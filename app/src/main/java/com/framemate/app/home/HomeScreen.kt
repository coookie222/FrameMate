package com.framemate.app.home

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.framemate.app.R
import com.framemate.app.data.PracticeRecord
import com.framemate.app.learn.LearningGoal
import com.framemate.app.ui.components.InitialAvatar
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.ProgressTrack
import com.framemate.app.ui.components.ThumbnailGradient
import com.framemate.app.ui.components.bottomDivider
import com.framemate.app.ui.components.cornerBrackets
import com.framemate.app.ui.components.fmCard
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import com.framemate.app.ui.theme.PlexMono
import java.io.File

/** 홈에서 "이어서 연습하기"의 목표 점수. */
const val PRACTICE_TARGET_SCORE = 80

/** L02 홈 */
@Composable
fun HomeScreen(
    userName: String,
    records: List<PracticeRecord>,
    onProfile: () -> Unit,
    onContinue: (LearningGoal) -> Unit,
    onFollow: () -> Unit,
    onTravel: () -> Unit,
    onLearn: () -> Unit,
    onOpenReport: (PracticeRecord) -> Unit,
    onSeeAllReports: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${userName}님, 반가워요", style = FmType.Body)
            InitialAvatar(userName, 36.dp, Modifier.clickable(onClick = onProfile))
        }
        Text("무엇을 찍어 볼까요?", style = FmType.Title, modifier = Modifier.padding(top = 4.dp))

        Spacer(Modifier.height(16.dp))
        ContinueCard(records, onContinue)

        Text("세 가지 모드", style = FmType.Section, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeCard(
                title = "따라 찍기",
                caption = "참고 사진 구도 재현",
                onClick = onFollow,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF5A5750), Color(0xFF36332E)))),
                ) {
                    Image(
                        painterResource(R.drawable.ill_follow_person),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = 10.dp),
                    )
                    Image(
                        painterResource(R.drawable.ill_follow_outline),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(x = 8.dp, y = 12.dp),
                    )
                }
            }
            ModeCard(
                title = "여행지 가이드",
                caption = "포토스팟 · 추천 구도",
                onClick = onTravel,
                modifier = Modifier.weight(1f),
            ) {
                Box(Modifier.fillMaxSize().background(FmColors.MapBg)) {
                    Image(
                        painterResource(R.drawable.ill_map),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .cornerBrackets(outset = 1.dp)
                .fmCard(border = FmColors.Gold.copy(alpha = 0.6f))
                .clickable(onClick = onLearn)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("사진 찍기 학습", style = FmType.CardTitle)
                Text("AI 코치가 실시간으로 구도를 알려줘요", style = FmType.Caption)
            }
            Image(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text("최근 리포트", style = FmType.Section)
            Text("전체 보기", style = FmType.Caption, modifier = Modifier.clickable(onClick = onSeeAllReports))
        }
        val latest = records.lastOrNull()
        if (latest == null) {
            Text(
                "아직 리포트가 없어요. 학습 모드로 한 장 찍어 보세요.",
                style = FmType.Caption,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            ReportRow(latest, onClick = { onOpenReport(latest) })
        }
    }
}

@Composable
private fun ContinueCard(records: List<PracticeRecord>, onContinue: (LearningGoal) -> Unit) {
    val last = records.lastOrNull()
    val goal = last?.goal ?: LearningGoal.PORTRAIT
    val done = records.count { it.goal == goal }
    val lastScore = records.lastOrNull { it.goal == goal && it.score != null }?.score

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fmCard()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (last == null) "처음 연습하기" else "이어서 연습하기", style = FmType.Eyebrow)
                Text("${goal.label} · ${done + 1}번째 연습", style = FmType.Section)
            }
            PrimaryButton(
                text = if (last == null) "시작하기" else "이어 하기",
                onClick = { onContinue(goal) },
                height = 40.dp,
                textStyle = FmType.ButtonSmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        ProgressTrack(fill = (lastScore ?: 0) / 100f, marker = PRACTICE_TARGET_SCORE / 100f)
        Text(
            buildAnnotatedString {
                append("지난 점수 ")
                withStyle(SpanStyle(fontFamily = PlexMono, fontWeight = FontWeight.Bold, color = FmColors.Fg)) {
                    append(lastScore?.toString() ?: "—")
                }
                append(" · 목표 ")
                withStyle(SpanStyle(fontFamily = PlexMono, fontWeight = FontWeight.Bold, color = FmColors.Fg)) {
                    append(PRACTICE_TARGET_SCORE.toString())
                }
            },
            style = FmType.Caption,
        )
    }
}

@Composable
private fun ModeCard(
    title: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    illustration: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .height(172.dp)
            .fmCard()
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(FmShape),
        ) { illustration() }
        Column {
            Text(title, style = FmType.CardTitle)
            Text(caption, style = FmType.Caption)
        }
    }
}

/** 리포트 한 줄 (홈 "최근 리포트"). */
@Composable
fun ReportRow(record: PracticeRecord, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .bottomDivider()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhotoThumbnail(record.photoPath, Modifier.size(44.dp))
        Column(Modifier.weight(1f)) {
            Text(record.goal.label, style = FmType.Body.copy(fontWeight = FontWeight.Bold, color = FmColors.Fg, lineHeight = 21.sp))
            Text("${relativeDay(record.createdAt)} · ${record.summary()}", style = FmType.Caption)
        }
        Text(record.score?.toString() ?: "—", style = FmType.numeric(17f, FontWeight.SemiBold))
    }
}

/** 기록 사진 썸네일. 파일이 없으면 디자인의 회색 그라데이션. */
@Composable
fun PhotoThumbnail(path: String?, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(FmShape)
            .background(Brush.linearGradient(ThumbnailGradient)),
    ) {
        if (path != null && File(path).exists()) {
            AsyncImage(
                model = File(path),
                contentDescription = "촬영한 사진",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun PracticeRecord.summary(): String = when {
    score == null -> "인물을 찾지 못했어요"
    primaryKind == null -> "모든 기준 통과"
    else -> "${primaryKind.reportLabel} 연습"
}

/** "오늘" / "어제" / "11월 20일" */
fun relativeDay(time: Long, now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (day) {
        today -> "오늘"
        today.minusDays(1) -> "어제"
        else -> "${day.monthValue}월 ${day.dayOfMonth}일"
    }
}
