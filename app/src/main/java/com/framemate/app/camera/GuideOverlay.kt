package com.framemate.app.camera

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.Direction

private val Good = Color(0xFF4CD964)
private val Okay = Color(0xFFFFCC00)
private val Bad = Color(0xFFFF6B5E)

fun scoreColor(score: Int): Color = when {
    score >= 80 -> Good
    score >= 50 -> Okay
    else -> Bad
}

/**
 * 카메라 영역(3:4) 위에 그리는 기본 가이드.
 * - 삼분할 격자, 목표 위치(점선), 현재 인물 위치(실선)
 * - 왼쪽 위 구도 점수 배지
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
) {
    // ── 격자 + 인물 박스 ──
    Canvas(Modifier.fillMaxSize()) {
        if (showGrid) drawThirdsGrid()
        if (showBoxes && result != null) {
            result.targetBox?.let { drawNormalizedBox(it, Color.White, dashed = true) }
            result.subjectBox?.let {
                drawNormalizedBox(it, result.score?.let(::scoreColor) ?: Color.White, dashed = false)
            }
        }
    }

    if (result == null) return

    // ── 점수 배지 ──
    result.score?.let { score ->
        CameraScoreBadge(score, Modifier.align(Alignment.TopStart).padding(12.dp))
    }

    // ── 코칭 카드: 체크리스트 + 행동 안내 + 숫자 ──
    var praiseIndex by remember { mutableIntStateOf(0) }
    val raw = CoachingWriter.write(result, goal, praiseIndex)
        ?: if (!result.personDetected) Coaching("인물이 보이지 않아요. 화면 안에 사람이 들어오게 해 주세요.") else null
    val goodNow = raw?.good == true
    LaunchedEffect(goodNow) { if (goodNow) praiseIndex++ }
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

/** 한 문구를 최소 [MIN_HOLD_MS] 동안 유지해서 깜빡이지 않게 한다. 같은 문구면 숫자만 바로 갱신. */
private const val MIN_HOLD_MS = 1500L

@Composable
fun rememberHeldCoaching(candidate: Coaching?): Coaching? {
    var held by remember { mutableStateOf(candidate) }
    var lastChange by remember { mutableLongStateOf(0L) }
    LaunchedEffect(candidate?.title) {
        if (candidate?.title == held?.title) return@LaunchedEffect
        val wait = MIN_HOLD_MS - (SystemClock.elapsedRealtime() - lastChange)
        if (wait > 0) delay(wait)
        held = candidate
        lastChange = SystemClock.elapsedRealtime()
    }
    return if (candidate != null && candidate.title == held?.title) candidate else held
}

/**
 * 점수 배지 ("구도 72점"). 따라 찍기·학습 카메라 공용.
 * 80점 이상 초록, 50점 이상 노랑, 그 아래 빨강.
 */
@Composable
fun CameraScoreBadge(score: Int?, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState((score ?: 0).toFloat(), label = "score")
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = if (score == null) "구도 –" else "구도 ${animated.toInt()}점",
            color = score?.let(::scoreColor) ?: Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
    }
}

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
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val arrow = if (c.good) "✓" else c.direction.arrow
            if (arrow.isNotEmpty()) {
                Text(
                    text = arrow,
                    color = if (c.good) Good else Okay,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(
                text = c.title,
                color = Color.White,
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
                color = Color.LightGray,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 체크리스트: 통과한 항목은 초록 점만, 고칠 항목만 이름을 같이 보여서 자리를 아낌
            c.checks.forEach { item ->
                Text(
                    text = if (item.ok) "●" else "● " + item.label,
                    color = if (item.ok) Good else Bad,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            if (actionLabel != null) {
                Text(
                    text = actionLabel,
                    color = Okay,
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

private fun DrawScope.drawThirdsGrid() {
    val line = Color.White.copy(alpha = 0.35f)
    val w = size.width
    val h = size.height
    for (i in 1..2) {
        drawLine(line, Offset(w * i / 3, 0f), Offset(w * i / 3, h), strokeWidth = 1.dp.toPx())
        drawLine(line, Offset(0f, h * i / 3), Offset(w, h * i / 3), strokeWidth = 1.dp.toPx())
    }
}

private fun DrawScope.drawNormalizedBox(box: RectF, color: Color, dashed: Boolean) {
    drawRect(
        color = color,
        topLeft = Offset(box.left * size.width, box.top * size.height),
        size = Size(box.width() * size.width, box.height() * size.height),
        style = Stroke(
            width = 2.dp.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(16f, 12f)) else null,
        ),
    )
}
