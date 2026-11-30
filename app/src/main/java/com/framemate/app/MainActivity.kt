package com.framemate.app

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.framemate.app.auth.FirebaseAuthGate
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.MlKitCompositionAnalyzer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.BoxScope
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.ShootingGoal
import com.framemate.app.analysis.TravelMode
import com.framemate.app.camera.DefaultGuideOverlay
import com.framemate.app.travel.TravelPersonGuide
import com.framemate.app.travel.PersonPlacement
import com.framemate.app.result.readPhotoAspect
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.framemate.app.camera.CameraPermissionGate
import androidx.compose.ui.platform.LocalContext
import com.framemate.app.camera.CameraScreen
import com.framemate.app.camera.ReferenceSlot
import com.framemate.app.camera.ReferenceStore
import com.framemate.app.navigation.FrameMateApp
import com.framemate.app.travel.DeviceRollEffect
import com.framemate.app.travel.TravelSceneAnalyzer
import com.framemate.app.result.ResultScreen
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 3안은 밝은 배경이라 상태 표시줄 아이콘을 어둡게 고정
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                FirebaseAuthGate { user ->
                    FrameMateApp(
                        userId = user.uid,
                        email = user.email.orEmpty(),
                        onSignOut = { FirebaseAuth.getInstance().signOut() },
                        followFlow = { referenceUri, slot, placement, onExit -> FrameMateCameraFlow(referenceUri, slot, placement, onExit) },
                    )
                }
            }
        }
    }
}

/**
 * 따라 찍기 흐름: 카메라(참고 사진 겹치기 + 실시간 구도 가이드) → 촬영 → 결과 비교.
 *
 * 전체 내비게이션은 UI 담당(정아람)이 통합할 예정이라,
 * 여기서는 상태 몇 개로 화면만 전환한다.
 */
@Composable
fun FrameMateCameraFlow(
    initialReferenceUri: Uri?,
    slot: ReferenceSlot = ReferenceSlot.FOLLOW,
    /** 포토스팟에 저장된 실루엣 인물 위치 (참고 사진 원본 기준). 없으면 자동 위치 */
    placement: PersonPlacement? = null,
    /** 결과 화면의 "홈으로". null이면 버튼을 숨긴다 */
    onExit: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    // 포토스팟에서 고른 사진이 있으면 그 사진, 없으면 들어온 곳(slot)에서 마지막으로 쓰던 참고 사진을 이어서 사용.
    // 홈 "따라 찍기"와 포토스팟 탭은 마지막 참고 사진을 따로 기억한다.
    var referenceUri by rememberSaveable(initialReferenceUri, slot) {
        mutableStateOf(initialReferenceUri ?: ReferenceStore.current(context, slot))
    }
    // 포토스팟에서 고른 사진도 그 칸의 마지막 참고 사진으로 기억 (다음에 "바로 촬영"으로 이어 찍기)
    LaunchedEffect(initialReferenceUri, slot) {
        if (initialReferenceUri != null) ReferenceStore.import(context, initialReferenceUri, slot)
    }
    var capturedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var capturedScore by rememberSaveable { mutableStateOf<Int?>(null) }

    // 포토스팟에서 들어오면 여행지 모드: 배경 중심으로 점수·코칭 (인물 분석은 그대로 감싸서 사용)
    val analyzer: CompositionAnalyzer = remember(slot) {
        if (slot == ReferenceSlot.PHOTO_SPOT) TravelSceneAnalyzer(MlKitCompositionAnalyzer())
        else MlKitCompositionAnalyzer()
    }
    DisposableEffect(analyzer) { onDispose { analyzer.close() } }
    val isTravel = analyzer is TravelSceneAnalyzer
    // 여행지 모드 인물 안내 (참고 사진이 바뀌면 처음 상태로): 모드(null = 자동), 실루엣 켜기, 옮긴 거리
    var travelMode by rememberSaveable(referenceUri) { mutableStateOf<TravelMode?>(null) }
    var showSilhouette by rememberSaveable(referenceUri) { mutableStateOf(true) }
    var silhouetteDx by rememberSaveable(referenceUri) { mutableFloatStateOf(0f) }
    var silhouetteDy by rememberSaveable(referenceUri) { mutableFloatStateOf(0f) }
    var silhouetteScale by rememberSaveable(referenceUri) { mutableFloatStateOf(1f) }
    // 포토스팟 인물 위치는 포토스팟에서 고른 그 사진일 때만 쓴다 (카메라에서 다른 사진을 고르면 자동 위치)
    val activePlacement = placement?.takeIf { referenceUri == initialReferenceUri }
    // 위치 변환에 필요한 참고 사진 원본의 세로 ÷ 가로
    val photoAspect by produceState<Float?>(null, referenceUri) {
        value = referenceUri?.let { uri -> withContext(Dispatchers.IO) { readPhotoAspect(context, uri) } }?.let { 1f / it }
    }
    if (analyzer is TravelSceneAnalyzer) {
        DeviceRollEffect { analyzer.setDeviceRoll(it) }
        LaunchedEffect(analyzer, activePlacement, photoAspect) {
            analyzer.setPlacement(activePlacement, photoAspect)
        }
        // 값이 바뀔 때마다 분석기에 전달 (키로 넣어야 바뀔 때 다시 실행됨)
        LaunchedEffect(analyzer, travelMode, showSilhouette, silhouetteScale, silhouetteDx, silhouetteDy) {
            analyzer.setPersonGuide(travelMode, showSilhouette, silhouetteScale, silhouetteDx, silhouetteDy)
        }
    }
    val guideOverlay: @Composable BoxScope.(CompositionResult?, Boolean, ShootingGoal) -> Unit = { result, showGrid, goal ->
        val scene = result?.scene
        // 실루엣을 띄우면 참고 사진 인물 자리(흰 모서리)는 겹치니까 숨김
        val silhouetteShown = isTravel && scene?.mode == TravelMode.WITH_PERSON && showSilhouette
        DefaultGuideOverlay(result, showGrid, showBoxes = true, goal = goal, showTarget = !silhouetteShown)
        if (isTravel) {
            TravelPersonGuide(
                scene = scene,
                showSilhouette = showSilhouette,
                scale = silhouetteScale,
                offsetX = silhouetteDx,
                offsetY = silhouetteDy,
                onModeChange = { travelMode = it },
                onShowSilhouetteChange = { showSilhouette = it },
                onTransform = { k, dx, dy ->
                    silhouetteScale = k
                    silhouetteDx = dx
                    silhouetteDy = dy
                },
            )
        }
    }

    CameraPermissionGate {
        val captured = capturedUri
        if (captured == null) {
            CameraScreen(
                referenceUri = referenceUri,
                analyzer = analyzer,
                onReferenceSelected = { referenceUri = it },
                referenceSlot = slot,
                guideOverlay = guideOverlay,
                onPhotoCaptured = { uri, score ->
                    capturedUri = uri
                    capturedScore = score
                },
            )
        } else {
            ResultScreen(
                referenceUri = referenceUri,
                capturedUri = captured,
                score = capturedScore,
                onHome = onExit,
                onRetake = {
                    capturedUri = null
                    capturedScore = null
                },
            )
        }
    }
}
