package com.framemate.app.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.framemate.app.learn.CheckKind
import com.framemate.app.learn.Coaching
import com.framemate.app.learn.LearningGoal
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** 리포트에 남길 항목 하나 (촬영 순간의 값). */
data class RecordedCheck(
    val kind: CheckKind,
    val ok: Boolean,
    val value: Float,
    val display: String,
    val target: String,
)

/** 학습 모드 촬영 기록 1건. */
data class PracticeRecord(
    val id: Long,
    val goal: LearningGoal,
    /** 인물을 못 찾은 채 찍었으면 null */
    val score: Int?,
    val checks: List<RecordedCheck>,
    /** 촬영 순간 "지금 고칠 한 가지" */
    val primaryKind: CheckKind?,
    /** 앱 내부 저장소의 사진 파일 경로 */
    val photoPath: String,
    val savedToGallery: Boolean = false,
    val createdAt: Long = id,
)

data class GoalStats(val goal: LearningGoal, val count: Int, val average: Int?)

/**
 * 학습 촬영 기록 저장소 (로그인한 사용자별).
 *
 * - 원본: Firestore `users/{uid}/practiceRecords/{id}` 문서에 기록 메타데이터를 저장하고 실시간으로 받는다.
 * - 사진 파일은 Storage에 올리지 않고 이 기기 안에만 둔다 (포토스팟과 같은 정책). 문서에는 [PracticeRecord.photoPath]만 남아서
 *   다른 기기에서는 파일이 없을 수 있다. 화면은 파일이 없으면 기본 배경만 그린다.
 * - 로컬 캐시: 사용자별 SharedPreferences. 오프라인이거나 Firestore가 실패해도 [add]·[markSaved] 결과가 바로 화면에 반영된다.
 * - 로그인 기능 전에 기기에 쌓인 기록(사용자 구분 없음)은 처음 로그인한 사용자 캐시로 옮기고, 서버 스냅샷을 받을 때 Firestore로 올린다.
 *
 * [start]로 실시간 구독을 시작하고, 돌려받은 [ListenerRegistration]은 화면이 사라질 때 remove 해야 한다.
 */
class PracticeRepository(context: Context, private val userId: String) {

    private val prefs = context.getSharedPreferences("practice_records_$userId", Context.MODE_PRIVATE)
    private val legacyPrefs = context.getSharedPreferences("practice_records", Context.MODE_PRIVATE)
    private val collection by lazy {
        FirebaseFirestore.getInstance().collection("users").document(userId).collection("practiceRecords")
    }
    private val _records = MutableStateFlow(migrateLegacy(load()))

    /** 오래된 것 → 최신 순 */
    val records: StateFlow<List<PracticeRecord>> = _records.asStateFlow()

    /** Firestore 실시간 구독. 서버 기준 스냅샷에 없는 로컬 기록(오프라인 중 실패·이전 기기 기록)은 다시 올린다. */
    fun start(): ListenerRegistration = collection.addSnapshotListener { snapshot, error ->
        if (error != null) {
            Log.w(TAG, "학습 기록을 불러오지 못해 기기 캐시를 보여 줍니다.", error)
            return@addSnapshotListener
        }
        if (snapshot == null) return@addSnapshotListener
        val remote = snapshot.documents.mapNotNull { doc ->
            doc.data?.let { practiceRecordFromFirestore(doc.id, it) }
        }
        val merged = mergeRecords(remote = remote, local = _records.value)
        updateLocal(merged)
        if (!snapshot.metadata.isFromCache) {
            val remoteIds = remote.mapTo(mutableSetOf()) { it.id }
            merged.filterNot { it.id in remoteIds }.forEach(::upload)
        }
    }

    fun add(goal: LearningGoal, coaching: Coaching, photoPath: String, now: Long = System.currentTimeMillis()): PracticeRecord {
        val evaluated = coaching as? Coaching.Evaluated
        val record = PracticeRecord(
            id = now,
            goal = goal,
            score = evaluated?.score,
            checks = evaluated?.checks.orEmpty().map {
                RecordedCheck(it.kind, it.ok, it.value, it.display, it.target)
            },
            primaryKind = evaluated?.primary?.kind,
            photoPath = photoPath,
        )
        updateLocal(_records.value + record)
        upload(record)
        return record
    }

    fun find(id: Long): PracticeRecord? = _records.value.firstOrNull { it.id == id }

    /** 같은 목표의 바로 이전 기록 (리포트의 "지난번보다 +16"). */
    fun previousOf(record: PracticeRecord): PracticeRecord? =
        _records.value.lastOrNull { it.goal == record.goal && it.createdAt < record.createdAt && it.score != null }

    fun markSaved(id: Long) {
        updateLocal(_records.value.map { if (it.id == id) it.copy(savedToGallery = true) else it })
        collection.document(id.toString()).update("savedToGallery", true)
            .addOnFailureListener { find(id)?.let(::upload) }
    }

    /**
     * 이 기기의 캐시만 비운다. Firestore 원본은 지우지 않아서 구독 중이면 다음 스냅샷에 다시 채워진다.
     * (지금 호출하는 곳은 없다. 기록 삭제 기능이 생기면 Firestore 문서 삭제를 따로 만든다.)
     */
    fun clear() = updateLocal(emptyList())

    private fun upload(record: PracticeRecord) {
        collection.document(record.id.toString()).set(record.toFirestore())
            .addOnFailureListener { Log.w(TAG, "학습 기록 ${record.id}을 Firestore에 저장하지 못했어요.", it) }
    }

    private fun updateLocal(list: List<PracticeRecord>) {
        _records.value = list
        prefs.edit { putString(KEY, list.toJsonString()) }
    }

    private fun load(): List<PracticeRecord> = parsePracticeRecords(prefs.getString(KEY, null))

    /** 사용자 구분 없이 저장되던 예전 기록을 이 사용자 캐시로 한 번 옮긴다. 다른 계정에는 다시 보이지 않는다. */
    private fun migrateLegacy(current: List<PracticeRecord>): List<PracticeRecord> {
        if (!legacyPrefs.contains(KEY)) return current
        val legacy = parsePracticeRecords(legacyPrefs.getString(KEY, null))
        val merged = mergeRecords(remote = current, local = legacy)
        prefs.edit { putString(KEY, merged.toJsonString()) }
        legacyPrefs.edit { remove(KEY) }
        return merged
    }

    private companion object {
        const val KEY = "records_v1"
        const val TAG = "PracticeRepository"
    }
}

/**
 * 같은 id면 서버(remote) 값을 쓰되 "갤러리에 저장됨"은 한쪽이라도 true면 유지하고,
 * 서버에 아직 없는 로컬 기록은 남긴다. 결과는 오래된 것 → 최신 순.
 */
internal fun mergeRecords(remote: List<PracticeRecord>, local: List<PracticeRecord>): List<PracticeRecord> {
    val localById = local.associateBy { it.id }
    val fromRemote = remote.map { r ->
        if (localById[r.id]?.savedToGallery == true && !r.savedToGallery) r.copy(savedToGallery = true) else r
    }
    val remoteIds = remote.mapTo(mutableSetOf()) { it.id }
    return (fromRemote + local.filterNot { it.id in remoteIds }).sortedWith(compareBy({ it.createdAt }, { it.id }))
}

/** 목표별 횟수·평균 (내 기록 화면). */
fun List<PracticeRecord>.statsByGoal(): List<GoalStats> = LearningGoal.entries.map { goal ->
    val scores = filter { it.goal == goal }.mapNotNull { it.score }
    GoalStats(goal, count { it.goal == goal }, scores.takeIf { it.isNotEmpty() }?.average()?.toInt())
}

fun List<PracticeRecord>.averageScore(): Int? =
    mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.average()?.toInt()

internal fun List<PracticeRecord>.toJsonString(): String = JSONArray(map { it.toJson() }).toString()

/** 깨진 항목은 건너뛰고 읽을 수 있는 기록만 돌려준다. */
internal fun parsePracticeRecords(raw: String?): List<PracticeRecord> {
    if (raw == null) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { runCatching { array.getJSONObject(it).toRecord() }.getOrNull() }
    }.getOrDefault(emptyList())
}

private fun PracticeRecord.toJson() = JSONObject().apply {
    put("id", id)
    put("goal", goal.name)
    score?.let { put("score", it) }
    put("checks", JSONArray(checks.map {
        JSONObject()
            .put("kind", it.kind.name)
            .put("ok", it.ok)
            .put("value", it.value.toDouble())
            .put("display", it.display)
            .put("target", it.target)
    }))
    primaryKind?.let { put("primary", it.name) }
    put("photo", photoPath)
    put("saved", savedToGallery)
    put("createdAt", createdAt)
}

private fun JSONObject.toRecord(): PracticeRecord {
    val checks = getJSONArray("checks")
    return PracticeRecord(
        id = getLong("id"),
        goal = LearningGoal.valueOf(getString("goal")),
        score = if (has("score")) getInt("score") else null,
        checks = (0 until checks.length()).map {
            val c = checks.getJSONObject(it)
            RecordedCheck(
                kind = CheckKind.valueOf(c.getString("kind")),
                ok = c.getBoolean("ok"),
                value = c.getDouble("value").toFloat(),
                display = c.getString("display"),
                target = c.getString("target"),
            )
        },
        primaryKind = optString("primary").takeIf { it.isNotEmpty() }?.let { CheckKind.valueOf(it) },
        photoPath = getString("photo"),
        savedToGallery = optBoolean("saved"),
        createdAt = optLong("createdAt", getLong("id")),
    )
}

/** Firestore 문서 필드. 문서 id가 기록 id라서 따로 넣지 않는다. */
internal fun PracticeRecord.toFirestore(): Map<String, Any?> = mapOf(
    "goal" to goal.name,
    "score" to score,
    "checks" to checks.map {
        mapOf(
            "kind" to it.kind.name,
            "ok" to it.ok,
            "value" to it.value.toDouble(),
            "display" to it.display,
            "target" to it.target,
        )
    },
    "primaryKind" to primaryKind?.name,
    "photoPath" to photoPath,
    "savedToGallery" to savedToGallery,
    "createdAt" to createdAt,
)

/** 읽을 수 없는 문서(필수 값 없음·모르는 목표)는 null. 숫자는 Firestore에서 Long/Double로 오므로 Number로 받는다. */
internal fun practiceRecordFromFirestore(docId: String, data: Map<String, Any?>): PracticeRecord? = runCatching {
    val id = docId.toLong()
    PracticeRecord(
        id = id,
        goal = LearningGoal.valueOf(data["goal"] as String),
        score = (data["score"] as? Number)?.toInt(),
        checks = (data["checks"] as? List<*>).orEmpty().mapNotNull { item ->
            val c = item as? Map<*, *> ?: return@mapNotNull null
            runCatching {
                RecordedCheck(
                    kind = CheckKind.valueOf(c["kind"] as String),
                    ok = c["ok"] as Boolean,
                    value = (c["value"] as Number).toFloat(),
                    display = c["display"] as? String ?: "",
                    target = c["target"] as? String ?: "",
                )
            }.getOrNull()
        },
        primaryKind = (data["primaryKind"] as? String)?.let { runCatching { CheckKind.valueOf(it) }.getOrNull() },
        photoPath = data["photoPath"] as? String ?: "",
        savedToGallery = data["savedToGallery"] as? Boolean ?: false,
        createdAt = (data["createdAt"] as? Number)?.toLong() ?: id,
    )
}.getOrNull()
