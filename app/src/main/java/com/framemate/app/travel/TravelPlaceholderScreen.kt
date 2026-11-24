package com.framemate.app.travel

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.framemate.app.R
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmType

/**
 * 여행지 탭 자리.
 * TODO(김승완): 포토스팟 목록·지도 화면이 합쳐지면 이 화면 대신 연결.
 */
@Composable
fun TravelPlaceholderScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Image(painterResource(R.drawable.ill_pin_card), contentDescription = null)
        Text("여행지 가이드를 준비하고 있어요", style = FmType.Section)
        Text(
            "관광지별 포토스팟과 추천 구도를 곧 볼 수 있어요.",
            style = FmType.Body,
            textAlign = TextAlign.Center,
        )
    }
}
