package com.framemate.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.framemate.app.R
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmType

enum class MainTab(
    val label: String,
    @DrawableRes val icon: Int,
    /** 디자인에 선택 상태 아이콘이 따로 있는 탭만 지정. 없으면 기본 아이콘을 금색으로 칠한다. */
    @DrawableRes val activeIcon: Int?,
) {
    HOME("홈", R.drawable.ic_nav_home, R.drawable.ic_nav_home_active),
    TRAVEL("여행지", R.drawable.ic_nav_travel, null),
    LEARN("학습", R.drawable.ic_nav_learn, null),
    RECORDS("내 기록", R.drawable.ic_nav_records, R.drawable.ic_nav_records_active),
}

/** 하단 탭 (높이 68 + 시스템 내비게이션 여백). */
@Composable
fun FmBottomNav(selected: MainTab?, onSelect: (MainTab) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FmColors.SurfaceRaised)
            .drawBehind {
                drawLine(FmColors.Border08, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                val active = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Image(
                        painter = painterResource(if (active) tab.activeIcon ?: tab.icon else tab.icon),
                        contentDescription = null,
                        colorFilter = if (active && tab.activeIcon == null) ColorFilter.tint(FmColors.Gold) else null,
                    )
                    Text(
                        text = tab.label,
                        style = FmType.NavLabel,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) FmColors.Fg else FmColors.Fg3,
                    )
                }
            }
        }
    }
}
