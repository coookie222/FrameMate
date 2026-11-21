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
}
