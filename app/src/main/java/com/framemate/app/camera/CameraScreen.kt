package com.framemate.app.camera

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.os.SystemClock
import androidx.compose.runtime.mutableLongStateOf
import coil.compose.AsyncImage
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.ShootingGoal
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import com.framemate.app.analysis.loadReferenceBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** 화면과 참고 사진 오버레이의 비율. 분석 좌표는 실제 PreviewView 변환으로 보정한다. */
const val CAMERA_ASPECT_RATIO = 3f / 4f

/** 참고 사진 겹치기 방식. 버튼을 누를 때마다 원본 → 윤곽선 → 흑백 순서로 바뀐다. */
enum class OverlayStyle(val label: String) {
    ORIGINAL("원본"),
    OUTLINE("윤곽선"),
    GRAYSCALE("흑백");

    fun next(): OverlayStyle = entries[(ordinal + 1) % entries.size]
}

/** 참고 사진 흑백 필터 */
private val GrayscaleFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** 자동 촬영 기준 점수 */
const val AUTO_CAPTURE_SCORE = 85

/** 자동 촬영 카운트다운 한 칸 시간 (2 → 1, 총 약 0.6초) */
private const val AUTO_CAPTURE_STEP_MS = 300L
/** 자동 촬영 직전, 이보다 오래된 분석 결과로는 찍지 않음 */
private const val AUTO_CAPTURE_MAX_RESULT_AGE_MS = 500L
/** 자동 촬영이 실패하면 이만큼 쉬었다가 다시 시도 */
private const val AUTO_CAPTURE_RETRY_AFTER_FAIL_MS = 2000L

/**
 * 따라 찍기 카메라 화면.
 *
 * - 후면 카메라 미리보기 + 촬영
 * - 갤러리에서 참고 사진 선택 (Android Photo Picker)
 * - 참고 사진 반투명 오버레이 + 투명도 조절 + 켜기/끄기
 * - [analyzer]가 있으면 실시간 구도 분석 → 점수·코칭 표시
 * - 자동 촬영: 점수가 [AUTO_CAPTURE_SCORE] 이상으로 유지되면 카운트다운 후 촬영
 *
 * @param onReferenceSelected 새 참고 사진(앱 폴더 복사본) Uri. 해제하면 null.
 * @param analyzer 구도 분석 모듈. null이면 분석 없이 카메라만 동작.
 * @param onPhotoCaptured 저장된 사진 Uri와 **셔터를 누른 순간의 구도 점수**(없으면 null).
 * @param guideOverlay 카메라 영역(3:4) 위에 그릴 가이드. UI 담당이 교체 가능.
 */
@Composable
fun CameraScreen(
    referenceUri: Uri?,
    analyzer: CompositionAnalyzer?,
    onReferenceSelected: (Uri?) -> Unit,
    onPhotoCaptured: (uri: Uri, score: Int?) -> Unit,
    /** 고른 참고 사진을 어느 칸에 기억할지 (홈 따라 찍기 / 포토스팟) */
    referenceSlot: ReferenceSlot = ReferenceSlot.FOLLOW,
    guideOverlay: @Composable BoxScope.(result: CompositionResult?, showGrid: Boolean, goal: ShootingGoal) -> Unit =
        { result, showGrid, goal -> DefaultGuideOverlay(result, showGrid, showBoxes = true, goal = goal) },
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
    // 마지막 분석 결과를 받은 시각. 자동 촬영 직전에 결과가 오래되지 않았는지 확인할 때 씀
    var analysisAt by remember { mutableLongStateOf(0L) }

    // 화면이 RESUMED일 때만 자동 촬영. 홈 버튼, 사진 고르기 화면 등으로 나가면 결과도 비움
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!isResumed) analysisResult = null
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }
    DisposableEffect(analyzer) {
        val active = AtomicBoolean(true)
        var frameAnalyzer: FrameAnalyzer? = null
        if (analyzer != null) {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            controller.setEnabledUseCases(
                CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
            )
            controller.setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            frameAnalyzer = FrameAnalyzer(analyzer) { result ->
                mainExecutor.execute {
                    if (active.get() && analyzer.isCurrent(result)) {
                        analysisResult = result
                        analysisAt = SystemClock.elapsedRealtime()
                    }
                }
            }
            controller.setImageAnalysisAnalyzer(analysisExecutor, frameAnalyzer)
        }
        onDispose {
            active.set(false)
            frameAnalyzer?.close()
            controller.clearImageAnalysisAnalyzer()
            controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            analysisResult = null
        }
    }

    // 참고 사진이 바뀌면 3:4로 잘라서 분석 모듈에 전달
    LaunchedEffect(referenceUri, analyzer) {
        if (analyzer == null) return@LaunchedEffect
        analysisResult = null
        analyzer.setReference(null) // Invalidate the previous photo before decoding the next one.
        val bitmap = referenceUri?.let { loadReferenceBitmap(context, it) }
        if (referenceUri != null && bitmap == null) {
            Toast.makeText(context, "참고 사진을 분석용으로 불러오지 못했어요.", Toast.LENGTH_SHORT).show()
        }
        withContext(Dispatchers.Default) {
            coroutineContext.ensureActive()
            analyzer.setReference(bitmap)
        }
    }

    var goal by rememberSaveable { mutableStateOf(ShootingGoal.REFERENCE) }
    LaunchedEffect(analyzer, goal) {
        analyzer?.setGoal(goal)
        analysisResult = null
    }

    var overlayAlpha by rememberSaveable { mutableFloatStateOf(0.5f) }
    var overlayVisible by rememberSaveable { mutableStateOf(true) }
    // 겹치기 방식: 원본(기본) → 윤곽선 → 흑백 순서로 바뀜
    var overlayStyle by rememberSaveable { mutableStateOf(OverlayStyle.ORIGINAL) }
    var outlineBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(referenceUri) {
        outlineBitmap = null
        val uri = referenceUri ?: return@LaunchedEffect
        val bitmap = loadReferenceBitmap(context, uri) ?: return@LaunchedEffect
        outlineBitmap = makeReferenceOutline(bitmap)
    }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var showGuide by rememberSaveable { mutableStateOf(true) }
    var isCapturing by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val pickReference = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        // 앱을 다시 켜도 쓸 수 있게 앱 폴더에 복사본을 만들어서 사용
        scope.launch {
            val local = ReferenceStore.import(context, picked, referenceSlot)
            if (local != null) {
                // 이전 참고 사진의 분석 결과가 남지 않게 초기화 (분석 모듈 PR #2)
                analyzer?.setReference(null)
                analysisResult = null
                onReferenceSelected(local)
            } else {
                Toast.makeText(context, "참고 사진을 불러오지 못했어요.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── 촬영 (셔터 버튼 / 자동 촬영 공용) ──
    // 자동 촬영이 실패하면 잠깐 쉬었다가 다시 시도 (저장 공간 부족 등으로 실패가 반복될 때 토스트가 쏟아지지 않게)
    var autoPaused by remember { mutableStateOf(false) }
    LaunchedEffect(autoPaused) {
        if (autoPaused) {
            delay(AUTO_CAPTURE_RETRY_AFTER_FAIL_MS)
            autoPaused = false
        }
    }

    fun capture(fromAuto: Boolean = false) {
        if (isCapturing) return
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
                if (fromAuto) autoPaused = true
                Toast.makeText(context, "촬영에 실패했어요: ${e.message}", Toast.LENGTH_SHORT).show()
            },
        )
    }

    // ── 자동 촬영: 점수가 기준 이상으로 잠깐 유지되면 카운트다운 후 촬영 ──
    var autoCapture by rememberSaveable { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    fun scoreIsFreshAndHigh(): Boolean =
        (analysisResult?.score ?: 0) >= AUTO_CAPTURE_SCORE &&
            SystemClock.elapsedRealtime() - analysisAt <= AUTO_CAPTURE_MAX_RESULT_AGE_MS
    val readyForAuto = autoCapture && isResumed && !isCapturing && !autoPaused &&
        (analysisResult?.score ?: 0) >= AUTO_CAPTURE_SCORE
    LaunchedEffect(readyForAuto) {
        if (!readyForAuto) {
            countdown = null
            return@LaunchedEffect
        }
        // 점수가 중간에 떨어지거나 화면을 벗어나면 readyForAuto가 false가 되어 이 카운트다운은 자동 취소됨.
        // 카운트다운 사이에 분석이 늦어 결과가 오래됐으면 찍지 않고, 새 결과가 오면 카운트다운을 다시 시작함
        runAutoCapture(
            steps = 2,
            stepMs = AUTO_CAPTURE_STEP_MS,
            wait = { delay(it) },
            onCountdown = { countdown = it },
            canShoot = { isResumed && scoreIsFreshAndHigh() },
            awaitFreshResult = {
                snapshotFlow { analysisAt }
                    .first { SystemClock.elapsedRealtime() - it <= AUTO_CAPTURE_MAX_RESULT_AGE_MS }
            },
            shoot = { capture(fromAuto = true) },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding(),
    ) {
        // 카메라는 위쪽에 붙이고, 남는 공간은 아래 조작부가 쓰도록
        Spacer(Modifier.height(8.dp))

        // ── 카메라 영역 (미리보기 + 참고 사진 오버레이 + 가이드) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CAMERA_ASPECT_RATIO)
                .onSizeChanged { analyzer?.setViewport(it.width, it.height) },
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
                val outline = outlineBitmap
                if (overlayStyle == OverlayStyle.OUTLINE && outline != null) {
                    // 윤곽선 모드: 흰 선만 겹쳐서 실제 카메라 화면이 또렷하게 보임
                    Image(
                        bitmap = outline.asImageBitmap(),
                        contentDescription = "참고 사진 윤곽선",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(overlayAlpha),
                    )
                } else if (overlayStyle != OverlayStyle.OUTLINE) {
                    // 흑백: 색이 섞여 탁해지지 않게 / 원본: 사진 그대로
                    AsyncImage(
                        model = referenceUri,
                        contentDescription = "참고 사진",
                        contentScale = ContentScale.Crop,
                        colorFilter = if (overlayStyle == OverlayStyle.GRAYSCALE) GrayscaleFilter else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(overlayAlpha),
                    )
                }
            }

            guideOverlay(if (showGuide) analysisResult else null, showGrid, goal)

            // 오른쪽 위: 격자 / 가이드 / 자동 촬영 켜기·끄기, 참고 사진 해제
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row {
                    ToggleChip("격자", showGrid) { showGrid = !showGrid }
                    if (analyzer != null) {
                        ToggleChip("가이드", showGuide) { showGuide = !showGuide }
                        ToggleChip("자동", autoCapture) { autoCapture = !autoCapture }
                    }
                }
                if (referenceUri != null) {
                    ToggleChip(overlayStyle.label, on = true) {
                        overlayStyle = overlayStyle.next()
                    }
                    ToggleChip("참고 해제 ✕", on = false) {
                        scope.launch {
                            ReferenceStore.clear(context, referenceSlot)
                            analyzer?.setReference(null)
                            analysisResult = null
                            onReferenceSelected(null)
                        }
                    }
                }
            }

            // 자동 촬영 카운트다운
            countdown?.let { n ->
                Text(
                    text = n.toString(),
                    color = Color.White,
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        if (autoCapture && analyzer != null) {
            Text(
                text = "자동 촬영 켜짐 · 구도 ${AUTO_CAPTURE_SCORE}점 이상이면 자동으로 찍어요",
                color = Color.LightGray,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 8.dp),
            )
        }

        // ── 하단 조작부 ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (analyzer != null) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    ShootingGoal.entries.forEach { option ->
                        TextButton(onClick = {
                            goal = option
                            analyzer.setGoal(option)
                            analysisResult = null
                        }) { Text(option.label, color = if (goal == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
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
                        valueRange = 0.2f..0.9f,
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
                    onClick = { capture() },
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
