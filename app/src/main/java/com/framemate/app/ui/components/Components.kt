package com.framemate.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import kotlin.math.roundToInt

/**
 * 3안의 상징인 "뷰파인더 모서리" 4개를 그린다 (선택된 카드, 인물 위치 표시 등).
 * @param outset 테두리 바깥으로 얼마나 튀어나오게 할지 (디자인에서 카드 테두리 위에 겹쳐 그림)
 */
fun Modifier.cornerBrackets(
    color: Color = FmColors.Gold,
    length: Dp = 16.dp,
    stroke: Dp = 2.dp,
    outset: Dp = 1.dp,
): Modifier = drawWithContent {
    drawContent()
    val s = stroke.toPx()
    val len = length.toPx()
    val r = 3.dp.toPx()
    val o = outset.toPx() - s / 2
    val l = -o
    val t = -o
    val rt = size.width + o
    val b = size.height + o
    val style = Stroke(width = s, cap = StrokeCap.Butt)
    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
        // (x, y) = 모서리, dx/dy = 선이 뻗어 나가는 방향(+1/-1)
        val path = Path().apply {
            moveTo(x, y + dy * (len - s / 2))
            lineTo(x, y + dy * r)
            quadraticTo(x, y, x + dx * r, y)
            lineTo(x + dx * (len - s / 2), y)
        }
        drawPath(path, color, style = style)
    }
    corner(l, t, 1f, 1f)
    corner(rt, t, -1f, 1f)
    corner(l, b, 1f, -1f)
    corner(rt, b, -1f, -1f)
}

/** 흰 카드 (surface-raised + 8% 테두리). */
fun Modifier.fmCard(border: Color = FmColors.Border08): Modifier =
    clip(FmShape).background(FmColors.SurfaceRaised).border(1.dp, border, FmShape)

/** 카메라 위에 뜨는 시트·카드 (surface-overlay = 흰색 + 그림자). */
fun Modifier.fmOverlayCard(): Modifier =
    shadow(16.dp, FmShape, ambientColor = Color(0x1C000000), spotColor = Color(0x30000000))
        .background(FmColors.SurfaceRaised, FmShape)
        .border(1.dp, FmColors.Border10, FmShape)

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    textStyle: TextStyle = FmType.Button,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(FmShape)
            .background(if (enabled) FmColors.Fg else FmColors.FgMuted)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = textStyle, color = Color.White)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    textStyle: TextStyle = FmType.Button,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(FmShape)
            .background(FmColors.SurfaceRaised)
            .border(BorderStroke(1.dp, FmColors.Border14), FmShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = textStyle, color = if (enabled) FmColors.Fg else FmColors.Fg3)
    }
}

/** Material 입력 칸을 L01 입력 칸 색(흰 바탕 + 14% 테두리, 포커스 fg, 오류 error)에 맞춘다. */
@Composable
fun fmTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = FmColors.SurfaceRaised,
    unfocusedContainerColor = FmColors.SurfaceRaised,
    disabledContainerColor = FmColors.SurfaceRaised,
    errorContainerColor = FmColors.SurfaceRaised,
    focusedBorderColor = FmColors.Fg,
    unfocusedBorderColor = FmColors.Border14,
    disabledBorderColor = FmColors.Border08,
    errorBorderColor = FmColors.Error,
    focusedLabelColor = FmColors.Fg,
    unfocusedLabelColor = FmColors.Fg3,
    errorLabelColor = FmColors.Error,
    cursorColor = FmColors.Fg,
)

/** 48dp 원형 터치 영역 안의 아이콘 (상단 바). */
@Composable
fun BarIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            colorFilter = tint?.let { androidx.compose.ui.graphics.ColorFilter.tint(it) },
        )
    }
}

/** 56dp 상단 바: [뒤로/닫기] 제목 ... [오른쪽 액션] */
@Composable
fun FmTopBar(
    title: String?,
    modifier: Modifier = Modifier,
    centerTitle: Boolean = false,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            navigation?.invoke()
            if (title != null && !centerTitle) Text(title, style = FmType.AppBar)
        }
        if (title != null && centerTitle) {
            Text(title, style = FmType.AppBar, modifier = Modifier.align(Alignment.Center))
        }
        Row(modifier = Modifier.align(Alignment.CenterEnd), content = actions)
    }
}

/**
 * 8dp 진행 막대. [fill] 0~1.
 * [marker]가 있으면 목표 지점에 2dp 노란 눈금, [range]가 있으면 목표 범위를 테두리 상자로 표시.
 */
@Composable
fun ProgressTrack(
    fill: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = FmColors.Fg,
    marker: Float? = null,
    range: ClosedFloatingPointRange<Float>? = null,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp),
    ) {
        val radius = CornerRadius(3.dp.toPx())
        drawRoundRect(FmColors.Track, cornerRadius = radius)
        drawRoundRect(fillColor, size = Size(size.width * fill.coerceIn(0f, 1f), size.height), cornerRadius = radius)
        // 눈금·범위 상자는 막대 위아래로 4dp씩 튀어나온다
        val top = -4.dp.toPx()
        val tall = 16.dp.toPx()
        if (marker != null) {
            drawRoundRect(
                FmColors.Focus,
                topLeft = Offset(size.width * marker.coerceIn(0f, 1f), top),
                size = Size(2.dp.toPx(), tall),
                cornerRadius = radius,
            )
        }
        if (range != null) {
            val start = range.start.coerceIn(0f, 1f)
            val end = range.endInclusive.coerceIn(start, 1f)
            val line = 1.dp.toPx()
            drawRoundRect(
                FmColors.Fg,
                topLeft = Offset(size.width * start + line / 2, top + line / 2),
                size = Size(size.width * (end - start) - line, tall - line),
                cornerRadius = radius,
                style = Stroke(line),
            )
        }
    }
}

/**
 * 부모 Box 크기에 대한 **비율**로 위치를 옮긴다 (BoxWithConstraints 없이 쓰는 offset).
 * Box의 자식은 부모 크기를 최대 제약으로 받으므로 그 값을 기준으로 삼는다.
 * 뒤에 `fillMaxWidth(비율)`을 붙이면 크기도 부모 대비 비율로 정할 수 있다.
 *
 * @param anchorEnd true면 지정한 위치에 오른쪽 끝을 맞춘다
 */
fun Modifier.fractionOffset(
    x: Float = 0f,
    y: Float = 0f,
    dx: Dp = 0.dp,
    dy: Dp = 0.dp,
    anchorEnd: Boolean = false,
): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {
        val px = (constraints.maxWidth * x).roundToInt() + dx.roundToPx() - if (anchorEnd) placeable.width else 0
        val py = (constraints.maxHeight * y).roundToInt() + dy.roundToPx()
        placeable.place(px, py)
    }
}

/** 회색 태그 칩 (목표 선택 화면의 "크기 · 위치 · 머리 위 여백"). */
@Composable
fun TagChip(text: String, strong: Boolean) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .background(if (strong) FmColors.ChipStrong else FmColors.ChipSoft, FmShape)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = FmType.Chip, color = if (strong) FmColors.Fg else FmColors.Fg2)
    }
}

/** 사진 위 어두운 칩 (로그인 미리보기, 리포트 사진 라벨). */
@Composable
fun DarkChip(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier
            .background(FmColors.OverlayDark, FmShape)
            .border(1.dp, FmColors.OverlayDarkBorder, FmShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        content = content,
    )
}

/** 이름 첫 글자 원형 아바타. */
@Composable
fun InitialAvatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(FmColors.SurfaceRaised)
            .border(1.dp, FmColors.Border14, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1),
            style = TextStyle(
                fontSize = (size.value * 0.39f).sp,
                fontWeight = FontWeight.Bold,
                color = FmColors.Fg,
            ),
        )
    }
}

/** 원 모양 라디오 (22dp). 선택되면 금색 테두리 + 노란 점. */
@Composable
fun FmRadio(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .border(2.dp, if (selected) FmColors.Gold else FmColors.RadioOff, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(10.dp).background(FmColors.Focus, CircleShape))
    }
}

/** 사진이 없을 때 쓰는 회색 그라데이션 썸네일 색 (디자인의 자리표시자). */
val ThumbnailGradient = listOf(Color(0xFF4A5862), Color(0xFF4F4A3E))

/** 가로선 구분자 (리스트 행 아래). */
fun Modifier.bottomDivider(color: Color = FmColors.Border08): Modifier = drawWithContent {
    drawContent()
    val y = size.height - 0.5.dp.toPx()
    drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
}
