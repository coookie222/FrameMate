package com.framemate.app.travel

import com.framemate.app.analysis.PersonFrame
import com.framemate.app.analysis.SceneCheck
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 여행지 점수. 인물보다 **배경이 참고 사진과 맞는지, 인물이 배경과 어울리는지**를 본다.
 *
 * - 인물 있음: 배경 60% · 수평 15% · 인물 어울림 25%
 * - 인물 없음: 배경 80% · 수평 20%
 * - 기울기 센서가 없으면 수평은 빼고 나머지 비율대로 계산
 *
 * 배경 점수 식은 분석 모듈(CompositionScorer)과 같은 규모로 맞췄다:
 * 화면의 20%만큼 어긋나면 자동 촬영 기준(85점)에 못 미친다.
 */
object TravelScorer {
    /** 배경 위치 허용 오차 (분석 모듈의 인물 위치 기준과 같음) */
    const val OFFSET_TOLERANCE = 0.045f
    /** 배경 크기 허용 범위 0.9~1.1배 */
    const val SCALE_TOLERANCE = 0.1f
    /** 이 각도까지는 수평으로 본다 */
    const val ROLL_TOLERANCE = 2f
    /** 인물이 화면 높이의 이 비율을 넘으면 배경이 가려진다고 본다 */
    const val PERSON_MAX_HEIGHT = 0.6f
    /** 참고 사진 속 인물 자리 허용 오차 (배경 위주라 인물 모드보다 넉넉하게) */
    const val PERSON_POSITION_TOLERANCE = 0.06f

    private val SQRT2 = sqrt(2f)

    fun evaluate(
        prepared: Boolean,
        alignment: Alignment?,
        rollDegrees: Float?,
        person: PersonFrame?,
        referencePerson: PersonFrame?,
        personBlocks: Boolean,
        moveSubjectLeft: Boolean,
    ): SceneCheck {
        if (!prepared) return SceneCheck(SceneCheck.Status.PREPARING, rollDegrees = rollDegrees)
        if (alignment == null) {
            return SceneCheck(
                SceneCheck.Status.SEARCHING,
                rollDegrees = rollDegrees,
                personHeight = person?.height,
            )
        }

        val backgroundLoss = 0.7f * clamp01(3f * hypot(alignment.dx, alignment.dy) / SQRT2) +
            0.3f * clamp01(abs(ln(alignment.scale)) / ln(1.25f))
        // 1°까지는 감점 없음, 4°면 수평 점수 0
        val levelLoss = rollDegrees?.let { clamp01((abs(it) - 1f) / 3f) }

        val personDx = if (person != null && referencePerson != null) referencePerson.centerX - person.centerX else null
        val personDy = if (person != null && referencePerson != null) referencePerson.centerY - person.centerY else null
        val personLoss = person?.let {
            var loss = if (personBlocks) 0.6f else 0f
            loss += 0.4f * clamp01((it.height - PERSON_MAX_HEIGHT) / 0.25f)
            if (personDx != null && personDy != null) {
                loss = max(loss, clamp01(3f * hypot(personDx, personDy) / SQRT2))
            }
            clamp01(loss)
        }

        var weightSum = 0f
        var loss = 0f
        fun add(part: Float, weight: Float) {
            loss += part * weight
            weightSum += weight
        }
        add(backgroundLoss, if (person != null) 0.6f else 0.8f)
        levelLoss?.let { add(it, if (person != null) 0.15f else 0.2f) }
        personLoss?.let { add(it, 0.25f) }
        val score = ((1f - loss / weightSum) * 100f).roundToInt().coerceIn(0, 100)

        return SceneCheck(
            status = SceneCheck.Status.MATCHED,
            score = score,
            offsetX = alignment.dx,
            offsetY = alignment.dy,
            scale = alignment.scale,
            rollDegrees = rollDegrees,
            personHeight = person?.height,
            personBlocks = personBlocks,
            moveSubjectLeft = moveSubjectLeft,
            personDx = personDx,
            personDy = personDy,
        )
    }

    /**
     * 중력 센서 값(휴대폰 기준 x: 오른쪽, y: 위쪽)으로 세로 화면의 기울기를 구한다.
     * 시계 방향으로 기울면 +. 휴대폰을 거의 눕히거나 가로로 들어 판단할 수 없으면 null.
     */
    fun rollFromGravity(ax: Float, ay: Float): Float? {
        if (hypot(ax, ay) < 0.35f * 9.81f) return null
        val degrees = Math.toDegrees(atan2(-ax, ay).toDouble()).toFloat()
        return if (abs(degrees) > 45f) null else degrees
    }

    private fun clamp01(v: Float) = v.coerceIn(0f, 1f)
}

/**
 * 인물이 참고 사진 배경의 주요 부분(윤곽선이 몰린 곳: 건물, 탑, 간판 등)을 가리는지 본다.
 * 참고 사진에도 인물이 있으면 그 자리의 윤곽선은 배경이 아니므로 뺀다.
 */
object SceneOcclusion {
    data class Result(val blocks: Boolean, val moveLeft: Boolean)

    /** 인물 박스가 가리는 윤곽선 비율이 이 값과 (박스 넓이 × [DENSITY]) 중 큰 값을 넘으면 가린다고 본다 */
    private const val MIN_FRACTION = 0.2f
    private const val DENSITY = 1.6f

    fun check(ref: EdgeMap, alignment: Alignment, person: PersonFrame, referencePerson: PersonFrame?): Result {
        // 지금 화면의 인물 박스 → 참고 사진 좌표
        fun toRefX(u: Float) = 0.5f + (u - 0.5f - alignment.dx) / alignment.scale
        fun toRefY(v: Float) = 0.5f + (v - 0.5f - alignment.dy) / alignment.scale
        val l = toRefX(person.left)
        val r = toRefX(person.right)
        val t = toRefY(person.top)
        val b = toRefY(person.bottom)
        val boxW = r - l

        var total = 0f
        var inside = 0f
        var left = 0f
        var right = 0f
        for (y in 0 until ref.h) {
            val v = (y + 0.5f) / ref.h
            for (x in 0 until ref.w) {
                val u = (x + 0.5f) / ref.w
                if (referencePerson != null &&
                    u in referencePerson.left..referencePerson.right &&
                    v in referencePerson.top..referencePerson.bottom
                ) continue
                val e = ref[x, y] * ref[x, y] // 윤곽선 세기 원래 값
                total += e
                if (v < t || v > b) continue
                when {
                    u in l..r -> inside += e
                    u >= l - boxW && u < l -> left += e
                    u > r && u <= r + boxW -> right += e
                }
            }
        }
        if (total <= 0f) return Result(blocks = false, moveLeft = false)
        val area = (r.coerceIn(0f, 1f) - l.coerceIn(0f, 1f)) * (b.coerceIn(0f, 1f) - t.coerceIn(0f, 1f))
        val fraction = inside / total
        return Result(
            blocks = fraction > max(MIN_FRACTION, DENSITY * area),
            moveLeft = left < right,
        )
    }
}
