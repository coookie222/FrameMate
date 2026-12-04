package com.framemate.app.travel

import com.framemate.app.analysis.Direction
import com.framemate.app.analysis.SceneCheck
import com.framemate.app.camera.CheckItem
import com.framemate.app.camera.Coaching
import com.framemate.app.camera.CoachingWriter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 여행지 모드 코칭 카드 문구. 따라 찍기 카드([CoachingWriter])와 같은 말투·형식을 쓰되,
 * 인물보다 **배경을 먼저 맞추고, 인물은 배경과 어울리는지**를 안내한다.
 *
 * 우선순위: 배경 좌우 → 배경 상하 → 배경 크기 → 수평 → 인물이 배경을 가림 → 인물이 너무 큼 → 인물 자리
 */
object TravelCoachingWriter {

    private val praises = listOf(
        "배경과 잘 어우러져요. 찍어 보세요",
        "참고 사진과 같은 풍경이에요",
        "배경이 딱 맞았어요. 찍어 보세요",
        "아주 좋아요. 흔들리지 않게 찍어요",
    )

    /** 참고 사진 없을 때 칭찬 */
    private val freePraises = listOf(
        "배경과 잘 어우러져요. 찍어 보세요",
        "풍경이 안정돼 보여요. 찍어 보세요",
        "구도가 좋아요. 셔터를 눌러 보세요",
        "아주 좋아요. 흔들리지 않게 찍어요",
    )

    fun write(scene: SceneCheck, praiseIndex: Int = 0): Coaching = when (scene.status) {
        SceneCheck.Status.PREPARING -> Coaching(title = "카메라 화면을 준비하고 있어요")
        SceneCheck.Status.SEARCHING -> Coaching(
            title = "참고 사진 속 장소를 비춰 보세요",
            detail = "배경을 찾는 중이에요. 천천히 움직여 보세요",
        )
        SceneCheck.Status.MATCHED -> matched(scene, praiseIndex)
        SceneCheck.Status.FREE -> free(scene, praiseIndex)
    }

    /**
     * 참고 사진이 없을 때: 수평 → 지평선이 머리를 지나감 → 인물이 너무 큼 → 인물 자리 → 지평선 위치 순서.
     */
    private fun free(s: SceneCheck, praiseIndex: Int): Coaching {
        val roll = s.rollDegrees
        val levelOk = roll == null || abs(roll) <= TravelScorer.ROLL_TOLERANCE
        val horizon = s.horizonY
        val horizonTarget = horizon?.let { TravelScorer.nearestThird(it) }
        val horizonOk = horizon == null || horizonTarget == null ||
            (!s.horizonThroughHead && abs(horizon - horizonTarget) <= TravelScorer.THIRDS_TOLERANCE)
        val hasPerson = s.personHeight != null
        val tooBig = (s.personHeight ?: 0f) > TravelScorer.PERSON_MAX_HEIGHT
        val thirdDx = s.personThirdDx
        val placeOk = thirdDx == null || abs(thirdDx) <= TravelScorer.THIRDS_TOLERANCE

        val checks = buildList {
            if (roll != null) add(CheckItem("수평", levelOk))
            if (horizon != null) add(CheckItem("지평선", horizonOk))
            if (hasPerson) add(CheckItem("인물", !tooBig && placeOk))
        }

        val coaching = when {
            !levelOk && roll != null -> Coaching(
                title = "휴대폰 ${if (roll > 0) "오른쪽" else "왼쪽"}을 살짝 올려 보세요",
                detail = "수평이 ${abs(roll).roundToInt()}° 기울었어요",
            )
            s.horizonThroughHead -> Coaching(
                title = "자세를 낮춰 지평선이 어깨 아래로 오게 해 보세요",
                detail = "지평선이 인물 머리를 지나가요",
                direction = Direction.DOWN,
            )
            tooBig -> Coaching(
                title = "인물이 배경 쪽으로 물러서게 해 보세요",
                detail = "인물이 화면 높이의 ${CoachingWriter.pct(s.personHeight ?: 0f)}를 차지해요",
            )
            !placeOk && thirdDx != null -> {
                // 인물을 화면 오른쪽으로 보내려면 카메라는 왼쪽으로 돌린다
                val camLeft = thirdDx > 0
                Coaching(
                    title = "카메라를 ${CoachingWriter.degree(abs(thirdDx))} ${if (camLeft) "왼쪽" else "오른쪽"}으로 돌려 보세요",
                    detail = "인물을 ${if (camLeft) "오른쪽" else "왼쪽"} 3분의 1 선에 두면 배경이 넓게 보여요",
                    direction = if (camLeft) Direction.LEFT else Direction.RIGHT,
                )
            }
            !horizonOk && horizon != null && horizonTarget != null -> {
                // 지평선을 화면 위로 올리려면 카메라를 내린다
                val camDown = horizonTarget < horizon
                Coaching(
                    title = "카메라를 ${CoachingWriter.degree(abs(horizon - horizonTarget))} ${if (camDown) "아래로 내려" else "위로 들어"} 보세요",
                    detail = if (camDown) "지평선을 위쪽 3분의 1 선에 두면 땅과 바다가 넓어져요"
                    else "지평선을 아래쪽 3분의 1 선에 두면 하늘이 넓어져요",
                    direction = if (camDown) Direction.DOWN else Direction.UP,
                )
            }
            horizon == null && !hasPerson -> Coaching(
                title = "풍경이 넓게 보이도록 담아 보세요",
                detail = "지평선이나 인물이 보이면 구도를 알려 드려요",
            )
            else -> Coaching(
                title = freePraises[praiseIndex.mod(freePraises.size)],
                detail = s.score?.let { "여행지 점수 ${it}점" },
                good = true,
            )
        }
        return coaching.copy(checks = checks)
    }

    private fun matched(s: SceneCheck, praiseIndex: Int): Coaching {
        val tol = TravelScorer.OFFSET_TOLERANCE
        val xOk = abs(s.offsetX) <= tol
        val yOk = abs(s.offsetY) <= tol
        val scaleOk = s.scale in (1f - TravelScorer.SCALE_TOLERANCE)..(1f + TravelScorer.SCALE_TOLERANCE)
        val roll = s.rollDegrees
        val levelOk = roll == null || abs(roll) <= TravelScorer.ROLL_TOLERANCE
        val hasPerson = s.personHeight != null
        val tooBig = (s.personHeight ?: 0f) > TravelScorer.PERSON_MAX_HEIGHT
        val pdx = s.personDx
        val pdy = s.personDy
        val placeOk = pdx == null || pdy == null ||
            (abs(pdx) <= TravelScorer.PERSON_POSITION_TOLERANCE && abs(pdy) <= TravelScorer.PERSON_POSITION_TOLERANCE)
        val personOk = !s.personBlocks && !tooBig && placeOk

        val checks = buildList {
            add(CheckItem("배경", xOk && yOk && scaleOk))
            if (roll != null) add(CheckItem("수평", levelOk))
            if (hasPerson) add(CheckItem("인물", personOk))
        }

        val coaching = when {
            !xOk && abs(s.offsetX) >= abs(s.offsetY) -> {
                // 배경이 오른쪽에 보이면 카메라를 오른쪽으로 돌려야 참고 사진 위치로 온다
                val camRight = s.offsetX > 0
                Coaching(
                    title = "카메라를 ${CoachingWriter.degree(abs(s.offsetX))} ${if (camRight) "오른쪽" else "왼쪽"}으로 돌려 보세요",
                    detail = "배경이 참고 사진보다 ${CoachingWriter.pct(abs(s.offsetX))} ${if (camRight) "오른쪽" else "왼쪽"}에 있어요",
                    direction = if (camRight) Direction.RIGHT else Direction.LEFT,
                )
            }
            !yOk -> {
                val camDown = s.offsetY > 0
                Coaching(
                    title = "카메라를 ${CoachingWriter.degree(abs(s.offsetY))} ${if (camDown) "아래로 내려" else "위로 들어"} 보세요",
                    detail = "배경이 참고 사진보다 ${CoachingWriter.pct(abs(s.offsetY))} ${if (camDown) "아래" else "위"}에 있어요",
                    direction = if (camDown) Direction.DOWN else Direction.UP,
                )
            }
            !scaleOk && s.scale > 1f -> Coaching(
                title = "${CoachingWriter.steps(s.scale)} 뒤로 물러나 보세요",
                detail = "배경이 참고 사진보다 ${CoachingWriter.pct(s.scale - 1f)} 크게 보여요",
                direction = Direction.FARTHER,
            )
            !scaleOk -> Coaching(
                title = "${CoachingWriter.steps(s.scale)} 다가가 보세요",
                detail = "배경이 참고 사진보다 ${CoachingWriter.pct(1f - s.scale)} 작게 보여요",
                direction = Direction.CLOSER,
            )
            !levelOk && roll != null -> Coaching(
                // 시계 방향(+)으로 기울면 오른쪽이 내려가 있음
                title = "휴대폰 ${if (roll > 0) "오른쪽" else "왼쪽"}을 살짝 올려 보세요",
                detail = "수평이 ${abs(roll).roundToInt()}° 기울었어요",
            )
            s.personBlocks -> Coaching(
                title = "인물이 ${if (s.moveSubjectLeft) "왼쪽" else "오른쪽"}으로 반 걸음 옮기게 해 보세요",
                detail = "인물이 배경의 주요 부분을 가려요",
            )
            tooBig -> Coaching(
                title = "인물이 배경 쪽으로 물러서게 해 보세요",
                detail = "인물이 화면 높이의 ${CoachingWriter.pct(s.personHeight ?: 0f)}를 차지해요",
            )
            !placeOk && pdx != null && pdy != null -> {
                val horizontal = abs(pdx) >= abs(pdy)
                if (horizontal) {
                    Coaching(
                        title = "인물이 ${if (pdx > 0) "오른쪽" else "왼쪽"}으로 옮겨 서게 해 보세요",
                        detail = "참고 사진 속 자리까지 ${CoachingWriter.pct(abs(pdx))}",
                    )
                } else {
                    Coaching(
                        title = if (pdy > 0) "인물이 조금 앞으로 나오게 해 보세요"
                        else "인물이 조금 뒤로 물러서게 해 보세요",
                        detail = "참고 사진 속 자리까지 ${CoachingWriter.pct(abs(pdy))}",
                    )
                }
            }
            else -> Coaching(
                title = praises[praiseIndex.mod(praises.size)],
                detail = s.score?.let { "여행지 점수 ${it}점" },
                good = true,
            )
        }
        return coaching.copy(checks = checks)
    }
}
