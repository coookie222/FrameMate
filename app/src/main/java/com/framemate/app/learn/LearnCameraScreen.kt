package com.framemate.app.learn

import androidx.compose.foundation.layout.Spacer
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.framemate.app.R
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.camera.CameraScoreBadge
import com.framemate.app.camera.CoachingCard
import com.framemate.app.camera.ToggleChip
import com.framemate.app.camera.rememberHeldCoaching
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import com.framemate.app.data.PracticeRecord
import com.framemate.app.home.PhotoThumbnail
import com.framemate.app.travel.DeviceRollEffect
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

/**
 * L04 · L05 · L06 학습 카메라.
 *
 * 분석 모듈([analyzer])이 주는 인물 영역으로 [LearningCoach]가 목표별 코칭을 만들고,
 * [CoachingStabilizer]가 깜빡임 없이 한 가지씩 보여준다.
 * 학습 사진은 앱 안에 먼저 저장하고, 리포트에서 "갤러리에 저장"을 눌러야 갤러리로 복사된다.
 */
@Composable
fun LearnCameraScreen(
    initialGoal: LearningGoal,
    analyzer: CompositionAnalyzer,
    lastRecord: PracticeRecord?,
    onClose: () -> Unit,
    onWhy: (CheckKind) -> Unit,
    onOpenRecord: (PracticeRecord) -> Unit,
    onCaptured: (goal: LearningGoal, coaching: Coaching, photo: File) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var goal by rememberSaveable { mutableStateOf(initialGoal) }
    // 사진 비율 3:4 ↔ 2:3 (오른쪽 위 칩). 인물 중심은 2:3, 풍경 + 인물은 3:4가 기본. 삼분할은 2:3 고정
    var portraitWide by rememberSaveable { mutableStateOf(false) }
    var sceneryWide by rememberSaveable { mutableStateOf(true) }
    val wide = when (goal) {
        LearningGoal.PORTRAIT -> portraitWide
        LearningGoal.SCENERY -> sceneryWide
        LearningGoal.THIRDS -> false
    }

    // ── 카메라 권한 ──
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(hasPermission()) }
    var resumed by remember(lifecycleOwner) { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    LaunchedEffect(Unit) {
        if (!granted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    // 설정에서 권한을 켜고 돌아오면 바로 시작
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    granted = hasPermission()
                    denied = !granted
                    resumed = true
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ── 코칭 상태: 화면/리포트는 동일한 최신 분석 결과를 사용 ──
    var frame by remember { mutableStateOf(LearningFrame()) }
    val subject = frame.subject
    val coaching = frame.coaching
    val currentGoal by rememberUpdatedState(goal)
    var session by remember { mutableStateOf<LearningAnalysisSession?>(null) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    var flashOn by rememberSaveable { mutableStateOf(false) }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var capturing by remember { mutableStateOf(false) }

    val controller = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        }
    }
    LaunchedEffect(flashOn) {
        controller.imageCaptureFlashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    // 상단 바(닫기·점수·플래시)가 미리보기 위를 덮는 높이. 머리 위 여백은 이 아래부터 잰다.
    val topBarHeight = 56.dp
    val topBarPx = with(LocalDensity.current) { topBarHeight.roundToPx() }
    // 3:4처럼 사진 영역이 미리보기 칸보다 작으면 위쪽이 비어서 상단 바가 사진을 덜 가린다. 실제로 가리는 높이만 뺀다
    var areaHeight by remember { mutableStateOf(0) }
    val coveredPx = if (areaHeight > 0 && viewport.height > 0)
        (topBarPx - (areaHeight - viewport.height)).coerceIn(0, topBarPx) else topBarPx
    val coveredDp = with(LocalDensity.current) { coveredPx.toDp() }
    LaunchedEffect(session, coveredPx) { session?.setTopInset(coveredPx) }
    DisposableEffect(lifecycleOwner, analyzer, granted, resumed) {
        if (!granted || !resumed) return@DisposableEffect onDispose { }
        val executor = Executors.newSingleThreadExecutor()
        val binding = LearningAnalysisSession(analyzer, currentGoal, ContextCompat.getMainExecutor(context)) {
            frame = it
        }
        binding.setTopInset(coveredPx)
        binding.setViewport(viewport.width, viewport.height)
        session = binding
        controller.setImageAnalysisAnalyzer(executor, binding)
        try {
            controller.bindToLifecycle(lifecycleOwner)
        } catch (_: Exception) {
            binding.close()
            session = null
            frame = LearningFrame()
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            Toast.makeText(context, "카메라를 시작하지 못했어요. 권한을 확인한 뒤 다시 열어 주세요.", Toast.LENGTH_LONG).show()
        }
        onDispose {
            binding.close()
            session = null
            frame = LearningFrame()
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            executor.shutdown()
        }
    }
    // 전신 사진에서 휴대폰을 아래로 숙여 찍는지 보기 위한 앞뒤 기울기 (#38), 풍경 + 인물의 좌우 수평
    DeviceRollEffect(onRoll = { session?.setRoll(it) }, onPitch = { session?.setPitch(it) })
    LaunchedEffect(session) {
        while (isActive && session != null) {
            delay(250)
            session?.snapshot() // Clear stale scores even if the camera stops producing frames.
        }
    }

    val evaluated = coaching as? Coaching.Evaluated

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding(),
    ) {
        // 따라 찍기 카메라와 같은 배치: 위에 미리보기(남는 공간 전부), 아래 조작부(필요한 높이만)
        Spacer(Modifier.height(8.dp))
        // ── 미리보기 영역 (사진은 화면에 보이는 범위대로 저장됨) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { areaHeight = it.height }
                .background(Brush.verticalGradient(listOf(Color(0xFF4A5862), Color(0xFF737A70), Color(0xFF4F4A3E)))),
        ) {
            if (granted) {
                // 3:4를 고르면 그 비율로, 2:3이면 지금처럼 남는 공간 전부(약 2:3)로 찍는다. 남는 위쪽은 상단 바 자리
                val frameAspect = if (wide) WIDE_PHOTO_ASPECT else null
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(frameAspect?.let { Modifier.aspectRatio(it) } ?: Modifier.fillMaxSize())
                        .clipToBounds(),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                // 사진 영역 밖으로 비치지 않게 TextureView 방식 (따라 찍기 카메라와 같음, #49)
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                this.controller = controller
                            }
                        },
                        modifier = Modifier.fillMaxSize().onSizeChanged {
                            viewport = it
                            session?.setViewport(it.width, it.height)
                        },
                    )
                    LearnOverlay(goal, coaching, subject, showGrid, measureTop = coveredDp)
                }
            }

            // 사진 비율 바꾸기 (누를 때마다 3:4 ↔ 2:3). 인물 중심·풍경 + 인물에서만
            if (granted && goal != LearningGoal.THIRDS) {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 60.dp, end = 12.dp)) {
                    ToggleChip(if (wide) "3:4" else "2:3", on = true) {
                        if (goal == LearningGoal.PORTRAIT) portraitWide = !portraitWide else sceneryWide = !sceneryWide
                    }
                }
            }

            // 상단 바: 닫기 · 구도 점수 · 플래시(또는 격자)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIconButton(R.drawable.ic_close, "닫기", onClose)
                // 따라 찍기 카메라와 같은 점수 배지
                CameraScoreBadge(evaluated?.score)
                if (goal == LearningGoal.THIRDS) {
                    BarIconButton(R.drawable.ic_grid, if (showGrid) "격자 끄기" else "격자 켜기", { showGrid = !showGrid },
                        tint = if (showGrid) null else FmColors.Fg3)
                } else {
                    BarIconButton(R.drawable.ic_flash, if (flashOn) "플래시 끄기" else "플래시 켜기", { flashOn = !flashOn },
                        tint = if (flashOn) FmColors.Gold else null)
                }
            }

            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            ) {
                if (granted) {
                    // 따라 찍기 카메라와 같은 코칭 카드 (체크리스트 + 행동 문구 + 숫자)
                    val card = rememberHeldCoaching(LearnCardWriter.write(coaching, subject, frame.hint))
                    val whyKind = evaluated?.primary?.kind
                    AnimatedContent(
                        targetState = card,
                        contentKey = { it?.title },
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "learnCoaching",
                    ) { current ->
                        if (current != null) {
                            CoachingCard(
                                current,
                                actionLabel = if (whyKind != null && !current.good) "왜 그런가요?" else null,
                                onAction = { whyKind?.let(onWhy) },
                            )
                        }
                    }
                } else if (denied) {
                    CameraPermissionCard(
                        onOpenSettings = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                            )
                        },
                        onLater = onClose,
                    )
                }
            }
        }

        // ── 하단 조작부 ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(FmColors.SurfaceBase)
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LearningGoal.entries.forEach { g ->
                    val selected = g == goal
                    Text(
                        g.tabLabel,
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 22.95.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) FmColors.FocusText else FmColors.Fg3,
                        ),
                        modifier = Modifier.clickable(enabled = !capturing) {
                            if (goal != g) {
                                goal = g
                                frame = LearningFrame()
                                session?.setGoal(g)
                            }
                        },
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp, end = 40.dp, top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PhotoThumbnail(
                    lastRecord?.photoPath,
                    Modifier
                        .size(48.dp)
                        .border(1.dp, FmColors.Border14, FmShape)
                        .clickable(enabled = lastRecord != null) { lastRecord?.let(onOpenRecord) },
                )
                Shutter(
                    highlighted = evaluated?.success == true,
                    enabled = granted && resumed && session != null && !capturing,
                    onClick = {
                        capturing = true
                        val captureSession = session
                        val atShutter = captureSession?.snapshot()?.coaching ?: Coaching.Searching
                        val shotGoal = goal
                        capturePhoto(
                            context = context,
                            controller = controller,
                            mirrored = false,
                            onSaved = { file ->
                                capturing = false
                                if (session !== captureSession || captureSession == null) {
                                    // 촬영 중 화면이 바뀌면 결과를 리포트로 넘기지 않으므로 사진 파일도 남기지 않는다
                                    file.delete()
                                    Toast.makeText(context, "화면이 바뀌어 방금 찍은 사진은 저장하지 않았어요", Toast.LENGTH_SHORT).show()
                                } else {
                                    onCaptured(shotGoal, atShutter, file)
                                }
                            },
                            onError = { e ->
                                capturing = false
                                if (session === captureSession) {
                                    Toast.makeText(context, "촬영에 실패했어요: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    },
                )
                // 카메라 전환 버튼 자리: 셔터가 가운데에 오도록 빈칸으로 둔다
                Spacer(Modifier.size(48.dp))
            }
        }
    }
}

@Composable
private fun Shutter(highlighted: Boolean, enabled: Boolean, onClick: () -> Unit) {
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

/** 학습 사진을 앱 내부 저장소(files/learning)에 저장한다. */
private fun capturePhoto(
    context: android.content.Context,
    controller: LifecycleCameraController,
    mirrored: Boolean,
    onSaved: (File) -> Unit,
    onError: (Exception) -> Unit,
) {
    val dir = File(context.filesDir, LEARNING_PHOTO_DIR).apply { mkdirs() }
    val name = "FrameMate_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.KOREA).format(System.currentTimeMillis())
    val file = File(dir, "$name.jpg")
    val options = ImageCapture.OutputFileOptions.Builder(file)
        .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = mirrored })
        .build()
    controller.takePicture(
        options,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) = onSaved(file)
            override fun onError(exception: ImageCaptureException) = onError(exception)
        },
    )
}

/** 학습 카메라에서 칩으로 고르는 넓은 사진 비율 (세로 3:4, 너비/높이) */
const val WIDE_PHOTO_ASPECT = 3f / 4f

const val LEARNING_PHOTO_DIR = "learning"
