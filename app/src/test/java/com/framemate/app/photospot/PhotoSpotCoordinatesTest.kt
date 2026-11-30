package com.framemate.app.photospot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSpotCoordinatesTest {

    @Test
    fun `둘 다 비우면 위치 없음으로 본다`() {
        assertEquals(null to null, parseCoordinates("", "  "))
    }

    @Test
    fun `범위 안의 숫자는 그대로 읽는다`() {
        assertEquals(37.5512 to 126.9882, parseCoordinates(" 37.5512 ", "126.9882"))
    }

    @Test
    fun `하나만 입력하면 잘못된 입력이다`() {
        assertNull(parseCoordinates("37.5", ""))
        assertNull(parseCoordinates("", "126.9"))
    }

    @Test
    fun `숫자가 아니거나 범위를 넘으면 잘못된 입력이다`() {
        assertNull(parseCoordinates("abc", "126.9"))
        assertNull(parseCoordinates("91", "126.9"))
        assertNull(parseCoordinates("37.5", "-181"))
    }

    @Test
    fun `위도와 경도가 모두 있어야 지도에 표시한다`() {
        assertTrue(PhotoSpot(name = "a", location = "", latitude = 1.0, longitude = 2.0).hasLocation)
        assertFalse(PhotoSpot(name = "a", location = "", latitude = 1.0).hasLocation)
    }

    @Test
    fun `쉼표 소수점 좌표도 읽는다`() {
        assertEquals(37.5512 to 126.9882, parseCoordinates("37,5512", "126,9882"))
    }
}
