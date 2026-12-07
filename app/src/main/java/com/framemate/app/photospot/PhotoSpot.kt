package com.framemate.app.photospot

import android.content.Context
import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PhotoSpot(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val location: String,
    val referenceUri: Uri? = null,
    val imageUrl: String? = null,
    val createdBy: String = "",
    /** 촬영 위치. 둘 다 있어야 지도에 마커로 표시한다. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** 촬영 방향 안내 (예: 타워를 정면에 두고 북쪽을 바라보기) */
    val direction: String = "",
    /** 인물 배치 안내 (예: 인물은 왼쪽 1/3, 타워는 오른쪽) */
    val placement: String = "",
    /** 공유 사진 출처 표기 (예: 사진: 작가 · CC BY-SA 4.0 · Wikimedia Commons). 콘솔에서만 넣는다. */
    val imageCredit: String = "",
    /**
     * 카메라 실루엣이 설 자리 (KAN-26). 셋 다 참고 사진 원본 기준 0~1이고, 없으면 카메라가 자동 위치를 쓴다.
     * personX·personY는 어깨선 가운데, personSize는 사진 너비 대비 어깨 너비.
     */
    val personX: Double? = null,
    val personY: Double? = null,
    val personSize: Double? = null,
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null
    val hasPersonPosition: Boolean get() = personX != null && personY != null && personSize != null
}

/** 위도·경도 문자열을 검사한다. 둘 다 비었으면 위치 없음(null to null)으로 본다. */
fun parseCoordinates(latText: String, lngText: String): Pair<Double?, Double?>? {
    val lat = latText.toDecimalText()
    val lng = lngText.toDecimalText()
    if (lat.isEmpty() && lng.isEmpty()) return null to null
    val latValue = lat.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
    val lngValue = lng.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
    return latValue to lngValue
}

/**
 * 인물 위치 문자열을 검사한다. 셋 다 비었으면 위치 없음(null, null, null)으로 본다.
 * 일부만 넣었거나 숫자가 아니거나 범위(위치 0~1, 어깨 너비 0 초과 1 이하)를 벗어나면 null.
 */
fun parsePersonPosition(xText: String, yText: String, sizeText: String): Triple<Double?, Double?, Double?>? {
    val x = xText.toDecimalText()
    val y = yText.toDecimalText()
    val size = sizeText.toDecimalText()
    if (x.isEmpty() && y.isEmpty() && size.isEmpty()) return Triple(null, null, null)
    return validPersonPosition(x.toDoubleOrNull(), y.toDoubleOrNull(), size.toDoubleOrNull())
}

/**
 * 세 값이 모두 범위(위치 0~1, 어깨 너비 0 초과 1 이하) 안이면 그대로, 아니면 null.
 * Firestore 콘솔에서 직접 넣은 값(예: 0.75 대신 75)도 이걸로 걸러서 카메라가 자동 위치를 쓰게 한다.
 */
fun validPersonPosition(x: Double?, y: Double?, size: Double?): Triple<Double, Double, Double>? {
    if (x == null || y == null || size == null) return null
    if (x !in 0.0..1.0 || y !in 0.0..1.0 || size <= 0.0 || size > 1.0) return null
    return Triple(x, y, size)
}

/** 키보드에 따라 소수점이 쉼표(0,5)로 들어오기도 해서 점으로 바꿔 읽는다. */
private fun String.toDecimalText(): String = trim().replace(',', '.')

/** Firestore stores shared metadata and HTTPS image URLs; picked photos stay on this device. */
class PhotoSpotRepository(context: Context) {
    private val db = FirebaseFirestore.getInstance().collection("photoSpots")
    private val preferences = context.getSharedPreferences("photo_spots", Context.MODE_PRIVATE)
    private val localImages = context.getSharedPreferences("photo_spot_images", Context.MODE_PRIVATE)

    fun observe(onData: (List<PhotoSpot>) -> Unit, onError: (Exception) -> Unit): ListenerRegistration =
        db.addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error)
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            val remote = snapshot.documents.mapNotNull { doc ->
                val name = doc.getString("name")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val url = doc.getString("imageUrl")?.takeIf(::isSharedPhotoAddress)
                val uri = localImages.getString(doc.id, null)?.let(Uri::parse)
                    ?: legacySpots().firstOrNull { it.id == doc.id }?.referenceUri
                val person = validPersonPosition(doc.getDouble("personX"), doc.getDouble("personY"), doc.getDouble("personSize"))
                PhotoSpot(
                    id = doc.id,
                    name = name,
                    location = doc.getString("location").orEmpty(),
                    referenceUri = uri,
                    imageUrl = url,
                    createdBy = doc.getString("createdBy").orEmpty(),
                    latitude = doc.getDouble("latitude"),
                    longitude = doc.getDouble("longitude"),
                    direction = doc.getString("direction").orEmpty(),
                    placement = doc.getString("placement").orEmpty(),
                    imageCredit = doc.getString("imageCredit").orEmpty(),
                    personX = person?.first,
                    personY = person?.second,
                    personSize = person?.third,
                )
            }
            val remoteIds = remote.mapTo(mutableSetOf()) { it.id }
            onData(remote + legacySpots().filterNot { it.id in remoteIds })
        }

    fun save(spot: PhotoSpot, userId: String, onSuccess: () -> Unit, onError: (Exception) -> Unit) {
        val url = spot.imageUrl?.trim()?.takeIf(String::isNotBlank)
        val data = mapOf(
            "name" to spot.name,
            "location" to spot.location,
            "imageUrl" to (url ?: ""),
            "latitude" to spot.latitude,
            "longitude" to spot.longitude,
            "direction" to spot.direction,
            "placement" to spot.placement,
            "personX" to spot.personX,
            "personY" to spot.personY,
            "personSize" to spot.personSize,
        )
        val task = if (spot.createdBy.isNotBlank()) {
            if (spot.createdBy != userId) {
                onError(IllegalAccessException("다른 사용자의 포토스팟은 수정할 수 없어요."))
                return
            }
            db.document(spot.id).update(data)
        } else {
            db.document(spot.id).set(data + mapOf(
                "createdBy" to userId,
                "createdAt" to FieldValue.serverTimestamp(),
            ))
        }
        task.addOnSuccessListener {
            if (spot.referenceUri != null) {
                localImages.edit().putString(spot.id, spot.referenceUri.toString()).apply()
            } else {
                localImages.edit().remove(spot.id).apply()
            }
            removeLegacy(spot.id)
            onSuccess()
        }.addOnFailureListener(onError)
    }

    fun delete(spot: PhotoSpot, userId: String, onSuccess: () -> Unit, onError: (Exception) -> Unit) {
        if (spot.createdBy.isBlank()) {
            removeLegacy(spot.id)
            localImages.edit().remove(spot.id).apply()
            onSuccess()
            return
        }
        if (spot.createdBy != userId) {
            onError(IllegalAccessException("다른 사용자의 포토스팟은 삭제할 수 없어요."))
            return
        }
        db.document(spot.id).delete().addOnSuccessListener {
            localImages.edit().remove(spot.id).apply()
            onSuccess()
        }.addOnFailureListener(onError)
    }

    private fun legacySpots(): List<PhotoSpot> {
        val json = runCatching { JSONArray(preferences.getString("items", "[]")) }.getOrNull()
            ?: return emptyList()
        return buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val uri = item.optString("referenceUri").takeIf(String::isNotBlank)?.let(Uri::parse)
                    ?: continue
                val name = item.optString("name").takeIf(String::isNotBlank) ?: continue
                add(PhotoSpot(item.optString("id"), name, item.optString("location"), uri))
            }
        }
    }

    private fun removeLegacy(id: String) {
        val json = JSONArray()
        legacySpots().filterNot { it.id == id }.forEach { spot ->
            json.put(JSONObject().apply {
                put("id", spot.id)
                put("name", spot.name)
                put("location", spot.location)
                put("referenceUri", spot.referenceUri.toString())
            })
        }
        preferences.edit().putString("items", json.toString()).apply()
    }
}

/** 앱 안(assets/photospots)에 넣은 사진 주소의 앞부분. 이미지 라이브러리(Coil)가 그대로 읽는 형식이다. */
const val BUNDLED_PHOTO_PREFIX = "file:///android_asset/photospots/"

private val BUNDLED_PHOTO_NAME = Regex("[A-Za-z0-9_-]+\\.(jpg|jpeg|png|webp)")

/** 앱 안 사진 주소면 assets/photospots 안의 파일 이름, 아니면 null. 다른 폴더로 빠져나가는 이름은 받지 않는다. */
fun bundledPhotoName(url: String): String? {
    if (!url.startsWith(BUNDLED_PHOTO_PREFIX)) return null
    return url.removePrefix(BUNDLED_PHOTO_PREFIX).takeIf { BUNDLED_PHOTO_NAME.matches(it) }
}

/** 팀원 모두에게 보이는 포토스팟 사진 주소인지: HTTPS 주소이거나 앱 안에 넣은 사진 */
fun isSharedPhotoAddress(url: String): Boolean = url.startsWith("https://") || bundledPhotoName(url) != null
