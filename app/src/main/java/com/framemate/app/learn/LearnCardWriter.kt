package com.framemate.app.learn

import com.framemate.app.analysis.Direction
import com.framemate.app.camera.CheckItem
import kotlin.math.abs
import kotlin.math.roundToInt
import com.framemate.app.camera.Coaching as Card

/**
 * 학습 카메라의 판단 결과([LearningCoach])를 따라 찍기와 같은 코칭 카드 내용으로 바꾼다.
 *
 * - 기준·점수·성공 여부는 [LearningCoach] 결과를 그대로 쓴다 (리포트와 일치).
 * - 문구만 따라 찍기 카메라와 같은 방식으로 만든다:
 *   촬영자 행동("카메라를 살짝 왼쪽으로 돌려 보세요") + 정도(살짝/조금/많이, 걸음 수) + 숫자.
 */
object LearnCardWriter {

    /** @param hint 인물을 못 찾았을 때 분석 모듈이 알려준 이유. 있으면 그대로 보여준다. */
    fun write(coaching: Coaching, subject: SubjectBox?, hint: String? = null): Card = when (coaching) {
        Coaching.Searching -> Card(
            title = "인물을 찾고 있어요",
            detail = hint ?: "찍을 사람의 상반신이 화면에 들어오게 해 주세요",
        )
        is Coaching.Evaluated -> {
            val checks = coaching.checks.map { CheckItem(it.kind.chip, it.ok) }
            val primary = coaching.primary
            if (primary == null) {
                Card(
                    title = coaching.successTitle,
                    detail = coaching.successBody.replace("\n", " "),
                    checks = checks,
                    good = true,
                )
            } else {
                forCheck(primary, subject).copy(checks = checks)
            }
        }
    }

    private fun forCheck(c: CheckResult, subject: SubjectBox?): Card {
        val v = c.value
        return when (c.kind) {
            CheckKind.SIZE -> sizeCard(v, Thresholds.PORTRAIT_SIZE, "인물 크기 ${pct(v)} → 목표 ${c.target}", closerHint = "")
            CheckKind.SCENE_RATIO -> sizeCard(v, Thresholds.SCENE_RATIO, "인물 비율 ${pct(v)} → 목표 ${c.target}",
                closerHint = "", fartherHint = " 배경을 넉넉하게 담아")
            CheckKind.POSITION -> {
                // 인물이 왼쪽에 있으면 카메라를 왼쪽으로 돌려야 인물이 가운데로 온다
                val left = v < 0.5f
                val off = abs(v - 0.5f)
                Card(
                    title = "카메라를 ${degree(off)} ${if (left) "왼쪽" else "오른쪽"}으로 돌려 보세요",
                    detail = "가운데에서 ${pct(off)} 벗어났어요",
                    direction = if (left) Direction.LEFT else Direction.RIGHT,
                )
            }
            CheckKind.HEADROOM -> {
                val range = Thresholds.HEADROOM
                val tooMuch = v > range.endInclusive
                val off = if (tooMuch) v - range.endInclusive else range.start - v
                Card(
                    title = if (tooMuch) "카메라를 ${degree(off)} 내려 머리 위 여백을 줄여 보세요"
                            else "카메라를 ${degree(off)} 들어 머리 위 여백을 늘려 보세요",
                    detail = "머리 위 여백 ${pct(v)} → 목표 ${c.target}",
                    direction = if (tooMuch) Direction.DOWN else Direction.UP,
                )
            }
            CheckKind.THIRDS_LINE -> {
                val cx = subject?.centerX
                val line = subject?.let { LearningCoach.nearestThirdsLine(it) }
                val side = if ((line ?: 0f) > 0.5f) "오른쪽" else "왼쪽"
                if (cx == null || line == null) {
                    Card(title = c.headline, detail = c.advice.replace("\n", " "))
                } else {
                    // 인물이 선보다 왼쪽이면 카메라를 왼쪽으로 돌려야 인물이 선으로 간다
                    val turnLeft = cx < line
                    Card(
                        title = "카메라를 ${degree(v)} ${if (turnLeft) "왼쪽" else "오른쪽"}으로 돌려 보세요",
                        detail = "$side 삼분할선까지 ${pct(v)}",
                        direction = if (turnLeft) Direction.LEFT else Direction.RIGHT,
                    )
                }
            }
            CheckKind.LEAD_ROOM -> Card(title = c.headline, detail = c.advice.replace("\n", " "))
            // 전신 (#38): 발은 카메라 각도, 눈은 걸음 수, 허리는 카메라 높이로 안내
            CheckKind.FEET -> {
                val cut = c.display == "잘림"
                val tiltDown = cut || v > Thresholds.FULL_FEET.endInclusive
                Card(
                    title = if (tiltDown) "카메라를 살짝 내려 발까지 담아 보세요"
                            else "카메라를 살짝 들어 발을 화면 아래 끝에 맞춰 보세요",
                    detail = if (cut) "발이 화면 밖으로 잘렸어요" else "발 위치 ${pct(v)} → 목표 ${c.target}",
                    direction = if (tiltDown) Direction.DOWN else Direction.UP,
                )
            }
            CheckKind.EYE_LINE -> {
                val tooBig = v < Thresholds.FULL_EYE.start
                Card(
                    title = if (tooBig) "한두 걸음 뒤로 물러나 보세요" else "한 걸음 다가가 보세요",
                    detail = "눈 높이 ${pct(v)} → 목표 ${c.target}",
                    direction = if (tooBig) Direction.FARTHER else Direction.CLOSER,
                )
            }
            CheckKind.TILT -> Card(
                title = "휴대폰을 세우고 허리 높이에서 찍어 보세요",
                detail = "아래로 ${v.roundToInt()}° 숙였어요",
            )
            CheckKind.GROUND -> Card(
                title = "카메라를 살짝 들어 발을 화면 아래 끝에 맞춰 보세요",
                detail = "발 아래 여백 ${pct(v)} → 목표 ${c.target}",
                direction = Direction.UP,
            )
            // 방향(왼쪽/오른쪽)은 LearningCoach가 advice에 넣어 둔다 (value는 기울기 크기만)
            CheckKind.LEVEL -> Card(
                title = c.advice.replace("\n", " "),
                detail = "수평이 ${v.roundToInt()}° 기울었어요",
            )
            CheckKind.HIP_LINE -> Card(
                title = if (v > Thresholds.FULL_HIP.endInclusive) "휴대폰을 허리 높이로 낮춰 찍어 보세요"
                        else "휴대폰을 조금 올려 허리 높이에서 찍어 보세요",
                detail = "허리 높이 ${pct(v)} → 목표 ${c.target}",
            )
        }
    }

    /** 인물 크기(높이 비율)가 범위를 벗어났을 때: 다가가기 / 물러나기 + 걸음 수 */
    private fun sizeCard(
        v: Float,
        range: ClosedFloatingPointRange<Float>,
        detail: String,
        closerHint: String,
        fartherHint: String = "",
    ): Card {
        val mid = (range.start + range.endInclusive) / 2
        return if (v < range.start) {
            Card("${steps(mid / v.coerceAtLeast(0.01f))} 다가가$closerHint 보세요", detail, Direction.CLOSER)
        } else {
            Card("${steps(v / mid)} 뒤로 물러나$fartherHint 보세요", detail, Direction.FARTHER)
        }
    }

    // 따라 찍기 카메라(CoachingWriter)와 같은 기준
    private fun degree(diff: Float): String = when {
        diff < 0.08f -> "살짝"
        diff < 0.18f -> "조금"
        else -> "많이"
    }

    private fun steps(ratio: Float): String = when {
        ratio < 1.3f -> "반 걸음"
        ratio < 1.7f -> "한 걸음"
        else -> "두세 걸음"
    }

    private fun pct(v: Float) = "${(v * 100).roundToInt()}%"
}
