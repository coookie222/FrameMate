package com.framemate.app.camera

import android.graphics.RectF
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
import com.framemate.app.analysis.CoachingTip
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

    // ── 코칭 카드 ──
    val tip = when {
        result.tips.isNotEmpty() -> result.tips.first()
        !result.personDetected -> CoachingTip("인물이 보이지 않아요. 화면 안에 사람이 들어오게 해 주세요.")
        else -> result.tips.firstOrNull()
    }
    AnimatedContent(
        targetState = tip,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(12.dp),
        label = "tip",
    ) { current ->
        if (current != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current.direction != Direction.NONE) {
                    Text(
                        text = current.direction.arrow,
                        color = Okay,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
                Text(
                    text = current.message,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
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
