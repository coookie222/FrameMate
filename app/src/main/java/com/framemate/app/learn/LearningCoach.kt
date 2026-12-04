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
        kinds = listOf(CheckKind.SCENE_RATIO),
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
}

/** 인물 외곽과 머리 위 여백. 손을 올리면 top과 headroom은 다를 수 있다. */
data class SubjectBox(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val headroom: Float = top,
) {
    val centerX get() = (left + right) / 2
    val height get() = bottom - top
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
    val SCENE_RATIO = 0.20f..0.35f
    const val THIRDS_TOLERANCE = 0.04f
    /** 확장 기능(시선 방향 여유)용. 현재 삼분할 평가에서는 쓰지 않는다. */
    const val LEAD_ROOM_MIN = 1.5f
}

object LearningCoach {

    /**
     * @param topInset 미리보기 위쪽에서 상단 바에 가려지는 높이 (0~1, 미리보기 높이 대비).
     *   머리 위 여백은 이 아래, 실제로 보이는 영역 기준으로 잰다.
     */
    fun evaluate(goal: LearningGoal, subject: SubjectBox?, topInset: Float = 0f): Coaching {
        if (subject == null || listOf(subject.left, subject.top, subject.right, subject.bottom, subject.headroom)
                .any { !it.isFinite() } || subject.right <= subject.left || subject.height <= 0f)
            return Coaching.Searching
        val s = subject.clamped()
        if (s.right <= s.left || s.height <= 0f || s.headroom > s.bottom) return Coaching.Searching
        return when (goal) {
            LearningGoal.PORTRAIT -> build(
                checks = listOf(size(s, 0.35f), position(s, 0.30f), headroom(s, 0.35f, topInset)),
                successTitle = "딱 맞았어요",
                successBody = "이대로 셔터를 눌러 보세요.",
            )
            LearningGoal.SCENERY -> build(
                checks = listOf(sceneRatio(s, 1f)),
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

    private fun build(checks: List<CheckResult>, successTitle: String, successBody: String): Coaching.Evaluated {
        val rawScore = (100 * (1 - checks.sumOf { it.penalty.toDouble() })).roundToInt().coerceIn(0, 100)
        // A passing score must agree with the checklist and highlighted shutter.
        val score = if (checks.all { it.ok }) rawScore else rawScore.coerceAtMost(84)
        val primary = checks.filter { !it.ok }.maxByOrNull { it.penalty }
        return Coaching.Evaluated(score, checks, primary, successTitle, successBody)
    }

    // ── 항목별 규칙 ──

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
                "카메라를 살짝 내려서 머리 위에는\n손가락 한 마디만큼만 남겨 보세요."
            v < range.start -> "머리 위가 너무 꽉 차 있어요" to
                "카메라를 살짝 올려서 머리 위에\n손가락 한 마디만큼 여유를 주세요."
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
