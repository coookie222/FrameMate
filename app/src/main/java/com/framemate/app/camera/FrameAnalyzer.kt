package com.framemate.app.camera

import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import java.util.concurrent.atomic.AtomicBoolean

/** At most one inference at a time, with a 150ms minimum start interval. */
class FrameAnalyzer(
    private val analyzer: CompositionAnalyzer,
    private val minIntervalMs: Long = 150L,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val onResult: (CompositionResult) -> Unit,
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val busy = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    @Volatile private var lastStart: Long? = null

    override fun getTargetCoordinateSystem() = ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED
    override fun getDefaultTargetResolution() = Size(640, 480)
    override fun updateTransform(matrix: Matrix?) = analyzer.updateViewTransform(matrix)

    override fun analyze(image: ImageProxy) {
        val now = clock()
        val last = lastStart
        if (closed.get() || (last != null && now - last < minIntervalMs) ||
            !busy.compareAndSet(false, true)) {
            image.close()
            return
        }
        lastStart = now
        val completed = AtomicBoolean(false)
        try {
            analyzer.analyze(image) { result ->
                if (completed.compareAndSet(false, true)) {
                    busy.set(false)
                    if (!closed.get()) onResult(result)
                }
            }
        } catch (_: Exception) {
            if (completed.compareAndSet(false, true)) {
                runCatching { image.close() }
                busy.set(false)
                if (!closed.get()) onResult(CompositionResult.NONE)
            }
        }
    }

    /** Pending frames remain owned by the detector; only suppress late UI delivery. */
    override fun close() { closed.set(true) }
}
