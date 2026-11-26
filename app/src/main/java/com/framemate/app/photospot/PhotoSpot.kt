package com.framemate.app.photospot

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PhotoSpot(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val location: String,
    val referenceUri: Uri,
)

/** Local MVP storage, behind a small API that can later be replaced by Firestore. */
class PhotoSpotRepository(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<PhotoSpot> {
        val json = runCatching { JSONArray(preferences.getString(KEY_SPOTS, "[]")) }.getOrNull()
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

    fun save(spot: PhotoSpot) {
        val spots = getAll().filterNot { it.id == spot.id } + spot
        preferences.edit().putString(KEY_SPOTS, JSONArray().apply {
            spots.forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("location", item.location)
                    put("referenceUri", item.referenceUri.toString())
                })
            }
        }.toString()).apply()
    }

    fun delete(id: String) {
        val spots = getAll().filterNot { it.id == id }
        preferences.edit().putString(KEY_SPOTS, JSONArray().apply {
            spots.forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("location", item.location)
                    put("referenceUri", item.referenceUri.toString())
                })
            }
        }.toString()).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "photo_spots"
        const val KEY_SPOTS = "items"
    }
}
