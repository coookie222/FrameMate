package com.framemate.app.analysis

import org.junit.Assert.*
import org.junit.Test

class CompositionTest {
    private val target = PersonFrame(.3f,.2f,.7f,.8f)
    @Test fun identicalScores100() {
        assertEquals(100, CompositionScorer.evaluate(target,target,ShootingGoal.REFERENCE)!!.score)
    }
    @Test fun missingReferenceHasNoScore() {
        assertNull(CompositionScorer.evaluate(target,null,ShootingGoal.REFERENCE))
    }
    @Test fun shiftLowersScoreAndGivesCorrectDirection() {
        val shifted = PersonFrame(.1f,.2f,.5f,.8f)
        val result = CompositionScorer.evaluate(shifted,target,ShootingGoal.REFERENCE)!!
        assertTrue(result.score < 100)
        assertTrue(result.tip.message.contains("오른쪽"))
    }
    @Test fun smallerPersonNeedsApproach() {
        val result = CompositionScorer.evaluate(PersonFrame(.4f,.35f,.6f,.65f),target,ShootingGoal.REFERENCE)!!
        assertTrue(result.tip.message.contains("가까이"))
        assertTrue(result.score in 0..99)
    }
    @Test fun goalsWorkWithoutReference() {
        ShootingGoal.entries.filter { it != ShootingGoal.REFERENCE }.forEach {
            assertTrue(CompositionScorer.evaluate(target,null,it)!!.score in 0..100)
        }
    }
    @Test fun centerIgnoresSize() {
        assertEquals(100, CompositionScorer.evaluate(PersonFrame(.45f,.45f,.55f,.55f),null,ShootingGoal.CENTER)!!.score)
    }
    @Test fun thirdsAcceptsEitherSide() {
        for (x in listOf(1f/3,2f/3)) {
            assertEquals(100,CompositionScorer.evaluate(PersonFrame(x-.1f,.3f,x+.1f,.7f),null,ShootingGoal.THIRDS)!!.score)
        }
    }
    @Test fun smootherResetsAfterLoss() {
        val smoother=FrameSmoother()
        smoother.update(target)
        val next=PersonFrame(.1f,.1f,.2f,.4f)
        assertNotEquals(next,smoother.update(next))
        smoother.reset()
        assertEquals(next,smoother.update(next))
    }
    @Test(expected=IllegalArgumentException::class) fun invalidBoundsRejected() {
        PersonFrame(Float.NaN,0f,1f,1f)
    }

    @Test fun twentyPercentOffsetCannotTrigger85PointAutoCapture() {
        val offset = PersonFrame(.5f,.2f,.9f,.8f)
        assertEquals(58, CompositionScorer.evaluate(offset,null,ShootingGoal.CENTER)!!.score)
        assertEquals(77, CompositionScorer.evaluate(offset,target,ShootingGoal.REFERENCE)!!.score)
        val scenery = PersonFrame(.61f,.44f,.79f,.8f)
        assertTrue(CompositionScorer.evaluate(scenery,null,ShootingGoal.SCENERY)!!.score < 85)
    }
    @Test fun scoreFallsMonotonicallyAndStaysBounded() {
        val scores = listOf(0f,.05f,.1f,.2f,.3f).map { offset ->
            CompositionScorer.evaluate(PersonFrame(.1f+offset,.4f,.3f+offset,.6f),null,ShootingGoal.CENTER)!!.score
        }
        assertEquals(scores.sorted(), scores)
        assertTrue(scores.all { it in 0..100 })
        assertEquals(0,CompositionScorer.evaluate(PersonFrame(0f,0f,.1f,.1f),
            PersonFrame(.9f,.9f,1f,1f),ShootingGoal.REFERENCE)!!.score)
    }
    @Test fun thirdsIgnoresVerticalPositionAndNeverGivesVerticalCoaching() {
        for (x in listOf(1f/3,2f/3)) for (y in listOf(.15f,.5f,.85f)) {
            val result = CompositionScorer.evaluate(PersonFrame(x-.1f,y-.1f,x+.1f,y+.1f),null,ShootingGoal.THIRDS)!!
            assertEquals(100,result.score)
            assertEquals(y,result.target.centerY,.0001f)
            assertEquals(Direction.NONE,result.tip.direction)
        }
        val result = CompositionScorer.evaluate(PersonFrame(.4f,.75f,.6f,.95f),null,ShootingGoal.THIRDS)!!
        assertTrue(result.score < 85)
        assertEquals(Direction.RIGHT,result.tip.direction)
    }
    @Test fun widePersonDoesNotGetPerfectThirdsScoreByClampingTarget() {
        assertTrue(CompositionScorer.evaluate(PersonFrame(0f,.1f,1f,.9f),null,ShootingGoal.THIRDS)!!.score < 85)
    }
    @Test fun headroomDifferenceProducesSpecificCoaching() {
        val reference = PersonFrame(.3f,.15f,.7f,.85f)
        val current = PersonFrame(.3f,.2f,.7f,.86f)
        val result = CompositionScorer.evaluate(current,reference,ShootingGoal.REFERENCE)!!
        assertTrue(result.tip.message.contains("머리 위 여백"))
        assertEquals(Direction.UP,result.tip.direction)
        assertEquals(.2f,current.headroom,0f)
        assertTrue(result.score < 100)
    }
}
