package com.framemate.app.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.framemate.app.R

/**
 * 숫자(점수 · 퍼센트)용 고정폭 글꼴. 디자인: IBM Plex Mono.
 * 한글은 디자인의 Noto Sans KR = 안드로이드 기본 한글 글꼴(Noto Sans CJK)이라 따로 넣지 않았다.
 */
val PlexMono = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_mono_bold, FontWeight.Bold),
)

/** L10 타이포 토큰 (Title 26 · Section 16 · Body 15 · Caption 12.5 · Numeric). */
object FmType {
    val Title = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 36.92.sp, color = FmColors.Fg)
    val AppBar = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 28.9.sp, color = FmColors.Fg)
    val Section = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp, color = FmColors.Fg)
    val CardTitle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 22.5.sp, color = FmColors.Fg)
    val Body = TextStyle(fontSize = 14.sp, lineHeight = 23.8.sp, color = FmColors.Fg2)
    val BodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 26.25.sp, color = FmColors.Fg2)
    val Label = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 22.1.sp, color = FmColors.Fg2)
    val Caption = TextStyle(fontSize = 12.5.sp, lineHeight = 20.sp, color = FmColors.Fg3)
    val Eyebrow = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, lineHeight = 18.75.sp, color = FmColors.FocusText)
    val Chip = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, lineHeight = 12.5.sp, color = FmColors.Fg)
    val Button = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 27.2.sp)
    val ButtonSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 22.4.sp)
    val NavLabel = TextStyle(fontSize = 11.5.sp, lineHeight = 16.1.sp)

    fun numeric(size: Float, weight: FontWeight = FontWeight.Bold) =
        TextStyle(fontFamily = PlexMono, fontSize = size.sp, fontWeight = weight, lineHeight = 1.0.em, color = FmColors.Fg)
}
