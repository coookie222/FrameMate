package com.framemate.app.learn

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.framemate.app.analysis.CoachingTip
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.PersonFrame
import com.framemate.app.analysis.ShootingGoal
import com.framemate.app.analysis.TestFrame
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

private class PendingAnalysis : CompositionAnalyzer {
    data class Pending(val image: ImageProxy, val revision: Long, val callback: (CompositionResult) -> Unit)
    val requests = mutableListOf<Pending>()
    var revision = 0L
    var viewport = 0 to 0
    var configuredGoal = ShootingGoal.REFERENCE
    var transform: Matrix? = null
    var closes = 0
    override fun setReference(bitmap: Bitmap?) { revision++ }
    override fun setGoal(goal: ShootingGoal) { this.configuredGoal = goal; revision++ }
    override fun setViewport(width: Int, height: Int) { viewport = width to height; revision++ }
    override fun updateViewTransform(sensorToView: Matrix?) { transform = sensorToView; revision++ }
    override fun isCurrent(result: CompositionResult) = result.revision == revision
    override fun analyze(image: ImageProxy, onResult: (CompositionResult) -> Unit) {
        requests += Pending(image, revision, onResult)
    }
    fun complete(
        index: Int,
        person: PersonFrame? = PersonFrame(.35f,.12f,.65f,.64f),
        score: Int = 1,
        tips: List<CoachingTip> = emptyList(),
    ) {
        val pending = requests[index]
        pending.image.close()
        pending.callback(CompositionResult(person != null, score = score, tips = tips, revision = pending.revision, subject = person))
    }
    override fun close() { closes++ }
}

private class QueuedDelivery : Executor {
    private val queue = ArrayDeque<Runnable>()
    override fun execute(command: Runnable) { queue.addLast(command) }
    fun drain() { while (queue.isNotEmpty()) queue.removeFirst().run() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class LearningAnalysisSessionTest {
    private var now = 0L
    private val backend = PendingAnalysis()
    private val delivery = QueuedDelivery()
    private val frames = mutableListOf<LearningFrame>()
    private fun session() = LearningAnalysisSession(backend, LearningGoal.PORTRAIT, delivery, { now }, frames::add)

    @Test fun usesMeasuredHeadroomAndLearningScoreWithoutSecondCoordinateSmoothing() {
        val session = session()
        val person = PersonFrame(.35f,.02f,.65f,.54f,headroom=.12f)
        session.analyze(TestFrame().image)
        backend.complete(0,person,score=1)
        delivery.drain()
        val frame = session.snapshot()
        assertEquals(.02f,frame.subject!!.top,0f)
        assertEquals(.12f,frame.subject!!.headroom,0f)
        assertTrue((frame.coaching as Coaching.Evaluated).score >= 85)
        assertEquals(frame, frames.last())
        session.close()
    }

    @Test fun viewportAndPreviewTransformAreForwardedToTheDetector() {
        val session = session()
        session.setViewport(1080,1500)
        session.updateTransform(Matrix())
        assertEquals(1080 to 1500,backend.viewport)
        assertNotNull(backend.transform)
        assertEquals(ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,session.targetCoordinateSystem)
        val revision = backend.revision
        session.setViewport(1080,1500)
        session.updateTransform(Matrix())
        assertEquals(revision,backend.revision)
        session.close()
    }

    @Test fun goalChangeDropsQueuedOldGoalAndAcceptsNewGoal() {
        val session = session()
        session.analyze(TestFrame().image)
        backend.complete(0)
        session.setGoal(LearningGoal.THIRDS)
        delivery.drain()
        assertSame(Coaching.Searching, session.snapshot().coaching)
        assertEquals(ShootingGoal.THIRDS,backend.configuredGoal)
        session.analyze(TestFrame().image)
        backend.complete(1,PersonFrame(.60f,.70f,.733f,.98f))
        delivery.drain()
        val result = session.snapshot().coaching as Coaching.Evaluated
        assertEquals(listOf(CheckKind.THIRDS_LINE),result.checks.map { it.kind })
        assertTrue(result.success)
        session.close()
    }

    @Test fun geometryChangeDropsInFlightResultButStillReleasesItsFrame() {
        val session = session()
        val image = TestFrame()
        session.analyze(image.image)
        session.setViewport(300,500)
        backend.complete(0)
        delivery.drain()
        assertEquals(1,image.closes)
        assertNull(session.snapshot().subject)
        session.close()
    }

    @Test fun stopSuppressesLateCallbacksAndDoesNotCloseDestinationOwnedDetector() {
        val session = session()
        val image = TestFrame()
        session.analyze(image.image)
        session.close()
        backend.complete(0)
        delivery.drain()
        assertTrue(frames.isEmpty())
        assertEquals(1,image.closes)
        val dropped = TestFrame()
        session.analyze(dropped.image)
        assertEquals(1,dropped.closes)
        assertEquals(0,backend.closes)
        assertNull(backend.transform)
        assertSame(Coaching.Searching,session.snapshot().coaching)
    }

    @Test fun hintCarriesAnalyzerTipOnlyWhilePersonIsMissing() {
        val session = session()
        val reason = "한 명의 양쪽 어깨와 얼굴 또는 골반이 화면 안에 보이도록 담아 주세요"
        session.analyze(TestFrame().image)
        backend.complete(0, null, tips = listOf(CoachingTip(reason)))
        delivery.drain()
        val missing = session.snapshot()
        assertNull(missing.subject)
        assertSame(Coaching.Searching, missing.coaching)
        assertEquals(reason, missing.hint)

        now = 150
        session.analyze(TestFrame().image)
        backend.complete(1, tips = listOf(CoachingTip("참고 사진 분석 완료")))
        delivery.drain()
        val found = session.snapshot()
        assertNotNull(found.subject)
        assertTrue(found.coaching is Coaching.Evaluated)
        assertNull(found.hint)
        session.close()
    }

    @Test fun headroomIsMeasuredBelowTopBar() {
        val session = session()
        session.setViewport(1000, 1000)
        session.setTopInset(100)
        session.analyze(TestFrame().image)
        backend.complete(0, PersonFrame(.35f,.02f,.65f,.54f,headroom=.28f))
        delivery.drain()
        val checks = (session.snapshot().coaching as Coaching.Evaluated).checks
        // 미리보기 맨 위 기준 28%, 상단 바 10% → 보이는 영역 기준 (0.28 - 0.1) / 0.9 = 20%
        assertEquals(.2f, checks.single { it.kind == CheckKind.HEADROOM }.value, .001f)
        session.close()
    }

    @Test fun detectionLossClearsScoreImmediately() {
        val session = session()
        session.analyze(TestFrame().image); backend.complete(0); delivery.drain()
        assertTrue(session.snapshot().coaching is Coaching.Evaluated)
        now = 150
        session.analyze(TestFrame().image); backend.complete(1,null); delivery.drain()
        assertSame(Coaching.Searching,session.snapshot().coaching)
        assertNull(session.snapshot().subject)
        session.close()
    }

    @Test fun shutterAndWatchdogRejectStaleScores() {
        val session = session()
        session.analyze(TestFrame().image); backend.complete(0); delivery.drain()
        now = LearningAnalysisSession.MAX_RESULT_AGE_MS + 1
        assertSame(Coaching.Searching,session.snapshot().coaching)
        delivery.drain()
        assertSame(Coaching.Searching,frames.last().coaching)
        session.analyze(TestFrame().image); backend.complete(1); delivery.drain()
        assertTrue(session.snapshot().coaching is Coaching.Evaluated)
        session.close()
    }

    @Test fun resultInvalidatedByBackendIsNotDelivered() {
        val session = session()
        session.analyze(TestFrame().image); backend.complete(0)
        backend.setReference(null)
        delivery.drain()
        assertTrue(frames.isEmpty())
        session.close()
    }

    @Test fun mainThreadQueueCannotMakeAnOldResultFreshAgain() {
        val session = session()
        session.analyze(TestFrame().image); backend.complete(0)
        now = LearningAnalysisSession.MAX_RESULT_AGE_MS + 1
        delivery.drain()
        assertSame(Coaching.Searching,session.snapshot().coaching)
        assertTrue(frames.none { it.coaching is Coaching.Evaluated })
        session.close()
    }

    @Test fun mlKitGeometryFlowsThroughSessionToLearningChecks() {
        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(
            org.robolectric.RuntimeEnvironment.getApplication())
        val live = com.framemate.app.analysis.FakePoseBackend()
        val still = com.framemate.app.analysis.FakePoseBackend()
        val bitmap = Bitmap.createBitmap(300,400,Bitmap.Config.ARGB_8888)
        val detector = com.framemate.app.analysis.MlKitCompositionAnalyzer(live,still) {
            com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap,0)
        }
        val session = LearningAnalysisSession(detector,LearningGoal.PORTRAIT,delivery,{now},frames::add)
        session.setViewport(300,400)
        session.updateTransform(Matrix())
        val image = TestFrame()
        session.analyze(image.image)
        live.requests.single().setResult(com.framemate.app.analysis.upperBodyLandmarks())
        delivery.drain()
        val frame = session.snapshot()
        assertEquals(.07f,frame.subject!!.headroom,.0001f)
        val checks = (frame.coaching as Coaching.Evaluated).checks
        assertEquals(.07f,checks.single { it.kind == CheckKind.HEADROOM }.value,.0001f)
        assertEquals(1,image.closes)
        session.close()
        detector.close()
        assertEquals(1,live.closes)
        assertEquals(1,still.closes)
    }
}
