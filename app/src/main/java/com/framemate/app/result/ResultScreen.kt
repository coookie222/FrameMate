package com.framemate.app.result

import android.media.ExifInterface
import android.graphics.BitmapFactory
import android.content.Context
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.framemate.app.ui.theme.FmColors
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import com.framemate.app.camera.CAMERA_ASPECT_RATIO
import com.framemate.app.camera.scoreColor

private enum class CompareMode { SideBySide, Blend }

/**
 * 촬영 결과 화면. 사진은 이미 갤러리에 저장된 상태.
 * 참고 사진이 있으면 "나란히 보기"와 "겹쳐 보기"로 비교할 수 있다.
 */
@Composable
fun ResultScreen(
    referenceUri: Uri?,
    capturedUri: Uri,
    score: Int?,
    onRetake: () -> Unit,
    /** 홈으로 나가기. null이면 버튼을 숨긴다 */
    onHome: (() -> Unit)? = null,
) {
    var mode by rememberSaveable { mutableStateOf(CompareMode.SideBySide) }
    // 겹쳐 보기: 내 사진 65% 위에 참고 사진이 35% 비치게 시작 (카메라 참고 사진 기본 투명도 35%와 맞춤)
    var blend by rememberSaveable { mutableFloatStateOf(0.65f) }

    BackHandler(onBack = onRetake)

    // 찍힌 사진의 실제 비율 (미리보기가 화면에 맞춰 늘어나므로 폰마다 다를 수 있음)
    val context = LocalContext.current
    val aspect = remember(capturedUri) { readPhotoAspect(context, capturedUri) ?: CAMERA_ASPECT_RATIO }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .systemBarsPadding()
            .padding(16.dp),
    ) {
        Text("촬영 결과", color = FmColors.Fg, style = MaterialTheme.typography.titleLarge)
        Text(
            "갤러리의 Pictures/FrameMate 폴더에 저장됐어요.",
            color = FmColors.Fg2,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (score != null) {
            Text(
                text = "촬영 순간 구도 점수: ${score}점",
                color = scoreColor(score),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(12.dp))

        if (referenceUri != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeButton("나란히 보기", mode == CompareMode.SideBySide) { mode = CompareMode.SideBySide }
                ModeButton("겹쳐 보기", mode == CompareMode.Blend) { mode = CompareMode.Blend }
            }
            Spacer(Modifier.height(12.dp))
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                referenceUri == null -> LabeledPhoto(capturedUri, "내 사진", aspect)

                mode == CompareMode.SideBySide -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledPhoto(referenceUri, "참고 사진", aspect, Modifier.weight(1f))
                    LabeledPhoto(capturedUri, "내 사진", aspect, Modifier.weight(1f))
                }

                else -> Box(
                    modifier = Modifier
                        .aspectRatio(aspect, matchHeightConstraintsFirst = true)
                        .clip(RoundedCornerShape(12.dp)),
                ) {
                    AsyncImage(
                        model = referenceUri,
                        contentDescription = "참고 사진",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    AsyncImage(
                        model = capturedUri,
                        contentDescription = "내 사진",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(blend),
                    )
                }
            }
        }

        if (referenceUri != null && mode == CompareMode.Blend) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("참고", color = FmColors.Fg)
                Slider(
                    value = blend,
                    onValueChange = { blend = it },
                    colors = SliderDefaults.colors(
                        thumbColor = FmColors.Fg,
                        activeTrackColor = FmColors.Focus,
                        inactiveTrackColor = FmColors.Track,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                Text("내 사진", color = FmColors.Fg)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onHome != null) {
                OutlinedButton(onClick = onHome, modifier = Modifier.weight(1f)) {
                    Text("홈으로", color = FmColors.Fg)
                }
            }
            Button(onClick = onRetake, modifier = Modifier.weight(1f)) {
                Text("다시 찍기")
            }
        }
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) Button(onClick = onClick) { Text(label) }
    else OutlinedButton(onClick = onClick) { Text(label, color = FmColors.Fg) }
}

@Composable
private fun LabeledPhoto(uri: Uri, label: String, aspect: Float, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(
            model = uri,
            contentDescription = label,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .weight(1f, fill = false)
                .aspectRatio(aspect, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(12.dp)),
        )
        Text(label, color = FmColors.Fg, modifier = Modifier.padding(top = 6.dp))
    }
}

/** 사진 파일의 너비/높이 비율 (EXIF 회전 반영). 읽지 못하면 null. */
/** 사진의 너비 ÷ 높이 (EXIF 회전 반영). 읽을 수 없으면 null */
internal fun readPhotoAspect(context: Context, uri: Uri): Float? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val rotation = context.contentResolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL
    val (w, h) = bounds.outWidth to bounds.outHeight
    if (w <= 0 || h <= 0) return@runCatching null
    val swapped = rotation == ExifInterface.ORIENTATION_ROTATE_90 || rotation == ExifInterface.ORIENTATION_ROTATE_270 ||
        rotation == ExifInterface.ORIENTATION_TRANSPOSE || rotation == ExifInterface.ORIENTATION_TRANSVERSE
    if (swapped) h.toFloat() / w else w.toFloat() / h
}.getOrNull()
