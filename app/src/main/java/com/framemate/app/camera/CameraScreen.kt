package com.framemate.app.camera

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.camera.core.ImageCapture
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.R
import androidx.compose.material3.SliderDefaults
import com.framemate.app.ui.theme.FmType
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmColors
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clipToBounds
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
import com.framemate.app.analysis.loadImageAspect
import com.framemate.app.analysis.loadReferenceBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** 미리보기 크기를 재기 전 기본 비율 (세로 2:3). 실제로는 미리보기가 남는 공간을 다 쓰고, 참고 사진도 그 비율로 자른다. CameraController가 미리보기 범위대로 사진을 잘라 저장하므로 화면 = 실제 사진. */
const val CAMERA_ASPECT_RATIO = 2f / 3f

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
 * @param onReferenceSelected 새 참고 사진(앱 폴더 복사본) Uri. (참고 사진 켜기/끄기는 화면 안에서만 바뀌고 사진은 지우지 않음)
 * @param analyzer 구도 분석 모듈. null이면 분석 없이 카메라만 동작.
 * @param onPhotoCaptured 저장된 사진 Uri와 **셔터를 누른 순간의 구도 점수**(없으면 null).
 * @param guideOverlay 카메라 영역(2:3) 위에 그릴 가이드. UI 담당이 교체 가능.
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

    // 실제 미리보기 비율 (너비/높이). 화면 크기에 따라 정해지고, 참고 사진도 이 비율로 자른다.
    var viewAspect by remember { mutableFloatStateOf(CAMERA_ASPECT_RATIO) }

    // 참고 사진 켜기/끄기. 끄면 겹치기와 참고 비교만 멈추고 사진은 그대로 기억한다 (다시 켜면 바로 돌아옴).
    // 새 사진을 고르면 다시 켜진다.
    var referenceOn by rememberSaveable(referenceUri) { mutableStateOf(true) }
    val activeReference = referenceUri?.takeIf { referenceOn }

    // 따라 찍기: 세로 참고 사진이면 미리보기(= 찍히는 사진)를 참고 사진 비율에 맞춰 같은 모양으로 찍는다.
    // 가로 사진은 미리보기가 너무 납작해지므로 지금처럼 화면 비율로 가운데를 자른다.
    var frameAspect by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(activeReference) {
        frameAspect = activeReference?.let { loadImageAspect(context, it) }?.takeIf { it <= 1f }
    }

    // 참고 사진이 바뀌거나 켜고 끄면 미리보기와 같은 비율로 잘라서 분석 모듈에 전달
    LaunchedEffect(activeReference, analyzer, viewAspect) {
        if (analyzer == null) return@LaunchedEffect
        analysisResult = null
        analyzer.setReference(null) // Invalidate the previous photo before decoding the next one.
        val bitmap = activeReference?.let { loadReferenceBitmap(context, it, aspect = viewAspect) }
        if (activeReference != null && bitmap == null) {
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

    // 참고 사진 기본 투명도 35% (50%는 실제 카메라 화면이 잘 안 보여서 낮춤)
    var overlayAlpha by rememberSaveable { mutableFloatStateOf(0.35f) }
    var overlayVisible by rememberSaveable { mutableStateOf(true) }
    // 겹치기 방식: 원본(기본) → 윤곽선 → 흑백 순서로 바뀜
    var overlayStyle by rememberSaveable { mutableStateOf(OverlayStyle.ORIGINAL) }
    var outlineBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(referenceUri, viewAspect) {
        outlineBitmap = null
        val uri = referenceUri ?: return@LaunchedEffect
        val bitmap = loadReferenceBitmap(context, uri, aspect = viewAspect) ?: return@LaunchedEffect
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

    // 플래시 (학습 카메라와 같은 상단 바 버튼)
    var flashOn by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(flashOn) {
        controller.imageCaptureFlashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val score = if (showGuide) analysisResult?.score else null

    // ── 학습 카메라(정아람)와 같은 화면 구성 ──
    // 위: 미리보기 (아래 조작부를 뺀 남는 공간 전부. 상단 바 · 오른쪽 칩 · 코칭 카드가 겹침)
    // 아래: 목표 탭 · 투명도 · [참고 사진] 셔터 [겹치기]
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding(),
    ) {
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // 사진 영역: 세로 참고 사진이 있으면 그 비율, 없으면 남는 공간 전부.
            // 남는 위쪽은 상단 바 자리로 쓰이도록 아래에 붙인다.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(frameAspect?.let { Modifier.aspectRatio(it) } ?: Modifier.fillMaxSize())
                    // 사진 영역 밖으로 카메라 화면이 비치지 않게 자른다 (찍히는 사진 = 보이는 영역)
                    .clipToBounds()
                    .onSizeChanged {
                        analyzer?.setViewport(it.width, it.height)
                        if (it.width > 0 && it.height > 0) viewAspect = it.width.toFloat() / it.height
                    },
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            // SurfaceView는 위 clipToBounds로 잘리지 않아 사진 영역 밖까지 비친다. TextureView 방식으로 그린다.
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            this.controller = controller
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                if (activeReference != null && overlayVisible) {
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

                // 격자 · 인물 모서리 · 코칭 카드
                guideOverlay(if (showGuide) analysisResult else null, showGrid, goal)
            }

            // 상단 바: 닫기 · 구도 점수 · 격자 / 플래시
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIconButton(R.drawable.ic_close, "닫기", { backDispatcher?.onBackPressed() })
                CameraScoreBadge(score)
                Row {
                    BarIconButton(R.drawable.ic_grid, if (showGrid) "격자 끄기" else "격자 켜기", { showGrid = !showGrid },
                        tint = if (showGrid) null else FmColors.Fg3)
                    BarIconButton(R.drawable.ic_flash, if (flashOn) "플래시 끄기" else "플래시 켜기", { flashOn = !flashOn },
                        tint = if (flashOn) FmColors.Gold else null)
                }
            }

            // 오른쪽 칩 (학습 카메라 체크 칩 자리): 가이드 · 자동 · 겹치기 방식 · 참고 사진 켜기/끄기
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 60.dp, end = 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (analyzer != null) {
                    ToggleChip("가이드", showGuide) { showGuide = !showGuide }
                    ToggleChip("자동 촬영", autoCapture) { autoCapture = !autoCapture }
                }
                if (activeReference != null) {
                    ToggleChip(overlayStyle.label, on = true) {
                        overlayStyle = overlayStyle.next()
                    }
                }
                if (referenceUri != null) {
                    // 끄면 참고 없이 찍고, 다시 켜면 같은 사진으로 돌아온다 (사진은 지우지 않음)
                    ToggleChip("참고 사진", on = referenceOn) { referenceOn = !referenceOn }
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

        // ── 하단 조작부 (학습 카메라와 같은 구성, 필요한 높이만 차지) ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 목표 탭
            if (analyzer != null) {
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShootingGoal.entries.forEach { option ->
                        val selected = goal == option
                        Text(
                            option.label,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) FmColors.FocusText else FmColors.Fg3,
                            modifier = Modifier.clickable(enabled = !isCapturing) {
                                if (!selected) {
                                    goal = option
                                    analyzer.setGoal(option)
                                    analysisResult = null
                                }
                            },
                        )
                    }
                }
            }

            // 참고 사진 투명도
            if (activeReference != null) {
                Row(
                    modifier = Modifier.padding(horizontal = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "투명도 ${(overlayAlpha * 100).roundToInt()}%",
                        style = FmType.Caption,
                        modifier = Modifier.width(80.dp),
                    )
                    Slider(
                        value = overlayAlpha,
                        onValueChange = { overlayAlpha = it },
                        valueRange = 0.2f..0.9f,
                        enabled = overlayVisible,
                        colors = SliderDefaults.colors(
                            thumbColor = FmColors.Fg,
                            activeTrackColor = FmColors.Focus,
                            inactiveTrackColor = FmColors.Track,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // [참고 사진] 셔터 [겹치기] — 학습 카메라의 [지난 사진] 셔터 [후면 카메라] 자리
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp, end = 40.dp, top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 참고 사진 썸네일 (누르면 사진 고르기)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(FmColors.ChipStrong, FmShape)
                        .border(1.dp, FmColors.Border14, FmShape)
                        .clip(FmShape)
                        .clickable(onClickLabel = "참고 사진 고르기") {
                            pickReference.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (referenceUri != null) {
                        AsyncImage(
                            model = referenceUri,
                            contentDescription = "참고 사진 변경",
                            contentScale = ContentScale.Crop,
                            // 참고 사진을 꺼 두면 흐리게
                            modifier = Modifier.fillMaxSize().alpha(if (referenceOn) 1f else 0.4f),
                        )
                    } else {
                        Text("참고\n사진", style = FmType.numeric(11f), color = FmColors.Fg3, textAlign = TextAlign.Center)
                    }
                }

                ShutterButton(
                    highlighted = (score ?: 0) >= AUTO_CAPTURE_SCORE,
                    enabled = !isCapturing,
                    onClick = { capture() },
                )

                // 겹치기 켜기/끄기
                Text(
                    text = if (overlayVisible) "겹치기\n끄기" else "겹치기\n켜기",
                    style = FmType.numeric(11f),
                    color = if (activeReference != null) FmColors.Fg3 else FmColors.FgMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(enabled = activeReference != null) { overlayVisible = !overlayVisible }
                        .wrapContentHeight(),
                )
            }

            if (autoCapture && analyzer != null) {
                Text(
                    text = "자동 촬영 켜짐 · 구도 ${AUTO_CAPTURE_SCORE}점 이상이면 자동으로 찍어요",
                    style = FmType.Caption,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** 학습 카메라 칩과 같은 모양 (켜짐: 노랑, 꺼짐: 반투명 흰색) */
@Composable
internal fun ToggleChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = FmType.Chip,
        color = FmColors.Fg,
        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .padding(start = 6.dp)
            .background(if (on) FmColors.Focus else FmColors.OverlayLight, FmShape)
            .border(1.dp, FmColors.Border10, FmShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

/** 학습 카메라 셔터와 같은 모양. 구도가 기준 점수를 넘으면 테두리가 금색. */
@Composable
private fun ShutterButton(highlighted: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(76.dp)
            .border(4.dp, if (highlighted) FmColors.Gold else FmColors.Fg, CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = "촬영", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(60.dp)
                .background(if (enabled) FmColors.Fg else FmColors.FgMuted, CircleShape),
        )
    }
}
