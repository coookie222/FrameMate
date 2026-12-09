package com.framemate.app.learn

import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.ShootingGoal
import com.framemate.app.camera.FrameAnalyzer
import java.util.concurrent.Executor

internal data class LearningFrame(
    val subject: SubjectBox? = null,
    val coaching: Coaching = Coaching.Searching,
    /** 인물을 못 찾았을 때 분석 모듈이 알려준 이유 (예: "카메라 화면을 준비하고 있어요") */
    val hint: String? = null,
)

/** One foreground camera binding. The navigation destination owns/ closes the ML detector. */
internal class LearningAnalysisSession(
    private val analyzer: CompositionAnalyzer,
    initialGoal: LearningGoal,
    private val delivery: Executor,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val onFrame: (LearningFrame) -> Unit,
) : ImageAnalysis.Analyzer, AutoCloseable {
    private val lock = Any()
    private var closed = false
    private var generation = 0L
    private var goal = initialGoal
    private var viewport = 0 to 0
    private var topInsetPx = 0
    // 휴대폰을 앞뒤로 숙인 각도 (카메라가 아래를 보면 +). 센서가 없으면 null
    @Volatile private var pitchDegrees: Float? = null
    @Volatile private var rollDegrees: Float? = null
    private var transform: FloatArray? = null
    private val stabilizer = CoachingStabilizer()
    private var latest = LearningFrame()
    private var lastResultAt: Long? = null
    private var bridge = newBridge()

    init {
        analyzer.setReference(null)
        analyzer.updateViewTransform(null)
        analyzer.setGoal(initialGoal.analysisGoal())
    }

    private fun newBridge(): FrameAnalyzer {
        val token = generation
        return FrameAnalyzer(analyzer, clock = clock) { result ->
            val completedAt = clock()
            delivery.execute {
                synchronized(lock) {
                    if (!closed && token == generation &&
                        (analyzer.isCurrent(result) || result == CompositionResult.NONE)) {
                        if (clock() - completedAt > MAX_RESULT_AGE_MS) resetLocked()
                        else accept(result, completedAt)
                    }
                }
            }
        }
    }

    private fun accept(result: CompositionResult, completedAt: Long) {
        // No RectF fallback: it cannot distinguish raised hands from estimated headroom.
        val subject = result.subject?.takeIf { result.personDetected }?.let {
            SubjectBox(it.left, it.top, it.right, it.bottom, it.headroom,
                eyeY = it.body.eyeY, hipY = it.body.hipY, kneeY = it.body.kneeY, feetY = it.body.feetY)
        }
        val now = clock()
        val topInset = if (viewport.second > 0) topInsetPx.toFloat() / viewport.second else 0f
        val coaching = stabilizer.update(LearningCoach.evaluate(goal, subject, topInset, pitchDegrees, rollDegrees), now)
        val hint = if (subject == null) result.tips.firstOrNull()?.message else null
        latest = LearningFrame(subject, coaching, hint)
        lastResultAt = completedAt
        onFrame(latest)
    }

    /** Close the old bridge so already queued results cannot cross a goal/geometry change. */
    private fun resetLocked() {
        generation++
        bridge.close()
        bridge = newBridge()
        stabilizer.reset()
        latest = LearningFrame()
        lastResultAt = null
        val token = generation
        delivery.execute {
            synchronized(lock) {
                // Do not erase a fresh result delivered before this reset runnable.
                if (!closed && token == generation && lastResultAt == null) onFrame(latest)
            }
        }
    }

    fun setGoal(next: LearningGoal) = synchronized(lock) {
        if (!closed && goal != next) {
            goal = next
            analyzer.setGoal(next.analysisGoal())
            resetLocked()
        }
    }

    /** 미리보기 위를 덮는 상단 바 높이(px). 머리 위 여백을 그 아래부터 재는 데 쓴다. */
    fun setTopInset(px: Int) = synchronized(lock) {
        if (!closed) topInsetPx = px.coerceAtLeast(0)
    }

    /** 휴대폰을 앞뒤로 숙인 각도. 전신 사진에서 위에서 내려다보고 찍는지 판단하는 데 쓴다 (#38) */
    fun setPitch(degrees: Float?) {
        pitchDegrees = degrees?.takeIf { it.isFinite() }
    }

    /** 휴대폰 좌우 기울기. 풍경 + 인물에서 수평 판단에 쓴다 */
    fun setRoll(degrees: Float?) {
        rollDegrees = degrees?.takeIf { it.isFinite() }
    }

    fun setViewport(width: Int, height: Int) = synchronized(lock) {
        if (!closed && viewport != (width to height)) {
            viewport = width to height
            analyzer.setViewport(width, height)
            resetLocked()
        }
    }

    override fun getTargetCoordinateSystem() = ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED
    override fun getDefaultTargetResolution() = bridge.defaultTargetResolution

    override fun updateTransform(matrix: Matrix?) = synchronized(lock) {
        if (!closed) {
            val values = matrix?.let { FloatArray(9).also(it::getValues) }
            if (!java.util.Arrays.equals(transform, values)) {
                transform = values
                analyzer.updateViewTransform(matrix)
                resetLocked()
            }
        }
    }

    override fun analyze(image: ImageProxy) {
        val target = synchronized(lock) { if (closed) null else bridge }
        if (target == null) image.close() else target.analyze(image)
    }

    /**
     * 최신 분석 결과를 돌려준다. 단순 조회가 아니라 **상태를 바꿀 수 있다**:
     * 마지막 결과가 [MAX_RESULT_AGE_MS]보다 오래됐으면 점수·코칭을 초기화하고 빈 결과를 돌려준다.
     * 카메라 프레임이 멈춰도 오래된 점수가 남지 않도록 화면 감시 루프(250ms)와 셔터가 함께 호출한다.
     */
    fun snapshot(): LearningFrame = synchronized(lock) {
        val at = lastResultAt
        if (closed) return@synchronized LearningFrame()
        if (at != null && clock() - at > MAX_RESULT_AGE_MS) {
            analyzer.setReference(null)
            resetLocked()
        }
        latest
    }

    override fun close() = synchronized(lock) {
        if (!closed) {
            closed = true
            generation++
            bridge.close()
            analyzer.updateViewTransform(null)
            analyzer.setReference(null)
            stabilizer.reset()
            latest = LearningFrame()
            lastResultAt = null
        }
    }

    companion object {
        const val MAX_RESULT_AGE_MS = 1_000L
    }
}

private fun LearningGoal.analysisGoal(): ShootingGoal = when (this) {
    LearningGoal.PORTRAIT -> ShootingGoal.CENTER
    LearningGoal.SCENERY -> ShootingGoal.SCENERY
    LearningGoal.THIRDS -> ShootingGoal.THIRDS
}
