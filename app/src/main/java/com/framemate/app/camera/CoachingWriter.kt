package com.framemate.app.camera

import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.Direction
import com.framemate.app.analysis.ShootingGoal
import com.framemate.app.travel.TravelCoachingWriter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** 체크리스트 한 칸 (예: 위치 ✓, 머리 위 여백 !) */
data class CheckItem(val label: String, val ok: Boolean)

/** 화면에 보여줄 코칭 카드 내용 */
data class Coaching(
    /** 큰 글씨 한 줄: 촬영자가 지금 할 행동 */
    val title: String,
    /** 작은 글씨 한 줄: 얼마나 벗어났는지 숫자 */
    val detail: String? = null,
    /** 카드 왼쪽 화살표 = **카메라를 움직일 방향** (다가가기/물러나기는 ⊕/⊖) */
    val direction: Direction = Direction.NONE,
    val checks: List<CheckItem> = emptyList(),
    val good: Boolean = false,
)

/**
 * 분석 결과(현재 인물 위치 [CompositionResult.subject], 목표 위치 [CompositionResult.target])로
 * 더 구체적인 코칭 문구를 만든다. 분석 모듈 코드는 건드리지 않고 카메라 쪽에서만 처리한다.
 *
 * - 정도 표현: 차이 크기에 따라 "살짝 / 조금 / 많이", 걸음 수
 * - 촬영자 행동: "인물이 오른쪽에 오도록" 대신 "카메라를 왼쪽으로 돌려 보세요"
 * - 체크리스트: 위치 / 크기 / 머리 위 여백 / 자세 상태를 한 번에
 *
 * 판단 기준(0.045, 자세 0.1)은 분석 모듈 [com.framemate.app.analysis.CompositionScorer]와 같다.
 * 우선순위는 크기 → 좌우 → 상하 → 머리 위 여백 → 자세. 다가가거나 물러나면 위치가 같이 바뀌어서 크기를 먼저 맞춘다.
 */
object CoachingWriter {

    private const val TOLERANCE = 0.045f
    private const val POSE_TOLERANCE = 0.1f

    private val praises = listOf(
        "좋아요, 지금 바로 찍어 보세요",
        "구도가 딱 맞았어요. 셔터를 눌러 보세요",
        "완벽해요. 이대로 촬영하면 돼요",
        "아주 좋아요. 흔들리지 않게 찍어 보세요",
    )

    /** @param praiseIndex 칭찬 문구를 돌려 쓰기 위한 번호 (구도가 맞을 때마다 1씩 증가) */
    fun write(result: CompositionResult, goal: ShootingGoal, praiseIndex: Int = 0): Coaching? {
        // 여행지 모드(포토스팟): 배경 중심 판단으로 따로 안내
        result.scene?.let { return TravelCoachingWriter.write(it, praiseIndex) }

        val subject = result.subject
        val target = result.target
        // 인물을 못 찾았거나 참고 사진 준비 중: 분석 모듈이 준 안내를 그대로 사용
        if (!result.personDetected || subject == null || target == null) {
            val tip = result.tips.firstOrNull() ?: return null
            return Coaching(title = tip.message, direction = Direction.NONE)
        }

        val positionOnly = goal == ShootingGoal.CENTER || goal == ShootingGoal.THIRDS
        val dx = target.centerX - subject.centerX            // + 이면 인물이 화면에서 오른쪽으로 가야 함
        val dy = if (goal == ShootingGoal.THIRDS) 0f else target.centerY - subject.centerY // + 이면 아래로
        val sizeRatio = subject.height / target.height       // 1보다 작으면 인물이 작게 나옴
        val headroomDiff = subject.headroom - target.headroom // + 이면 머리 위가 더 비어 있음
        // 너비까지 본 크기 차이 (CompositionScorer의 sizeError와 같은 식). 팔을 벌리는 등 자세가 다르면 커짐
        val widthDiff = subject.width - target.width
        val shapeError = (abs(widthDiff) / max(subject.width, target.width) +
            abs(subject.height - target.height) / max(subject.height, target.height)) / 2

        val xOk = abs(dx) <= TOLERANCE
        val yOk = abs(dy) <= TOLERANCE
        val sizeOk = positionOnly || sizeRatio in 0.9f..1.1f
        val headroomOk = positionOnly || abs(headroomDiff) <= TOLERANCE
        val poseOk = positionOnly || shapeError <= POSE_TOLERANCE

        val checks = buildList {
            if (!positionOnly) add(CheckItem("크기", sizeOk))
            add(CheckItem(if (goal == ShootingGoal.THIRDS) "삼분할선" else "위치", xOk && yOk))
            if (!positionOnly) {
                add(CheckItem("머리 위 여백", headroomOk))
                add(CheckItem("자세", poseOk))
            }
        }

        // 크기를 먼저 맞춘다: 다가가거나 물러나면 위치도 같이 바뀌므로, 위치는 크기가 맞은 뒤에 안내
        val coaching = when {
            !sizeOk && sizeRatio < 0.9f -> Coaching(
                title = "${steps(sizeRatio)} 다가가 보세요",
                detail = "인물이 목표보다 ${pct(1 - sizeRatio)} 작게 보여요",
                direction = Direction.CLOSER,
            )
            !sizeOk -> Coaching(
                title = "${steps(1 / sizeRatio)} 뒤로 물러나 보세요",
                detail = "인물이 목표보다 ${pct(sizeRatio - 1)} 크게 보여요",
                direction = Direction.FARTHER,
            )
            !xOk && abs(dx) >= abs(dy) -> {
                // 인물을 화면 오른쪽으로 보내려면 카메라는 왼쪽으로 돌린다
                val camLeft = dx > 0
                val where = when (goal) {
                    ShootingGoal.THIRDS -> "삼분할선까지 ${pct(abs(dx))}"
                    ShootingGoal.CENTER -> "가운데에서 ${pct(abs(dx))} 벗어났어요"
                    else -> "목표 위치까지 ${pct(abs(dx))}"
                }
                Coaching(
                    title = "카메라를 ${degree(abs(dx))} ${if (camLeft) "왼쪽" else "오른쪽"}으로 돌려 보세요",
                    detail = where,
                    direction = if (camLeft) Direction.LEFT else Direction.RIGHT,
                )
            }
            !yOk -> {
                // 인물을 화면 아래로 보내려면 카메라를 위로 든다
                val camUp = dy > 0
                Coaching(
                    title = "카메라를 ${degree(abs(dy))} ${if (camUp) "위로 들어" else "아래로 내려"} 보세요",
                    detail = "세로 위치가 ${pct(abs(dy))} 어긋났어요",
                    direction = if (camUp) Direction.UP else Direction.DOWN,
                )
            }
            !headroomOk -> {
                val tooMuch = headroomDiff > 0
                Coaching(
                    title = if (tooMuch) "카메라를 ${degree(headroomDiff)} 내려 머리 위 여백을 줄여 보세요"
                            else "카메라를 ${degree(-headroomDiff)} 들어 머리 위 여백을 늘려 보세요",
                    detail = "머리 위 여백 ${pct(subject.headroom)} → 목표 ${pct(target.headroom)}",
                    direction = if (tooMuch) Direction.DOWN else Direction.UP,
                )
            }
            !poseOk -> Coaching(
                title = "팔과 몸의 자세를 참고 사진처럼 맞춰 보세요",
                detail = "인물 폭이 목표보다 ${pct(abs(widthDiff) / target.width)} ${if (widthDiff > 0) "넓어요" else "좁아요"}",
                direction = Direction.NONE,
            )
            else -> Coaching(
                title = praises[praiseIndex.mod(praises.size)],
                detail = result.score?.let { "구도 점수 ${it}점" },
                good = true,
            )
        }
        return coaching.copy(checks = checks)
    }

    /** 화면 비율 차이 → 정도 표현 */
    internal fun degree(diff: Float): String = when {
        diff < 0.08f -> "살짝"
        diff < 0.18f -> "조금"
        else -> "많이"
    }

    /** 크기 비율(목표/현재, 1보다 큼) → 걸음 수 */
    internal fun steps(ratio: Float): String {
        val r = if (ratio < 1f) 1f / ratio else ratio
        return when {
            r < 1.3f -> "반 걸음"
            r < 1.7f -> "한 걸음"
            else -> "두세 걸음"
        }
    }

    internal fun pct(v: Float): String = "${(v * 100).roundToInt()}%"
}

