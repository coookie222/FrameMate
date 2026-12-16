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
    fun `머리 위 여백은 상단 바 아래 보이는 영역 기준으로 잰다`() {
        // 미리보기 맨 위 기준 34%, 상단 바가 9%를 가림 → 보이는 영역 기준 약 27% (목표 안)
        val box = SubjectBox(0.35f, 0.34f, 0.65f, 0.86f)
        val withBar = LearningCoach.evaluate(LearningGoal.PORTRAIT, box, topInset = 0.09f) as Coaching.Evaluated
        val headroom = withBar.checks.first { it.kind == CheckKind.HEADROOM }
        assertTrue(headroom.ok)
        assertEquals((0.34f - 0.09f) / 0.91f, headroom.value, 0.001f)
        // 상단 바를 고려하지 않으면 34%로 너무 비었다고 판단
        assertFalse(evaluated(LearningGoal.PORTRAIT, box).checks.first { it.kind == CheckKind.HEADROOM }.ok)
        // 정수리가 상단 바 뒤에 있으면 0%
        assertEquals(0f, LearningCoach.visibleHeadroom(0.05f, 0.09f), 0.0001f)
    }

    // ── 전신 사진 (#38) ──

    /** 좋은 예 1번(전봇대 옆)과 비슷한 전신: 눈 38%, 허리 62%, 발끝 99% */
    private fun fullBody(eye: Float? = 0.38f, hip: Float? = 0.62f, knee: Float? = 0.80f, feet: Float? = 0.985f) =
        SubjectBox(0.40f, 0.35f, 0.60f, feet ?: 0.95f, eyeY = eye, hipY = hip, kneeY = knee, feetY = feet)

    @Test
    fun `전신 - 발·눈·허리가 맞으면 성공하고 머리 위 여백과 크기는 보지 않는다`() {
        val result = evaluated(LearningGoal.PORTRAIT, fullBody())
        assertTrue(result.success)
        assertTrue(result.score >= 85)
        assertEquals(listOf(CheckKind.FEET, CheckKind.POSITION, CheckKind.EYE_LINE, CheckKind.HIP_LINE), result.checks.map { it.kind })
        assertEquals("전신이 잘 담겼어요", result.successTitle)
    }

    @Test
    fun `전신 - 발이 아래 끝에서 떠 있으면 다른 항목보다 먼저 발을 맞추게 한다`() {
        // 나쁜 예 4번과 비슷: 발 95%, 눈 27%(눈이 더 크게 벗어남)
        val result = evaluated(LearningGoal.PORTRAIT, fullBody(eye = 0.27f, hip = 0.45f, feet = 0.95f))
        assertEquals(CheckKind.FEET, result.primary?.kind)
        assertEquals("발이 화면 아래에서 떠 있어요", result.primary?.headline)
        assertTrue(result.score < 85)
    }

    @Test
    fun `전신 - 무릎은 보이는데 발이 안 보이면 발이 잘렸다고 안내`() {
        val result = evaluated(LearningGoal.PORTRAIT, fullBody(feet = null))
        val feet = result.checks.first { it.kind == CheckKind.FEET }
        assertFalse(feet.ok)
        assertEquals("잘림", feet.display)
        assertEquals(CheckKind.FEET, result.primary?.kind)
        assertEquals("발이 잘렸어요", result.primary?.headline)
    }

    @Test
    fun `전신 - 발이 맞은 뒤 눈이 위쪽 가로선보다 위면 뒤로 물러나게 한다`() {
        val result = evaluated(LearningGoal.PORTRAIT, fullBody(eye = 0.27f))
        assertEquals(CheckKind.EYE_LINE, result.primary?.kind)
        assertEquals("한두 걸음 뒤로 물러나 보세요.", result.primary?.advice)
    }

    @Test
    fun `전신 - 허리가 아래쪽 가로선보다 많이 아래면 휴대폰을 낮추라고 안내`() {
        val result = evaluated(LearningGoal.PORTRAIT, fullBody(hip = 0.78f))
        val hip = result.checks.first { it.kind == CheckKind.HIP_LINE }
        assertFalse(hip.ok)
        assertEquals("다리가 짧아 보여요", hip.headline)
    }

    @Test
    fun `전신 - 휴대폰을 아래로 많이 숙이면 세워서 찍으라고 안내`() {
        val tilted = LearningCoach.evaluate(LearningGoal.PORTRAIT, fullBody(), pitchDegrees = 25f) as Coaching.Evaluated
        val tilt = tilted.checks.first { it.kind == CheckKind.TILT }
        assertFalse(tilt.ok)
        assertEquals("25°", tilt.display)
        assertEquals(CheckKind.TILT, tilted.primary?.kind)
        // 15° 이하이거나 위로 젖힌 것은 통과
        val level = LearningCoach.evaluate(LearningGoal.PORTRAIT, fullBody(), pitchDegrees = -10f) as Coaching.Evaluated
        assertTrue(level.success)
        // 반신에서는 기울기를 보지 않음
        val half = LearningCoach.evaluate(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.12f, 0.65f, 0.64f), pitchDegrees = 30f) as Coaching.Evaluated
        assertTrue(half.checks.none { it.kind == CheckKind.TILT })
    }

    @Test
    fun `발과 무릎이 안 보이면 지금처럼 반신 기준`() {
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.12f, 0.65f, 0.64f, eyeY = 0.2f, hipY = 0.6f))
        assertEquals(listOf(CheckKind.SIZE, CheckKind.POSITION, CheckKind.HEADROOM), result.checks.map { it.kind })
    }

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
        // 머리 위 40% (목표 12–30%)
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.40f, 0.65f, 0.92f))
        assertEquals(CheckKind.HEADROOM, result.primary?.kind)
        assertEquals("40%", result.primary?.display)
        assertEquals("12–30%", result.primary?.target)
        assertEquals("머리 위가 너무 비어 있어요", result.primary?.headline)
        // 막대는 0~50% 눈금: 40% → 0.80, 목표 12–30% → 0.24..0.60
        assertEquals(0.80f, result.primary!!.barValue!!, 0.001f)
        assertEquals(0.24f, result.primary!!.barRange!!.start, 0.001f)
        assertEquals(0.60f, result.primary!!.barRange!!.endInclusive, 0.001f)
    }

    @Test
    fun `인물 중심 - 가장 크게 벗어난 항목 하나만 고르고 나머지는 남은 팁으로 센다`() {
        // 너무 작고(22%) 왼쪽에 치우침, 머리 위 여백은 정상
        val result = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.05f, 0.15f, 0.25f, 0.37f))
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
        val far = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.45f, 0.65f, 0.97f)).score
        val near = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.34f, 0.65f, 0.86f)).score
        val ok = evaluated(LearningGoal.PORTRAIT, SubjectBox(0.35f, 0.20f, 0.65f, 0.72f)).score
        assertTrue("$far < $near < $ok", far < near && near < ok)
    }

    @Test
    fun `풍경과 인물 - 인물이 크면 물러나라고 안내`() {
        val result = evaluated(LearningGoal.SCENERY, SubjectBox(0.3f, 0.1f, 0.7f, 0.9f))
        assertEquals(CheckKind.SCENE_RATIO, result.primary?.kind)
        assertEquals("배경이 잘 안 보여요", result.primary?.headline)
    }

    @Test
    fun `풍경과 인물 - 화면 높이 30~45% 인물은 통과`() {
        val result = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.50f, 0.55f, 0.88f))
        assertTrue(result.success)
    }

    @Test
    fun `풍경과 인물 - 인물 비율이 맞아도 수평이 기울면 수평부터 안내`() {
        val small = SubjectBox(0.45f, 0.50f, 0.55f, 0.88f)
        val tilted = LearningCoach.evaluate(LearningGoal.SCENERY, small, rollDegrees = 6f) as Coaching.Evaluated
        assertFalse(tilted.success)
        assertTrue(tilted.score <= 84)
        assertEquals(CheckKind.LEVEL, tilted.primary?.kind)
        assertTrue(tilted.primary!!.advice.contains("오른쪽"))
        val left = LearningCoach.evaluate(LearningGoal.SCENERY, small, rollDegrees = -6f) as Coaching.Evaluated
        assertTrue(left.primary!!.advice.contains("왼쪽"))
        // 2° 이내면 통과, 인물 비율 항목은 그대로 남아 있다
        val level = LearningCoach.evaluate(LearningGoal.SCENERY, small, rollDegrees = 1.5f) as Coaching.Evaluated
        assertTrue(level.success)
        assertEquals(listOf(CheckKind.SCENE_RATIO, CheckKind.LEVEL), level.checks.map { it.kind })
    }

    @Test
    fun `풍경과 인물 - 인물이 30%보다 작으면 다가가라고 안내`() {
        val result = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.60f, 0.55f, 0.85f))
        assertEquals(CheckKind.SCENE_RATIO, result.primary?.kind)
        assertEquals("인물이 배경에 묻혀요", result.primary?.headline)
    }

    @Test
    fun `풍경과 인물 - 발 아래가 길게 비면 안내, 다리가 잘리면 상관없다`() {
        // 발이 보이고 발 아래가 17% 비어 있음
        val floating = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.45f, 0.55f, 0.83f, feetY = 0.83f))
        assertEquals(CheckKind.GROUND, floating.primary?.kind)
        assertFalse(floating.success)
        // 발이 화면 아래 끝 가까이 (여백 3%)
        val grounded = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.59f, 0.55f, 0.97f, feetY = 0.97f))
        assertTrue(grounded.success)
        // 무릎까지만 보이고 발은 잘림 → 발밑 항목 없음
        val cut = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.61f, 0.55f, 0.99f, kneeY = 0.95f))
        assertTrue(cut.checks.none { it.kind == CheckKind.GROUND })
        assertTrue(cut.success)
    }

    @Test
    fun `풍경과 인물 - 수평 센서가 없으면 인물 비율만 본다`() {
        val result = evaluated(LearningGoal.SCENERY, SubjectBox(0.45f, 0.50f, 0.55f, 0.88f))
        assertEquals(listOf(CheckKind.SCENE_RATIO), result.checks.map { it.kind })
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
        val first = evaluated(LearningGoal.PORTRAIT, SubjectBox(.35f,.40f,.65f,.92f))
        // 너무 작고(22%) 머리 위도 좁음(8%) → 크기가 더 크게 벗어나 새 항목은 크기
        val next = evaluated(LearningGoal.PORTRAIT, SubjectBox(.4f,.08f,.6f,.30f))
        assertEquals(CheckKind.HEADROOM, first.primary?.kind)
        assertEquals(CheckKind.SIZE, next.primary?.kind)
        stabilizer.update(first, 0)
        val held = stabilizer.update(next, 100) as Coaching.Evaluated
        assertEquals(CheckKind.HEADROOM, held.primary?.kind)
        assertEquals(next.score, held.score)
        assertEquals(next.checks, held.checks)
        assertEquals(.08f, held.primary!!.value, .001f)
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
        val slightlyTooHigh = evaluated(LearningGoal.PORTRAIT, SubjectBox(.35f,.301f,.65f,.821f))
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
