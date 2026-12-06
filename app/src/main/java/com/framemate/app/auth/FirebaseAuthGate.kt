package com.framemate.app.auth

import android.util.Patterns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.framemate.app.ui.components.fmTextFieldColors
import com.framemate.app.ui.theme.FmColors
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser

@Composable
fun FirebaseAuthGate(content: @Composable (FirebaseUser) -> Unit) {
    val auth = remember { FirebaseAuth.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    Surface(Modifier.fillMaxSize(), color = FmColors.SurfaceBase, contentColor = FmColors.Fg) {
        val signedInUser = user
        if (signedInUser == null) {
            EmailPasswordScreen(auth)
        } else {
            // Account changes must discard the previous account's camera/list/editor state.
            key(signedInUser.uid) { content(signedInUser) }
        }
    }
}

@Composable
private fun EmailPasswordScreen(auth: FirebaseAuth) {
    var email by rememberSaveable { mutableStateOf("") }
    // Passwords are deliberately excluded from saved instance state.
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var signingUp by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("FrameMate", style = MaterialTheme.typography.headlineLarge)
        Text(if (signingUp) "회원가입" else "로그인", style = MaterialTheme.typography.titleLarge)
        Text("로그인하고 포토스팟을 저장하거나 팀원과 공유하세요.")
        OutlinedTextField(
            value = email, onValueChange = { email = it }, enabled = !busy,
            label = { Text("이메일") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            colors = fmTextFieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it }, enabled = !busy,
            label = { Text("비밀번호") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            colors = fmTextFieldColors(), modifier = Modifier.fillMaxWidth(),
        )
        if (signingUp) {
            OutlinedTextField(
                value = confirmation, onValueChange = { confirmation = it }, enabled = !busy,
                label = { Text("비밀번호 확인") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = fmTextFieldColors(), modifier = Modifier.fillMaxWidth(),
            )
            Text("비밀번호는 6자 이상으로 입력해 주세요.")
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val address = email.trim()
                message = when {
                    !Patterns.EMAIL_ADDRESS.matcher(address).matches() -> "올바른 이메일 주소를 입력해 주세요."
                    password.isEmpty() -> "비밀번호를 입력해 주세요."
                    signingUp && password.length < 6 -> "비밀번호는 6자 이상으로 입력해 주세요."
                    signingUp && password != confirmation -> "비밀번호 확인이 일치하지 않아요."
                    else -> null
                }
                if (message == null) {
                    busy = true
                    val task = if (signingUp) auth.createUserWithEmailAndPassword(address, password)
                    else auth.signInWithEmailAndPassword(address, password)
                    task.addOnCompleteListener { result ->
                        busy = false
                        if (result.isSuccessful) {
                            password = ""
                            confirmation = ""
                        } else {
                            message = firebaseErrorMessage(result.exception ?: IllegalStateException())
                        }
                    }
                }
            },
        ) { Text(if (busy) "처리 중…" else if (signingUp) "회원가입" else "로그인") }
        TextButton(enabled = !busy, onClick = {
            signingUp = !signingUp
            password = ""
            confirmation = ""
            message = null
        }) { Text(if (signingUp) "이미 계정이 있어요 · 로그인" else "처음이신가요? 회원가입") }
    }
}
