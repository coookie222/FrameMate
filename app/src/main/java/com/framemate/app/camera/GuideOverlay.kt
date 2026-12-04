package com.framemate.app.camera

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.border
import com.framemate.app.ui.components.fractionOffset
import com.framemate.app.ui.components.cornerBrackets
import com.framemate.app.ui.theme.FmType
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmColors
import android.graphics.RectF
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.framemate.app.analysis.ShootingGoal
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.Direction


fun scoreColor(score: Int): Color = when {
    // 밝은 배경에서도 잘 보이도록 앱 테마의 진한 색 사용
    score >= 80 -> FmColors.OkText
    score >= 50 -> FmColors.FocusText
    else -> FmColors.AdjustText
}

/**
 * 카메라 영역(2:3) 위에 그리는 기본 가이드.
 * - 삼분할 격자, 목표 위치(점선), 현재 인물 위치(실선)
 * - (구도 점수 배지는 상단 바 가운데, CameraScreen)
 * - 아래쪽 코칭 카드
 *
 * 코칭 카드 디자인은 UI 담당(정아람)이 [CameraScreen]의 guideOverlay로 교체할 수 있다.
 */
@Composable
fun BoxScope.DefaultGuideOverlay(
    result: CompositionResult?,
    showGrid: Boolean,
    showBoxes: Boolean,
    goal: ShootingGoal = ShootingGoal.REFERENCE,
    /** 목표 자리(흰 모서리)를 그릴지. 여행지 모드에서 실루엣을 띄우면 겹치지 않게 끈다 */
    showTarget: Boolean = true,
) {
    // ── 격자 + 인물 박스 ──
    Canvas(Modifier.fillMaxSize()) {
        if (showGrid) drawThirdsGrid()
    }
    // 학습 카메라와 같은 모서리 표시: 목표 자리 = 흰 모서리, 현재 인물 = 노란 모서리
    if (showBoxes && result != null) {
        if (showTarget) result.targetBox?.let { BracketBox(it, Color.White, 28.dp) }
        result.subjectBox?.let { BracketBox(it, FmColors.Focus, 16.dp) }
    }

    if (result == null) return

    // 점수 배지는 학습 카메라처럼 상단 바 가운데에 있다 (CameraScreen)

    // ── 코칭 카드: 체크리스트 + 행동 안내 + 숫자 ──
    var praiseIndex by remember { mutableIntStateOf(0) }
    val raw = CoachingWriter.write(result, goal, praiseIndex)
        ?: if (!result.personDetected) Coaching("인물이 보이지 않아요. 화면 안에 사람이 들어오게 해 주세요.") else null
    val goodNow = raw?.good == true
    // 구도가 맞았다가 벗어날 때 다음 칭찬으로 넘김 (맞는 순간 문구가 한 번 더 바뀌어 깜빡이지 않게)
    LaunchedEffect(goodNow) { if (!goodNow) praiseIndex++ }
    val coaching = rememberHeldCoaching(raw)

    AnimatedContent(
        targetState = coaching,
        contentKey = { it?.title },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(8.dp),
        label = "coaching",
    ) { current ->
        if (current != null) CoachingCard(current)
    }
}

/**
 * 구도 안내 문구가 너무 자주 바뀌어 깜빡이지 않게, **실패 안내끼리 바뀔 때만** 제목을 최소 [MIN_HOLD_MS] 동안 유지한다.
 *
 * - 체크리스트는 붙잡는 동안에도 항상 최신 값을 보여 준다.
 * - 인물을 놓치거나(안내 없음/인물 없음 문구), 구도가 맞거나, 맞았다가 벗어나면 바로 바꾼다.
 *   그래서 인물이 나갔는데 "찍어 보세요"가 남거나, 틀린 체크가 남지 않는다.
 * - 같은 제목이면 숫자(detail)도 바로 갱신한다.
 */
private const val MIN_HOLD_MS = 1500L

@Composable
fun rememberHeldCoaching(candidate: Coaching?): Coaching? {
    var held by remember { mutableStateOf(candidate) }
    var lastChange by remember { mutableLongStateOf(0L) }
    val prev = held
    // 실패 안내(인물이 있고 아직 안 맞음) → 다른 실패 안내일 때만 붙잡는다. 나머지는 즉시 전환
    val immediate = candidate == null || prev == null ||
        candidate.good || prev.good ||
        candidate.checks.isEmpty() || prev.checks.isEmpty()
    LaunchedEffect(candidate?.title, immediate) {
        if (candidate?.title == held?.title) return@LaunchedEffect
        if (!immediate) {
            val wait = MIN_HOLD_MS - (SystemClock.elapsedRealtime() - lastChange)
            if (wait > 0) delay(wait)
        }
        held = candidate
        lastChange = SystemClock.elapsedRealtime()
    }
    return when {
        candidate == null -> null
        immediate || candidate.title == prev?.title -> candidate
        else -> prev!!.copy(checks = candidate.checks)
    }
}

/**
 * 점수 배지 ("구도 72점"). 따라 찍기·학습 카메라 공용.
 * 80점 이상 초록, 50점 이상 노랑, 그 아래 빨강.
 */
@Composable
fun CameraScoreBadge(score: Int?, modifier: Modifier = Modifier) {
    // 학습 카메라와 같은 모양: 평소 반투명 흰색, 기준 점수(자동 촬영 점수) 이상이면 노랑
    val success = (score ?: 0) >= AUTO_CAPTURE_SCORE
    val animated by animateFloatAsState((score ?: 0).toFloat(), label = "score")
    Row(
        modifier = modifier
            .height(34.dp)
            .then(
                if (success) Modifier.background(FmColors.Focus, FmShape)
                else Modifier
                    .background(FmColors.OverlayLight, FmShape)
                    .border(1.dp, FmColors.Border10, FmShape),
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            "구도 점수",
            fontSize = 13.sp,
            fontWeight = if (success) FontWeight.Bold else FontWeight.Medium,
            color = FmColors.Fg,
        )
        Text(if (score == null) "—" else animated.toInt().toString(), style = FmType.numeric(15f), color = FmColors.Fg)
    }
}

/** 코칭 카드 배경 불투명도. 글씨가 잘 읽히는 선에서 미리보기가 비쳐 보이게. */
const val COACHING_CARD_ALPHA = 0.65f

/**
 * 코칭 카드 (체크리스트 + 화살표 + 행동 문구 + 숫자). 따라 찍기·학습 카메라 공용.
 * @param actionLabel 카드 아래 작은 링크 (예: "왜 그런가요?"). null이면 표시 안 함.
 */
@Composable
fun CoachingCard(
    c: Coaching,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    // 카메라 화면을 덜 가리도록 두 줄짜리 납작한 카드
    // 1줄: 화살표 + 행동 문구        2줄: 숫자 · 체크 점 · 링크
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 반투명 카드: 뒤의 미리보기가 비쳐 보여 화면을 덜 가린다
            .background(FmColors.SurfaceRaised.copy(alpha = COACHING_CARD_ALPHA), FmShape)
            .border(1.dp, FmColors.Border10, FmShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val arrow = if (c.good) "✓" else c.direction.arrow
            if (arrow.isNotEmpty()) {
                Text(
                    text = arrow,
                    color = if (c.good) FmColors.OkText else FmColors.AdjustText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(
                text = c.title,
                color = FmColors.Fg,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = c.detail.orEmpty(),
                color = FmColors.Fg3,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 체크리스트: 통과한 항목은 초록 점만, 고칠 항목만 이름을 같이 보여서 자리를 아낌
            c.checks.forEach { item ->
                Text(
                    text = if (item.ok) "●" else "● " + item.label,
                    color = if (item.ok) FmColors.OkText else FmColors.Error,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            if (actionLabel != null) {
                Text(
                    text = actionLabel,
                    color = FmColors.FocusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clickable(onClick = onAction),
                )
            }
        }
    }
}

/** 0~1 정규화 영역을 모서리 괄호로 표시 (학습 카메라의 cornerBrackets 재사용) */
@Composable
private fun BracketBox(box: RectF, color: Color, length: Dp) {
    Box(
        Modifier
            .fractionOffset(x = box.left.coerceIn(0f, 1f), y = box.top.coerceIn(0f, 1f))
            .fillMaxWidth(box.width().coerceIn(0f, 1f))
            .fillMaxHeight(box.height().coerceIn(0f, 1f))
            .cornerBrackets(color = color, length = length, outset = 1.dp),
    )
}

private fun DrawScope.drawThirdsGrid() {
    val line = Color.White.copy(alpha = 0.35f)
    val w = size.width
    val h = size.height
    for (i in 1..2) {
        drawLine(line, Offset(w * i / 3, 0f), Offset(w * i / 3, h), strokeWidth = 1.dp.toPx())
        drawLine(line, Offset(0f, h * i / 3), Offset(w, h * i / 3), strokeWidth = 1.dp.toPx())
    }
}

