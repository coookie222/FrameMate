package com.framemate.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 피그마 "디자인 3안 (Light)"의 색 토큰. L10 프레임 하단 팔레트와 같은 이름을 쓴다.
 * 화면에서는 MaterialTheme 대신 이 값을 직접 쓴다 (디자인과 1:1로 맞추기 위해).
 */
object FmColors {
    val SurfaceBase = Color(0xFFF6F6F3)
    val SurfaceRaised = Color(0xFFFFFFFF)
    val Fg = Color(0xFF161616)
    val Fg2 = Color(0xFF5E5D59)
    /** 캡션 · 비활성 탭 글자 */
    val Fg3 = Color(0xFF8A8984)
    val FgMuted = Color(0xFFA9A8A3)

    /** 포커스 채움 (점수 배지 · 선택 라디오) */
    val Focus = Color(0xFFFFD43B)
    /** 포커스 계열 글자 (밝은 배경 위 노란색 대신) */
    val FocusText = Color(0xFF8A6800)
    /** 모서리 브래킷 · 강조 테두리 */
    val Gold = Color(0xFFC08A00)

    val Adjust = Color(0xFFFF8A5B)
    val AdjustText = Color(0xFFC4501F)
    val Error = Color(0xFFE0602F)
    val Ok = Color(0xFF5FD08A)
    val OkText = Color(0xFF1E8A4C)

    val Border08 = Color(0x14000000)
    val Border10 = Color(0x1A000000)
    val Border14 = Color(0x24000000)
    val Track = Color(0x12000000)
    val ChipStrong = Color(0x0F000000)
    val ChipSoft = Color(0x0A000000)
    val RadioOff = Color(0xFF9A9994)
    val MapBg = Color(0xFFEDEDEA)

    /** 사진 위에 올리는 어두운 칩 */
    val OverlayDark = Color(0xB817181A)
    val OverlayDarkBorder = Color(0x1AFFFFFF)
    val OnDark = Color(0xFFF2F1EE)
    /** 카메라 위 밝은 칩 */
    val OverlayLight = Color(0xE6FFFFFF)
}

/** 3안은 모든 카드·버튼 모서리가 3dp. */
val FmShape = RoundedCornerShape(3.dp)

@Composable
fun FrameMateTheme(content: @Composable () -> Unit) {
    // 비워 둔 슬롯은 Material 기본 보라색으로 채워지므로, Material 컴포넌트를 그대로 쓰는 화면
    // (로그인 · 포토스팟 · 다이얼로그 · 메뉴 등)도 3안 색만 나오게 모든 슬롯을 토큰으로 채운다.
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = FmColors.Fg,
            onPrimary = FmColors.SurfaceRaised,
            primaryContainer = FmColors.Focus,
            onPrimaryContainer = FmColors.Fg,
            inversePrimary = FmColors.Focus,
            secondary = FmColors.Fg2,
            onSecondary = FmColors.SurfaceRaised,
            secondaryContainer = FmColors.MapBg,
            onSecondaryContainer = FmColors.Fg,
            tertiary = FmColors.Gold,
            onTertiary = FmColors.SurfaceRaised,
            tertiaryContainer = FmColors.Focus,
            onTertiaryContainer = FmColors.Fg,
            background = FmColors.SurfaceBase,
            onBackground = FmColors.Fg,
            surface = FmColors.SurfaceRaised,
            onSurface = FmColors.Fg,
            surfaceVariant = FmColors.MapBg,
            onSurfaceVariant = FmColors.Fg2,
            surfaceTint = FmColors.SurfaceRaised,
            inverseSurface = FmColors.Fg,
            inverseOnSurface = FmColors.OnDark,
            error = FmColors.Error,
            onError = FmColors.SurfaceRaised,
            errorContainer = FmColors.SurfaceRaised,
            onErrorContainer = FmColors.AdjustText,
            outline = FmColors.Border14,
            outlineVariant = FmColors.Border08,
            surfaceBright = FmColors.SurfaceRaised,
            surfaceDim = FmColors.SurfaceBase,
            surfaceContainerLowest = FmColors.SurfaceRaised,
            surfaceContainerLow = FmColors.SurfaceRaised,
            surfaceContainer = FmColors.SurfaceRaised,
            surfaceContainerHigh = FmColors.SurfaceRaised,
            surfaceContainerHighest = FmColors.SurfaceBase,
        ),
        content = content,
    )
}
