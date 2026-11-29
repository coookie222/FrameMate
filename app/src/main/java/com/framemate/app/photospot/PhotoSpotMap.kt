package com.framemate.app.photospot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.framemate.app.BuildConfig
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmType
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.rememberCameraPositionState

/** 포토스팟에 좌표가 아직 없어서, 처음에는 한반도 전체가 보이도록 둔다. */
private val KOREA_CENTER = LatLng(36.5, 127.8)
private const val KOREA_ZOOM = 6.5f

/**
 * 여행지 탭의 지도 영역.
 * 지도 키(local.properties의 MAPS_API_KEY)가 없는 기기에서는 지도를 만들지 않고 안내만 보여 준다.
 * 포토스팟 마커는 좌표 필드가 생긴 뒤(KAN-14, KAN-24) 이 지도 위에 추가한다.
 */
@Composable
fun PhotoSpotMap(modifier: Modifier = Modifier) {
    val shaped = modifier.clip(RoundedCornerShape(16.dp))
    if (!BuildConfig.HAS_MAPS_API_KEY) {
        MapKeyMissing(shaped)
        return
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(KOREA_CENTER, KOREA_ZOOM)
    }
    GoogleMap(
        modifier = shaped,
        cameraPositionState = cameraPositionState,
        uiSettings = MapUiSettings(zoomControlsEnabled = false, mapToolbarEnabled = false),
    )
}

@Composable
private fun MapKeyMissing(modifier: Modifier) {
    Box(modifier.background(FmColors.MapBg).padding(20.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("지도 키가 필요해요", style = FmType.CardTitle)
            Text(
                "local.properties에 MAPS_API_KEY를 넣고 다시 빌드하면 지도가 보여요.",
                style = FmType.Caption,
                textAlign = TextAlign.Center,
            )
        }
    }
}
