package com.framemate.app.travel

import com.framemate.app.photospot.PhotoSpot

/**
 * 포토스팟에 저장된 실루엣 인물 위치 (승완님 #35: personX, personY, personSize).
 * 세 값이 모두 있을 때만 쓰고, 하나라도 없으면 null (카메라가 자동 위치를 씀).
 */
fun PhotoSpot.personPlacement(): PersonPlacement? {
    val x = personX ?: return null
    val y = personY ?: return null
    val size = personSize ?: return null
    return PersonPlacement(x.toFloat(), y.toFloat(), size.toFloat())
}
