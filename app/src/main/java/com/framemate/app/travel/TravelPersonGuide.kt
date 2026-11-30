package com.framemate.app.travel

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.analysis.SceneCheck
import com.framemate.app.analysis.TravelMode
import com.framemate.app.analysis.UpperBody
import com.framemate.app.camera.ToggleChip
import com.framemate.app.ui.components.fractionOffset
import com.framemate.app.ui.theme.FmColors
import kotlin.math.abs

/**
 * 여행지 모드 인물 안내 화면 요소 (카메라 미리보기 위).
 *
 * - 왼쪽 위 칩: [풍경] [인물] 두 칸 (지금 모드가 노란색), "인물"일 때 "실루엣" 켜기/끄기
 * - 상반신 실루엣: 머리·어깨·가슴까지 (아래는 흐려짐), 머리 위에 "여기에 서기" 표시.
 *   한 손가락으로 옮기고 두 손가락으로 크기를 조절한다. 노란색이고, 인물의 머리·어깨가 맞으면 초록색 "딱 맞아요"로 바뀐다.
 *
 * 옮긴 거리([offsetX], [offsetY])는 화면 쪽이 들고 있어서, 분석 결과를 기다리지 않고 바로 따라 움직인다.
 */
@Composable
fun BoxScope.TravelPersonGuide(
    scene: SceneCheck?,
    showSilhouette: Boolean,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    onModeChange: (TravelMode) -> Unit,
    onShowSilhouetteChange: (Boolean) -> Unit,
    onTransform: (scale: Float, dx: Float, dy: Float) -> Unit,
) {
    if (scene == null) return
    val mode = scene.mode
    val base = scene.silhouetteBase
    val body = if (mode == TravelMode.WITH_PERSON && showSilhouette && base != null) {
        SilhouettePlanner.adjusted(base, scale, offsetX, offsetY)
    } else null

    if (body != null && base != null) {
        val fits = !scene.personMissing && scene.personScale != null &&
            scene.personScale in TravelScorer.PERSON_SCALE_MIN..TravelScorer.PERSON_SCALE_MAX &&
            (scene.personDx?.let { abs(it) <= TravelScorer.PERSON_POSITION_TOLERANCE } ?: false) &&
            (scene.personDy?.let { abs(it) <= TravelScorer.PERSON_POSITION_TOLERANCE } ?: false)
        // 노란색(앱 강조색), 머리·어깨가 맞으면 초록색
        val color by animateColorAsState(if (fits) FmColors.OkText else FmColors.Focus, label = "silhouette")
        val latestBase by rememberUpdatedState(base)
        val latestScale by rememberUpdatedState(scale)
        val latestOffset by rememberUpdatedState(Offset(offsetX, offsetY))
        val latestOnTransform by rememberUpdatedState(onTransform)
        var area by remember { mutableStateOf(IntSize.Zero) }
        val measurer = rememberTextMeasurer()

        // 그림은 화면 전체에, 손가락 입력은 실루엣 자리에만 받는다 (카메라 확대·초점 터치를 막지 않게)
        Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }) {
            drawUpperBody(body, color)
            drawStandTag(measurer, body, fits)
        }
        val handle = body.touchArea()
        Box(
            Modifier
                .fractionOffset(x = handle.left, y = handle.top)
                .fillMaxWidth(handle.width)
                .fillMaxHeight(handle.height)
                .pointerInput(Unit) {
                    // 한 손가락: 옮기기, 두 손가락: 벌리면 커지고 오므리면 작아짐
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (area.width == 0 || area.height == 0) return@detectTransformGestures
                        val k = (latestScale * zoom).coerceIn(SilhouettePlanner.MIN_SCALE, SilhouettePlanner.MAX_SCALE)
                        val scaledBase = SilhouettePlanner.scaled(latestBase, k)
                        val current = SilhouettePlanner.moved(scaledBase, latestOffset.x, latestOffset.y)
                        // 화면 밖으로 못 나가게 옮긴 결과를 기준으로 거리를 다시 계산
                        val next = SilhouettePlanner.moved(current, pan.x / area.width, pan.y / area.height)
                        latestOnTransform(k, next.centerX - scaledBase.centerX, next.crownY - scaledBase.crownY)
                    }
                },
        )
    }

    Row(
        Modifier
            .align(Alignment.TopStart)
            .padding(top = 60.dp, start = 6.dp),
    ) {
        // 두 칸 중 지금 모드가 노란색
        ToggleChip("풍경", on = mode == TravelMode.SCENERY) { onModeChange(TravelMode.SCENERY) }
        ToggleChip("인물", on = mode == TravelMode.WITH_PERSON) { onModeChange(TravelMode.WITH_PERSON) }
        if (mode == TravelMode.WITH_PERSON) {
            ToggleChip("실루엣", on = showSilhouette) { onShowSilhouetteChange(!showSilhouette) }
        }
    }
}

/** 실루엣을 잡을 수 있는 영역 (머리~가슴, 조금 넉넉하게). 화면 비율 0~1 */
private data class TouchArea(val left: Float, val top: Float, val width: Float, val height: Float)

private fun UpperBody.touchArea(): TouchArea {
    // 두 손가락을 올릴 수 있게 실루엣보다 넉넉하게
    val half = maxOf(shoulderWidth / 2 * 1.4f, 0.18f)
    val left = (centerX - half).coerceIn(0f, 1f)
    val right = (centerX + half).coerceIn(0f, 1f)
    val top = (crownY - headToShoulder * 0.8f).coerceIn(0f, 1f)
    val bottom = (shoulderY + headToShoulder * (SilhouettePlanner.BODY_BELOW_SHOULDER + 1.2f)).coerceIn(0f, 1f)
    return TouchArea(left, top, (right - left).coerceAtLeast(0.01f), (bottom - top).coerceAtLeast(0.01f))
}

/**
 * 머리(타원) + 목 + 어깨 + 가슴까지의 상반신 실루엣.
 * 아래쪽은 선을 긋지 않고 점점 흐려지게 해서, 상반신만 맞추면 되고 전신으로 서도 된다는 느낌을 준다.
 */
private fun DrawScope.drawUpperBody(body: UpperBody, color: Color) {
    val w = size.width
    val h = size.height
    val s = body.headToShoulder * h
    val cx = body.centerX * w
    val crown = body.crownY * h
    val shoulderY = body.shoulderY * h
    val halfShoulder = body.shoulderWidth * w / 2
    val headH = s * 0.72f
    val headW = headH * 0.8f
    val neckHalf = headW * 0.28f
    val neckY = crown + headH * 0.95f
    val bottom = shoulderY + s * SilhouettePlanner.BODY_BELOW_SHOULDER

    // 왼쪽 아래 → 왼쪽 어깨 → 목 → 오른쪽 어깨 → 오른쪽 아래 (아래쪽은 열어 둠)
    val outline = Path().apply {
        moveTo(cx - halfShoulder * 0.88f, bottom)
        lineTo(cx - halfShoulder * 0.95f, shoulderY + s * 0.3f)
        quadraticTo(cx - halfShoulder, shoulderY + s * 0.05f, cx - halfShoulder * 0.8f, shoulderY)
        quadraticTo(cx - neckHalf, shoulderY - s * 0.08f, cx - neckHalf, neckY)
        lineTo(cx + neckHalf, neckY)
        quadraticTo(cx + neckHalf, shoulderY - s * 0.08f, cx + halfShoulder * 0.8f, shoulderY)
        quadraticTo(cx + halfShoulder, shoulderY + s * 0.05f, cx + halfShoulder * 0.95f, shoulderY + s * 0.3f)
        lineTo(cx + halfShoulder * 0.88f, bottom)
    }
    val torso = Path().apply {
        addPath(outline)
        close()
    }
    val headTopLeft = Offset(cx - headW / 2, crown)
    val headSize = Size(headW, headH)
    val fade = Brush.verticalGradient(
        0f to color.copy(alpha = 0.22f),
        0.6f to color.copy(alpha = 0.22f),
        1f to Color.Transparent,
        startY = crown,
        endY = bottom,
    )
    val lineFade = Brush.verticalGradient(
        0f to color.copy(alpha = 0.95f),
        0.55f to color.copy(alpha = 0.95f),
        1f to Color.Transparent,
        startY = crown,
        endY = bottom,
    )
    val line = Stroke(
        width = 2.5.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())),
    )
    // 밝은 배경에서도 보이게 어두운 테두리를 먼저 깔고 그 위에 색 점선
    val shadowFade = Brush.verticalGradient(
        0f to Color.Black.copy(alpha = 0.35f),
        0.55f to Color.Black.copy(alpha = 0.35f),
        1f to Color.Transparent,
        startY = crown,
        endY = bottom,
    )
    val shadow = Stroke(width = 4.5.dp.toPx())
    drawPath(torso, fade)
    drawOval(color.copy(alpha = 0.22f), headTopLeft, headSize)
    drawPath(outline, shadowFade, style = shadow)
    drawOval(Color.Black.copy(alpha = 0.35f), headTopLeft, headSize, style = shadow)
    drawPath(outline, lineFade, style = line)
    drawOval(color.copy(alpha = 0.95f), headTopLeft, headSize, style = line)
}

/** 실루엣 머리 위 표시 ("여기에 서기", 맞으면 "딱 맞아요") */
private fun DrawScope.drawStandTag(
    measurer: TextMeasurer,
    body: UpperBody,
    fits: Boolean,
) {
    val text = if (fits) "딱 맞아요" else "여기에 서기"
    val layout = measurer.measure(
        text,
        TextStyle(
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (fits) Color.White else Color(0xFF141414),
        ),
    )
    val padX = 8.dp.toPx()
    val padY = 3.dp.toPx()
    val tagW = layout.size.width + padX * 2
    val tagH = layout.size.height + padY * 2
    val x = (body.centerX * size.width - tagW / 2).coerceIn(0f, (size.width - tagW).coerceAtLeast(0f))
    val y = (body.crownY * size.height - tagH - 6.dp.toPx()).coerceAtLeast(0f)
    drawRoundRect(
        color = if (fits) FmColors.OkText else FmColors.Focus,
        topLeft = Offset(x, y),
        size = Size(tagW, tagH),
        cornerRadius = CornerRadius(3.dp.toPx()),
    )
    drawText(layout, topLeft = Offset(x + padX, y + padY))
}
