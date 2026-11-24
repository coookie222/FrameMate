package com.framemate.app.learn

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.R
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.ProgressTrack
import com.framemate.app.ui.components.SecondaryButton
import com.framemate.app.ui.components.fmOverlayCard
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import com.framemate.app.ui.theme.PlexMono

/**
 * 카메라 위 코칭 시트. 한 번에 하나만 고치게 한다 (L10 "학습 모드 여정과 코칭 시트").
 * - 탐색: 인물을 찾고 있어요
 * - 조정: 지금 고칠 한 가지 + 진행 막대 + "왜 그런가요?"
 * - 성공: 딱 맞았어요
 */
@Composable
fun CoachingSheet(
    coaching: Coaching,
    onWhy: (CheckKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 같은 단계(탐색/조정 항목/성공) 안에서는 숫자만 바뀌고, 단계가 바뀔 때만 페이드
    val stage = when (coaching) {
        Coaching.Searching -> "search"
        is Coaching.Evaluated -> coaching.primary?.kind?.name ?: "ok"
    }
    AnimatedContent(
        targetState = stage to coaching,
        contentKey = { it.first },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = modifier,
        label = "coaching",
    ) { (_, current) ->
        SheetSurface {
            when (current) {
                Coaching.Searching -> IconMessage(
                    icon = R.drawable.ic_search,
                    iconBg = FmColors.ChipStrong,
                    title = "인물을 찾고 있어요",
                    body = "찍을 사람의 상반신이 화면에 들어오게\n해 주세요. 찾으면 바로 코칭을 시작해요.",
                )
                is Coaching.Evaluated -> {
                    val primary = current.primary
                    if (primary == null) {
                        IconMessage(
                            icon = R.drawable.ic_check_20,
                            iconBg = FmColors.Ok.copy(alpha = 0.16f),
                            title = current.successTitle,
                            body = current.successBody,
                        )
                    } else {
                        AdjustContent(primary, current.remainingTips, onWhy)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSurface(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fmOverlayCard()
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 20.dp),
    ) {
        // 손잡이
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 36.dp, height = 4.dp)
                .background(FmColors.Border10, RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun IconMessage(icon: Int, iconBg: Color, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(iconBg, FmShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(icon), contentDescription = null)
        }
        Column {
            Text(title, style = FmType.Section)
            Text(body, style = FmType.Body)
        }
    }
}

@Composable
private fun AdjustContent(primary: CheckResult, remainingTips: Int, onWhy: (CheckKind) -> Unit) {
    Text("지금 고칠 한 가지 · ${primary.kind.chip}", style = FmType.Eyebrow.copy(color = FmColors.AdjustText))
    Text(
        primary.headline,
        style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 27.55.sp, color = FmColors.Fg),
        modifier = Modifier.padding(top = 6.dp),
    )
    Text(primary.advice, style = FmType.Body, modifier = Modifier.padding(top = 8.dp))

    if (primary.barValue != null && primary.barRange != null) {
        Spacer(Modifier.height(14.dp))
        ProgressTrack(fill = primary.barValue, fillColor = FmColors.Adjust, range = primary.barRange)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                buildAnnotatedString {
                    append("지금 ")
                    withStyle(SpanStyle(fontFamily = PlexMono, fontWeight = FontWeight.Bold, color = FmColors.Fg)) {
                        append(primary.display)
                    }
                },
                style = FmType.Caption,
            )
            Text(
                buildAnnotatedString {
                    append("목표 ")
                    withStyle(SpanStyle(fontFamily = PlexMono)) { append(primary.target) }
                },
                style = FmType.Caption,
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "왜 그런가요?",
            style = FmType.Body.copy(fontWeight = FontWeight.Bold, color = FmColors.FocusText),
            modifier = Modifier.clickable { onWhy(primary.kind) },
        )
        Text("남은 팁 ${remainingTips}개", style = FmType.Caption)
    }
}

/** 카메라 왼쪽 위 체크 칩 (크기 ✓ · 위치 ✓ · 머리 위 여백 !). */
@Composable
fun CheckChips(checks: List<CheckResult>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        checks.forEach { check ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(FmColors.OverlayLight, FmShape)
                    .border(1.dp, if (check.ok) FmColors.Border10 else FmColors.Error.copy(alpha = 0.6f), FmShape)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Image(
                    painterResource(if (check.ok) R.drawable.ic_check_13 else R.drawable.ic_exclaim_13),
                    contentDescription = if (check.ok) "통과" else "고칠 항목",
                )
                Text(check.kind.chip, style = FmType.Chip)
            }
        }
    }
}

/** L10 "오류 · 카메라 권한 없음" 카드. */
@Composable
fun CameraPermissionCard(onOpenSettings: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .fmOverlayCard()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("카메라를 쓸 수 없어요", style = FmType.Section)
        Text("설정에서 카메라 권한을 켜면 바로 코칭을 시작할 수 있어요.", style = FmType.Body)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("설정 열기", onOpenSettings, Modifier.weight(1f), height = 44.dp, textStyle = FmType.ButtonSmall)
            SecondaryButton("나중에", onLater, Modifier.weight(1f), height = 44.dp, textStyle = FmType.ButtonSmall)
        }
    }
}
