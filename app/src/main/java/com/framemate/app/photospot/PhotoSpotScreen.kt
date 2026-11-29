package com.framemate.app.photospot

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.launch

@Composable
fun PhotoSpotScreen(
    userId: String,
    email: String,
    onStartFollowing: (Uri) -> Unit,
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

    DisposableEffect(repository) {
        val listener = repository.observe(
            onData = { spots = it; loading = false },
            onError = { message = firebaseErrorMessage(it); loading = false },
        )
        onDispose { listener.remove() }
    }

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("여행지 포토스팟", style = MaterialTheme.typography.headlineSmall)
        Text("참고 사진을 저장해 두고 카메라 오버레이로 구도를 맞춰보세요.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { editingSpot = null; showEditor = true }) { Text("포토스팟 추가") }
            OutlinedButton(onClick = onStartWithoutReference) { Text("바로 촬영") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(email.ifBlank { "로그인됨" }, modifier = Modifier.weight(1f))
            TextButton(onClick = { FirebaseAuth.getInstance().signOut() }) { Text("로그아웃") }
        }
        PhotoSpotMap(Modifier.fillMaxWidth().height(200.dp))
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("포토스팟 불러오는 중…")
            }
            spots.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("저장한 포토스팟이 아직 없어요.\n추천 구도 사진을 추가해 보세요.")
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(spots, key = { it.id }) { spot ->
                    PhotoSpotCard(
                        spot = spot,
                        canEdit = spot.createdBy.isBlank() || spot.createdBy == userId,
                        loadingImage = loadingImageId == spot.id,
                        onUse = {
                            val uri = spot.referenceUri
                            if (uri != null) {
                                onStartFollowing(uri)
                            } else {
                                val url = spot.imageUrl.orEmpty()
                                loadingImageId = spot.id
                                message = null
                                scope.launch {
                                    val cached = cacheReferencePhoto(context, url)
                                    loadingImageId = null
                                    if (cached != null) onStartFollowing(cached)
                                    else message = "참고 사진을 내려받지 못했어요. 사진 주소와 인터넷 연결을 확인해 주세요."
                                }
                            }
                        },
                        onEdit = { editingSpot = spot; showEditor = true },
                        onDelete = {
                            if (!busy) {
                                busy = true
                                message = null
                                repository.delete(spot, userId,
                                    onSuccess = {
                                        spots = spots.filterNot { it.id == spot.id }
                                        busy = false
                                    },
                                    onError = { message = firebaseErrorMessage(it); busy = false },
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showEditor) {
        PhotoSpotEditor(
            existing = editingSpot,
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
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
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
    val validUrl = imageUrl.isBlank() || (imageUrl.startsWith("https://") &&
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("장소/구도 이름") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("위치 (선택)") }, singleLine = true)
                OutlinedTextField(
                    value = imageUrl, onValueChange = { imageUrl = it },
                    label = { Text("공유 사진 HTTPS 주소 (선택)") }, singleLine = true,
                    isError = !validUrl,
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
                enabled = !busy && name.isNotBlank() && validUrl &&
                    (selectedUri != null || imageUrl.isNotBlank()),
                onClick = {
                    onSave(PhotoSpot(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name.trim(), location = location.trim(),
                        referenceUri = selectedUri, imageUrl = imageUrl.trim().ifBlank { null },
                        createdBy = existing?.createdBy.orEmpty(),
                    ))
                },
            ) { Text(if (busy) "저장 중…" else "저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
        shape = RoundedCornerShape(20.dp),
    )
}
