package com.framemate.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidationTest {

    @Test
    fun `비밀번호가 짧으면 지금 글자 수를 함께 알려준다`() {
        val errors = AuthRepository.validate("aram@framemate.app", "123456")
        assertNull(errors.email)
        assertEquals("비밀번호는 8자 이상이에요 (지금 6자)", errors.password)
    }

    @Test
    fun `이메일 형식이 틀리면 오류`() {
        assertEquals("이메일 형식을 확인해 주세요", AuthRepository.validate("aram", "12345678").email)
    }

    @Test
    fun `올바른 입력은 통과`() {
        assertTrue(AuthRepository.validate("aram@framemate.app", "12345678").isValid)
    }

    @Test
    fun `이름은 이메일 앞부분`() {
        assertEquals("aram", AuthRepository.nameFrom("aram@framemate.app"))
    }
}
