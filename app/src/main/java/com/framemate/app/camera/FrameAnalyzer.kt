package com.framemate.app.camera

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CameraX 프레임을 [CompositionAnalyzer]로 넘겨주는 다리.
 *
 * 매 프레임(초당 30장)을 다 분석하면 폰이 뜨거워지고 느려지므로
 * - 이전 분석이 아직 안 끝났으면 건너뛰고
 * - 마지막 분석 후 [minIntervalMs]가 안 지났으면 건너뛴다.
 */
class FrameAnalyzer(
    private val analyzer: CompositionAnalyzer,
    private val minIntervalMs: Long = 150L,
    private val onResult: (CompositionResult) -> Unit,
) : ImageAnalysis.Analyzer {

    private val busy = AtomicBoolean(false)
    @Volatile private var lastStart = 0L

    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastStart < minIntervalMs || !busy.compareAndSet(false, true)) {
            image.close()
            return
        }
        lastStart = now

        try {
            analyzer.analyze(image) { result ->
                busy.set(false)
                onResult(result)
            }
        } catch (e: Exception) {
            // 분석기에서 예외가 나도 카메라가 멈추지 않게
            runCatching { image.close() }
            busy.set(false)
            onResult(CompositionResult.NONE)
        }
    }
}
