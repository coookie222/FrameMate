package com.framemate.app.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningCoachTest {

    private fun evaluated(goal: LearningGoal, box: SubjectBox) =
        LearningCoach.evaluate(goal, box) as Coaching.Evaluated

    @Test
    fun `인물이 없으면 탐색 상태`() {
        assertSame(Coaching.Searching, LearningCoach.evaluate(LearningGoal.PORTRAIT, null))
    }

    @Test
    fun `인물 중심 - 모든 기준을 맞추면 성공`() {
        // 가운데, 머리 위 12%, 키 52%
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.12f, 0.65f, 0.64f))
        assertTrue(result.success)
        assertTrue(result.score >= 85)
        assertEquals(listOf(CheckKind.SIZE, CheckKind.POSITION, CheckKind.HEADROOM), result.checks.map { it.kind })
    }

    @Test
    fun `인물 중심 - 머리 위가 비면 머리 위 여백을 고치라고 한다`() {
        // 디자인 L05 상황: 머리 위 28%
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.28f, 0.65f, 0.80f))
        assertEquals(CheckKind.HEADROOM, result.primary?.kind)
        assertEquals("28%", result.primary?.display)
        assertEquals("8–15%", result.primary?.target)
        assertEquals("머리 위가 너무 비어 있어요", result.primary?.headline)
        // 막대는 0~50% 눈금: 28% → 0.56, 목표 8–15% → 0.16..0.30
        assertEquals(0.56f, result.primary!!.barValue!!, 0.001f)
        assertEquals(0.16f, result.primary!!.barRange!!.start, 0.001f)
        assertEquals(0.30f, result.primary!!.barRange!!.endInclusive, 0.001f)
    }

    @Test
    fun `인물 중심 - 가장 크게 벗어난 항목 하나만 고르고 나머지는 남은 팁으로 센다`() {
        // 너무 작고(22%) 왼쪽에 치우침, 머리 위 여백은 정상
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.05f, 0.10f, 0.25f, 0.32f))
        assertEquals(2, result.checks.count { !it.ok })
        assertEquals(1, result.remainingTips)
        assertEquals(CheckKind.SIZE, result.primary?.kind)
        assertEquals("한두 걸음 가까이 가 보세요.", result.primary?.advice)
    }

    @Test
    fun `인물 중심 - 인물이 왼쪽이면 카메라를 왼쪽으로 돌리라고 안내`() {
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.05f, 0.12f, 0.35f, 0.64f))
        val position = result.checks.first { it.kind == CheckKind.POSITION }
        assertFalse(position.ok)
        assertEquals("왼쪽", position.display)
        assertTrue(position.advice.startsWith("카메라를 왼쪽으로"))
    }

    @Test
    fun `점수는 맞춰 갈수록 오른다`() {
        val far = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.40f, 0.65f, 0.92f)).score
        val near = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.20f, 0.65f, 0.72f)).score
        val ok = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.12f, 0.65f, 0.64f)).score
        assertTrue("$far < $near < $ok", far < near && near < ok)
    }

    @Test
    fun `풍경과 인물 - 인물이 크면 물러나라고 안내`() {
        val result = evaluated(LearningGoal.SCENERY, SubjectBox(0.3f, 0.1f, 0.7f, 0.9f))
        assertEquals(CheckKind.SCENE_RATIO, result.primary?.kind)
        assertEquals("배경이 잘 안 보여요", result.primary?.headline)
    }

    @Test
    fun `풍경과 인물 - 작은 인물은 통과`() {
        val result = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.55f, 0.55f, 0.83f))
        assertTrue(result.success)
    }

    @Test
    fun `삼분할 - 오른쪽 선 위에 있으면 성공 문구에 오른쪽 선과 왼쪽 빈 공간`() {
        val result = evaluated(LearningGoal.THIRDS, SubjectBox(0.60f, 0.30f, 0.733f, 0.71f))
        assertTrue(result.success)
        assertEquals("오른쪽 선에 딱 맞았어요", result.successTitle)
        assertTrue(result.successBody.contains("왼쪽 빈 공간"))
    }

    @Test
    fun `삼분할 - 가운데 인물은 선에 맞추라고 안내`() {
        val result = evaluated(LearningGoal.THIRDS, SubjectBox(0.45f, 0.3f, 0.60f, 0.7f))
        assertEquals(CheckKind.THIRDS_LINE, result.primary?.kind)
        assertEquals(2f / 3, LearningCoach.nearestThirdsLine(SubjectBox(0.45f, 0.3f, 0.60f, 0.7f)), 0.001f)
    }

    @Test
    fun `안정화는 항목만 유지하고 현재 점수와 측정값은 즉시 반영`() {
        val stabilizer = CoachingStabilizer(holdMs = 700)
        val first = evaluated(LearningGoal.PORTRAIT, SubjectBox(.35f,.28f,.65f,.80f))
        val next = evaluated(LearningGoal.PORTRAIT, SubjectBox(.4f,.18f,.6f,.40f))
        assertEquals(CheckKind.HEADROOM, first.primary?.kind)
        assertEquals(CheckKind.SIZE, next.primary?.kind)
        stabilizer.update(first, 0)
        val held = stabilizer.update(next, 100) as Coaching.Evaluated
        assertEquals(CheckKind.HEADROOM, held.primary?.kind)
        assertEquals(next.score, held.score)
        assertEquals(next.checks, held.checks)
        assertEquals(.18f, held.primary!!.value, .001f)
        assertEquals(CheckKind.SIZE, (stabilizer.update(next, 800) as Coaching.Evaluated).primary?.kind)
    }

    @Test
    fun `인식 실패와 성공 취소는 이전 고득점을 유지하지 않는다`() {
        val stabilizer = CoachingStabilizer()
        val ok = evaluated(LearningGoal.PORTRAIT, SubjectBox(.35f,.12f,.65f,.64f))
        val bad = evaluated(LearningGoal.PORTRAIT, SubjectBox(.05f,.12f,.35f,.64f))
        stabilizer.update(ok, 0)
        assertEquals(bad, stabilizer.update(bad, 10))
        assertSame(Coaching.Searching, stabilizer.update(Coaching.Searching, 20))
        assertEquals(ok, stabilizer.update(ok, 30))
    }

    @Test
    fun `손끝 대신 별도 머리 여백을 평가한다`() {
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(.35f,.02f,.65f,.54f,headroom=.12f))
        val headroom = result.checks.single { it.kind == CheckKind.HEADROOM }
        assertTrue(headroom.ok)
        assertEquals(.12f,headroom.value,.0001f)
    }

    @Test
    fun `체크리스트가 실패하면 성공 점수에 도달하지 않는다`() {
        for (x in listOf(.1f,.3f,.42f,.5f,.58f,.7f,.9f)) {
            val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(x-.05f,.12f,x+.05f,.64f))
            assertEquals(result.success, result.score >= 85)
        }
        val slightlyTooHigh = evaluated(LearningGoal.PORTRAIT, SubjectBox(.35f,.151f,.65f,.671f))
        assertFalse(slightlyTooHigh.success)
        assertTrue(slightlyTooHigh.score < 85)
    }

    @Test
    fun `삼분할 점수는 세로 위치나 시선 추정에 의존하지 않는다`() {
        val goal = LearningGoal.THIRDS
        val upper = evaluated(goal, SubjectBox(.60f,.02f,.733f,.30f))
        val lower = evaluated(goal, SubjectBox(.60f,.70f,.733f,.98f))
        assertEquals(upper.score, lower.score)
        assertEquals(listOf(CheckKind.THIRDS_LINE), upper.checks.map { it.kind })
        assertFalse(goal.kinds.contains(CheckKind.LEAD_ROOM))
    }

    @Test
    fun `비정상 좌표와 크기가 없는 영역은 점수를 만들지 않는다`() {
        for (box in listOf(
            SubjectBox(Float.NaN,.1f,.6f,.7f),
            SubjectBox(.5f,.1f,.4f,.7f),
            SubjectBox(.3f,.1f,.6f,.7f,headroom=Float.POSITIVE_INFINITY),
            SubjectBox(-.5f,.1f,-.1f,.7f),
            SubjectBox(.3f,.1f,.6f,.7f,headroom=.8f),
        )) assertSame(Coaching.Searching, LearningCoach.evaluate(LearningGoal.PORTRAIT,box))
    }

    @Test
    fun `조사 - 받침에 따라 으로와 로, 이와 가`() {
        assertEquals("인물 중심으로", withRo("인물 중심"))
        assertEquals("풍경 + 인물로", withRo("풍경 + 인물"))
        assertEquals("삼분할 구도로", withRo("삼분할 구도"))
        assertEquals("인물 크기가", withIGa("인물 크기"))
        assertEquals("머리 위 여백이", withIGa("머리 위 여백"))
    }

    @Test
    fun `성공이면 고칠 항목이 없다`() {
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.12f, 0.65f, 0.64f))
        assertNull(result.primary)
        assertEquals(0, result.remainingTips)
    }

    @Test
    fun `삼분할선에 가까워질수록 점수가 높고 선 위는 100점`() {
        val x = 1f / 3
        val scores = listOf(.08f,.04f,.02f,0f).map { offset ->
            evaluated(LearningGoal.THIRDS, SubjectBox(x+offset-.05f,.2f,x+offset+.05f,.7f)).score
        }
        assertEquals(scores.sorted(), scores)
        assertEquals(100,scores.last())
    }
}
