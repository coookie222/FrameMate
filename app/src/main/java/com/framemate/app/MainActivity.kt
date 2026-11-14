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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.framemate.app.camera.CameraPermissionGate
import com.framemate.app.camera.CameraScreen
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
 * 따라 찍기 흐름: 카메라(참고 사진 겹치기) → 촬영 → 결과 비교.
 *
 * 전체 내비게이션은 UI 담당(정아람)이 통합할 예정이라,
 * 여기서는 상태 두 개(참고 사진, 촬영 결과)로 화면만 전환한다.
 */
@Composable
fun FrameMateCameraFlow() {
    var referenceUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var capturedUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    CameraPermissionGate {
        val captured = capturedUri
        if (captured == null) {
            CameraScreen(
                referenceUri = referenceUri,
                onReferenceSelected = { referenceUri = it },
                onPhotoCaptured = { capturedUri = it },
            )
        } else {
            ResultScreen(
                referenceUri = referenceUri,
                capturedUri = captured,
                onRetake = { capturedUri = null },
            )
        }
    }
}
