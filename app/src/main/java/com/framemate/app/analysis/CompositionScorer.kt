package com.framemate.app.analysis

import kotlin.math.*

/** Display-normalized landmark envelope, not a segmentation silhouette. */
data class PersonFrame(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    init { require(listOf(left, top, right, bottom).all { it.isFinite() && it in 0f..1f } && right > left && bottom > top) }
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
    val width get() = right - left
    val height get() = bottom - top
    val margins get() = listOf(left, top, 1 - right, 1 - bottom)
}
enum class ShootingGoal(val label: String) {
    REFERENCE("참고 비교"), CENTER("인물 중심"), SCENERY("풍경+인물"), THIRDS("삼분할")
}
data class CompositionEvaluation(val score: Int, val tip: CoachingTip, val current: PersonFrame, val target: PersonFrame)

object CompositionScorer {
    fun evaluate(current: PersonFrame, reference: PersonFrame?, goal: ShootingGoal): CompositionEvaluation? {
        val target = when (goal) {
            ShootingGoal.REFERENCE -> reference ?: return null
            ShootingGoal.CENTER -> centered(.5f, .5f, current.width, current.height)
            ShootingGoal.SCENERY -> centered(.5f, .62f, .18f, .36f)
            ShootingGoal.THIRDS -> centered(if (current.centerX < .5f) 1f/3 else 2f/3, .5f, current.width, current.height)
        }
        val dx = target.centerX - current.centerX
        val dy = target.centerY - current.centerY
        val positionError = hypot(dx, dy) / sqrt(2f)
        val sizeError = (abs(current.width-target.width) / max(current.width,target.width) +
            abs(current.height-target.height) / max(current.height,target.height)) / 2
        val positionOnly = goal == ShootingGoal.CENTER || goal == ShootingGoal.THIRDS
        val loss = if (positionOnly) positionError else .65f * positionError + .35f * sizeError
        val score = ((1-loss.coerceIn(0f,1f))*100).roundToInt()
        val tip = when {
            abs(dx) > .045f && abs(dx) >= abs(dy) -> if (dx > 0) CoachingTip("인물이 화면 오른쪽에 오도록 구도를 조정하세요", Direction.RIGHT) else CoachingTip("인물이 화면 왼쪽에 오도록 구도를 조정하세요", Direction.LEFT)
            abs(dy) > .045f -> if (dy > 0) CoachingTip("인물이 화면 아래쪽에 오도록 구도를 조정하세요", Direction.DOWN) else CoachingTip("인물이 화면 위쪽에 오도록 구도를 조정하세요", Direction.UP)
            !positionOnly && current.height < target.height * .9f -> CoachingTip("인물이 더 크게 보이도록 가까이 이동하세요", Direction.CLOSER)
            !positionOnly && current.height > target.height * 1.1f -> CoachingTip("인물이 더 작게 보이도록 뒤로 이동하세요", Direction.FARTHER)
            !positionOnly && sizeError > .1f -> CoachingTip("참고 구도에 맞게 팔과 몸의 자세를 조정하세요", Direction.NONE)
            else -> CoachingTip("좋은 구도예요. 촬영해 보세요!", Direction.NONE)
        }
        return CompositionEvaluation(score, tip, current, target)
    }
    private fun centered(x: Float, y: Float, w: Float, h: Float): PersonFrame {
        val cx = x.coerceIn(w/2, 1-w/2)
        val cy = y.coerceIn(h/2, 1-h/2)
        return PersonFrame(cx-w/2,cy-h/2,cx+w/2,cy+h/2)
    }
}

/** Reset after detection loss/reference change; smooth geometry before scoring. */
class FrameSmoother {
    private var previous: PersonFrame? = null
    fun reset() { previous = null }
    fun update(frame: PersonFrame): PersonFrame {
        val old = previous
        fun blend(a: Float, b: Float) = a*.65f+b*.35f
        return (if (old == null) frame else PersonFrame(blend(old.left,frame.left),blend(old.top,frame.top),blend(old.right,frame.right),blend(old.bottom,frame.bottom))).also { previous = it }
    }
}
