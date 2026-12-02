package com.framemate.app.photospot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.framemate.app.BuildConfig
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FmShape
import com.framemate.app.ui.theme.FmType
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState

/** 좌표가 있는 포토스팟이 없을 때는 한반도 전체가 보이도록 둔다. */
private val KOREA_CENTER = LatLng(36.5, 127.8)
private const val KOREA_ZOOM = 6f
private const val SINGLE_SPOT_ZOOM = 15f

/**
 * 여행지 탭의 지도 영역. 좌표가 있는 포토스팟을 마커로 보여 준다.
 * 지도 키(local.properties의 MAPS_API_KEY)가 없는 기기에서는 지도를 만들지 않고 안내만 보여 준다.
 *
 * @param onLongPress 지도를 길게 누른 위치로 새 포토스팟을 추가할 때 쓴다.
 * @param onSpotClick 마커 말풍선을 눌렀을 때 그 포토스팟을 넘긴다.
 * @param onMultiTouchChange 두 손가락 이상이 지도에 닿으면 true. 그동안 페이지 스크롤을 막는 데 쓴다.
 *
 * 지도가 스크롤되는 목록 안에 있어서, 한 손가락 끌기는 페이지 스크롤에 양보하고
 * 지도 이동은 두 손가락이 닿았을 때만 켠다. (확대·축소, 마커 누르기, 길게 누르기는 그대로)
 */
@Composable
fun PhotoSpotMap(
    spots: List<PhotoSpot>,
    onLongPress: (LatLng) -> Unit,
    onSpotClick: (PhotoSpot) -> Unit,
    modifier: Modifier = Modifier,
    onMultiTouchChange: (Boolean) -> Unit = {},
) {
    val shaped = modifier.clip(RoundedCornerShape(16.dp))
    if (!BuildConfig.HAS_MAPS_API_KEY) {
        MapKeyMissing(shaped)
        return
    }
    val located = spots.filter { it.hasLocation }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(KOREA_CENTER, KOREA_ZOOM)
    }
    // 처음 좌표가 있는 포토스팟을 받았을 때 한 번만 화면을 맞춘다. 이후에는 사용자가 움직인 위치를 유지한다.
    var fitted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(located.isNotEmpty()) {
        if (fitted || located.isEmpty()) return@LaunchedEffect
        val points = located.map { LatLng(it.latitude!!, it.longitude!!) }
        val update = if (points.size == 1) {
            CameraUpdateFactory.newLatLngZoom(points.first(), SINGLE_SPOT_ZOOM)
        } else {
            val bounds = LatLngBounds.builder().apply { points.forEach(::include) }.build()
            CameraUpdateFactory.newLatLngBounds(bounds, 120)
        }
        // 지도가 아직 배치되기 전이면 bounds 이동이 실패할 수 있어서, 실패하면 다음 기회에 다시 맞춘다.
        fitted = runCatching { cameraPositionState.animate(update) }.isSuccess
    }
    var multiTouch by remember { mutableStateOf(false) }
    val reportMultiTouch by rememberUpdatedState(onMultiTouchChange)
    // 두 손가락을 댄 채로 지도가 화면에서 사라지면 해제 이벤트가 안 오므로, 사라질 때 목록 스크롤을 되돌린다
    DisposableEffect(Unit) {
        onDispose { if (multiTouch) reportMultiTouch(false) }
    }
    GoogleMap(
        // 지도(안드로이드 뷰)보다 먼저 손가락 수를 본다. 이벤트는 소비하지 않고 그대로 지도에 넘긴다.
        modifier = shaped.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val now = event.changes.count { it.pressed } >= 2
                    if (now != multiTouch) {
                        multiTouch = now
                        reportMultiTouch(now)
                    }
                }
            }
        },
        cameraPositionState = cameraPositionState,
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            mapToolbarEnabled = false,
            scrollGesturesEnabled = multiTouch,
        ),
        onMapLongClick = onLongPress,
    ) {
        located.forEach { spot ->
            // 수정으로 위치가 바뀌면 마커 상태를 새로 만든다.
            key(spot.id, spot.latitude, spot.longitude) {
                Marker(
                    state = rememberMarkerState(position = LatLng(spot.latitude!!, spot.longitude!!)),
                    title = spot.name,
                    snippet = spot.location.ifBlank { null },
                    onInfoWindowClick = { onSpotClick(spot) },
                )
            }
        }
    }
}

/** 상세 화면용 작은 지도. 한 포토스팟 위치만 보여 주고 지도 이동은 막는다. */
@Composable
fun PhotoSpotLocationMap(spot: PhotoSpot, modifier: Modifier = Modifier) {
    // 상세 화면의 다른 카드·사진과 같은 3안 모서리(3dp)를 쓴다.
    val shaped = modifier.clip(FmShape)
    val lat = spot.latitude
    val lng = spot.longitude
    if (lat == null || lng == null) return
    if (!BuildConfig.HAS_MAPS_API_KEY) {
        MapKeyMissing(shaped)
        return
    }
    val position = LatLng(lat, lng)
    val cameraPositionState = rememberCameraPositionState {
        this.position = CameraPosition.fromLatLngZoom(position, SINGLE_SPOT_ZOOM)
    }
    GoogleMap(
        modifier = shaped,
        cameraPositionState = cameraPositionState,
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            mapToolbarEnabled = false,
            scrollGesturesEnabled = false,
            zoomGesturesEnabled = false,
            rotationGesturesEnabled = false,
            tiltGesturesEnabled = false,
        ),
    ) {
        Marker(state = rememberMarkerState(position = position), title = spot.name)
    }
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
