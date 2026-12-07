package com.framemate.app.travel

import com.framemate.app.analysis.PersonFrame
import com.framemate.app.analysis.SceneCheck
import com.framemate.app.analysis.TravelMode
import com.framemate.app.analysis.UpperBody
import com.framemate.app.analysis.upperBody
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
 * - 인물 있음(또는 실루엣을 띄웠는데 인물이 없음): 배경 60% · 수평 15% · 인물 25%
 * - 인물 없음 또는 "풍경만": 배경 80% · 수평 20%
 * - 인물 점수: 실루엣이 있으면 실루엣 자리·크기에 맞는지, 없으면 배경을 가리는지·너무 큰지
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

    /** 실루엣과 인물 키 비율이 이 범위 안이면 맞은 것으로 본다 */
    const val PERSON_SCALE_MIN = 0.87f
    const val PERSON_SCALE_MAX = 1.15f

    /**
     * 참고 사진이 있을 때의 여행지 점수.
     *
     * @param target 인물이 서야 할 자리 (실루엣). null이면 자리는 안 보고 가림·크기만 본다
     * @param requirePerson 실루엣을 띄운 "인물과 함께" 모드. 인물이 없으면 인물 점수 0
     * @param mode 화면에 보여 줄 현재 모드 (판단에는 [person]·[target]으로 이미 반영됨)
     * @param silhouetteBase 사용자가 옮기기 전 자동 실루엣 자리 (화면 표시용)
     */
    fun evaluate(
        prepared: Boolean,
        alignment: Alignment?,
        rollDegrees: Float?,
        person: PersonFrame?,
        target: UpperBody?,
        personBlocks: Boolean,
        moveSubjectLeft: Boolean,
        requirePerson: Boolean = false,
        mode: TravelMode = TravelMode.WITH_PERSON,
        silhouetteBase: UpperBody? = null,
    ): SceneCheck {
        val silhouette = target?.takeIf { requirePerson }
        if (!prepared) {
            return SceneCheck(SceneCheck.Status.PREPARING, rollDegrees = rollDegrees, mode = mode,
                silhouetteBase = silhouetteBase, silhouette = silhouette)
        }
        if (alignment == null) {
            return SceneCheck(
                SceneCheck.Status.SEARCHING,
                rollDegrees = rollDegrees,
                personHeight = person?.height,
                mode = mode,
                silhouetteBase = silhouetteBase,
                silhouette = silhouette,
            )
        }

        val backgroundLoss = 0.7f * clamp01(3f * hypot(alignment.dx, alignment.dy) / SQRT2) +
            0.3f * clamp01(abs(ln(alignment.scale)) / ln(1.25f))
        // 1°까지는 감점 없음, 4°면 수평 점수 0
        val levelLoss = rollDegrees?.let { clamp01((abs(it) - 1f) / 3f) }

        // 상반신(머리 꼭대기·어깨) 기준 비교: 상반신만 찍든 전신을 찍든 같은 기준
        val upper = person?.upperBody()
        val personDx = if (upper != null && target != null) target.centerX - upper.centerX else null
        val personDy = if (upper != null && target != null) target.crownY - upper.crownY else null
        val personScale = if (upper != null && target != null) upper.headToShoulder / target.headToShoulder else null
        val personMissing = requirePerson && person == null
        val personLoss = when {
            personMissing -> 1f
            person == null -> null
            else -> {
                var loss = if (personBlocks) 0.6f else 0f
                if (personScale != null) {
                    loss = max(loss, clamp01(abs(ln(personScale)) / ln(1.4f)))
                } else {
                    loss += 0.4f * clamp01((person.height - PERSON_MAX_HEIGHT) / 0.25f)
                }
                if (personDx != null && personDy != null) {
                    loss = max(loss, clamp01(3f * hypot(personDx, personDy) / SQRT2))
                }
                clamp01(loss)
            }
        }

        var weightSum = 0f
        var loss = 0f
        fun add(part: Float, weight: Float) {
            loss += part * weight
            weightSum += weight
        }
        val withPerson = personLoss != null
        add(backgroundLoss, if (withPerson) 0.6f else 0.8f)
        levelLoss?.let { add(it, if (withPerson) 0.15f else 0.2f) }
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
            mode = mode,
            silhouetteBase = silhouetteBase,
            silhouette = silhouette,
            personMissing = personMissing,
            personScale = personScale,
        )
    }

    /** 지평선·인물이 3분의 1 선에서 이만큼 떨어져 있으면 맞은 것으로 본다 */
    const val THIRDS_TOLERANCE = 0.06f

    /**
     * 참고 사진이 없을 때의 여행지 점수. 비교할 사진 대신 **배경과 어울리는 기본 구도**를 본다.
     *
     * - 인물 없음: 수평 50% · 지평선 위치 50%
     * - 인물 있음(또는 실루엣을 띄웠는데 인물이 없음): 수평 25% · 인물 자리 35% · 인물 크기 20% · 지평선 20%
     *   (인물 자리·크기는 실루엣이 있으면 실루엣 기준, 없으면 가까운 3분의 1 선과 최대 크기 기준)
     * - 지평선이 화면 가운데에 있으면 감점, 위나 아래 3분의 1 선이면 만점
     * - 인물이 있을 때 지평선이 머리·목을 지나가면 지평선 점수 0
     * - 잴 수 있는 게 하나도 없으면 점수 없음
     */
    fun evaluateFree(
        rollDegrees: Float?,
        horizonY: Float?,
        person: PersonFrame?,
        target: UpperBody? = null,
        requirePerson: Boolean = false,
        mode: TravelMode = TravelMode.WITH_PERSON,
        silhouetteBase: UpperBody? = null,
    ): SceneCheck {
        val levelLoss = rollDegrees?.let { clamp01((abs(it) - 1f) / 3f) }
        val upper = person?.upperBody()
        // 머리·목 구간: 어깨선을 알면 머리 꼭대기~어깨선, 모르면 키의 위쪽 25%
        val headBottom = upper?.shoulderY ?: person?.let { it.headroom + 0.25f * it.height }
        val throughHead = person != null && horizonY != null && headBottom != null &&
            horizonY >= person.headroom && horizonY <= headBottom
        val horizonLoss = horizonY?.let {
            if (throughHead) 1f else clamp01(distanceToThird(it) / (1f / 6f))
        }
        val personMissing = requirePerson && person == null
        // 실루엣이 있으면 실루엣 자리·크기, 없으면 가까운 3분의 1 선과 최대 크기 기준
        val personX = upper?.centerX ?: person?.centerX
        val thirdDx = if (target == null) personX?.let { nearestThird(it) - it } else null
        val personDx = if (upper != null && target != null) target.centerX - upper.centerX else null
        val personDy = if (upper != null && target != null) target.crownY - upper.crownY else null
        val personScale = if (upper != null && target != null) upper.headToShoulder / target.headToShoulder else null
        val placeLoss = when {
            personMissing -> 1f
            personDx != null && personDy != null -> clamp01(3f * hypot(personDx, personDy) / SQRT2)
            thirdDx != null -> clamp01(abs(thirdDx) / 0.17f)
            else -> null
        }
        val sizeLoss = when {
            personMissing -> 1f
            personScale != null -> clamp01(abs(ln(personScale)) / ln(1.4f))
            person != null -> clamp01((person.height - PERSON_MAX_HEIGHT) / 0.25f)
            else -> null
        }

        var weightSum = 0f
        var loss = 0f
        fun add(part: Float?, weight: Float) {
            if (part == null) return
            loss += part * weight
            weightSum += weight
        }
        if (person == null && !personMissing) {
            add(levelLoss, 0.5f)
            add(horizonLoss, 0.5f)
        } else {
            add(levelLoss, 0.25f)
            add(placeLoss, 0.35f)
            add(sizeLoss, 0.2f)
            add(horizonLoss, 0.2f)
        }
        // 지평선도 인물도 없으면(도시 골목 등) 수평 하나로는 구도를 판단할 수 없다.
        // 점수를 주면 수평만 맞춰도 100점이 되어 자동 촬영이 아무 곳이나 찍으므로 점수를 매기지 않는다.
        // 단, 실루엣 모드에서 인물이 아직 없으면(personMissing) 낮은 점수로 "서 주세요"를 안내한다.
        val measurable = horizonY != null || person != null || personMissing
        val score = if (measurable && weightSum > 0f) ((1f - loss / weightSum) * 100f).roundToInt().coerceIn(0, 100) else null

        return SceneCheck(
            status = SceneCheck.Status.FREE,
            score = score,
            rollDegrees = rollDegrees,
            personHeight = person?.height,
            personDx = personDx,
            personDy = personDy,
            horizonY = horizonY,
            horizonThroughHead = throughHead,
            personThirdDx = thirdDx,
            mode = mode,
            silhouetteBase = silhouetteBase,
            silhouette = target?.takeIf { requirePerson },
            personMissing = personMissing,
            personScale = personScale,
        )
    }

    /** 1/3, 2/3 중 가까운 선 */
    fun nearestThird(v: Float): Float = if (v < 0.5f) 1f / 3f else 2f / 3f

    private fun distanceToThird(v: Float): Float = minOf(abs(v - 1f / 3f), abs(v - 2f / 3f))

    /**
     * 중력 센서 값(휴대폰 기준 x: 오른쪽, y: 위쪽)으로 세로 화면의 기울기를 구한다.
     * 시계 방향으로 기울면 +. 휴대폰을 거의 눕히거나 가로로 들어 판단할 수 없으면 null.
     */
    fun rollFromGravity(ax: Float, ay: Float): Float? {
        if (hypot(ax, ay) < 0.35f * 9.81f) return null
        val degrees = Math.toDegrees(atan2(-ax, ay).toDouble()).toFloat()
        return if (abs(degrees) > 45f) null else degrees
    }

    /**
     * 중력 센서 값(y: 위쪽, z: 화면에서 나오는 쪽)으로 세로로 든 휴대폰을 앞뒤로 숙인 각도를 구한다.
     * 후면 카메라가 아래(바닥 쪽)를 보도록 숙이면 +. 거의 눕혀서 판단할 수 없으면 null. (학습 전신 #38)
     */
    fun pitchFromGravity(ay: Float, az: Float): Float? {
        if (hypot(ay, az) < 0.35f * 9.81f || ay <= 0f) return null
        return Math.toDegrees(atan2(az, ay).toDouble()).toFloat()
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
