package com.framemate.app.data

import com.framemate.app.learn.CheckKind
import com.framemate.app.learn.LearningGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// org.json은 안드로이드 구현이라 Robolectric으로 돌린다.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PracticeRecordSerializationTest {

    private val evaluated = PracticeRecord(
        id = 1_700_000_000_000L,
        goal = LearningGoal.PORTRAIT,
        score = 84,
        checks = listOf(
            RecordedCheck(CheckKind.HEADROOM, ok = true, value = 0.12f, display = "12%", target = "10~15%"),
            RecordedCheck(CheckKind.SIZE, ok = false, value = 0.3f, display = "30%", target = "40~60%"),
        ),
        primaryKind = CheckKind.SIZE,
        photoPath = "/data/user/0/com.framemate.app/files/practice_1.jpg",
        savedToGallery = true,
    )

    private val noPerson = PracticeRecord(
        id = 1_700_000_100_000L,
        goal = LearningGoal.PORTRAIT,
        score = null,
        checks = emptyList(),
        primaryKind = null,
        photoPath = "/data/user/0/com.framemate.app/files/practice_2.jpg",
    )

    @Test
    fun `기기 캐시 JSON은 저장한 그대로 다시 읽힌다`() {
        val restored = parsePracticeRecords(listOf(evaluated, noPerson).toJsonString())
        assertEquals(listOf(evaluated, noPerson), restored)
    }

    @Test
    fun `깨진 캐시는 빈 목록, 깨진 항목만 건너뛴다`() {
        assertEquals(emptyList<PracticeRecord>(), parsePracticeRecords(null))
        assertEquals(emptyList<PracticeRecord>(), parsePracticeRecords("not json"))
        val mixed = "[{\"id\":1,\"goal\":\"NOPE\"}," + listOf(evaluated).toJsonString().removePrefix("[")
        assertEquals(listOf(evaluated), parsePracticeRecords(mixed))
    }

    @Test
    fun `Firestore 문서 필드는 저장한 그대로 다시 읽힌다`() {
        listOf(evaluated, noPerson).forEach { record ->
            assertEquals(record, practiceRecordFromFirestore(record.id.toString(), record.toFirestore()))
        }
    }

    @Test
    fun `Firestore 숫자는 Long·Double로 와도 읽힌다`() {
        val data = evaluated.toFirestore().toMutableMap().apply {
            put("score", 84L)
            put("createdAt", evaluated.createdAt.toDouble())
        }
        val restored = practiceRecordFromFirestore(evaluated.id.toString(), data)
        assertEquals(84, restored?.score)
        assertEquals(evaluated.createdAt, restored?.createdAt)
    }

    @Test
    fun `읽을 수 없는 Firestore 문서는 null`() {
        assertNull(practiceRecordFromFirestore("abc", evaluated.toFirestore()))
        assertNull(practiceRecordFromFirestore("1", evaluated.toFirestore() + ("goal" to "UNKNOWN")))
        assertNull(practiceRecordFromFirestore("1", emptyMap()))
    }

    @Test
    fun `합칠 때 같은 id는 서버 값, 서버에 없는 로컬 기록은 남고 시간순`() {
        val remoteEdited = evaluated.copy(score = 90, savedToGallery = false)
        val merged = mergeRecords(remote = listOf(noPerson, remoteEdited), local = listOf(evaluated))
        assertEquals(listOf(evaluated.id, noPerson.id), merged.map { it.id })
        assertEquals(90, merged.first().score)
        // 갤러리 저장 표시는 한쪽이라도 true면 유지
        assertTrue(merged.first().savedToGallery)

        val localOnly = noPerson.copy(id = 1_600_000_000_000L, createdAt = 1_600_000_000_000L)
        assertEquals(listOf(localOnly, evaluated), mergeRecords(remote = listOf(evaluated), local = listOf(localOnly)))
    }
}
