package com.framemate.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.MlKitCompositionAnalyzer
import androidx.compose.runtime.DisposableEffect
import com.framemate.app.camera.CameraPermissionGate
import androidx.compose.ui.platform.LocalContext
import com.framemate.app.camera.CameraScreen
import com.framemate.app.camera.ReferenceStore
import com.framemate.app.result.ResultScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                FrameMateCameraFlow()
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
fun FrameMateCameraFlow() {
    val context = LocalContext.current
    // 앱을 다시 켜면 마지막 참고 사진을 이어서 사용
    var referenceUri by rememberSaveable { mutableStateOf(ReferenceStore.current(context)) }
    var capturedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var capturedScore by rememberSaveable { mutableStateOf<Int?>(null) }

    val analyzer: CompositionAnalyzer = remember { MlKitCompositionAnalyzer() }
    DisposableEffect(analyzer) { onDispose { analyzer.close() } }

    CameraPermissionGate {
        val captured = capturedUri
        if (captured == null) {
            CameraScreen(
                referenceUri = referenceUri,
                analyzer = analyzer,
                onReferenceSelected = { referenceUri = it },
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
                onRetake = {
                    capturedUri = null
                    capturedScore = null
                },
            )
        }
    }
}
