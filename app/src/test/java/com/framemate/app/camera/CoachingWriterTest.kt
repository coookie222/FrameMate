package com.framemate.app.camera

import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.PersonFrame
import com.framemate.app.analysis.ShootingGoal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachingWriterTest {
    private val target = PersonFrame(.35f, .2f, .65f, .8f)

    private fun write(subject: PersonFrame) = CoachingWriter.write(
        CompositionResult(personDetected = true, score = 90, subject = subject, target = target),
        ShootingGoal.REFERENCE,
    )!!

    @Test fun sameFrameIsGood() {
        assertTrue(write(target).good)
    }

    @Test fun armsSpreadWithSameHeightIsNotGood() {
        // 높이와 중심은 같고 너비만 넓음 (팔을 벌린 자세)
        val c = write(PersonFrame(.2f, .2f, .8f, .8f))
        assertFalse(c.good)
        assertTrue(c.title.contains("자세"))
        assertFalse(c.checks.first { it.label == "자세" }.ok)
    }
}
