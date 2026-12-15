package com.framemate.app.photospot

import com.framemate.app.travel.PersonPlacement
import com.framemate.app.travel.personPlacement
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import com.google.android.gms.maps.model.LatLng
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.framemate.app.auth.firebaseErrorMessage
import com.google.firebase.auth.FirebaseAuth
import com.framemate.app.ui.components.fmTextFieldColors
import com.framemate.app.ui.theme.FmColors
import kotlinx.coroutines.launch

@Composable
fun PhotoSpotScreen(
    userId: String,
    email: String,
    /** 참고 사진과 포토스팟에 저장된 실루엣 인물 위치(없으면 null) */
    onStartFollowing: (Uri, PersonPlacement?) -> Unit,
    onStartWithoutReference: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context, userId) { PhotoSpotRepository(context) }
    val scope = rememberCoroutineScope()
    var spots by remember(userId) { mutableStateOf(emptyList<PhotoSpot>()) }
    var loading by remember(userId) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var loadingImageId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var editingSpot by remember { mutableStateOf<PhotoSpot?>(null) }
    var pickedLocation by remember { mutableStateOf<LatLng?>(null) }
    var detailId by rememberSaveable(userId) { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var mapGesture by remember { mutableStateOf(false) }

    DisposableEffect(repository) {
        val listener = repository.observe(
            onData = { spots = it; loading = false },
            onError = { message = firebaseErrorMessage(it); loading = false },
        )
        onDispose { listener.remove() }
    }

    fun startFollowing(spot: PhotoSpot) {
        val uri = spot.referenceUri
        val placement = spot.personPlacement()
        if (uri != null) {
            onStartFollowing(uri, placement)
            return
        }
        val url = spot.imageUrl.orEmpty()
        loadingImageId = spot.id
        message = null
        scope.launch {
            val cached = cacheReferencePhoto(context, url)
            loadingImageId = null
            if (cached != null) onStartFollowing(cached, placement)
            else message = "참고 사진을 내려받지 못했어요. 사진 주소와 인터넷 연결을 확인해 주세요."
        }
    }

    fun deleteSpot(spot: PhotoSpot) {
        if (busy) return
        busy = true
        message = null
        repository.delete(spot, userId,
            onSuccess = {
                spots = spots.filterNot { it.id == spot.id }
                if (detailId == spot.id) detailId = null
                busy = false
            },
            onError = { message = firebaseErrorMessage(it); busy = false },
        )
    }

    val detail = spots.firstOrNull { it.id == detailId }
    if (detail != null) {
        BackHandler { detailId = null }
        PhotoSpotDetailScreen(
            spot = detail,
            canEdit = detail.createdBy.isBlank() || detail.createdBy == userId,
            loadingImage = loadingImageId == detail.id,
            message = message,
            onBack = { detailId = null },
            onUse = { startFollowing(detail) },
            onEdit = { editingSpot = detail; pickedLocation = null; showEditor = true },
            onDelete = { deleteSpot(detail) },
        )
    } else LazyColumn(
        state = listState,
        // 제목·지도·목록을 한 목록으로 묶어서 내릴 때 지도도 같이 올라가게 한다.
        // 지도를 두 손가락으로 움직이는 동안에는 페이지가 같이 스크롤되지 않게 막는다.
        userScrollEnabled = !mapGesture,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("여행지 포토스팟", style = MaterialTheme.typography.headlineSmall)
                Text("참고 사진을 저장해 두고 카메라 오버레이로 구도를 맞춰보세요.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { editingSpot = null; pickedLocation = null; showEditor = true }) { Text("포토스팟 추가") }
                    OutlinedButton(onClick = onStartWithoutReference) { Text("카메라 열기") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(email.ifBlank { "로그인됨" }, modifier = Modifier.weight(1f))
                    TextButton(onClick = { FirebaseAuth.getInstance().signOut() }) { Text("로그아웃") }
                }
            }
        }
        item(key = "map") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PhotoSpotMap(
                    spots = spots,
                    onLongPress = { editingSpot = null; pickedLocation = it; showEditor = true },
                    onSpotClick = { spot -> message = null; detailId = spot.id },
                    onMultiTouchChange = { mapGesture = it },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                )
                Text("지도는 두 손가락으로 움직이고, 길게 누르면 그 위치로 포토스팟을 추가할 수 있어요.",
                    style = MaterialTheme.typography.bodySmall)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
        when {
            loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                    Text("포토스팟 불러오는 중…")
                }
            }
            spots.isEmpty() -> item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                    Text("저장한 포토스팟이 아직 없어요.\n추천 구도 사진을 추가해 보세요.")
                }
            }
            else -> items(spots, key = { it.id }) { spot ->
                PhotoSpotCard(
                    spot = spot,
                    canEdit = spot.createdBy.isBlank() || spot.createdBy == userId,
                    loadingImage = loadingImageId == spot.id,
                    onUse = { startFollowing(spot) },
                    onOpen = { message = null; detailId = spot.id },
                    onEdit = { editingSpot = spot; pickedLocation = null; showEditor = true },
                    onDelete = { deleteSpot(spot) },
                )
            }
        }
    }

    if (showEditor) {
        PhotoSpotEditor(
            existing = editingSpot,
            initialLocation = pickedLocation,
            busy = busy,
            error = message,
            onDismiss = { if (!busy) showEditor = false },
            onSave = { spot ->
                busy = true
                message = null
                repository.save(spot, userId,
                    onSuccess = {
                        spots = spots.filterNot { it.id == spot.id } + spot.copy(createdBy = userId)
                        busy = false
                        showEditor = false
                    },
                    onError = { message = firebaseErrorMessage(it); busy = false },
                )
            },
        )
    }
}

@Composable
private fun PhotoSpotCard(
    spot: PhotoSpot,
    canEdit: Boolean,
    loadingImage: Boolean,
    onUse: () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = FmColors.SurfaceRaised, contentColor = FmColors.Fg),
        border = BorderStroke(1.dp, FmColors.Border08),
    ) {
        Column {
            val image = spot.referenceUri ?: spot.imageUrl
            if (image != null) {
                AsyncImage(
                    model = image,
                    contentDescription = "${spot.name} 참고 구도",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(190.dp),
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(spot.name, style = MaterialTheme.typography.titleMedium)
                if (spot.location.isNotBlank()) Text(spot.location, style = MaterialTheme.typography.bodyMedium)
                if (spot.direction.isNotBlank()) Text("촬영 방향 · ${spot.direction}", style = MaterialTheme.typography.bodySmall)
                if (spot.placement.isNotBlank()) Text("인물 배치 · ${spot.placement}", style = MaterialTheme.typography.bodySmall)
                if (spot.referenceUri != null && spot.imageUrl == null) {
                    Text("이 기기에서만 보이는 사진", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (image != null) {
                        Button(onClick = onUse, enabled = !loadingImage) {
                            Text(if (loadingImage) "사진 준비 중…" else "이 구도로 촬영")
                        }
                    }
                    if (canEdit) {
                        TextButton(onClick = onEdit) { Text("수정") }
                        TextButton(onClick = onDelete) { Text("삭제") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoSpotEditor(
    existing: PhotoSpot?,
    initialLocation: LatLng?,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (PhotoSpot) -> Unit,
) {
    val context = LocalContext.current
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var location by remember(existing?.id) { mutableStateOf(existing?.location.orEmpty()) }
    var selectedUri by remember(existing?.id) { mutableStateOf(existing?.referenceUri) }
    var imageUrl by remember(existing?.id) { mutableStateOf(existing?.imageUrl.orEmpty()) }
    var latText by remember(existing?.id, initialLocation) {
        mutableStateOf((initialLocation?.latitude ?: existing?.latitude)?.let(::formatCoordinate).orEmpty())
    }
    var lngText by remember(existing?.id, initialLocation) {
        mutableStateOf((initialLocation?.longitude ?: existing?.longitude)?.let(::formatCoordinate).orEmpty())
    }
    var direction by remember(existing?.id) { mutableStateOf(existing?.direction.orEmpty()) }
    var placement by remember(existing?.id) { mutableStateOf(existing?.placement.orEmpty()) }
    var personXText by remember(existing?.id) { mutableStateOf(existing?.personX?.let(::formatRatio).orEmpty()) }
    var personYText by remember(existing?.id) { mutableStateOf(existing?.personY?.let(::formatRatio).orEmpty()) }
    var personSizeText by remember(existing?.id) { mutableStateOf(existing?.personSize?.let(::formatRatio).orEmpty()) }
    val coordinates = parseCoordinates(latText, lngText)
    val person = parsePersonPosition(personXText, personYText, personSizeText)
    val validUrl = imageUrl.isBlank() || bundledPhotoName(imageUrl.trim()) != null || (imageUrl.startsWith("https://") &&
        android.util.Patterns.WEB_URL.matcher(imageUrl).matches())
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            selectedUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "포토스팟 추가" else "포토스팟 수정") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("장소/구도 이름") }, colors = fmTextFieldColors(), singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("위치 (선택)") }, colors = fmTextFieldColors(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText, onValueChange = { latText = it },
                        label = { Text("위도 (선택)") }, singleLine = true,
                        isError = coordinates == null, modifier = Modifier.weight(1f), colors = fmTextFieldColors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        value = lngText, onValueChange = { lngText = it },
                        label = { Text("경도 (선택)") }, singleLine = true,
                        isError = coordinates == null, modifier = Modifier.weight(1f), colors = fmTextFieldColors(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                if (coordinates == null) {
                    Text("위도(-90~90)와 경도(-180~180)를 함께 숫자로 입력하거나 둘 다 비워 주세요.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = direction, onValueChange = { direction = it }, label = { Text("촬영 방향 안내 (선택)") }, colors = fmTextFieldColors())
                OutlinedTextField(value = placement, onValueChange = { placement = it }, label = { Text("인물 배치 안내 (선택)") }, colors = fmTextFieldColors())
                Text("실루엣 위치 (선택) · 참고 사진 기준 어깨선 가운데와 어깨 너비를 0~1로 넣어요.",
                    style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RatioField(personXText, { personXText = it }, "가로", person == null, Modifier.weight(1f))
                    RatioField(personYText, { personYText = it }, "세로", person == null, Modifier.weight(1f))
                    RatioField(personSizeText, { personSizeText = it }, "어깨 너비", person == null, Modifier.weight(1f))
                }
                if (person == null) {
                    Text("가로·세로(0~1)와 어깨 너비(0 초과 1 이하)를 함께 숫자로 입력하거나 셋 다 비워 주세요.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = imageUrl, onValueChange = { imageUrl = it },
                    label = { Text("공유 사진 HTTPS 주소 (선택)") }, singleLine = true,
                    isError = !validUrl, colors = fmTextFieldColors(),
                )
                Text("기기 사진은 이 기기에만 남아요. 팀원에게도 보이려면 HTTPS 사진 주소를 입력하세요.",
                    style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedButton(onClick = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(if (selectedUri == null) "기기 사진 선택" else "기기 사진 변경") }
                selectedUri?.let {
                    AsyncImage(
                        model = it, contentDescription = "선택한 참고 사진",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank() && validUrl && coordinates != null && person != null &&
                    (selectedUri != null || imageUrl.isNotBlank()),
                onClick = {
                    onSave(PhotoSpot(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name.trim(), location = location.trim(),
                        referenceUri = selectedUri, imageUrl = imageUrl.trim().ifBlank { null },
                        createdBy = existing?.createdBy.orEmpty(),
                        latitude = coordinates?.first, longitude = coordinates?.second,
                        direction = direction.trim(), placement = placement.trim(),
                        personX = person?.first, personY = person?.second, personSize = person?.third,
                    ))
                },
            ) { Text(if (busy) "저장 중…" else "저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
        shape = RoundedCornerShape(20.dp),
    )
}

@Composable
private fun RatioField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean, modifier: Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) }, singleLine = true,
        isError = isError, modifier = modifier, colors = fmTextFieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** 0~1 비율은 소수점 3자리까지만 보여 준다. */
private fun formatRatio(value: Double): String = "%.3f".format(java.util.Locale.US, value)

/** 지도에서 고른 좌표를 입력 칸에 보여 줄 때 소수점 6자리(약 10cm)까지만 쓴다. */
private fun formatCoordinate(value: Double): String = "%.6f".format(java.util.Locale.US, value)
