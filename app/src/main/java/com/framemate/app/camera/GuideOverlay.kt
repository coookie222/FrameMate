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
        val animated by animateFloatAsState(score.toFloat(), label = "score")
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = "구도 ${animated.toInt()}점",
                color = scoreColor(score),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
        }
    }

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
            .padding(12.dp),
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
private fun rememberHeldCoaching(candidate: Coaching?): Coaching? {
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

@Composable
private fun CoachingCard(c: Coaching) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (c.checks.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                c.checks.forEach { item ->
                    Text(
                        text = (if (item.ok) "✓ " else "! ") + item.label,
                        color = if (item.ok) Good else Bad,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val arrow = if (c.good) "✓" else c.direction.arrow
            if (arrow.isNotEmpty()) {
                Text(
                    text = arrow,
                    color = if (c.good) Good else Okay,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
            Column {
                Text(
                    text = c.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyLarge,
                )
                c.detail?.let {
                    Text(text = it, color = Color.LightGray, fontSize = 13.sp)
                }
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
