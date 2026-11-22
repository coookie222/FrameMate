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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun PhotoSpotScreen(
    onStartFollowing: (Uri) -> Unit,
    onStartWithoutReference: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context) { PhotoSpotRepository(context) }
    var spots by remember { mutableStateOf(repository.getAll()) }
    var showEditor by remember { mutableStateOf(false) }
    var editingSpot by remember { mutableStateOf<PhotoSpot?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("여행지 포토스팟", style = MaterialTheme.typography.headlineSmall)
        Text("참고 사진을 저장해 두고 카메라 오버레이로 구도를 맞춰보세요.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { editingSpot = null; showEditor = true }) { Text("포토스팟 추가") }
            OutlinedButton(onClick = onStartWithoutReference) { Text("바로 촬영") }
        }

        if (spots.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("저장한 포토스팟이 아직 없어요.\n추천 구도 사진을 추가해 보세요.")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(spots, key = { it.id }) { spot ->
                    PhotoSpotCard(
                        spot = spot,
                        onUse = { onStartFollowing(spot.referenceUri) },
                        onEdit = { editingSpot = spot; showEditor = true },
                        onDelete = {
                            repository.delete(spot.id)
                            spots = repository.getAll()
                        },
                    )
                }
            }
        }
    }

    if (showEditor) {
        PhotoSpotEditor(
            existing = editingSpot,
            onDismiss = { showEditor = false },
            onSave = { spot ->
                repository.save(spot)
                spots = repository.getAll()
                showEditor = false
            },
        )
    }
}

@Composable
private fun PhotoSpotCard(spot: PhotoSpot, onUse: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column {
            AsyncImage(
                model = spot.referenceUri,
                contentDescription = "${spot.name} 참고 구도",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(190.dp),
            )
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(spot.name, style = MaterialTheme.typography.titleMedium)
                if (spot.location.isNotBlank()) Text(spot.location, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onUse) { Text("이 구도로 촬영") }
                    TextButton(onClick = onEdit) { Text("수정") }
                    TextButton(onClick = onDelete) { Text("삭제") }
                }
            }
        }
    }
}

@Composable
private fun PhotoSpotEditor(
    existing: PhotoSpot?,
    onDismiss: () -> Unit,
    onSave: (PhotoSpot) -> Unit,
) {
    val context = LocalContext.current
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var location by remember(existing?.id) { mutableStateOf(existing?.location.orEmpty()) }
    var selectedUri by remember(existing?.id) { mutableStateOf(existing?.referenceUri) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            selectedUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("포토스팟 추가") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("장소/구도 이름") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("위치 (선택)") }, singleLine = true)
                OutlinedButton(onClick = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(if (selectedUri == null) "참고 사진 선택" else "사진 변경") }
                selectedUri?.let {
                    AsyncImage(
                        model = it,
                        contentDescription = "선택한 참고 사진",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && selectedUri != null,
                onClick = {
                selectedUri?.let { uri ->
                    onSave(
                        PhotoSpot(
                            id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                            name = name.trim(),
                            location = location.trim(),
                            referenceUri = uri,
                        ),
                    )
                }
                },
            ) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
        shape = RoundedCornerShape(20.dp),
    )
}
