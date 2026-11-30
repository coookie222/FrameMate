package com.framemate.app.photospot

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.framemate.app.R
import com.framemate.app.ui.components.BarIconButton
import com.framemate.app.ui.components.FmTopBar
import com.framemate.app.ui.components.PrimaryButton
import com.framemate.app.ui.components.fmCard
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType

/**
 * 포토스팟 상세 화면 (KAN-23).
 * 참고 사진, 위치, 촬영 방향·인물 배치 안내(KAN-26)를 보여 주고 바로 촬영으로 넘어간다.
 * 피그마에 여행지 화면 시안이 없어서 디자인 3안 색·글꼴과 촬영 리포트 화면 구성을 따른다.
 */
@Composable
fun PhotoSpotDetailScreen(
    spot: PhotoSpot,
    canEdit: Boolean,
    loadingImage: Boolean,
    message: String?,
    onBack: () -> Unit,
    onUse: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val image = spot.referenceUri ?: spot.imageUrl
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.SurfaceBase)
            .statusBarsPadding(),
    ) {
        FmTopBar(
            title = "포토스팟",
            navigation = { BarIconButton(R.drawable.ic_back, "뒤로 가기", onBack) },
            actions = {
                if (canEdit) {
                    TextButton(onClick = onEdit) { Text("수정", style = FmType.Label.copy(color = FmColors.Fg)) }
                    TextButton(onClick = onDelete) { Text("삭제", style = FmType.Label.copy(color = FmColors.AdjustText)) }
                }
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(FmShape)
                    .background(FmColors.MapBg),
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) {
                    AsyncImage(
                        model = image,
                        contentDescription = "${spot.name} 참고 구도",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(painterResource(R.drawable.ill_pin_card), contentDescription = null)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(spot.name, style = FmType.Title)
                if (spot.location.isNotBlank()) Text(spot.location, style = FmType.BodyLarge)
                if (spot.referenceUri != null && spot.imageUrl == null) {
                    Text("이 기기에서만 보이는 사진이에요.", style = FmType.Caption)
                }
                // 라이선스(CC BY 등)에 따라 공유 사진의 출처를 함께 보여 준다.
                if (spot.imageCredit.isNotBlank() && spot.imageUrl != null) {
                    Text(spot.imageCredit, style = FmType.Caption)
                }
            }

            Section("촬영 위치") {
                if (spot.hasLocation) {
                    PhotoSpotLocationMap(spot, Modifier.fillMaxWidth().height(170.dp))
                } else {
                    Text("아직 촬영 위치가 없어요. 수정에서 위도·경도를 넣거나 지도를 길게 눌러 추가할 수 있어요.", style = FmType.Caption)
                }
            }

            Section("촬영 가이드") {
                GuideCard("촬영 방향", spot.direction, "어느 쪽을 바라보고 찍을지 아직 안내가 없어요.")
                Spacer(Modifier.height(8.dp))
                GuideCard("인물 배치", spot.placement, "인물을 어디에 세울지 아직 안내가 없어요.")
            }

            message?.let { Text(it, style = FmType.Caption.copy(color = FmColors.Error)) }
            Spacer(Modifier.height(4.dp))
        }
        PrimaryButton(
            text = if (loadingImage) "사진 준비 중…" else "이 구도로 촬영",
            onClick = onUse,
            enabled = image != null && !loadingImage,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = FmType.Section)
        content()
    }
}

@Composable
private fun GuideCard(label: String, text: String, emptyText: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fmCard()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = FmType.Eyebrow, modifier = Modifier.padding(top = 2.dp))
        Text(
            text.ifBlank { emptyText },
            style = if (text.isBlank()) FmType.Caption else FmType.Body.copy(color = FmColors.Fg),
            modifier = Modifier.weight(1f),
        )
    }
}
