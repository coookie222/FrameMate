package com.framemate.app.learn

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
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import com.framemate.app.camera.FrameAnalyzer
import com.framemate.app.data.PracticeRecord
import com.framemate.app.home.PhotoThumbnail
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    // ── 카메라 권한 ──
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(hasPermission()) }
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
            if (event == Lifecycle.Event.ON_RESUME && hasPermission()) {
                granted = true
                denied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ── 코칭 상태 ──
    val stabilizer = remember { CoachingStabilizer() }
    var subject by remember { mutableStateOf<SubjectBox?>(null) }
    var coaching by remember { mutableStateOf<Coaching>(Coaching.Searching) }
    val currentGoal by rememberUpdatedState(goal)
    LaunchedEffect(goal) {
        stabilizer.reset()
        coaching = Coaching.Searching
    }

    var flashOn by rememberSaveable { mutableStateOf(false) }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var frontCamera by rememberSaveable { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }

    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        }
    }
    LaunchedEffect(frontCamera) {
        controller.cameraSelector =
            if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }
    LaunchedEffect(flashOn) {
        controller.imageCaptureFlashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }
    // 학습 모드는 참고 사진 없이 분석
    LaunchedEffect(analyzer) {
        withContext(Dispatchers.Default) { analyzer.setReference(null) }
    }
    if (granted) {
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        DisposableEffect(lifecycleOwner, analyzer) {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            controller.setImageAnalysisAnalyzer(
                analysisExecutor,
                FrameAnalyzer(analyzer) { result ->
                    mainExecutor.execute {
                        val box = result.subjectBox
                            ?.takeIf { result.personDetected }
                            ?.let { SubjectBox(it.left, it.top, it.right, it.bottom) }
                        subject = smooth(subject, box)
                        coaching = stabilizer.update(
                            LearningCoach.evaluate(currentGoal, subject),
                            System.currentTimeMillis(),
                        )
                    }
                },
            )
            controller.bindToLifecycle(lifecycleOwner)
            onDispose {
                controller.clearImageAnalysisAnalyzer()
                controller.unbind()
            }
        }
        DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val evaluated = coaching as? Coaching.Evaluated

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase),
    ) {
        // ── 미리보기 영역 ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Brush.verticalGradient(listOf(Color(0xFF4A5862), Color(0xFF737A70), Color(0xFF4F4A3E)))),
        ) {
            if (granted) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            this.controller = controller
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                LearnOverlay(goal, coaching, subject, showGrid, measureTop = topInset + 56.dp)
            }

            // 상단 바: 닫기 · 구도 점수 · 플래시(또는 격자)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarIconButton(R.drawable.ic_close, "닫기", onClose)
                ScoreBadge(coaching)
                if (goal == LearningGoal.THIRDS) {
                    BarIconButton(R.drawable.ic_grid, if (showGrid) "격자 끄기" else "격자 켜기", { showGrid = !showGrid },
                        tint = if (showGrid) null else FmColors.Fg3)
                } else {
                    BarIconButton(R.drawable.ic_flash, if (flashOn) "플래시 끄기" else "플래시 켜기", { flashOn = !flashOn },
                        tint = if (flashOn) FmColors.Gold else null)
                }
            }

            if (granted && evaluated != null && !evaluated.success && evaluated.checks.size > 1) {
                CheckChips(
                    evaluated.checks,
                    Modifier
                        .statusBarsPadding()
                        .padding(start = 16.dp, top = 64.dp),
                )
            }

            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            ) {
                if (granted) {
                    CoachingSheet(coaching, onWhy)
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
                .padding(bottom = 28.dp),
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
                        modifier = Modifier.clickable { goal = g },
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
                    enabled = granted && !capturing,
                    onClick = {
                        capturing = true
                        val atShutter = coaching
                        val shotGoal = goal
                        capturePhoto(
                            context = context,
                            controller = controller,
                            mirrored = frontCamera,
                            onSaved = { file ->
                                capturing = false
                                onCaptured(shotGoal, atShutter, file)
                            },
                            onError = { e ->
                                capturing = false
                                Toast.makeText(context, "촬영에 실패했어요: ${e.message}", Toast.LENGTH_SHORT).show()
                            },
                        )
                    },
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FmColors.SurfaceRaised)
                        .clickable(enabled = granted) { frontCamera = !frontCamera },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(R.drawable.ic_switch_camera), contentDescription = "카메라 전환")
                }
            }
        }
    }
}

@Composable
private fun ScoreBadge(coaching: Coaching) {
    val evaluated = coaching as? Coaching.Evaluated
    val success = evaluated?.success == true
    Row(
        modifier = Modifier
            .height(34.dp)
            .then(
                if (success) Modifier.background(FmColors.Focus, FmShape)
                else Modifier
                    .background(FmColors.OverlayLight, FmShape)
                    .border(1.dp, FmColors.Border10, FmShape),
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            "구도 점수",
            style = TextStyle(
                fontSize = 13.sp,
                lineHeight = 13.sp,
                fontWeight = if (success) FontWeight.Bold else FontWeight.Medium,
                color = FmColors.Fg,
            ),
        )
        Text(evaluated?.score?.toString() ?: "—", style = FmType.numeric(15f))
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

/** 프레임마다 흔들리는 인물 영역을 부드럽게 (지수 이동 평균). */
private fun smooth(previous: SubjectBox?, next: SubjectBox?, t: Float = 0.4f): SubjectBox? {
    if (next == null || previous == null) return next
    fun lerp(a: Float, b: Float) = a + (b - a) * t
    return SubjectBox(
        lerp(previous.left, next.left),
        lerp(previous.top, next.top),
        lerp(previous.right, next.right),
        lerp(previous.bottom, next.bottom),
    )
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

const val LEARNING_PHOTO_DIR = "learning"
