package com.framemate.app.learn

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.R
import com.framemate.app.data.PracticeRecord
import com.framemate.app.data.RecordedCheck
import com.framemate.app.home.PhotoThumbnail
import com.framemate.app.camera.CAMERA_ASPECT_RATIO
import com.framemate.app.result.readPhotoAspect
import android.net.Uri
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.components.DarkChip
import com.framemate.app.ui.components.FmTopBar
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.SecondaryButton
import com.framemate.app.ui.components.bottomDivider
import com.framemate.app.ui.components.fmCard
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** L07 촬영 리포트 */
@Composable
fun ReportScreen(
    record: PracticeRecord,
    previous: PracticeRecord?,
    onClose: () -> Unit,
    onRetake: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        FmTopBar(
            title = "촬영 리포트",
            centerTitle = true,
            navigation = { BarIconButton(R.drawable.ic_close, "닫기", onClose) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp),
        ) {
            // 찍은 사진을 자르지 않고 원래 비율 그대로 보여 준다 (세로 사진은 높이 420dp까지, 가운데 정렬)
            val photoAspect = remember(record.photoPath) {
                record.photoPath?.let { readPhotoAspect(context, Uri.fromFile(File(it))) } ?: CAMERA_ASPECT_RATIO
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.aspectRatio(photoAspect)) {
                    PhotoThumbnail(record.photoPath, Modifier.fillMaxSize())
                    DarkChip(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 12.dp)
                            .height(28.dp),
                    ) {
                        Text("${record.goal.label} · ${relativeTime(record.createdAt)}", style = FmType.Chip.copy(color = FmColors.OnDark))
                    }
                }
            }

            Row(
                modifier = Modifier.padding(top = 16.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(record.score?.toString() ?: "—", style = FmType.numeric(52f, FontWeight.SemiBold))
                Column(Modifier.padding(bottom = 4.dp)) {
                    Text("구도 점수", style = FmType.Caption)
                    ScoreDelta(record, previous)
                }
            }

            Spacer(Modifier.height(14.dp))
            if (record.checks.isEmpty()) {
                Text(
                    "촬영할 때 인물을 찾지 못해서 구도를 평가하지 못했어요.",
                    style = FmType.Body,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fmCard()
                        .padding(16.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fmCard()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    record.checks.forEachIndexed { i, check ->
                        CheckRow(check, divider = i < record.checks.lastIndex)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FmColors.Focus.copy(alpha = 0.18f), FmShape)
                    .border(1.dp, FmColors.Gold.copy(alpha = 0.35f), FmShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painterResource(R.drawable.ic_bulb),
                    contentDescription = null,
                    modifier = Modifier.padding(top = 3.dp),
                )
                Text(
                    reportInsight(record, previous),
                    style = TextStyle(fontSize = 14.sp, lineHeight = 23.1.sp, color = FmColors.Fg),
                )
            }
            Spacer(Modifier.height(24.dp))
        }

        Row(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryButton("다시 찍기", onRetake, Modifier.weight(128f))
            PrimaryButton(
                text = if (record.savedToGallery) "갤러리에 저장됨" else "갤러리에 저장",
                enabled = !record.savedToGallery && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { copyToGallery(context, File(record.photoPath)) }
                        saving = false
                        if (ok) onSaved()
                        Toast.makeText(
                            context,
                            if (ok) "갤러리의 Pictures/FrameMate 폴더에 저장했어요." else "사진을 저장하지 못했어요.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.weight(180f),
            )
        }
    }
}

@Composable
private fun ScoreDelta(record: PracticeRecord, previous: PracticeRecord?) {
    val now = record.score
    val before = previous?.score
    val (text, color) = when {
        now == null -> "평가 없음" to FmColors.Fg3
        before == null -> "첫 기록이에요" to FmColors.Fg3
        now >= before -> "지난번보다 +${now - before}" to FmColors.OkText
        else -> "지난번보다 ${now - before}" to FmColors.AdjustText
    }
    Text(text, style = FmType.Label.copy(fontWeight = FontWeight.Bold, color = color))
}

@Composable
private fun CheckRow(check: RecordedCheck, divider: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (divider) Modifier.bottomDivider() else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painterResource(if (check.ok) R.drawable.ic_check_18 else R.drawable.ic_exclaim_18),
            contentDescription = if (check.ok) "통과" else "고칠 항목",
            modifier = Modifier.size(18.dp),
        )
        Text(
            check.kind.reportLabel,
            style = TextStyle(fontSize = 15.sp, lineHeight = 25.5.sp, color = FmColors.Fg),
            modifier = Modifier.weight(1f),
        )
        val numeric = check.display.any { it.isDigit() }
        Text(
            check.display,
            style = if (numeric) FmType.numeric(12.5f, FontWeight.Normal).copy(lineHeight = 20.sp)
            else FmType.Caption.copy(color = FmColors.Fg),
        )
        if (check.target != check.display && numeric) {
            Text("/ ${check.target.removeSuffix("%")}", style = FmType.Caption)
        }
    }
}

/** 리포트 아래 한 줄 조언. 지난 기록과 비교해 좋아진 항목이 있으면 먼저 칭찬한다. */
fun reportInsight(record: PracticeRecord, previous: PracticeRecord?): String {
    if (record.checks.isEmpty()) return "상반신이 화면에 들어오게 하고 다시 찍어 보세요."
    val improved = previous?.checks?.let { before ->
        record.checks.firstNotNullOfOrNull { now ->
            val old = before.firstOrNull { it.kind == now.kind } ?: return@firstNotNullOfOrNull null
            if (!old.ok && now.ok) now to old else null
        }
    }
    val failing = record.checks.firstOrNull { it.kind == record.primaryKind } ?: record.checks.firstOrNull { !it.ok }
    val tail = when {
        failing != null -> "다음엔 ${failing.kind.reportLabel}만 맞춰 보세요 (지금 ${failing.display}, 목표 ${failing.target})."
        else -> "모든 기준을 맞췄어요. 다른 장소에서도 같은 구도로 연습해 보세요."
    }
    return if (improved != null) {
        val (now, old) = improved
        "${withIGa(now.kind.reportLabel)} ${old.display}에서 ${withRo(now.display)} 좋아졌어요. $tail"
    } else tail
}

/** "방금 전" / "5분 전" / "3시간 전" / 그 이전은 날짜 */
fun relativeTime(time: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = abs(now - time) / 60_000
    return when {
        minutes < 1 -> "방금 전"
        minutes < 60 -> "${minutes}분 전"
        minutes < 24 * 60 -> "${minutes / 60}시간 전"
        else -> com.framemate.app.home.relativeDay(time, now)
    }
}

/** 앱 안에 저장된 학습 사진을 갤러리(Pictures/FrameMate)로 복사한다. */
internal fun copyToGallery(context: Context, file: File): Boolean {
    // 다른 기기에서 찍은 기록은 사진 파일이 이 기기에 없다. 빈 갤러리 항목을 만들지 않도록 먼저 확인.
    if (!file.exists()) return false
    val resolver = context.contentResolver
    var pendingUri: android.net.Uri? = null
    return try {
        // 원본을 열 수 없는 경우에는 갤러리 항목을 만들지 않는다.
        file.inputStream().use { input ->
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FrameMate")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            pendingUri = uri
            val output = resolver.openOutputStream(uri)
                ?: throw java.io.IOException("Cannot open gallery output")
            output.use { input.copyTo(it) }
            val published = resolver.update(uri, ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }, null, null)
            check(published == 1) { "Cannot publish gallery photo" }
        }
        true
    } catch (_: Exception) {
        pendingUri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
        false
    }
}
