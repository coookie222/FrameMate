package com.framemate.app.camera

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.TestFrame
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class FrameAnalyzerTest {
    private class ManualAnalyzer : CompositionAnalyzer {
        var requests=0
        var pending:((CompositionResult)->Unit)?=null
        var frame:ImageProxy?=null
        var fail=false
        override fun setReference(bitmap: Bitmap?) {}
        override fun analyze(image:ImageProxy,onResult:(CompositionResult)->Unit) {
            requests++
            if(fail) error("synthetic failure")
            frame=image; pending=onResult
        }
        fun finish() { frame!!.close(); pending!!(CompositionResult.NONE) }
    }
    @Test fun busyAndIntervalFramesAreClosedAndDropped() {
        val backend=ManualAnalyzer(); var now=0L; var results=0
        val analyzer=FrameAnalyzer(backend,150L,{now}) { results++ }
        val first=TestFrame(); analyzer.analyze(first.image)
        now=200; val busy=TestFrame(); analyzer.analyze(busy.image)
        assertEquals(1,busy.closes); assertEquals(1,backend.requests)
        backend.finish()
        now=100; val throttled=TestFrame(); analyzer.analyze(throttled.image)
        assertEquals(1,throttled.closes)
        now=300; val next=TestFrame(); analyzer.analyze(next.image); backend.finish()
        assertEquals(2,results); assertEquals(1,first.closes); assertEquals(1,next.closes)
    }
    @Test fun exceptionDoesNotKeepAnalyzerBusy() {
        val backend=ManualAnalyzer(); var now=0L; var results=0
        val analyzer=FrameAnalyzer(backend,150L,{now}) { results++ }
        backend.fail=true
        val first=TestFrame(); analyzer.analyze(first.image)
        assertEquals(1,first.closes); assertEquals(1,results)
        backend.fail=false; now=200
        analyzer.analyze(TestFrame().image); backend.finish()
        assertEquals(2,results)
    }
    @Test fun stoppedBridgeIgnoresLateCallbackAndClosesNewFrames() {
        val backend=ManualAnalyzer(); var results=0
        val analyzer=FrameAnalyzer(backend,clock={0L}) { results++ }
        val frame=TestFrame(); analyzer.analyze(frame.image); analyzer.close()
        backend.finish()
        val next=TestFrame(); analyzer.analyze(next.image)
        assertEquals(0,results); assertEquals(1,frame.closes); assertEquals(1,next.closes)
    }
    @Test fun duplicateCallbackIsNotDeliveredTwice() {
        val backend=ManualAnalyzer(); var results=0
        val analyzer=FrameAnalyzer(backend,clock={0L}) { results++ }
        analyzer.analyze(TestFrame().image); backend.finish()
        backend.pending!!(CompositionResult.NONE)
        assertEquals(1,results)
    }
}
