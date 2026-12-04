package com.framemate.app.travel

import com.framemate.app.analysis.UpperBody

/**
 * 여행지 모드 "인물과 함께"에서 카메라 화면에 띄울 **상반신 실루엣** 자리를 정한다.
 *
 * 상반신(머리·어깨)만 맞추면 상반신 사진이든 전신 사진이든 아래쪽은 자연스럽게 맞는다.
 * - 참고 사진에 인물이 있으면 그 사람의 머리·어깨 자리와 크기 그대로
 * - 없으면 3분의 1 세로선 중 배경의 주요 부분(윤곽선이 몰린 곳)을 덜 가리는 쪽에,
 *   전신이 화면 높이의 절반 가까이 나오는 크기로 (화면 아래쪽, 카메라 가까이 선 사람)
 * - 참고 사진도 없으면 왼쪽 3분의 1 선
 *
 * 포토스팟에 인물 위치가 숫자로 저장돼 있으면([PersonPlacement], 승완님 KAN-26) 그 값이 가장 먼저다.
 * [fromPlacement]로 화면 기준으로 바꿔서 [plan]의 placement로 넘긴다.
 */
object SilhouettePlanner {
    /** 자동 실루엣의 머리 꼭대기~어깨선 길이 (화면 높이 비율). 전신 약 47%에 해당 */
    const val DEFAULT_HEAD_TO_SHOULDER = 0.08f
    /** 자동 실루엣의 머리 꼭대기 y (전신이면 발이 화면 맨 아래 근처에 오는 높이) */
    const val DEFAULT_CROWN_Y = 0.52f
    /** 실제 사람의 어깨 폭 ÷ 머리 꼭대기~어깨선 길이 */
    private const val SHOULDER_RATIO = 1.45f

    /**
     * @param referencePerson 참고 사진 속 인물의 상반신. 있으면 그대로 쓴다
     * @param reference 참고 사진 윤곽선. 인물이 없을 때 배경을 덜 가리는 쪽을 고르는 데 쓴다
     * @param viewAspect 미리보기 화면 세로 ÷ 가로 (어깨 폭을 화면 비율로 바꾸는 데 씀)
     */
    fun plan(
        referencePerson: UpperBody?,
        reference: EdgeMap?,
        viewAspect: Float,
        placement: UpperBody? = null,
    ): UpperBody {
        if (placement != null) return placement
        if (referencePerson != null) return referencePerson
        val left = 1f / 3f
        val right = 2f / 3f
        val base = auto(left, viewAspect)
        if (reference == null) return base
        val other = auto(right, viewAspect)
        return if (bandEnergy(reference, base) <= bandEnergy(reference, other)) base else other
    }

    /**
     * 포토스팟에 저장된 인물 위치(참고 사진 **원본** 기준)를 카메라 화면 기준 상반신으로 바꾼다.
     *
     * 카메라 화면은 참고 사진의 가운데를 화면 비율로 잘라 쓰므로([com.framemate.app.analysis.loadReferenceBitmap]와 같은 방식),
     * 잘린 만큼 위치와 크기를 다시 계산한다. 머리 꼭대기는 어깨 폭으로 추정한다.
     *
     * @param photoAspect 참고 사진 원본의 세로 ÷ 가로
     * @param viewAspect 카메라 미리보기의 세로 ÷ 가로
     * @return 잘린 뒤 화면 밖이거나 값이 이상하면 null (그때는 자동 위치)
     */
    fun fromPlacement(placement: PersonPlacement, photoAspect: Float, viewAspect: Float): UpperBody? {
        if (photoAspect <= 0f || viewAspect <= 0f) return null
        // 원본 너비를 1로 두면 높이는 photoAspect. 그중 화면 비율만큼 가운데를 자른다
        val cropW: Float
        val cropH: Float
        if (photoAspect > viewAspect) {
            cropW = 1f
            cropH = viewAspect
        } else {
            cropH = photoAspect
            cropW = photoAspect / viewAspect
        }
        val offsetX = (1f - cropW) / 2
        val offsetY = (photoAspect - cropH) / 2
        val centerX = (placement.shoulderX - offsetX) / cropW
        val shoulderY = (placement.shoulderY * photoAspect - offsetY) / cropH
        val shoulderWidth = placement.shoulderWidth / cropW
        // 어깨 폭(원본 너비 단위) → 머리~어깨 길이(잘린 높이 비율)
        val headToShoulder = placement.shoulderWidth / SHOULDER_RATIO / cropH
        val crownY = shoulderY - headToShoulder
        if (centerX !in 0f..1f || shoulderY !in 0f..1f || crownY < 0f || shoulderWidth <= 0f) return null
        return runCatching { UpperBody(centerX, crownY, shoulderY, shoulderWidth) }.getOrNull()
    }

    /** 가운데 x가 [centerX]인 자동 크기 실루엣 */
    fun auto(centerX: Float, viewAspect: Float): UpperBody {
        val s = DEFAULT_HEAD_TO_SHOULDER
        return UpperBody(
            centerX = centerX,
            crownY = DEFAULT_CROWN_Y,
            shoulderY = DEFAULT_CROWN_Y + s,
            shoulderWidth = SHOULDER_RATIO * s * viewAspect.coerceIn(1f, 2.5f),
        )
    }

    /** 사용자가 두 손가락으로 조절할 수 있는 실루엣 크기 배율 범위 */
    const val MIN_SCALE = 0.5f
    const val MAX_SCALE = 2.5f

    /**
     * 어깨선 가운데를 기준으로 실루엣 크기를 [scale]배로 바꾼다 ([MIN_SCALE]~[MAX_SCALE]로 제한).
     * 머리~어깨 길이와 어깨 폭이 함께 커지고 작아진다.
     */
    fun scaled(base: UpperBody, scale: Float): UpperBody {
        val k = scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val s = base.headToShoulder * k
        return base.copy(crownY = base.shoulderY - s, shoulderWidth = base.shoulderWidth * k)
    }

    /** 크기 조절([scale]) 후 옮기기([dx], [dy]). 화면에 보이는 최종 실루엣 */
    fun adjusted(base: UpperBody, scale: Float, dx: Float, dy: Float): UpperBody =
        moved(scaled(base, scale), dx, dy)

    /** 사용자가 끌어서 옮긴 만큼([dx], [dy], 화면 비율) 실루엣을 옮긴다. 머리·어깨가 화면 밖으로는 안 나간다 */
    fun moved(base: UpperBody, dx: Float, dy: Float): UpperBody {
        val halfW = base.shoulderWidth / 2
        val cx = (base.centerX + dx).coerceIn(halfW.coerceAtMost(0.5f), (1f - halfW).coerceAtLeast(0.5f))
        val maxCrown = (1f - base.headToShoulder * BODY_BELOW_SHOULDER - base.headToShoulder).coerceAtLeast(0f)
        val crown = (base.crownY + dy).coerceIn(0f, maxCrown)
        return base.copy(centerX = cx, crownY = crown, shoulderY = crown + base.headToShoulder)
    }

    /** 실루엣을 그릴 때 어깨선 아래로 보여 주는 가슴 높이 (머리~어깨 길이 배수) */
    const val BODY_BELOW_SHOULDER = 1.3f

    /** 실루엣이 덮는 자리(머리~가슴)의 윤곽선 세기 합 */
    private fun bandEnergy(ref: EdgeMap, body: UpperBody): Float {
        val half = body.shoulderWidth / 2
        val bottom = body.shoulderY + body.headToShoulder * BODY_BELOW_SHOULDER
        var sum = 0f
        for (y in 0 until ref.h) {
            val v = (y + 0.5f) / ref.h
            if (v < body.crownY || v > bottom) continue
            for (x in 0 until ref.w) {
                val u = (x + 0.5f) / ref.w
                if (u < body.centerX - half || u > body.centerX + half) continue
                sum += ref[x, y] * ref[x, y]
            }
        }
        return sum
    }
}

/**
 * 포토스팟에 저장된 인물 위치 (승완님 포토스팟 필드 personX, personY, personSize).
 * 셋 다 참고 사진 원본 기준 0~1.
 */
data class PersonPlacement(
    /** 어깨선 가운데 x (personX) */
    val shoulderX: Float,
    /** 어깨선 가운데 y (personY) */
    val shoulderY: Float,
    /** 사진 너비 대비 어깨 너비 (personSize) */
    val shoulderWidth: Float,
)
