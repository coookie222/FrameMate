package com.framemate.app.learn

import com.framemate.app.analysis.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnCardWriterTest {

    private fun card(goal: LearningGoal, s: SubjectBox) =
        LearnCardWriter.write(LearningCoach.evaluate(goal, s), s)

    @Test fun searching() {
        val c = LearnCardWriter.write(Coaching.Searching, null)
        assertEquals("인물을 찾고 있어요", c.title)
        assertTrue(c.checks.isEmpty())
    }

    @Test fun portraitTooSmallTellsToStepCloser() {
        // 높이 20% (목표 45–60%), 가운데, 머리 위 여백 10%
        val c = card(LearningGoal.PORTRAIT, SubjectBox(0.45f, 0.10f, 0.55f, 0.30f, headroom = 0.10f))
        assertEquals(Direction.CLOSER, c.direction)
        assertTrue(c.title, c.title.endsWith("다가가 보세요"))
        assertEquals(3, c.checks.size)
    }

    @Test fun portraitLeftTellsToTurnCameraLeft() {
        // 크기·여백은 맞고 가로 중심 0.30 (가운데에서 20% 벗어남)
        val c = card(LearningGoal.PORTRAIT, SubjectBox(0.20f, 0.15f, 0.40f, 0.67f, headroom = 0.15f))
        assertEquals(Direction.LEFT, c.direction)
        assertEquals("카메라를 많이 왼쪽으로 돌려 보세요", c.title)
        assertEquals("가운데에서 20% 벗어났어요", c.detail)
    }

    @Test fun thirdsTurnsTowardLine() {
        // 중심 0.60, 가까운 선 2/3: 인물이 선보다 왼쪽이라 카메라를 왼쪽으로 (LearningCoach와 같은 방향)
        val c = card(LearningGoal.THIRDS, SubjectBox(0.55f, 0.30f, 0.65f, 0.80f))
        assertEquals(Direction.LEFT, c.direction)
        assertTrue(c.detail!!, c.detail!!.startsWith("오른쪽 삼분할선까지"))
    }

    @Test fun successIsGoodAndMatchesCoach() {
        val s = SubjectBox(0.40f, 0.15f, 0.60f, 0.67f, headroom = 0.15f)
        assertTrue(LearningCoach.evaluate(LearningGoal.PORTRAIT, s).let { it is Coaching.Evaluated && it.success })
        val eval = LearningCoach.evaluate(LearningGoal.PORTRAIT, s) as Coaching.Evaluated
        val c = LearnCardWriter.write(eval, s)
        assertEquals(eval.success, c.good)
        assertTrue(c.checks.all { it.ok } == eval.checks.all { it.ok })
    }
}
