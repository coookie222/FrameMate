package com.framemate.app.records

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.R
import com.framemate.app.data.PracticeRecord
import com.framemate.app.data.User
import com.framemate.app.data.averageScore
import com.framemate.app.data.statsByGoal
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.components.InitialAvatar
import com.framemate.app.ui.components.ProgressTrack
import com.framemate.app.ui.components.fmCard
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmType
import com.framemate.app.ui.theme.PlexMono

/** L09 내 기록 (프로필 · 학습 통계 · 저장한 포토스팟) */
@Composable
fun RecordsScreen(
    user: User,
    records: List<PracticeRecord>,
    onBrowseSpots: () -> Unit,
    onSignOut: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 20.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("내 기록", style = FmType.AppBar)
            Box {
                BarIconButton(R.drawable.ic_settings, "설정", { menuOpen = true })
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("로그아웃") },
                        onClick = {
                            menuOpen = false
                            onSignOut()
                        },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                InitialAvatar(user.name, 56.dp)
                Column {
                    Text(user.name, style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 27.55.sp, color = FmColors.Fg))
                    Text("${user.email} · ${user.provider} 로그인", style = FmType.Caption)
                }
            }

            Row(
                modifier = Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(records.size.takeIf { it > 0 }?.toString(), "학습 촬영", Modifier.weight(1f))
                StatCard(records.averageScore()?.toString(), "평균 점수", Modifier.weight(1f))
                // TODO(김승완): 저장한 포토스팟 개수 연결
                StatCard(null, "포토스팟", Modifier.weight(1f))
            }

            Text("목표별 연습", style = FmType.Section, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                records.statsByGoal().forEach { stats ->
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(stats.goal.label, style = FmType.Body.copy(color = FmColors.Fg))
                            Text(
                                buildAnnotatedString {
                                    if (stats.count == 0) {
                                        append("아직 없어요")
                                    } else {
                                        append("${stats.count}회 · 평균 ")
                                        withStyle(SpanStyle(fontFamily = PlexMono, fontWeight = FontWeight.Bold, color = FmColors.Fg)) {
                                            append(stats.average?.toString() ?: "—")
                                        }
                                    }
                                },
                                style = FmType.Caption,
                            )
                        }
                        ProgressTrack(fill = (stats.average ?: 0) / 100f, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRoundRect(
                            color = FmColors.Border14,
                            cornerRadius = CornerRadius(3.dp.toPx()),
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                        )
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Image(painterResource(R.drawable.ill_pin_card), contentDescription = null)
                Column(Modifier.weight(1f)) {
                    Text("저장한 포토스팟이 아직 없어요", style = FmType.Body.copy(fontWeight = FontWeight.Bold, color = FmColors.Fg))
                    Text("여행지 가이드에서 구도를 저장해 보세요.", style = FmType.Caption)
                    Text(
                        "포토스팟 둘러보기",
                        style = FmType.Body.copy(fontWeight = FontWeight.Bold, color = FmColors.FocusText),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clickable(onClick = onBrowseSpots),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatCard(value: String?, label: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .fmCard()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            value ?: "—",
            style = FmType.numeric(22f, FontWeight.SemiBold).copy(
                lineHeight = 28.6.sp,
                color = if (value == null) FmColors.Fg3 else FmColors.Fg,
            ),
        )
        Text(label, style = FmType.Caption)
    }
}
