package com.framemate.app.travel

import com.framemate.app.analysis.Direction
import com.framemate.app.analysis.PersonFrame
import com.framemate.app.analysis.SceneCheck
import com.framemate.app.analysis.Shoulders
import com.framemate.app.analysis.TravelMode
import com.framemate.app.analysis.UpperBody
import com.framemate.app.analysis.upperBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SceneMatcherTest {
    /** 지평선, 탑, 건물, 창문, 길이 있는 가짜 풍경 (밝기 0~255) */
    private fun scenery(u: Float, v: Float): Float {
        var g = if (v > 0.55f) 90f else 180f
        if (u in 0.30f..0.38f && v in 0.15f..0.55f) g = 40f
        if (u in 0.55f..0.80f && v in 0.35f..0.55f) g = 120f
        if (u in 0.62f..0.70f && v in 0.40f..0.47f) g = 230f
        if (v > 0.70f && abs(u - 0.5f) < (v - 0.70f) * 0.8f) g = 60f
        return g
    }

    /** 참고 사진을 (dx, dy)만큼 밀고 [s]배 키워 보이는 화면 */
    private fun grid(dx: Float = 0f, dy: Float = 0f, s: Float = 1f, f: (Float, Float) -> Float = ::scenery): FloatArray {
        val w = SceneMatcher.W
        val h = SceneMatcher.H
        val out = FloatArray(w * h)
        for (y in 0 until h * 3) for (x in 0 until w * 3) {
            val u = (x + 0.5f) / (w * 3)
            val v = (y + 0.5f) / (h * 3)
            out[(y / 3) * w + x / 3] += f(0.5f + (u - 0.5f - dx) / s, 0.5f + (v - 0.5f - dy) / s) / 9f
        }
        return out
    }

    private fun align(dx: Float = 0f, dy: Float = 0f, s: Float = 1f) =
        SceneMatcher.align(SceneMatcher.edges(grid()), SceneMatcher.edges(grid(dx, dy, s)))

    @Test fun sameSceneIsCentered() {
        val a = align()!!
        assertEquals(0f, a.dx, 0.02f)
        assertEquals(0f, a.dy, 0.02f)
        assertEquals(1f, a.scale, 0.06f)
    }

    @Test fun findsShift() {
        val a = align(dx = 0.12f, dy = -0.06f)!!
        assertEquals(0.12f, a.dx, 0.04f)
        assertEquals(-0.06f, a.dy, 0.04f)
    }

    @Test fun findsLargerBackground() {
        val a = align(s = 1.15f)!!
        assertTrue("scale ${a.scale}", a.scale > 1.05f)
    }

    @Test fun plainWallIsNotMatched() {
        val ref = SceneMatcher.edges(grid())
        val wall = SceneMatcher.edges(grid { _, _ -> 128f })
        assertNull(SceneMatcher.align(ref, wall))
    }
}

class TravelScorerTest {
    private val matched = Alignment(0f, 0f, 1f, 0.9f)

    private fun eval(
        alignment: Alignment? = matched,
        roll: Float? = 0f,
        person: PersonFrame? = null,
        target: UpperBody? = null,
        blocks: Boolean = false,
    ) = TravelScorer.evaluate(true, alignment, roll, person, target, blocks, moveSubjectLeft = true)

    @Test fun alignedLandscapeWithoutPersonScoresHigh() {
        val s = eval()
        assertEquals(SceneCheck.Status.MATCHED, s.status)
        assertEquals(100, s.score)
    }

    @Test fun shiftedBackgroundIsBelowAutoCapture() {
        val s = eval(alignment = Alignment(0.2f, 0f, 1f, 0.9f))
        assertTrue("score ${s.score}", s.score!! < 85)
    }

    @Test fun tiltLowersScore() {
        assertTrue(eval(roll = 4f).score!! < 85)
        assertEquals(100, eval(roll = 0.5f).score)
    }

    @Test fun notFoundHasNoScore() {
        val s = eval(alignment = null)
        assertEquals(SceneCheck.Status.SEARCHING, s.status)
        assertNull(s.score)
    }

    @Test fun blockingPersonLowersScore() {
        val person = PersonFrame(0.4f, 0.3f, 0.6f, 0.8f)
        assertTrue(eval(person = person, blocks = true).score!! < eval(person = person).score!!)
    }

    @Test fun rollSignIsClockwisePositive() {
        // 시계 방향으로 기울이면 중력 센서 x가 음수가 된다
        assertTrue(TravelScorer.rollFromGravity(-1.7f, 9.66f)!! > 5f)
        assertTrue(TravelScorer.rollFromGravity(1.7f, 9.66f)!! < -5f)
        assertNull(TravelScorer.rollFromGravity(9.8f, 0f))
        assertNull(TravelScorer.rollFromGravity(0.1f, 0.2f))
    }
}

class SceneOcclusionTest {
    @Test fun personOnTowerBlocks() {
        // 왼쪽 가운데에만 윤곽선이 몰린 참고 사진
        val w = SceneMatcher.W
        val h = SceneMatcher.H
        val v = FloatArray(w * h) { 0.2f }
        for (y in 10 until 30) for (x in 10 until 15) v[y * w + x] = 3f // 탑: 인물 박스 오른쪽으로 삐져나옴
        val ref = EdgeMap(w, h, v)
        val align = Alignment(0f, 0f, 1f, 0.9f)
        val onTower = SceneOcclusion.check(ref, align, PersonFrame(0.2f, 0.2f, 0.4f, 0.65f), null)
        assertTrue(onTower.blocks)
        assertTrue(onTower.moveLeft) // 탑이 오른쪽으로 이어지니 왼쪽으로 비켜야 함
        val aside = SceneOcclusion.check(ref, align, PersonFrame(0.65f, 0.3f, 0.8f, 0.8f), null)
        assertFalse(aside.blocks)
    }
}

class TravelCoachingWriterTest {
    @Test fun backgroundToTheRightMeansTurnRight() {
        val c = TravelCoachingWriter.write(SceneCheck(SceneCheck.Status.MATCHED, 70, offsetX = 0.1f))
        assertEquals(Direction.RIGHT, c.direction)
        assertTrue(c.title.contains("오른쪽"))
        assertFalse(c.checks.first { it.label == "배경" }.ok)
    }

    @Test fun backgroundBiggerMeansStepBack() {
        val c = TravelCoachingWriter.write(SceneCheck(SceneCheck.Status.MATCHED, 80, scale = 1.2f))
        assertEquals(Direction.FARTHER, c.direction)
    }

    @Test fun tiltedRightRaisesRightSide() {
        val c = TravelCoachingWriter.write(SceneCheck(SceneCheck.Status.MATCHED, 80, rollDegrees = 5f))
        assertTrue(c.title.contains("오른쪽"))
        assertFalse(c.checks.first { it.label == "수평" }.ok)
    }

    @Test fun alignedSceneIsGood() {
        val c = TravelCoachingWriter.write(SceneCheck(SceneCheck.Status.MATCHED, 95, rollDegrees = 0.5f, personHeight = 0.4f))
        assertTrue(c.good)
        assertTrue(c.checks.all { it.ok })
    }

    @Test fun searchingHasNoChecks() {
        val c = TravelCoachingWriter.write(SceneCheck(SceneCheck.Status.SEARCHING))
        assertFalse(c.good)
        assertTrue(c.checks.isEmpty())
        assertNotNull(c.detail)
    }
}

class HorizonFinderTest {
    private fun twoTone(horizon: Float, tilt: Float = 0f): FloatArray {
        val w = SceneMatcher.W
        val h = SceneMatcher.H
        val out = FloatArray(w * h)
        for (y in 0 until h * 3) for (x in 0 until w * 3) {
            val u = (x + 0.5f) / (w * 3)
            val v = (y + 0.5f) / (h * 3)
            val line = horizon + (u - 0.5f) * tilt
            out[(y / 3) * w + x / 3] += (if (v < line) 200f else 70f) / 9f
        }
        return out
    }

    @Test fun findsHorizonNearUpperThird() {
        assertEquals(0.33f, HorizonFinder.find(twoTone(0.33f))!!, 0.03f)
    }

    @Test fun findsHorizonInMiddle() {
        assertEquals(0.5f, HorizonFinder.find(twoTone(0.5f))!!, 0.03f)
    }

    @Test fun plainOrVerticalOnlyHasNoHorizon() {
        val w = SceneMatcher.W
        assertNull(HorizonFinder.find(FloatArray(w * SceneMatcher.H) { 128f }))
        // 세로 기둥만 있는 화면
        assertNull(HorizonFinder.find(FloatArray(w * SceneMatcher.H) { i -> if (i % w in 10..13) 30f else 200f }))
    }
}

class DevicePitchTest {
    @Test fun uprightPhoneIsLevelAndTiltingTheCameraDownIsPositive() {
        assertEquals(0f, TravelScorer.pitchFromGravity(9.81f, 0f)!!, 0.01f)
        // 화면이 하늘 쪽으로 30° 젖혀짐 = 후면 카메라가 30° 아래를 봄
        val down = TravelScorer.pitchFromGravity(9.81f * 0.866f, 9.81f * 0.5f)!!
        assertEquals(30f, down, 0.1f)
        // 거의 눕히거나 뒤집으면 판단하지 않음
        assertNull(TravelScorer.pitchFromGravity(0.5f, 0.5f))
        assertNull(TravelScorer.pitchFromGravity(-9.0f, 1f))
    }
}

class TravelFreeTest {
    @Test fun horizonOnThirdWithoutPersonIsGood() {
        val s = TravelScorer.evaluateFree(rollDegrees = 0f, horizonY = 0.34f, person = null)
        assertEquals(SceneCheck.Status.FREE, s.status)
        assertTrue("score ${s.score}", s.score!! >= 85)
        assertTrue(TravelCoachingWriter.write(s).good)
    }

    @Test fun horizonInMiddleIsBelowAutoCapture() {
        val s = TravelScorer.evaluateFree(rollDegrees = 0f, horizonY = 0.5f, person = null)
        assertTrue("score ${s.score}", s.score!! < 85)
        val c = TravelCoachingWriter.write(s)
        assertFalse(c.good)
        assertFalse(c.checks.first { it.label == "지평선" }.ok)
    }

    @Test fun horizonThroughHeadIsFlagged() {
        // 머리 꼭대기 0.3, 키 0.5 → 머리·목 구간 0.3~0.425
        val person = PersonFrame(0.25f, 0.3f, 0.42f, 0.8f, headroom = 0.3f)
        val s = TravelScorer.evaluateFree(0f, 0.36f, person)
        assertTrue(s.horizonThroughHead)
        assertTrue(TravelCoachingWriter.write(s).title.contains("자세를 낮춰"))
    }

    @Test fun personOnThirdLineIsGood() {
        val person = PersonFrame(0.25f, 0.4f, 0.42f, 0.85f, headroom = 0.4f) // 가운데 x≈0.335
        val s = TravelScorer.evaluateFree(0f, 0.3f, person)
        assertFalse(s.horizonThroughHead)
        assertTrue(TravelCoachingWriter.write(s).good)
    }

    @Test fun centeredPersonIsToldToMoveToThird() {
        val person = PersonFrame(0.42f, 0.4f, 0.58f, 0.85f, headroom = 0.4f) // 가운데 x=0.5
        val c = TravelCoachingWriter.write(TravelScorer.evaluateFree(0f, null, person))
        assertFalse(c.good)
        assertTrue(c.detail!!.contains("3분의 1"))
    }

    @Test fun levelOnlyWithoutHorizonOrPersonHasNoScoreOrPraise() {
        // 도시 골목처럼 지평선도 인물도 안 잡히면 수평만 맞아도 점수·칭찬을 주지 않는다 (자동 촬영 방지)
        val s = TravelScorer.evaluateFree(rollDegrees = 0f, horizonY = null, person = null)
        assertNull(s.score)
        val c = TravelCoachingWriter.write(s)
        assertFalse(c.good)
        assertEquals("풍경이 넓게 보이도록 담아 보세요", c.title)
    }

    @Test fun nothingMeasurableHasNoScore() {
        val s = TravelScorer.evaluateFree(null, null, null)
        assertNull(s.score)
        assertFalse(TravelCoachingWriter.write(s).good)
    }
}

class SilhouetteTest {
    private val aspect = 1.5f
    private val matched = Alignment(0f, 0f, 1f, 0.9f)

    /** 머리 꼭대기 [crown], 어깨선 [shoulderY], 어깨 가운데 [cx]인 사람. [bottom]으로 상반신/전신 구도를 바꾼다 */
    private fun person(cx: Float, crown: Float, shoulderY: Float, bottom: Float, armSpan: Float = 0.1f) = PersonFrame(
        left = cx - armSpan, top = crown, right = cx + armSpan, bottom = bottom, headroom = crown,
        shoulders = Shoulders(cx, shoulderY, 0.15f),
    )

    @Test fun referencePersonIsUsedAsIs() {
        val ref = UpperBody(0.6f, 0.3f, 0.4f, 0.2f)
        assertEquals(ref, SilhouettePlanner.plan(ref, null, aspect))
    }

    @Test fun withoutReferenceUsesLeftThird() {
        assertEquals(1f / 3f, SilhouettePlanner.plan(null, null, aspect).centerX, 0.001f)
    }

    @Test fun avoidsSideWithLandmark() {
        // 왼쪽 3분의 1 선 근처에 탑이 있는 참고 사진 → 오른쪽에 세운다
        val w = SceneMatcher.W
        val h = SceneMatcher.H
        val v = FloatArray(w * h) { 0.2f }
        for (y in 0 until h) for (x in 8 until 14) v[y * w + x] = 3f
        val s = SilhouettePlanner.plan(null, EdgeMap(w, h, v), aspect)
        assertEquals(2f / 3f, s.centerX, 0.001f)
    }

    @Test fun movedStaysOnScreen() {
        val base = SilhouettePlanner.auto(1f / 3f, aspect)
        val m = SilhouettePlanner.moved(base, -5f, -5f)
        assertTrue(m.centerX - m.shoulderWidth / 2 >= -0.0001f)
        assertEquals(0f, m.crownY, 0.0001f)
        assertEquals(base.headToShoulder, m.headToShoulder, 0.0001f)
    }

    @Test fun upperBodyComesFromShoulders() {
        val u = person(0.4f, 0.3f, 0.38f, 0.9f).upperBody()!!
        assertEquals(0.4f, u.centerX, 0.0001f)
        assertEquals(0.08f, u.headToShoulder, 0.0001f)
        assertNull(PersonFrame(0.3f, 0.3f, 0.5f, 0.9f).upperBody())
    }

    @Test fun missingPersonIsAskedToStand() {
        val target = UpperBody(0.33f, 0.45f, 0.52f, 0.15f)
        val s = TravelScorer.evaluate(true, matched, 0f, null, target, false, false, requirePerson = true)
        assertTrue(s.personMissing)
        assertTrue("score ${s.score}", s.score!! < 85)
        assertEquals("실루엣 자리에 서 주세요", TravelCoachingWriter.write(s).title)
    }

    @Test fun upperBodyMatchIsGoodForHalfAndFullBodyShots() {
        val target = UpperBody(0.33f, 0.45f, 0.52f, 0.15f)
        // 같은 머리·어깨, 하나는 상반신만(가슴까지), 하나는 전신(발까지), 팔 벌린 정도도 다름
        val half = person(0.33f, 0.45f, 0.52f, bottom = 0.62f)
        val full = person(0.33f, 0.45f, 0.52f, bottom = 0.95f, armSpan = 0.2f)
        for (p in listOf(half, full)) {
            val s = TravelScorer.evaluate(true, matched, 0f, p, target, false, false, requirePerson = true)
            assertEquals(1f, s.personScale!!, 0.001f)
            assertTrue("score ${s.score}", s.score!! >= 95)
            assertTrue(TravelCoachingWriter.write(s).good)
        }
    }

    @Test fun biggerUpperBodyIsToldToStepBack() {
        val target = UpperBody(0.33f, 0.45f, 0.52f, 0.15f)
        val big = person(0.33f, 0.45f, 0.55f, bottom = 0.95f) // 머리~어깨 0.10 (실루엣 0.07)
        val c = TravelCoachingWriter.write(TravelScorer.evaluate(true, matched, 0f, big, target, false, false, requirePerson = true))
        assertTrue(c.title, c.title.contains("뒤로"))
        assertTrue(c.detail!!.contains("상반신"))
    }

    @Test fun sidewaysOffsetIsToldToMove() {
        val target = UpperBody(0.33f, 0.45f, 0.52f, 0.15f)
        val off = person(0.5f, 0.45f, 0.52f, bottom = 0.9f)
        val c = TravelCoachingWriter.write(TravelScorer.evaluate(true, matched, 0f, off, target, false, false, requirePerson = true))
        assertTrue(c.title, c.title.contains("왼쪽"))
        assertTrue(c.detail!!.contains("실루엣 자리"))
    }

    @Test fun freeModeWithSilhouetteUsesSilhouette() {
        val target = UpperBody(0.66f, 0.45f, 0.52f, 0.15f)
        val s = TravelScorer.evaluateFree(0f, 0.3f, null, target, requirePerson = true, mode = TravelMode.WITH_PERSON)
        assertTrue(s.personMissing)
        assertEquals(target, s.silhouette)
        assertEquals("실루엣 자리에 서 주세요", TravelCoachingWriter.write(s).title)
    }
}

class PlacementTest {
    @Test fun samePhotoAspectKeepsPosition() {
        // 원본도 화면도 세로 2:3 → 자르지 않음
        val u = SilhouettePlanner.fromPlacement(PersonPlacement(0.3f, 0.6f, 0.15f), photoAspect = 1.5f, viewAspect = 1.5f)!!
        assertEquals(0.3f, u.centerX, 0.001f)
        assertEquals(0.6f, u.shoulderY, 0.001f)
        assertEquals(0.15f, u.shoulderWidth, 0.001f)
        assertTrue(u.crownY < u.shoulderY)
    }

    @Test fun widePhotoCropsSides() {
        // 정사각형 사진을 세로 2:3 화면에 → 좌우가 잘림 (가운데 2/3만 보임)
        val u = SilhouettePlanner.fromPlacement(PersonPlacement(0.5f, 0.5f, 0.2f), photoAspect = 1f, viewAspect = 1.5f)!!
        assertEquals(0.5f, u.centerX, 0.001f)
        assertEquals(0.5f, u.shoulderY, 0.001f)
        assertEquals(0.3f, u.shoulderWidth, 0.001f) // 잘린 너비 기준이라 1.5배
        // 잘린 왼쪽(원본 x < 1/6)에 선 사람은 화면 밖이라 자동 위치
        assertNull(SilhouettePlanner.fromPlacement(PersonPlacement(0.1f, 0.5f, 0.1f), 1f, 1.5f))
    }

    @Test fun tallPhotoCropsTopAndBottom() {
        // 세로 2:1 사진을 2:3 화면에 → 위아래가 잘림
        val u = SilhouettePlanner.fromPlacement(PersonPlacement(0.5f, 0.5f, 0.1f), photoAspect = 2f, viewAspect = 1.5f)!!
        assertEquals(0.5f, u.shoulderY, 0.001f)
        assertEquals(0.1f, u.shoulderWidth, 0.001f)
    }

    @Test fun placementWinsOverReferencePerson() {
        val fromSpot = UpperBody(0.7f, 0.4f, 0.48f, 0.15f)
        val inPhoto = UpperBody(0.3f, 0.4f, 0.48f, 0.15f)
        assertEquals(fromSpot, SilhouettePlanner.plan(inPhoto, null, 1.5f, placement = fromSpot))
    }
}

class SilhouetteScaleTest {
    private val base = UpperBody(0.5f, 0.4f, 0.48f, 0.2f)

    @Test fun scalingKeepsShoulderLine() {
        val big = SilhouettePlanner.scaled(base, 2f)
        assertEquals(0.48f, big.shoulderY, 0.0001f)
        assertEquals(0.16f, big.headToShoulder, 0.0001f)
        assertEquals(0.4f, big.shoulderWidth, 0.0001f)
    }

    @Test fun scaleIsLimited() {
        assertEquals(base.headToShoulder * SilhouettePlanner.MAX_SCALE, SilhouettePlanner.scaled(base, 10f).headToShoulder, 0.0001f)
        assertEquals(base.headToShoulder * SilhouettePlanner.MIN_SCALE, SilhouettePlanner.scaled(base, 0.1f).headToShoulder, 0.0001f)
    }

    @Test fun adjustedScalesThenMoves() {
        val a = SilhouettePlanner.adjusted(base, 1.5f, 0.1f, 0f)
        assertEquals(0.6f, a.centerX, 0.0001f)
        assertEquals(base.headToShoulder * 1.5f, a.headToShoulder, 0.0001f)
    }

    @Test fun biggerSilhouetteMeansPersonLooksSmaller() {
        // 실루엣을 키우면 같은 사람도 "작게 보인다"고 판단해야 한다
        val matched = Alignment(0f, 0f, 1f, 0.9f)
        val person = PersonFrame(0.4f, 0.4f, 0.6f, 0.9f, headroom = 0.4f, shoulders = Shoulders(0.5f, 0.48f, 0.2f))
        val target = SilhouettePlanner.adjusted(base, 1.5f, 0f, 0f)
        val s = TravelScorer.evaluate(true, matched, 0f, person, target, false, false, requirePerson = true)
        assertTrue(s.personScale!! < 0.87f)
        assertTrue(TravelCoachingWriter.write(s).title.contains("앞으로"))
    }
}
