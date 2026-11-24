package com.framemate.app.learn

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.ui.components.cornerBrackets
import com.framemate.app.ui.components.fractionOffset
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape

/**
 * 카메라 미리보기 위 가이드.
 * - 탐색: 화면 가운데 흰 모서리 (L04)
 * - 인물 중심/풍경: 인물 둘레 노란 모서리 + 머리 위 여백 자 (L05)
 * - 삼분할: 격자 + 맞춰야 할 선 강조 + 교차점 표시 (L06)
 *
 * @param measureTop 머리 위 여백 자를 그리기 시작할 높이 (상단 바 아래)
 */
@Composable
fun LearnOverlay(
    goal: LearningGoal,
    coaching: Coaching,
    subject: SubjectBox?,
    showGrid: Boolean,
    measureTop: Dp,
) {
    Box(Modifier.fillMaxSize()) {
        when {
            goal == LearningGoal.THIRDS -> ThirdsGuide(coaching, subject, showGrid)

            coaching is Coaching.Searching || subject == null ->
                // 인물이 들어와야 할 자리 (디자인 L04: 가로 25~75%, 세로 25~68%)
                Box(
                    Modifier
                        .fractionOffset(x = 0.25f, y = 0.25f)
                        .fillMaxWidth(0.5f)
                        .fillMaxHeight(0.43f)
                        .cornerBrackets(color = Color.White, length = 28.dp, outset = 1.dp),
                )

            else -> {
                // 인물 둘레 모서리
                Box(
                    Modifier
                        .fractionOffset(x = subject.left, y = subject.top)
                        .fillMaxWidth((subject.right - subject.left).coerceIn(0f, 1f))
                        .fillMaxHeight(subject.height.coerceIn(0f, 1f))
                        .cornerBrackets(color = FmColors.Focus, length = 16.dp, outset = 1.dp),
                )
                // 머리 위 여백을 고칠 때만 자를 보여준다
                val primary = (coaching as? Coaching.Evaluated)?.primary
                if (primary?.kind == CheckKind.HEADROOM) HeadroomRuler(subject, primary.display, measureTop)
            }
        }
    }
}

@Composable
private fun ThirdsGuide(coaching: Coaching, subject: SubjectBox?, showGrid: Boolean) {
    val line = subject?.let(LearningCoach::nearestThirdsLine)
    val lineOk = (coaching as? Coaching.Evaluated)?.checks
        ?.firstOrNull { it.kind == CheckKind.THIRDS_LINE }?.ok == true
    Canvas(Modifier.fillMaxSize()) {
        val faint = Color.White.copy(alpha = 0.35f)
        if (showGrid) {
            for (i in 1..2) {
                drawLine(faint, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.dp.toPx())
                drawLine(faint, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.dp.toPx())
            }
        }
        if (line != null) {
            val x = size.width * line
            drawLine(FmColors.Focus, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            if (lineOk) {
                val center = Offset(x, size.height / 3)
                drawCircle(FmColors.Focus, radius = 8.dp.toPx(), center = center)
                drawCircle(Color(0xFF0B0B0C), radius = 6.5.dp.toPx(), center = center, style = Stroke(3.dp.toPx()))
            }
        }
    }
}

/** 화면 위쪽(상단 바 아래)부터 정수리까지의 주황 자 + 퍼센트 라벨. */
@Composable
private fun HeadroomRuler(subject: SubjectBox, label: String, measureTop: Dp) {
    // 인물 오른쪽에 자리가 없으면 왼쪽에 그린다
    val onRight = subject.right <= 0.75f
    val anchorX = if (onRight) subject.right else subject.left
    val gap = 13.dp
    Canvas(Modifier.fillMaxSize()) {
        val x = size.width * anchorX + (if (onRight) gap else -gap).toPx()
        val top = measureTop.toPx()
        val bottom = (size.height * subject.headroom).coerceAtLeast(top + 8.dp.toPx())
        val stroke = 2.dp.toPx()
        val tick = 8.dp.toPx()
        drawLine(FmColors.Adjust, Offset(x, top), Offset(x, bottom), stroke)
        drawLine(FmColors.Adjust, Offset(x - tick, top + stroke / 2), Offset(x + tick, top + stroke / 2), stroke)
        drawLine(FmColors.Adjust, Offset(x - tick, bottom - stroke / 2), Offset(x + tick, bottom - stroke / 2), stroke)
    }
    Box(
        Modifier
            // 자의 세로 가운데 = (상단 바 아래 + 정수리) / 2
            .fractionOffset(
                x = anchorX,
                y = subject.headroom / 2,
                dx = if (onRight) gap + 10.dp else -(gap + 10.dp),
                dy = measureTop / 2 - 14.dp,
                anchorEnd = !onRight,
            )
            .height(28.dp)
            .background(FmColors.Adjust, FmShape)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A0E08)))
    }
}
