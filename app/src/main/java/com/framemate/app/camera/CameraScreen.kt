package com.framemate.app.camera

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlin.math.roundToInt

/** 카메라 영역 비율. 촬영 사진(4:3 세로)과 같게 맞춰서 화면에 보이는 그대로 찍히게 한다. */
const val CAMERA_ASPECT_RATIO = 3f / 4f

/**
 * 따라 찍기 카메라 화면.
 *
 * - 후면 카메라 미리보기 + 촬영
 * - 갤러리에서 참고 사진 선택 (Android Photo Picker)
 * - 참고 사진 반투명 오버레이 + 투명도 조절 + 켜기/끄기
 *
 * @param guideOverlay 3주차에 구도 점수·코칭 팝업을 카메라 위에 그릴 자리.
 *                     카메라 영역(3:4)과 같은 크기의 Box 안에서 호출된다.
 */
@Composable
fun CameraScreen(
    referenceUri: Uri?,
    onReferenceSelected: (Uri) -> Unit,
    onPhotoCaptured: (Uri) -> Unit,
    guideOverlay: @Composable BoxScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val controller = remember {
        LifecycleCameraController(context).apply {
            // 3주차: 구도 분석을 붙일 때 IMAGE_ANALYSIS도 켜고 setImageAnalysisAnalyzer() 연결
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }

    var overlayAlpha by rememberSaveable { mutableFloatStateOf(0.4f) }
    var overlayVisible by rememberSaveable { mutableStateOf(true) }
    var isCapturing by remember { mutableStateOf(false) }

    val pickReference = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onReferenceSelected(uri) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding(),
    ) {
        Spacer(Modifier.weight(1f))

        // ── 카메라 영역 (미리보기 + 참고 사진 오버레이 + 가이드) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CAMERA_ASPECT_RATIO),
        ) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        this.controller = controller
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (referenceUri != null && overlayVisible) {
                AsyncImage(
                    model = referenceUri,
                    contentDescription = "참고 사진",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(overlayAlpha),
                )
            }

            guideOverlay()
        }

        // ── 하단 조작부 ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.4f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            if (referenceUri != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "투명도 ${(overlayAlpha * 100).roundToInt()}%",
                        color = Color.White,
                        modifier = Modifier.width(96.dp),
                    )
                    Slider(
                        value = overlayAlpha,
                        onValueChange = { overlayAlpha = it },
                        valueRange = 0.1f..0.9f,
                        enabled = overlayVisible,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        pickReference.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.width(110.dp),
                ) {
                    Text(if (referenceUri == null) "참고 사진" else "사진 변경", color = Color.White)
                }

                ShutterButton(
                    enabled = !isCapturing,
                    onClick = {
                        isCapturing = true
                        takePhoto(
                            context = context,
                            controller = controller,
                            onSuccess = { uri ->
                                isCapturing = false
                                onPhotoCaptured(uri)
                            },
                            onFailure = { e ->
                                isCapturing = false
                                Toast.makeText(
                                    context,
                                    "촬영에 실패했어요: ${e.message}",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    },
                )

                TextButton(
                    onClick = { overlayVisible = !overlayVisible },
                    enabled = referenceUri != null,
                    modifier = Modifier.width(110.dp),
                ) {
                    Text(
                        text = if (overlayVisible) "겹치기 끄기" else "겹치기 켜기",
                        color = if (referenceUri != null) Color.White else Color.Gray,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(76.dp)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color.Gray)
            .clickable(enabled = enabled, onClick = onClick),
    )
}
