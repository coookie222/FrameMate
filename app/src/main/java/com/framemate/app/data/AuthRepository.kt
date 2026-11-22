package com.framemate.app.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class User(
    val email: String,
    val name: String,
    /** "이메일" 또는 "Google" */
    val provider: String,
)

/** 로그인 입력 검사 결과. null이면 통과. */
data class LoginErrors(val email: String? = null, val password: String? = null) {
    val isValid get() = email == null && password == null
}

/**
 * 로그인 상태 저장소.
 *
 * 지금은 **기기 안에만 저장하는 임시 구현**이다 (비밀번호 확인·서버 통신 없음).
 * TODO(김승완): Firebase Authentication 연동 시 [signIn]/[signUp]/[signOut]만 교체하면 화면은 그대로 동작.
 */
class AuthRepository(context: Context) {

    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)
    private val _user = MutableStateFlow(load())
    val user: StateFlow<User?> = _user.asStateFlow()

    fun signIn(email: String, password: String): LoginErrors {
        val errors = validate(email, password)
        if (errors.isValid) save(User(email.trim(), nameFrom(email), "이메일"))
        return errors
    }

    fun signUp(email: String, password: String): LoginErrors = signIn(email, password)

    fun signOut() {
        prefs.edit { clear() }
        _user.value = null
    }

    private fun save(user: User) {
        prefs.edit {
            putString("email", user.email)
            putString("name", user.name)
            putString("provider", user.provider)
        }
        _user.value = user
    }

    private fun load(): User? {
        val email = prefs.getString("email", null) ?: return null
        return User(email, prefs.getString("name", null) ?: nameFrom(email), prefs.getString("provider", null) ?: "이메일")
    }

    companion object {
        const val MIN_PASSWORD = 8
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        fun validate(email: String, password: String) = LoginErrors(
            email = when {
                email.isBlank() -> "이메일을 입력해 주세요"
                !EMAIL.matches(email.trim()) -> "이메일 형식을 확인해 주세요"
                else -> null
            },
            password = when {
                password.isEmpty() -> "비밀번호를 입력해 주세요"
                password.length < MIN_PASSWORD -> "비밀번호는 ${MIN_PASSWORD}자 이상이에요 (지금 ${password.length}자)"
                else -> null
            },
        )

        /** 회원가입에서 이름을 받기 전까지는 이메일 앞부분을 이름으로 쓴다. */
        fun nameFrom(email: String) = email.substringBefore('@').ifBlank { "사용자" }
    }
}
