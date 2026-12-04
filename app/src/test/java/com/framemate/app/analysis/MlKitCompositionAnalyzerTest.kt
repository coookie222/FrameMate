package com.framemate.app.analysis

import android.graphics.Bitmap
import android.graphics.Matrix
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.mlkit.vision.common.InputImage
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal class FakePoseBackend : PoseBackend {
    val requests = mutableListOf<TaskCompletionSource<List<Landmark>>>()
    var closes = 0
    var failImmediately = false
    override fun detect(image: InputImage): Task<List<Landmark>> {
        if (failImmediately) error("synthetic failure")
        return TaskCompletionSource<List<Landmark>>().also { requests += it }.task
    }
    override fun close() { closes++ }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MlKitCompositionAnalyzerTest {
    @org.junit.Before fun initializeMlKit() {
        // Robolectric does not run the library's initialization ContentProvider.
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(
            org.robolectric.RuntimeEnvironment.getApplication())
    }

    private fun bitmap() = Bitmap.createBitmap(300,400,Bitmap.Config.ARGB_8888)
    private fun analyzer(live: FakePoseBackend, still: FakePoseBackend = FakePoseBackend()) =
        MlKitCompositionAnalyzer(live,still) { InputImage.fromBitmap(bitmap(),0) }.apply {
            setViewport(300,400)
            updateViewTransform(Matrix())
        }

    @Test fun photoAndLiveMatchUsesTeamResultAndClosesFrameOnce() {
        val live=FakePoseBackend(); val still=FakePoseBackend(); val a=analyzer(live,still)
        a.setReference(bitmap()); still.requests[0].setResult(landmarks())
        val frame=TestFrame(); val results=mutableListOf<CompositionResult>()
        a.analyze(frame.image,results::add)
        assertEquals(0,frame.closes)
        live.requests[0].setResult(landmarks())
        assertEquals(1,frame.closes); assertEquals(1,results.size)
        assertEquals(100,results.single().score)
        assertNotNull(results.single().subjectBox); assertNotNull(results.single().subject)
        a.close()
    }
    @Test fun olderReferenceCompletionCannotReplaceNewPhoto() {
        val live=FakePoseBackend(); val still=FakePoseBackend(); val a=analyzer(live,still)
        a.setReference(bitmap()); a.setReference(bitmap())
        still.requests[1].setResult(landmarks())
        still.requests[0].setResult(landmarks(PersonFrame(.05f,.1f,.2f,.4f)))
        var result:CompositionResult?=null
        a.analyze(TestFrame().image) { result=it }
        live.requests[0].setResult(landmarks())
        assertEquals(100,result!!.score)
        a.close()
    }
    @Test fun referenceChangeInvalidatesPendingFrame() {
        val live=FakePoseBackend(); val a=analyzer(live); a.setGoal(ShootingGoal.CENTER)
        val frame=TestFrame(); var result:CompositionResult?=null
        a.analyze(frame.image) { result=it }
        a.setReference(bitmap())
        live.requests[0].setResult(landmarks())
        assertFalse(a.isCurrent(result!!)); assertNull(result!!.score); assertEquals(1,frame.closes)
        a.close()
    }
    @Test fun failureAndMissingPersonClearScoresAndReleaseFrames() {
        val live=FakePoseBackend(); val a=analyzer(live); a.setGoal(ShootingGoal.CENTER)
        val results=mutableListOf<CompositionResult>()
        val first=TestFrame(); a.analyze(first.image,results::add)
        live.requests[0].setException(IllegalStateException("test"))
        val second=TestFrame(); a.analyze(second.image,results::add)
        live.requests[1].setResult(emptyList())
        assertEquals(2,results.size); assertTrue(results.all { !it.personDetected && it.score==null })
        assertEquals(1,first.closes); assertEquals(1,second.closes)
        a.close()
    }
    @Test fun synchronousFailureReturnsOnceAndNextFrameCanRun() {
        val live=FakePoseBackend(); val a=analyzer(live); val results=mutableListOf<CompositionResult>()
        live.failImmediately=true
        val frame=TestFrame(); a.analyze(frame.image,results::add)
        assertEquals(1,frame.closes); assertEquals(1,results.size)
        live.failImmediately=false
        a.analyze(TestFrame().image,results::add); live.requests[0].setResult(landmarks())
        assertEquals(2,results.size)
        a.close()
    }
    @Test fun unavailableTransformDoesNotStartInferenceOrLeakFrame() {
        val live=FakePoseBackend(); val a=analyzer(live); a.updateViewTransform(null)
        val frame=TestFrame(); var callbacks=0
        a.analyze(frame.image) { callbacks++; assertNull(it.score) }
        assertEquals(1,frame.closes); assertEquals(1,callbacks); assertTrue(live.requests.isEmpty())
        a.close()
    }
    @Test fun closeSuppressesPendingScoreAndClosesBothDetectorsOnce() {
        val live=FakePoseBackend(); val still=FakePoseBackend(); val a=analyzer(live,still)
        a.setGoal(ShootingGoal.CENTER)
        val frame=TestFrame(); var result:CompositionResult?=null
        a.analyze(frame.image) { result=it }; a.close(); a.close()
        live.requests[0].setResult(landmarks())
        assertFalse(a.isCurrent(result!!)); assertEquals(1,frame.closes)
        assertEquals(1,live.closes); assertEquals(1,still.closes)
    }
    @Test fun noReferenceOrFailedReferenceNeverProducesComparisonScore() {
        val live=FakePoseBackend(); val still=FakePoseBackend(); val a=analyzer(live,still)
        val results=mutableListOf<CompositionResult>()
        a.analyze(TestFrame().image,results::add); live.requests[0].setResult(landmarks())
        a.setReference(bitmap()); still.requests[0].setResult(emptyList())
        a.analyze(TestFrame().image,results::add); live.requests[1].setResult(landmarks())
        assertTrue(results.all { it.personDetected && it.score==null && it.tips.isNotEmpty() })
        a.close()
    }
    @Test fun learningGoalWorksWithoutReference() {
        val live=FakePoseBackend(); val a=analyzer(live); a.setGoal(ShootingGoal.CENTER)
        var result:CompositionResult?=null
        a.analyze(TestFrame().image) { result=it }; live.requests[0].setResult(landmarks())
        assertEquals(100,result!!.score)
        a.close()
    }

    @Test fun upperBodyReferenceAndLiveUseTheSameHeadroomCorrection() {
        val live=FakePoseBackend(); val still=FakePoseBackend(); val a=analyzer(live,still)
        a.setReference(bitmap()); still.requests[0].setResult(upperBodyLandmarks())
        val frame=TestFrame(); var result:CompositionResult?=null
        a.analyze(frame.image) { result=it }; live.requests[0].setResult(upperBodyLandmarks())
        assertTrue(result!!.personDetected)
        assertEquals(100,result!!.score)
        assertEquals(.07f,result!!.subject!!.headroom,.0001f)
        assertEquals(result!!.subject,result!!.target)
        assertEquals(1,frame.closes)
        a.close()
    }
}
