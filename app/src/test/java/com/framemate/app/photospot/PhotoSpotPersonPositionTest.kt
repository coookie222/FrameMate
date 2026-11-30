package com.framemate.app.photospot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSpotPersonPositionTest {

    @Test
    fun `셋 다 비우면 실루엣 위치 없음으로 본다`() {
        assertEquals(Triple(null, null, null), parsePersonPosition("", " ", ""))
    }

    @Test
    fun `범위 안의 숫자는 그대로 읽는다`() {
        assertEquals(Triple(0.68, 0.62, 0.12), parsePersonPosition(" 0.68", "0.62 ", "0.12"))
        assertEquals(Triple(0.0, 1.0, 1.0), parsePersonPosition("0", "1", "1"))
    }

    @Test
    fun `일부만 입력하면 잘못된 입력이다`() {
        assertNull(parsePersonPosition("0.5", "0.5", ""))
        assertNull(parsePersonPosition("", "", "0.2"))
    }

    @Test
    fun `숫자가 아니거나 범위를 넘으면 잘못된 입력이다`() {
        assertNull(parsePersonPosition("abc", "0.5", "0.2"))
        assertNull(parsePersonPosition("1.2", "0.5", "0.2"))
        assertNull(parsePersonPosition("0.5", "-0.1", "0.2"))
        assertNull(parsePersonPosition("0.5", "0.5", "0"))
        assertNull(parsePersonPosition("0.5", "0.5", "1.5"))
    }

    @Test
    fun `세 값이 모두 있어야 실루엣 위치로 쓴다`() {
        assertTrue(PhotoSpot(name = "a", location = "", personX = 0.5, personY = 0.5, personSize = 0.2).hasPersonPosition)
        assertFalse(PhotoSpot(name = "a", location = "", personX = 0.5, personY = 0.5).hasPersonPosition)
    }

    @Test
    fun `쉼표 소수점도 읽는다`() {
        assertEquals(Triple(0.5, 0.25, 0.1), parsePersonPosition("0,5", "0,25", "0,1"))
    }

    @Test
    fun `저장된 값은 셋 다 범위 안일 때만 쓴다`() {
        assertEquals(Triple(0.75, 0.66, 0.12), validPersonPosition(0.75, 0.66, 0.12))
        assertNull(validPersonPosition(75.0, 0.66, 0.12))
        assertNull(validPersonPosition(0.75, 0.66, null))
        assertNull(validPersonPosition(0.75, 0.66, 0.0))
    }
}
