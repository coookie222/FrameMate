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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.loadReferenceBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** 카메라 영역 비율. 촬영 사진(4:3 세로)과 같게 맞춰서 화면에 보이는 그대로 찍히게 한다. */
const val CAMERA_ASPECT_RATIO = 3f / 4f

/**
 * 따라 찍기 카메라 화면.
 *
 * - 후면 카메라 미리보기 + 촬영
 * - 갤러리에서 참고 사진 선택 (Android Photo Picker)
 * - 참고 사진 반투명 오버레이 + 투명도 조절 + 켜기/끄기
 * - [analyzer]가 있으면 실시간 구도 분석 → 점수·코칭 표시
 *
 * @param analyzer 구도 분석 모듈. null이면 분석 없이 카메라만 동작.
 * @param onPhotoCaptured 저장된 사진 Uri와 **셔터를 누른 순간의 구도 점수**(없으면 null).
 * @param guideOverlay 카메라 영역(3:4) 위에 그릴 가이드. UI 담당이 교체 가능.
 */
@Composable
fun CameraScreen(
    referenceUri: Uri?,
    analyzer: CompositionAnalyzer?,
    onReferenceSelected: (Uri) -> Unit,
    onPhotoCaptured: (uri: Uri, score: Int?) -> Unit,
    guideOverlay: @Composable BoxScope.(result: CompositionResult?, showGrid: Boolean) -> Unit =
        { result, showGrid -> DefaultGuideOverlay(result, showGrid, showBoxes = true) },
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }

    // ── 실시간 구도 분석 연결 ──
    var analysisResult by remember { mutableStateOf<CompositionResult?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }
    DisposableEffect(analyzer) {
        if (analyzer != null) {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            controller.setEnabledUseCases(
                CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
            )
            controller.setImageAnalysisAnalyzer(
                analysisExecutor,
                FrameAnalyzer(analyzer) { result ->
                    mainExecutor.execute { analysisResult = result }
                },
            )
        }
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            analysisResult = null
        }
    }

    // 참고 사진이 바뀌면 3:4로 잘라서 분석 모듈에 전달
    LaunchedEffect(referenceUri, analyzer) {
        if (analyzer == null) return@LaunchedEffect
        val bitmap = referenceUri?.let { loadReferenceBitmap(context, it) }
        if (referenceUri != null && bitmap == null) {
            Toast.makeText(context, "참고 사진을 분석용으로 불러오지 못했어요.", Toast.LENGTH_SHORT).show()
        }
        withContext(Dispatchers.Default) { analyzer.setReference(bitmap) }
    }

    var overlayAlpha by rememberSaveable { mutableFloatStateOf(0.4f) }
    var overlayVisible by rememberSaveable { mutableStateOf(true) }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var showGuide by rememberSaveable { mutableStateOf(true) }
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

            guideOverlay(if (showGuide) analysisResult else null, showGrid)

            // 오른쪽 위: 격자 / 가이드 켜기·끄기
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                ToggleChip("격자", showGrid) { showGrid = !showGrid }
                if (analyzer != null) {
                    ToggleChip("가이드", showGuide) { showGuide = !showGuide }
                }
            }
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
                        val scoreAtShutter = analysisResult?.score
                        takePhoto(
                            context = context,
                            controller = controller,
                            onSuccess = { uri ->
                                isCapturing = false
                                onPhotoCaptured(uri, scoreAtShutter)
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
private fun ToggleChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (on) Color.Black else Color.White,
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) Color.White else Color.Black.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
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
