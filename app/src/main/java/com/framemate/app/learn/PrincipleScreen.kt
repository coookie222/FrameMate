package com.framemate.app.learn

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.framemate.app.R
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.components.FmTopBar
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.cornerBrackets
import com.framemate.app.ui.components.fmCard
import com.framemate.app.ui.components.fractionOffset
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import com.framemate.app.ui.theme.PlexMono

/** 비교 그림 한 칸. [centerX]는 칸 너비 대비 인물 가운데 위치(0~1). */
private data class Panel(
    @DrawableRes val image: Int,
    val label: String,
    val caption: String,
    val good: Boolean = false,
    val centerX: Float = 0.5f,
    val top: Dp,
    /** 잘못된 예시를 흐리게 (같은 그림을 재사용할 때) */
    val faded: Boolean = false,
    val grid: Boolean = false,
    /** 그림을 기울여 보여 줄 각도(도). 수평 예시에 쓴다 */
    val rotation: Float = 0f,
)

private data class Principle(
    val goal: LearningGoal,
    val title: String,
    val panels: List<Panel>,
    val body: String,
    val criterion: String,
)

/** 항목별 원리 설명. 피그마에는 머리 위 여백(L08)만 있어서 나머지는 같은 틀로 구성했다. */
private fun principleOf(kind: CheckKind): Principle = when (kind) {
    CheckKind.HEADROOM -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "머리 위 여백은\n붙지도 비지도 않게",
        panels = listOf(
            Panel(R.drawable.ill_headroom_wide, "너무 넓음", "가라앉아 보여요", top = 62.dp),
            Panel(R.drawable.ill_headroom_good, "적당함", "얼굴에 시선이 가요", good = true, top = 16.dp),
            Panel(R.drawable.ill_headroom_tight, "너무 좁음", "답답해 보여요", top = (-10).dp),
        ),
        body = "사람의 눈은 사진에서 가장 넓은 빈 공간부터 훑어요. 머리 위가 비면 시선이 하늘로 새고, " +
            "너무 꽉 차면 답답하게 느껴져요. 눈이 화면 위쪽 1/3 선 근처에 오도록 머리 위를 남기면 시선이 자연스럽게 얼굴에 머물러요.",
        criterion = "화면 높이의 12–30%",
    )
    CheckKind.SIZE -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "인물은 화면 높이의\n절반쯤 차게",
        panels = listOf(
            Panel(R.drawable.ill_headroom_wide, "너무 작음", "배경에 묻혀요", top = 62.dp),
            Panel(R.drawable.ill_headroom_good, "적당함", "표정이 잘 보여요", good = true, top = 16.dp),
            Panel(R.drawable.ill_headroom_tight, "너무 큼", "몸이 잘려 보여요", top = (-10).dp),
        ),
        body = "인물을 크게 찍으면 시선이 인물에 모이고, 작게 찍으면 배경이 강조돼요. " +
            "인물 중심 사진은 화면 높이의 절반 정도를 채우면 표정과 옷차림이 함께 잘 보여요.",
        criterion = "화면 높이의 45–60%",
    )
    CheckKind.POSITION -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "주인공은\n화면 가운데에",
        panels = listOf(
            Panel(R.drawable.ill_headroom_good, "왼쪽 치우침", "한쪽이 허전해요", centerX = 0.2f, top = 16.dp, faded = true),
            Panel(R.drawable.ill_headroom_good, "가운데", "안정적이에요", good = true, top = 16.dp),
            Panel(R.drawable.ill_headroom_good, "오른쪽 치우침", "기울어 보여요", centerX = 0.8f, top = 16.dp, faded = true),
        ),
        body = "인물 중심 사진에서 주인공이 한쪽으로 치우치면 빈 쪽이 더 눈에 띄어 시선이 흩어져요. " +
            "가운데에 두면 보는 사람이 바로 인물에 집중할 수 있어요.",
        criterion = "가운데에서 좌우 8% 이내",
    )
    CheckKind.SCENE_RATIO -> Principle(
        goal = LearningGoal.SCENERY,
        title = "배경이 주인공일 땐\n인물을 작게",
        panels = listOf(
            Panel(R.drawable.ill_headroom_tight, "인물이 너무 큼", "장소가 안 보여요", top = (-10).dp),
            Panel(R.drawable.ill_headroom_wide, "적당함", "장소와 인물이 함께 보여요", good = true, top = 62.dp),
        ),
        body = "여행 사진은 어디에서 찍었는지가 함께 기억돼야 해요. 인물이 화면 높이의 3분의 1 정도를 차지하면 " +
            "배경이 넉넉하게 남아 장소의 분위기가 살아나요.",
        criterion = "화면 높이의 30–45%",
    )
    CheckKind.THIRDS_LINE -> Principle(
        goal = LearningGoal.THIRDS,
        title = "인물을 세로선\n위에 두기",
        panels = listOf(
            Panel(R.drawable.ill_headroom_good, "가운데", "평범해 보여요", top = 16.dp, faded = true, grid = true),
            Panel(R.drawable.ill_headroom_good, "삼분할선 위", "자연스럽고 안정적이에요", good = true, centerX = 2f / 3, top = 16.dp, grid = true),
        ),
        body = "화면을 가로세로 3등분한 선 위에 인물을 두면, 남은 빈 공간이 배경을 보여 주면서도 " +
            "시선이 인물로 자연스럽게 모여요. 사진가들이 가장 많이 쓰는 구도예요.",
        criterion = "선에서 화면 너비의 4% 이내",
    )
    CheckKind.LEAD_ROOM -> Principle(
        goal = LearningGoal.THIRDS,
        title = "바라보는 쪽에\n공간 남기기",
        panels = listOf(
            Panel(R.drawable.ill_headroom_good, "벽을 보는 느낌", "답답해 보여요", centerX = 0.82f, top = 16.dp, faded = true),
            Panel(R.drawable.ill_headroom_good, "시선 쪽이 넓음", "이야기가 느껴져요", good = true, centerX = 2f / 3, top = 16.dp),
        ),
        body = "인물이 바라보는 방향에 빈 공간이 있으면 보는 사람도 그 방향을 따라가며 이야기를 상상해요. " +
            "반대로 시선 앞이 막혀 있으면 사진이 답답하게 느껴져요.",
        criterion = "넓은 쪽 여백이 1.5배 이상",
    )
    // 전신 사진 (#38). 그림은 기존 일러스트를 재사용한다 (전신 전용 그림이 생기면 교체).
    CheckKind.FEET -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "전신 사진은 발을\n화면 아래 끝에",
        panels = listOf(
            Panel(R.drawable.ill_headroom_wide, "발 아래가 빔", "인물이 떠 보여요", top = 62.dp, faded = true),
            Panel(R.drawable.ill_headroom_good, "아래 끝에 닿음", "다리가 길어 보여요", good = true, top = 16.dp),
        ),
        body = "전신 사진에서는 발을 화면 아래 끝에 맞추는 게 머리 위 여백보다 중요해요. " +
            "발 아래가 비면 인물이 떠 보이고 다리가 짧아 보여요. 발이 잘리지 않게 조금만 남겨 주세요.",
        criterion = "발끝이 화면 높이의 96–99.5%",
    )
    CheckKind.EYE_LINE -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "눈은 위쪽\n가로선 근처에",
        panels = listOf(
            Panel(R.drawable.ill_headroom_tight, "가로선보다 위", "화면이 꽉 차 보여요", top = (-10).dp, faded = true, grid = true),
            Panel(R.drawable.ill_headroom_good, "가로선 근처", "시선이 얼굴에 머물러요", good = true, top = 16.dp, grid = true),
        ),
        body = "격자의 위쪽 가로선은 사람이 사진을 볼 때 먼저 눈이 가는 자리예요. " +
            "전신 사진에서 눈이 이 선이나 조금 아래에 오면, 머리 위가 넉넉하면서도 시선이 얼굴로 모여요.",
        criterion = "화면 높이의 35–52%",
    )
    CheckKind.GROUND -> Principle(
        goal = LearningGoal.SCENERY,
        title = "발 아래를\n길게 비우지 않기",
        panels = listOf(
            Panel(R.drawable.ill_headroom_wide, "발 아래가 빔", "인물이 떠 보여요", top = 62.dp, faded = true),
            Panel(R.drawable.ill_headroom_good, "아래 끝에 가까움", "인물이 땅을 딛고 서 있어요", good = true, top = 16.dp),
        ),
        body = "풍경과 함께 찍을 때는 상반신만 담거나 다리가 조금 잘려도 괜찮아요. " +
            "하지만 발이 보이는데 그 아래가 길게 비면 인물이 떠 보이고 화면 아래가 허전해져요.",
        criterion = "발이 보이면 발 아래 여백 8% 이하",
    )
    CheckKind.LEVEL -> Principle(
        goal = LearningGoal.SCENERY,
        title = "풍경 사진은\n수평부터",
        panels = listOf(
            Panel(R.drawable.ill_headroom_wide, "기울어짐", "풍경이 쏟아질 것 같아요", top = 62.dp, faded = true, grid = true, rotation = 8f),
            Panel(R.drawable.ill_headroom_wide, "수평", "장소가 반듯하고 편안해 보여요", good = true, top = 62.dp, grid = true),
        ),
        body = "풍경이 함께 담기는 사진은 지평선이나 건물 선이 화면에 길게 들어와서, 휴대폰이 조금만 기울어도 " +
            "사진 전체가 기울어 보여요. 수평을 먼저 맞추면 장소가 반듯하게 담겨요.",
        criterion = "좌우 기울기 2° 이하",
    )
    CheckKind.TILT -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "휴대폰은 세워서\n허리 높이에서",
        panels = listOf(
            Panel(R.drawable.ill_headroom_tight, "아래로 숙임", "머리가 크고 다리가 짧아요", top = (-10).dp, faded = true),
            Panel(R.drawable.ill_headroom_good, "세워서 찍음", "몸 비율이 자연스러워요", good = true, top = 16.dp),
        ),
        body = "휴대폰을 눈높이에서 아래로 숙이면 카메라에 가까운 머리와 상체는 커지고, 먼 다리는 작아져요. " +
            "전신 사진은 허리 높이에서 휴대폰을 세워 찍으면 몸 비율이 그대로 담겨요.",
        criterion = "아래로 15° 이하",
    )
    CheckKind.HIP_LINE -> Principle(
        goal = LearningGoal.PORTRAIT,
        title = "허리는 아래쪽\n가로선 근처에",
        panels = listOf(
            Panel(R.drawable.ill_headroom_tight, "위에서 내려다봄", "다리가 짧아 보여요", top = (-10).dp, faded = true, grid = true),
            Panel(R.drawable.ill_headroom_good, "허리 높이에서", "비율이 좋아 보여요", good = true, top = 16.dp, grid = true),
        ),
        body = "휴대폰을 눈높이에서 아래로 숙여 찍으면 상체가 크고 다리가 짧아 보여요. " +
            "허리 높이에서 휴대폰을 세워 찍으면 허리가 아래쪽 가로선 근처에 오고 다리가 길어 보여요.",
        criterion = "화면 높이의 60–70%",
    )
}

/** L08 원리 상세 */
@Composable
fun PrincipleScreen(kind: CheckKind, onBack: () -> Unit) {
    val context = LocalContext.current
    val principle = remember(kind) { principleOf(kind) }
    var bookmarked by remember(kind) { mutableStateOf(Bookmarks.contains(context, kind)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        FmTopBar(
            title = null,
            navigation = { BarIconButton(R.drawable.ic_back, "뒤로", onBack) },
            actions = {
                BarIconButton(
                    R.drawable.ic_bookmark,
                    if (bookmarked) "저장 취소" else "원리 저장",
                    onClick = { bookmarked = Bookmarks.toggle(context, kind) },
                    tint = if (bookmarked) FmColors.Gold else null,
                )
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text("촬영 원리 · ${principle.goal.label}", style = FmType.Eyebrow)
            Text(principle.title, style = FmType.Title, modifier = Modifier.padding(top = 2.dp))

            Row(
                modifier = Modifier.padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                principle.panels.forEach { PanelView(it, Modifier.weight(1f)) }
            }

            Text("왜 그럴까요?", style = FmType.Section, modifier = Modifier.padding(top = 22.dp))
            Text(principle.body, style = FmType.BodyLarge, modifier = Modifier.padding(top = 4.dp))

            Row(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .fmCard()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("FrameMate 판단 기준", style = FmType.Body.copy(color = FmColors.Fg))
                Text(
                    criterionText(principle.criterion),
                    style = FmType.BodyLarge.copy(fontWeight = FontWeight.Bold, color = FmColors.Fg, lineHeight = FmType.BodyLarge.fontSize * 1.7f),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
        PrimaryButton(
            text = "카메라로 돌아가 다시 맞추기",
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        )
    }
}

/** 숫자 부분만 고정폭 글꼴로 */
private fun criterionText(text: String) = buildAnnotatedString {
    val match = Regex("[0-9.]+(–[0-9.]+)?%?").find(text)
    if (match == null) {
        append(text)
    } else {
        append(text.substring(0, match.range.first))
        withStyle(SpanStyle(fontFamily = PlexMono)) { append(match.value) }
        append(text.substring(match.range.last + 1))
    }
}

@Composable
private fun PanelView(panel: Panel, modifier: Modifier) {
    Column(modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .then(if (panel.good) Modifier.cornerBrackets(outset = 1.dp) else Modifier)
                .then(if (panel.good) Modifier.clip(FmShape).background(FmColors.SurfaceRaised) else Modifier.fmCard())
                .clip(FmShape),
        ) {
            if (panel.grid) {
                Canvas(Modifier.fillMaxSize()) {
                    val line = Color.Black.copy(alpha = 0.08f)
                    for (i in 1..2) {
                        drawLine(line, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.dp.toPx())
                    }
                }
            }
            val painter = painterResource(panel.image)
            val imageWidth = with(androidx.compose.ui.platform.LocalDensity.current) { painter.intrinsicSize.width.toDp() }
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier
                    .fractionOffset(x = panel.centerX, dx = -imageWidth / 2, dy = panel.top)
                    .rotate(panel.rotation)
                    .alpha(if (panel.faded) 0.25f else 1f),
            )
        }
        Text(
            panel.label,
            style = FmType.Label.copy(fontWeight = FontWeight.Bold, color = if (panel.good) FmColors.FocusText else FmColors.Fg),
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(panel.caption, style = FmType.Caption)
    }
}

/** 원리 저장(북마크). 기기 안에만 저장한다. */
private object Bookmarks {
    private fun prefs(context: Context) = context.getSharedPreferences("principle_bookmarks", Context.MODE_PRIVATE)

    fun contains(context: Context, kind: CheckKind) = prefs(context).getBoolean(kind.name, false)

    fun toggle(context: Context, kind: CheckKind): Boolean {
        val next = !contains(context, kind)
        prefs(context).edit { putBoolean(kind.name, next) }
        return next
    }
}
