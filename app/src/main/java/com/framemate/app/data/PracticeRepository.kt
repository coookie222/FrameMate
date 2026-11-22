package com.framemate.app.data

import android.content.Context
import androidx.core.content.edit
import com.framemate.app.learn.CheckKind
import com.framemate.app.learn.Coaching
import com.framemate.app.learn.LearningGoal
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
 * 학습 촬영 기록 저장소.
 *
 * 지금은 기기 안(SharedPreferences)에만 저장한다.
 * TODO(김승완): Firebase Firestore 연동 시 같은 메서드로 사용자별 기록을 저장하도록 교체.
 */
class PracticeRepository(context: Context) {

    private val prefs = context.getSharedPreferences("practice_records", Context.MODE_PRIVATE)
    private val _records = MutableStateFlow(load())

    /** 오래된 것 → 최신 순 */
    val records: StateFlow<List<PracticeRecord>> = _records.asStateFlow()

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
        update(_records.value + record)
        return record
    }

    fun find(id: Long): PracticeRecord? = _records.value.firstOrNull { it.id == id }

    /** 같은 목표의 바로 이전 기록 (리포트의 "지난번보다 +16"). */
    fun previousOf(record: PracticeRecord): PracticeRecord? =
        _records.value.lastOrNull { it.goal == record.goal && it.createdAt < record.createdAt && it.score != null }

    fun markSaved(id: Long) {
        update(_records.value.map { if (it.id == id) it.copy(savedToGallery = true) else it })
    }

    fun clear() = update(emptyList())

    private fun update(list: List<PracticeRecord>) {
        _records.value = list
        prefs.edit { putString(KEY, JSONArray(list.map { it.toJson() }).toString()) }
    }

    private fun load(): List<PracticeRecord> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { runCatching { array.getJSONObject(it).toRecord() }.getOrNull() }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val KEY = "records_v1"
    }
}

/** 목표별 횟수·평균 (내 기록 화면). */
fun List<PracticeRecord>.statsByGoal(): List<GoalStats> = LearningGoal.entries.map { goal ->
    val scores = filter { it.goal == goal }.mapNotNull { it.score }
    GoalStats(goal, count { it.goal == goal }, scores.takeIf { it.isNotEmpty() }?.average()?.toInt())
}

fun List<PracticeRecord>.averageScore(): Int? =
    mapNotNull { it.score }.takeIf { it.isNotEmpty() }?.average()?.toInt()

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
