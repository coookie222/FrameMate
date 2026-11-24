package com.framemate.app.auth

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.R
import com.framemate.app.data.AuthRepository
import com.framemate.app.data.LoginErrors
import com.framemate.app.ui.components.DarkChip
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.SecondaryButton
import com.framemate.app.ui.components.cornerBrackets
import com.framemate.app.ui.components.fractionOffset
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType

/** L01 로그인 · 검증 오류 */
@Composable
fun LoginScreen(auth: AuthRepository) {
    val context = LocalContext.current
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var signUpMode by rememberSaveable { mutableStateOf(false) }
    // 버튼을 한 번 누른 뒤부터 입력할 때마다 다시 검사
    var submitted by rememberSaveable { mutableStateOf(false) }
    val errors = if (submitted) AuthRepository.validate(email, password) else LoginErrors()

    fun submit() {
        submitted = true
        if (signUpMode) auth.signUp(email, password) else auth.signIn(email, password)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FrameMateLogo()
            Text("FrameMate", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 30.6.sp, color = FmColors.Fg))
        }

        Spacer(Modifier.height(24.dp))
        LoginHero()

        Spacer(Modifier.height(22.dp))
        Text("찍기 전에,\n구도부터 맞춰요", style = FmType.Title)

        Spacer(Modifier.height(18.dp))
        FieldLabel("이메일")
        FmTextField(
            value = email,
            onValueChange = { email = it },
            error = errors.email != null,
            placeholder = "name@example.com",
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        )
        errors.email?.let { FieldError(it) }

        Spacer(Modifier.height(12.dp))
        FieldLabel("비밀번호")
        FmTextField(
            value = password,
            onValueChange = { password = it },
            error = errors.password != null,
            placeholder = "${AuthRepository.MIN_PASSWORD}자 이상",
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation('•'),
            letterSpacing = if (showPassword) 0.sp else 3.sp,
            trailing = {
                Image(
                    painter = painterResource(R.drawable.ic_eye),
                    contentDescription = if (showPassword) "비밀번호 숨기기" else "비밀번호 보기",
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { showPassword = !showPassword },
                )
            },
        )
        errors.password?.let { FieldError(it) }

        Spacer(Modifier.height(18.dp))
        PrimaryButton(
            text = if (signUpMode) "가입하기" else "로그인",
            onClick = ::submit,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            text = "Google 계정으로 계속하기",
            onClick = {
                // TODO(김승완): Firebase Authentication의 Google 로그인 연결
                Toast.makeText(context, "Google 로그인은 Firebase 연동 후 사용할 수 있어요.", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))
        Text(
            text = buildAnnotatedString {
                append(if (signUpMode) "이미 계정이 있나요? " else "계정이 없나요? ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = FmColors.Fg)) {
                    append(if (signUpMode) "로그인" else "회원가입")
                }
            },
            style = FmType.Body,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable {
                    signUpMode = !signUpMode
                    submitted = false
                },
        )
    }
}

/** 28dp 로고: 금색 뷰파인더 모서리 + 사람 모양. */
@Composable
private fun FrameMateLogo() {
    Box(
        modifier = Modifier
            .size(28.dp)
            .cornerBrackets(length = 10.dp, outset = 1.dp),
    ) {
        Box(
            Modifier
                .offset(10.dp, 8.dp)
                .size(8.dp)
                .background(FmColors.Fg, CircleShape),
        )
        Box(
            Modifier
                .offset(7.dp, 17.dp)
                .size(width = 14.dp, height = 6.dp)
                .background(FmColors.Fg, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
        )
    }
}

/** 로그인 상단 미리보기 카드 (앱이 하는 일을 보여주는 그림). */
@Composable
private fun LoginHero() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(184.dp)
            .clip(FmShape)
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF3B4650),
                    0.6f to Color(0xFF5B6159),
                    1f to Color(0xFF3E3A31),
                ),
            ),
    ) {
        // 인물·모서리 가로 위치는 디자인 기준 폭 320에서의 비율로 맞춘다
        Box(
            Modifier
                .offset(y = 128.dp)
                .fillMaxWidth()
                .height(56.dp)
                .background(Color(0xFF2E2B25)),
        )
        Image(
            painter = painterResource(R.drawable.ill_login_silhouette),
            contentDescription = null,
            modifier = Modifier.fractionOffset(x = 186f / 320, dy = 52.dp),
        )
        Box(
            Modifier
                .fractionOffset(x = 176f / 320, dy = 30.dp)
                .size(width = 84.dp, height = 160.dp)
                .cornerBrackets(color = FmColors.Focus, length = 16.dp, outset = 1.dp),
        )
        DarkChip(
            modifier = Modifier
                .offset(16.dp, 16.dp)
                .height(28.dp),
        ) {
            Image(painterResource(R.drawable.ic_arrow_up_14), contentDescription = null)
            Text(
                "머리 위 여백 조금만 줄여요",
                style = FmType.Chip.copy(color = FmColors.OnDark),
            )
        }
        DarkChip(
            modifier = Modifier
                .offset(16.dp, 140.dp)
                .height(30.dp),
        ) {
            Text("구도 점수", style = TextStyle(fontSize = 12.sp, lineHeight = 20.4.sp, color = FmColors.FgMuted))
            Text("78", style = FmType.numeric(14f).copy(color = FmColors.OnDark))
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = FmType.Label, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun FieldError(message: String) {
    Row(
        modifier = Modifier.padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(R.drawable.ic_alert_14), contentDescription = null)
        Text(message, style = FmType.Label.copy(fontWeight = FontWeight.Normal, color = FmColors.AdjustText))
    }
}

@Composable
private fun FmTextField(
    value: String,
    onValueChange: (String) -> Unit,
    error: Boolean,
    placeholder: String,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    letterSpacing: androidx.compose.ui.unit.TextUnit = 0.sp,
    trailing: (@Composable () -> Unit)? = null,
) {
    val textStyle = TextStyle(fontSize = 15.sp, lineHeight = 25.5.sp, color = FmColors.Fg, letterSpacing = letterSpacing)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(FmColors.Fg),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(FmColors.SurfaceRaised, FmShape)
                    .border(1.dp, if (error) FmColors.Error else FmColors.Border14, FmShape)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = textStyle.copy(color = FmColors.FgMuted, letterSpacing = 0.sp))
                    }
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}
