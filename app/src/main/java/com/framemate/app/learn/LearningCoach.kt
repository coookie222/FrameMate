package com.framemate.app.learn

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 사진 찍기 학습 모드의 코칭 규칙 (UI 담당 구현).
 *
 * 분석 모듈이 주는 **인물 영역과 별도 머리 여백(0~1 정규화)** 으로 목표별 기준을 판단한다.
 * - 안드로이드 클래스를 쓰지 않아 JVM 단위 테스트로 검증할 수 있다.
 * - 기준 숫자는 [Thresholds]에 모아 두었다. 실제 기기로 찍어 보며 조정하면 된다.
 */

/** 촬영 목표. 기획서의 세 가지 학습 목표. */
enum class LearningGoal(
    val label: String,
    val tabLabel: String,
    val description: String,
    val kinds: List<CheckKind>,
) {
    PORTRAIT(
        label = "인물 중심",
        tabLabel = "인물 중심",
        description = "인물이 주인공인 사진. 표정과 옷차림이 잘 보이게.",
        kinds = listOf(CheckKind.SIZE, CheckKind.POSITION, CheckKind.HEADROOM),
    ),
    SCENERY(
        label = "풍경 + 인물",
        tabLabel = "풍경+인물",
        description = "장소가 함께 기억되는 사진. 배경이 넉넉하게.",
        kinds = listOf(CheckKind.SCENE_RATIO, CheckKind.GROUND, CheckKind.LEVEL),
    ),
    THIRDS(
        label = "삼분할 구도",
        tabLabel = "삼분할",
        description = "인물을 삼분할선 위에 두는 연습.",
        kinds = listOf(CheckKind.THIRDS_LINE),
    ),
}

/** 판단 항목. [chip]은 목표 선택·카메라 칩, [reportLabel]은 리포트 행 이름. */
enum class CheckKind(val chip: String, val reportLabel: String) {
    SIZE("크기", "인물 크기"),
    POSITION("위치", "가로 위치"),
    HEADROOM("머리 위 여백", "머리 위 여백"),
    SCENE_RATIO("인물 : 배경 비율", "인물 비율"),
    THIRDS_LINE("삼분할선 거리", "삼분할선 거리"),
    /** 확장 기능(시선 방향 여유)용으로 남겨 둔다. 현재 학습 목표의 체크 항목에서는 쓰지 않는다. */
    LEAD_ROOM("시선 방향 여유", "시선 방향 여유"),
    // 인물 중심에서 발이 보이는 전신 사진일 때만 쓰는 항목 (#38)
    FEET("발 위치", "발 위치"),
    EYE_LINE("눈 높이", "눈 높이"),
    HIP_LINE("허리 높이", "허리 높이"),
    TILT("휴대폰 기울기", "휴대폰 기울기"),
    /** 풍경 + 인물: 휴대폰 좌우 수평. 풍경은 조금만 기울어도 티가 난다 */
    LEVEL("수평", "수평"),
    /** 풍경 + 인물: 발 아래 빈 공간. 다리가 잘리는 건 괜찮고, 발 아래가 길게 비면 안 된다 */
    GROUND("발밑 여백", "발밑 여백"),
}

/**
 * 인물 외곽과 머리 위 여백. 손을 올리면 top과 headroom은 다를 수 있다.
 * 눈·골반·무릎·발 높이는 보일 때만 있다. 발이나 무릎이 보이면 전신 사진으로 본다 (#38).
 */
data class SubjectBox(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val headroom: Float = top,
    val eyeY: Float? = null,
    val hipY: Float? = null,
    val kneeY: Float? = null,
    val feetY: Float? = null,
) {
    val centerX get() = (left + right) / 2
    val height get() = bottom - top
    /** 발이 보이거나, 무릎은 보이는데 발이 잘린 경우 */
    val isFullBody get() = feetY != null || kneeY != null
}

/** 한 항목의 판단 결과. */
data class CheckResult(
    val kind: CheckKind,
    val ok: Boolean,
    /** 측정값 (단위는 항목마다 다름: 비율 0~1 또는 배수) */
    val value: Float,
    /** 화면 표시용 현재 값 ("28%", "가운데") */
    val display: String,
    /** 화면 표시용 목표 ("8–15%") */
    val target: String,
    /** 진행 막대 위치 (0~1). 막대가 의미 없으면 null */
    val barValue: Float?,
    val barRange: ClosedFloatingPointRange<Float>?,
    /** 점수에서 깎인 정도 (가중치 반영, 0~1) */
    val penalty: Float,
    /** 고칠 때 보여줄 문구 */
    val headline: String,
    val advice: String,
)

sealed interface Coaching {
    /** 인물을 아직 못 찾음 */
    data object Searching : Coaching

    data class Evaluated(
        val score: Int,
        val checks: List<CheckResult>,
        /** 지금 고칠 한 가지 (점수에 가장 크게 영향을 주는 항목). 다 맞으면 null */
        val primary: CheckResult?,
        val successTitle: String,
        val successBody: String,
    ) : Coaching {
        val success get() = primary == null
        val remainingTips get() = (checks.count { !it.ok } - 1).coerceAtLeast(0)
    }
}

/**
 * 목표별 기준. 인물 크기는 피그마 3안의 예시 값(45–60%).
 * 머리 위 여백은 실기기(2:3)에서 8–15%가 너무 바짝 붙어 12–30%로 넓힘 (상단 바 아래 보이는 영역 기준).
 * 잘 찍힌 반신 인물 사진 4장의 머리 위 여백이 약 12~31%였음.
 */
object Thresholds {
    val PORTRAIT_SIZE = 0.45f..0.60f
    const val PORTRAIT_CENTER_TOLERANCE = 0.08f
    val HEADROOM = 0.12f..0.30f
    /** 풍경 + 인물: 인물 높이 비율. 20–35%는 실기기에서 인물이 너무 작아 30–45%로 키움 (인물 중심 45–60%보다는 작게) */
    val SCENE_RATIO = 0.30f..0.45f
    const val THIRDS_TOLERANCE = 0.04f
    /** 확장 기능(시선 방향 여유)용. 현재 삼분할 평가에서는 쓰지 않는다. */
    const val LEAD_ROOM_MIN = 1.5f

    // 전신 사진 (#38): 잘 찍힌 전신 사진 3장과 위에서 내려다본 나쁜 예 1장을 격자 가로선 기준으로 잰 값.
    // 좋은 예는 발 97~99%, 눈 38~51%, 허리 62~68%. 나쁜 예는 발 95%, 눈 27%, 허리 45%.
    // 머리 위 여백·크기 대신 이 세 위치로 판단한다. 미리보기(=저장되는 사진) 높이 기준.
    /** 발끝: 화면 아래 끝에 닿되 잘리지 않게 */
    val FULL_FEET = 0.96f..0.995f
    /** 눈: 위쪽 가로선(1/3) ~ 가운데 */
    val FULL_EYE = 0.35f..0.52f
    /** 허리(골반): 아래쪽 가로선(2/3) 근처. 더 아래면 위에서 내려다본 사진처럼 다리가 짧아 보인다 */
    val FULL_HIP = 0.60f..0.70f
    /** 휴대폰을 아래로 이만큼(도) 넘게 숙이면 위에서 내려다본 사진이 된다. 실기기로 조정 */
    const val TILT_MAX_DEG = 15f

    /** 풍경 + 인물: 휴대폰 좌우 기울기 허용치(도). 여행지 모드 수평 기준(TravelScorer.ROLL_TOLERANCE)과 같다 */
    const val LEVEL_MAX_DEG = 2f

    /** 풍경 + 인물: 발이 보일 때 발 아래 빈 공간 최대치(화면 높이 대비). 전신 기준(발 96% 이상)보다 조금 넉넉하게 */
    const val SCENE_GROUND_MAX = 0.08f
}

object LearningCoach {

    /**
     * @param topInset 미리보기 위쪽에서 상단 바에 가려지는 높이 (0~1, 미리보기 높이 대비).
     *   머리 위 여백은 이 아래, 실제로 보이는 영역 기준으로 잰다.
     */
    fun evaluate(
        goal: LearningGoal,
        subject: SubjectBox?,
        topInset: Float = 0f,
        pitchDegrees: Float? = null,
        /** 휴대폰 좌우 기울기(도, + 이면 오른쪽이 내려감). 풍경 + 인물에서 수평 판단에 쓴다 */
        rollDegrees: Float? = null,
    ): Coaching {
        if (subject == null || listOf(subject.left, subject.top, subject.right, subject.bottom, subject.headroom)
                .any { !it.isFinite() } || subject.right <= subject.left || subject.height <= 0f)
            return Coaching.Searching
        val s = subject.clamped()
        if (s.right <= s.left || s.height <= 0f || s.headroom > s.bottom) return Coaching.Searching
        return when (goal) {
            LearningGoal.PORTRAIT -> if (s.isFullBody) build(
                // 전신: 발을 먼저 맞추고(카메라 각도), 그다음 눈·허리(걸음 수·카메라 높이)
                checks = listOfNotNull(feet(s, 0.35f), position(s, 0.25f), eyeLine(s, 0.25f), hipLine(s, 0.15f),
                    tilt(pitchDegrees, 0.15f)),
                successTitle = "전신이 잘 담겼어요",
                successBody = "발이 화면 아래에 닿아 다리가 길어 보여요. 이대로 셔터를 눌러 보세요.",
                priority = CheckKind.FEET,
            ) else build(
                checks = listOf(size(s, 0.35f), position(s, 0.30f), headroom(s, 0.35f, topInset)),
                successTitle = "딱 맞았어요",
                successBody = "이대로 셔터를 눌러 보세요.",
            )
            LearningGoal.SCENERY -> build(
                // 인물 비율은 그대로, 풍경이 반듯하게 담기도록 수평을 함께 본다
                // 상반신이나 다리가 잘린 사진은 괜찮고, 발이 보이면 발 아래가 길게 비지 않았는지 본다
                checks = listOfNotNull(sceneRatio(s, 0.5f), ground(s, 0.25f), level(rollDegrees, 0.25f)),
                successTitle = "배경과 인물이 잘 어울려요",
                successBody = "이대로 셔터를 눌러 보세요. 장소가 함께 기억되는 사진이 돼요.",
            )
            LearningGoal.THIRDS -> {
                val onRight = s.centerX >= 0.5f
                val side = if (onRight) "오른쪽" else "왼쪽"
                val emptySide = if (onRight) "왼쪽" else "오른쪽"
                build(
                    checks = listOf(thirdsLine(s, 1f)),
                    successTitle = "$side 선에 딱 맞았어요",
                    successBody = "이대로 셔터를 눌러 보세요. $emptySide 빈 공간이\n시선을 인물로 이끌어 줘요.",
                )
            }
        }
    }

    /** 삼분할 목표에서 인물이 가까운 세로선 (1/3 또는 2/3). */
    fun nearestThirdsLine(subject: SubjectBox): Float =
        if (subject.centerX < 0.5f) 1f / 3 else 2f / 3

    /** @param priority 이 항목이 틀렸으면 점수와 상관없이 먼저 고치게 한다 (전신의 발 위치) */
    private fun build(
        checks: List<CheckResult>,
        successTitle: String,
        successBody: String,
        priority: CheckKind? = null,
    ): Coaching.Evaluated {
        val rawScore = (100 * (1 - checks.sumOf { it.penalty.toDouble() })).roundToInt().coerceIn(0, 100)
        // A passing score must agree with the checklist and highlighted shutter.
        val score = if (checks.all { it.ok }) rawScore else rawScore.coerceAtMost(84)
        val primary = checks.firstOrNull { it.kind == priority && !it.ok }
            ?: checks.filter { !it.ok }.maxByOrNull { it.penalty }
        return Coaching.Evaluated(score, checks, primary, successTitle, successBody)
    }

    // ── 항목별 규칙 ──

    /** 전신: 발끝 위치. 무릎은 보이는데 발이 안 보이면 잘린 것으로 본다. */
    private fun feet(s: SubjectBox, weight: Float): CheckResult {
        val range = Thresholds.FULL_FEET
        val v = s.feetY ?: return CheckResult(
            kind = CheckKind.FEET, ok = false, value = 1f, display = "잘림", target = rangePct(range),
            barValue = 1f, barRange = range, penalty = weight,
            headline = "발이 잘렸어요", advice = "카메라를 살짝 내려서\n발까지 화면에 담아 보세요.",
        )
        val (headline, advice) = when {
            v < range.start -> "발이 화면 아래에서 떠 있어요" to "카메라를 살짝 들어서\n발을 화면 아래 끝에 맞춰 보세요."
            v > range.endInclusive -> "발이 잘릴 것 같아요" to "카메라를 살짝 내려서\n발 아래에 조금 여유를 주세요."
            else -> "발 위치가 좋아요" to ""
        }
        return check(CheckKind.FEET, v, range, weight, saturate = 0.06f, headline, advice,
            display = pct(v), target = rangePct(range), barScale = 1f)
    }

    /** 전신: 눈 높이. 위쪽 가로선보다 위면 인물이 화면을 꽉 채운 것 */
    private fun eyeLine(s: SubjectBox, weight: Float): CheckResult? {
        val v = s.eyeY ?: return null
        val range = Thresholds.FULL_EYE
        val (headline, advice) = when {
            v < range.start -> "인물이 화면을 꽉 채웠어요" to "한두 걸음 뒤로 물러나 보세요."
            v > range.endInclusive -> "인물이 작게 보여요" to "한 걸음 다가가 보세요."
            else -> "눈 높이가 좋아요" to ""
        }
        return check(CheckKind.EYE_LINE, v, range, weight, saturate = 0.15f, headline, advice,
            display = pct(v), target = rangePct(range), barScale = 1f)
    }

    /** 전신: 휴대폰을 아래로 숙인 각도. 센서가 없으면 항목을 빼고, 위로 젖힌 것(-)은 문제 삼지 않는다 */
    private fun tilt(pitch: Float?, weight: Float): CheckResult? {
        val v = pitch?.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: return null
        val max = Thresholds.TILT_MAX_DEG
        val (headline, advice) = if (v > max) "위에서 내려다보고 찍고 있어요" to "휴대폰을 세우고\n허리 높이에서 찍어 보세요."
            else "휴대폰 각도가 좋아요" to ""
        return check(CheckKind.TILT, v, 0f..max, weight, saturate = 20f, headline, advice,
            display = "${v.roundToInt()}°", target = "${max.roundToInt()}° 이하", barScale = 45f, ideal = 0f)
    }

    /** 풍경 + 인물: 발 아래 빈 공간. 발이 안 보이면(상반신, 다리 잘림) 항목을 빼서 통과시킨다 */
    private fun ground(s: SubjectBox, weight: Float): CheckResult? {
        val feet = s.feetY ?: return null
        val v = (1f - feet).coerceAtLeast(0f)
        val max = Thresholds.SCENE_GROUND_MAX
        val (headline, advice) = if (v > max) "발 아래가 너무 비어요" to "카메라를 살짝 들어서\n발을 화면 아래 끝에 가깝게 맞춰 보세요."
            else "발밑 여백이 좋아요" to ""
        return check(CheckKind.GROUND, v, 0f..max, weight, saturate = 0.15f, headline, advice,
            display = pct(v), target = "${pct(max)} 이하", barScale = 0.3f, ideal = 0f)
    }

    /** 풍경 + 인물: 휴대폰 좌우 수평. 센서 값이 없으면 항목을 빼고 인물 비율만 본다 */
    private fun level(roll: Float?, weight: Float): CheckResult? {
        val r = roll?.takeIf { it.isFinite() } ?: return null
        val v = abs(r)
        val max = Thresholds.LEVEL_MAX_DEG
        val side = if (r > 0) "오른쪽" else "왼쪽"
        val (headline, advice) = if (v > max) "수평이 기울었어요" to "휴대폰 ${side}을 살짝 올려\n수평을 맞춰 보세요."
            else "수평이 잘 맞아요" to ""
        return check(CheckKind.LEVEL, v, 0f..max, weight, saturate = 6f, headline, advice,
            display = "${v.roundToInt()}°", target = "${max.roundToInt()}° 이하", barScale = 10f, ideal = 0f)
    }

    /** 전신: 허리(골반) 높이. 아래쪽 가로선보다 많이 아래면 위에서 내려다본 사진처럼 다리가 짧아 보인다 */
    private fun hipLine(s: SubjectBox, weight: Float): CheckResult? {
        val v = s.hipY ?: return null
        val range = Thresholds.FULL_HIP
        val (headline, advice) = when {
            v > range.endInclusive -> "다리가 짧아 보여요" to "휴대폰을 허리 높이로 낮춰서\n세우고 찍어 보세요."
            v < range.start -> "카메라가 너무 낮아요" to "휴대폰을 조금 올려서\n허리 높이에서 찍어 보세요."
            else -> "허리 높이가 좋아요" to ""
        }
        return check(CheckKind.HIP_LINE, v, range, weight, saturate = 0.1f, headline, advice,
            display = pct(v), target = rangePct(range), barScale = 1f)
    }

    private fun size(s: SubjectBox, weight: Float): CheckResult {
        val v = s.height
        val range = Thresholds.PORTRAIT_SIZE
        val (headline, advice) = when {
            v < range.start -> "인물이 너무 작게 보여요" to "한두 걸음 가까이 가 보세요."
            v > range.endInclusive -> "인물이 너무 크게 보여요" to "한두 걸음 뒤로 물러나 보세요."
            else -> "인물 크기가 좋아요" to ""
        }
        return check(CheckKind.SIZE, v, range, weight, saturate = 0.25f, headline, advice,
            display = pct(v), target = rangePct(range), barScale = 1f)
    }

    private fun position(s: SubjectBox, weight: Float): CheckResult {
        val cx = s.centerX
        val tol = Thresholds.PORTRAIT_CENTER_TOLERANCE
        val range = (0.5f - tol)..(0.5f + tol)
        val where = when {
            cx < range.start -> "왼쪽"
            cx > range.endInclusive -> "오른쪽"
            else -> "가운데"
        }
        // 인물이 화면 왼쪽에 있으면 카메라를 왼쪽으로 돌려야 인물이 가운데로 온다
        val (headline, advice) = when (where) {
            "가운데" -> "가운데에 잘 있어요" to ""
            else -> "인물이 ${where}으로 치우쳤어요" to "카메라를 ${where}으로 살짝 돌려 인물을 가운데에 두세요."
        }
        return check(CheckKind.POSITION, cx, range, weight, saturate = 0.25f, headline, advice,
            display = where, target = "가운데", barScale = 1f)
    }

    /** 상단 바 아래(보이는 영역 맨 위)부터 정수리까지를 보이는 영역 높이 대비로 잰다. */
    internal fun visibleHeadroom(headroom: Float, topInset: Float): Float {
        val inset = if (topInset.isFinite()) topInset.coerceIn(0f, 0.4f) else 0f
        return ((headroom - inset) / (1f - inset)).coerceIn(0f, 1f)
    }

    private fun headroom(s: SubjectBox, weight: Float, topInset: Float): CheckResult {
        val v = visibleHeadroom(s.headroom, topInset)
        val range = Thresholds.HEADROOM
        val (headline, advice) = when {
            v > range.endInclusive -> "머리 위가 너무 비어 있어요" to
                "카메라를 살짝 내려서\n머리 위 빈 공간을 줄여 보세요."
            v < range.start -> "머리 위가 너무 꽉 차 있어요" to
                "카메라를 살짝 올려서\n머리 위에 여유를 주세요."
            else -> "머리 위 여백이 알맞아요" to ""
        }
        // 막대 눈금: 0~50% (디자인 L05와 같은 비율)
        return check(CheckKind.HEADROOM, v, range, weight, saturate = 0.2f, headline, advice,
            display = pct(v), target = rangePct(range), barScale = 0.5f)
    }

    private fun sceneRatio(s: SubjectBox, weight: Float): CheckResult {
        val v = s.height
        val range = Thresholds.SCENE_RATIO
        val (headline, advice) = when {
            v > range.endInclusive -> "배경이 잘 안 보여요" to "한두 걸음 물러나 배경을 넉넉하게 담아 보세요."
            v < range.start -> "인물이 배경에 묻혀요" to "한 걸음 가까이 가서 인물을 조금 더 크게 담아 보세요."
            else -> "비율이 좋아요" to ""
        }
        return check(CheckKind.SCENE_RATIO, v, range, weight, saturate = 0.2f, headline, advice,
            display = "인물 ${pct(v)}", target = rangePct(range), barScale = 1f)
    }

    private fun thirdsLine(s: SubjectBox, weight: Float): CheckResult {
        val line = nearestThirdsLine(s)
        val d = abs(s.centerX - line)
        val side = if (line > 0.5f) "오른쪽" else "왼쪽"
        // 인물이 선보다 왼쪽이면 카메라를 왼쪽으로 돌려야 인물이 오른쪽(선)으로 간다
        val turn = if (s.centerX < line) "왼쪽" else "오른쪽"
        val (headline, advice) = if (d <= Thresholds.THIRDS_TOLERANCE) {
            "$side 선에 맞았어요" to ""
        } else {
            "인물을 $side 선에 맞춰 보세요" to "카메라를 ${turn}으로 살짝 돌리면\n인물이 선 위에 와요."
        }
        return check(CheckKind.THIRDS_LINE, d, 0f..Thresholds.THIRDS_TOLERANCE, weight, saturate = 0.17f,
            headline, advice, display = pct(d), target = "${pct(Thresholds.THIRDS_TOLERANCE)} 이내", barScale = 1f / 3, ideal = 0f)
    }

    /**
     * 범위 안이면 통과. 점수는 범위 밖으로 벗어난 정도([saturate]만큼 벗어나면 가중치 전부 감점)에
     * 범위 안에서도 가운데에서 먼 만큼 최대 15%를 더 깎아, 맞춰 갈수록 점수가 오르게 한다.
     */
    private fun check(
        kind: CheckKind,
        v: Float,
        range: ClosedFloatingPointRange<Float>,
        weight: Float,
        saturate: Float,
        headline: String,
        advice: String,
        display: String,
        target: String,
        barScale: Float,
        ideal: Float = (range.start + range.endInclusive) / 2,
    ): CheckResult {
        val ok = v in range
        val outside = when {
            v < range.start -> range.start - v
            v > range.endInclusive -> v - range.endInclusive
            else -> 0f
        }
        val span = maxOf(ideal - range.start, range.endInclusive - ideal)
        val inner = if (ok && span > 0f) 0.15f * (abs(v - ideal) / span).coerceAtMost(1f) else 0f
        val raw = if (ok) inner else (0.15f + 0.85f * (outside / saturate)).coerceAtMost(1f)
        return CheckResult(
            kind = kind,
            ok = ok,
            value = v,
            display = display,
            target = target,
            barValue = (v / barScale).coerceIn(0f, 1f),
            barRange = (range.start / barScale).coerceIn(0f, 1f)..(range.endInclusive / barScale).coerceIn(0f, 1f),
            penalty = weight * raw,
            headline = headline,
            advice = advice,
        )
    }

    private fun SubjectBox.clamped() = SubjectBox(
        left.coerceIn(0f, 1f), top.coerceIn(0f, 1f), right.coerceIn(0f, 1f), bottom.coerceIn(0f, 1f),
        headroom.coerceIn(0f, 1f),
        eyeY = eyeY?.takeIf { it.isFinite() }?.coerceIn(0f, 1f),
        hipY = hipY?.takeIf { it.isFinite() }?.coerceIn(0f, 1f),
        kneeY = kneeY?.takeIf { it.isFinite() }?.coerceIn(0f, 1f),
        feetY = feetY?.takeIf { it.isFinite() }?.coerceIn(0f, 1f),
    )

    private fun pct(v: Float) = "${(v * 100).roundToInt()}%"
    private fun rangePct(r: ClosedFloatingPointRange<Float>) =
        "${(r.start * 100).roundToInt()}–${(r.endInclusive * 100).roundToInt()}%"
}

/** "인물 중심" → "인물 중심으로", "삼분할 구도" → "삼분할 구도로" (받침 없거나 ㄹ이면 "로"). */
fun withRo(word: String): String {
    val last = word.lastOrNull { it in '가'..'힣' } ?: return word + "로"
    val batchim = (last - '가') % 28
    return word + if (batchim == 0 || batchim == 8) "로" else "으로"
}

/** "인물 크기" → "인물 크기가", "머리 위 여백" → "머리 위 여백이" */
fun withIGa(word: String): String {
    val last = word.lastOrNull { it in '가'..'힣' } ?: return word + "이"
    return word + if ((last - '가') % 28 == 0) "가" else "이"
}

/**
 * 현재 수치와 성공 여부는 즉시 반영하고, 여전히 실패한 코칭 항목 사이의 전환만 지연한다.
 * 인식 실패·성공 전환에서는 예전 점수나 촬영 가능 상태를 유지하지 않는다.
 */
class CoachingStabilizer(private val holdMs: Long = 700) {
    private var shown: Coaching = Coaching.Searching
    private var candidateKey: CheckKind? = null
    private var candidateSince = 0L

    fun reset() {
        shown = Coaching.Searching
        candidateKey = null
    }

    fun update(next: Coaching, nowMs: Long): Coaching {
        if (next !is Coaching.Evaluated) {
            reset()
            return shown
        }
        val previous = shown as? Coaching.Evaluated
        val previousKind = previous?.primary?.kind
        val previousCheck = next.checks.firstOrNull { it.kind == previousKind && !it.ok }
        val nextKind = next.primary?.kind
        if (previousCheck == null || nextKind == previousKind || nextKind == null) {
            shown = next
            candidateKey = null
        } else {
            if (candidateKey != nextKind) {
                candidateKey = nextKind
                candidateSince = nowMs
            }
            shown = if (nowMs - candidateSince >= holdMs) {
                candidateKey = null
                next
            } else next.copy(primary = previousCheck)
        }
        return shown
    }
}
