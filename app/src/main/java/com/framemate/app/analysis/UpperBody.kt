package com.framemate.app.analysis

/**
 * 상반신 기준(머리 꼭대기, 어깨선, 어깨 폭). 화면을 0~1로 정규화한 좌표.
 *
 * 여행지 모드 실루엣과 인물 비교에 쓴다. 상반신만 찍든 전신을 찍든
 * 머리·어깨 자리와 크기가 맞으면 아래쪽은 자연스럽게 맞는다는 생각으로,
 * 사람 전체 상자(팔·다리에 따라 크게 바뀜) 대신 상반신만 비교한다.
 */
data class UpperBody(
    /** 어깨 가운데 x */
    val centerX: Float,
    /** 머리 꼭대기 y */
    val crownY: Float,
    /** 어깨선 y */
    val shoulderY: Float,
    /** 어깨 폭 (화면 너비 비율) */
    val shoulderWidth: Float,
) {
    init {
        require(listOf(centerX, crownY, shoulderY, shoulderWidth).all { it.isFinite() })
        require(shoulderY > crownY && shoulderWidth > 0f)
    }

    /** 머리 꼭대기부터 어깨선까지 길이. 크기 비교 기준 (상반신·전신 구도와 상관없이 같은 사람이면 거리만 반영) */
    val headToShoulder: Float get() = shoulderY - crownY
}

/** 어깨 정보가 있으면 상반신 기준으로 바꾼다. 없거나 어깨가 머리보다 위면 null */
fun PersonFrame.upperBody(): UpperBody? = shoulders
    ?.takeIf { it.y > headroom && it.width > 0f }
    ?.let { UpperBody(it.centerX, headroom, it.y, it.width) }
