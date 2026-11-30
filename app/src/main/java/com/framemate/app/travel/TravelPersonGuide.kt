package com.framemate.app.travel

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
 * - 왼쪽 위 칩: "풍경만" ↔ "인물과 함께", "인물과 함께"일 때 "실루엣" 켜기/끄기
 * - 상반신 실루엣: 머리·어깨·가슴까지. 손가락으로 끌어서 옮길 수 있다.
 *   인물의 머리·어깨가 실루엣에 맞으면 초록색으로 바뀐다.
 *
 * 옮긴 거리([offsetX], [offsetY])는 화면 쪽이 들고 있어서, 분석 결과를 기다리지 않고 바로 따라 움직인다.
 */
@Composable
fun BoxScope.TravelPersonGuide(
    scene: SceneCheck?,
    showSilhouette: Boolean,
    offsetX: Float,
    offsetY: Float,
    onModeChange: (TravelMode) -> Unit,
    onShowSilhouetteChange: (Boolean) -> Unit,
    onOffsetChange: (dx: Float, dy: Float) -> Unit,
) {
    if (scene == null) return
    val mode = scene.mode
    val base = scene.silhouetteBase
    val body = if (mode == TravelMode.WITH_PERSON && showSilhouette && base != null) {
        SilhouettePlanner.moved(base, offsetX, offsetY)
    } else null

    if (body != null && base != null) {
        val fits = !scene.personMissing && scene.personScale != null &&
            scene.personScale in TravelScorer.PERSON_SCALE_MIN..TravelScorer.PERSON_SCALE_MAX &&
            (scene.personDx?.let { abs(it) <= TravelScorer.PERSON_POSITION_TOLERANCE } ?: false) &&
            (scene.personDy?.let { abs(it) <= TravelScorer.PERSON_POSITION_TOLERANCE } ?: false)
        val color by animateColorAsState(if (fits) FmColors.OkText else Color.White, label = "silhouette")
        val latestBody by rememberUpdatedState(body)
        val latestBase by rememberUpdatedState(base)
        val latestOnOffset by rememberUpdatedState(onOffsetChange)
        var area by remember { mutableStateOf(IntSize.Zero) }

        // 그림은 화면 전체에, 손가락 입력은 실루엣 자리에만 받는다 (카메라 확대·초점 터치를 막지 않게)
        Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }) {
            drawUpperBody(body, color)
        }
        val handle = body.touchArea()
        Box(
            Modifier
                .fractionOffset(x = handle.left, y = handle.top)
                .fillMaxWidth(handle.width)
                .fillMaxHeight(handle.height)
                .pointerInput(Unit) {
                    detectDragGestures { change, amount ->
                        if (area.width == 0 || area.height == 0) return@detectDragGestures
                        change.consume()
                        // 화면 밖으로 못 나가게 옮긴 결과를 기준으로 거리를 다시 계산
                        val next = SilhouettePlanner.moved(
                            latestBody,
                            amount.x / area.width,
                            amount.y / area.height,
                        )
                        latestOnOffset(next.centerX - latestBase.centerX, next.crownY - latestBase.crownY)
                    }
                },
        )
    }

    Row(
        Modifier
            .align(Alignment.TopStart)
            .padding(top = 60.dp, start = 6.dp),
    ) {
        ToggleChip(
            label = if (mode == TravelMode.WITH_PERSON) "인물과 함께" else "풍경만",
            on = mode == TravelMode.WITH_PERSON,
        ) {
            onModeChange(if (mode == TravelMode.WITH_PERSON) TravelMode.SCENERY else TravelMode.WITH_PERSON)
        }
        if (mode == TravelMode.WITH_PERSON) {
            ToggleChip("실루엣", on = showSilhouette) { onShowSilhouetteChange(!showSilhouette) }
        }
    }
}

/** 실루엣을 잡을 수 있는 영역 (머리~가슴, 조금 넉넉하게). 화면 비율 0~1 */
private data class TouchArea(val left: Float, val top: Float, val width: Float, val height: Float)

private fun UpperBody.touchArea(): TouchArea {
    val half = shoulderWidth / 2 * 1.3f
    val left = (centerX - half).coerceIn(0f, 1f)
    val right = (centerX + half).coerceIn(0f, 1f)
    val top = (crownY - headToShoulder * 0.3f).coerceIn(0f, 1f)
    val bottom = (shoulderY + headToShoulder * SilhouettePlanner.BODY_BELOW_SHOULDER).coerceIn(0f, 1f)
    return TouchArea(left, top, (right - left).coerceAtLeast(0.01f), (bottom - top).coerceAtLeast(0.01f))
}

/** 머리(타원) + 목 + 어깨 + 가슴까지의 상반신 실루엣 */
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

    val torso = Path().apply {
        moveTo(cx - neckHalf, neckY)
        quadraticTo(cx - neckHalf, shoulderY - s * 0.08f, cx - halfShoulder * 0.8f, shoulderY)
        quadraticTo(cx - halfShoulder, shoulderY + s * 0.05f, cx - halfShoulder * 0.95f, shoulderY + s * 0.3f)
        lineTo(cx - halfShoulder * 0.88f, bottom)
        lineTo(cx + halfShoulder * 0.88f, bottom)
        lineTo(cx + halfShoulder * 0.95f, shoulderY + s * 0.3f)
        quadraticTo(cx + halfShoulder, shoulderY + s * 0.05f, cx + halfShoulder * 0.8f, shoulderY)
        quadraticTo(cx + neckHalf, shoulderY - s * 0.08f, cx + neckHalf, neckY)
        close()
    }
    val headTopLeft = Offset(cx - headW / 2, crown)
    val headSize = Size(headW, headH)
    val fill = color.copy(alpha = 0.18f)
    val line = Stroke(
        width = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())),
    )
    drawPath(torso, fill)
    drawOval(fill, headTopLeft, headSize)
    drawPath(torso, color.copy(alpha = 0.9f), style = line)
    drawOval(color.copy(alpha = 0.9f), headTopLeft, headSize, style = line)
}
