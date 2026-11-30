package com.framemate.app.travel

import com.framemate.app.analysis.UpperBody

/**
 * 여행지 모드 "인물과 함께"에서 카메라 화면에 띄울 **상반신 실루엣** 자리를 정한다.
 *
 * 상반신(머리·어깨)만 맞추면 상반신 사진이든 전신 사진이든 아래쪽은 자연스럽게 맞는다.
 * - 참고 사진에 인물이 있으면 그 사람의 머리·어깨 자리와 크기 그대로
 * - 없으면 3분의 1 세로선 중 배경의 주요 부분(윤곽선이 몰린 곳)을 덜 가리는 쪽에,
 *   전신이 화면 높이의 40% 정도로 나오는 크기로
 * - 참고 사진도 없으면 왼쪽 3분의 1 선
 *
 * 나중에 포토스팟에 인물 위치(placement)가 숫자로 저장되면 그 값을 [plan]의 첫 번째 후보로 넣으면 된다.
 */
object SilhouettePlanner {
    /** 자동 실루엣의 머리 꼭대기~어깨선 길이 (화면 높이 비율). 전신 약 40%에 해당 */
    const val DEFAULT_HEAD_TO_SHOULDER = 0.07f
    /** 자동 실루엣의 머리 꼭대기 y (발이 화면 아래쪽 근처에 오는 높이) */
    const val DEFAULT_CROWN_Y = 0.48f
    /** 실제 사람의 어깨 폭 ÷ 머리 꼭대기~어깨선 길이 */
    private const val SHOULDER_RATIO = 1.45f

    /**
     * @param referencePerson 참고 사진 속 인물의 상반신. 있으면 그대로 쓴다
     * @param reference 참고 사진 윤곽선. 인물이 없을 때 배경을 덜 가리는 쪽을 고르는 데 쓴다
     * @param viewAspect 미리보기 화면 세로 ÷ 가로 (어깨 폭을 화면 비율로 바꾸는 데 씀)
     */
    fun plan(referencePerson: UpperBody?, reference: EdgeMap?, viewAspect: Float): UpperBody {
        if (referencePerson != null) return referencePerson
        val left = 1f / 3f
        val right = 2f / 3f
        val base = auto(left, viewAspect)
        if (reference == null) return base
        val other = auto(right, viewAspect)
        return if (bandEnergy(reference, base) <= bandEnergy(reference, other)) base else other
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
