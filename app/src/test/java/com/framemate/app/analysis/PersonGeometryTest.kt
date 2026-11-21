package com.framemate.app.analysis

import android.graphics.Matrix
import com.google.mlkit.vision.pose.PoseLandmark
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal fun landmarks(frame: PersonFrame = PersonFrame(.3f,.2f,.7f,.8f)): List<Landmark> {
    val ids = listOf(PoseLandmark.LEFT_SHOULDER,PoseLandmark.RIGHT_SHOULDER,
        PoseLandmark.LEFT_HIP,PoseLandmark.RIGHT_HIP,PoseLandmark.NOSE,
        PoseLandmark.LEFT_KNEE,PoseLandmark.RIGHT_KNEE,PoseLandmark.LEFT_ANKLE,PoseLandmark.RIGHT_ANKLE)
    return ids.mapIndexed { i, id ->
        val x = if (i % 2 == 0) frame.left else frame.right
        val y = frame.top + (frame.bottom - frame.top) * i / (ids.size - 1)
        Landmark(id, x * 300, y * 400, .99f)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PersonGeometryTest {
    @Test fun rotationAndSensorCropMapToActualView() {
        // Sensor 800x600 → analysis buffer 400x300. Preview displays upright crop.
        val sensorToBuffer = Matrix().apply { setScale(.5f,.5f) }
        val uprightBuffer = mapOf(
            0 to floatArrayOf(100f,75f), 90 to floatArrayOf(225f,100f),
            180 to floatArrayOf(300f,225f), 270 to floatArrayOf(75f,300f))
        for ((rotation, point) in uprightBuffer) {
            // Independent sensor→view: scale .75, then offset as if preview cropped.
            val sensorToView = Matrix().apply { setScale(.75f,.75f); postTranslate(-30f,-20f) }
            val transform = PersonGeometry.liveTransform(400,300,rotation,sensorToBuffer,sensorToView,300,400)!!
            transform.mapPoints(point)
            assertEquals(.4f,point[0],.0001f) // (200*.75 - 30) / 300
            assertEquals(.23125f,point[1],.0001f) // (150*.75 - 20) / 400
        }
    }
    @Test fun singularAndInvalidTransformsAreRejected() {
        assertNull(PersonGeometry.liveTransform(300,400,90,Matrix().apply { setScale(0f,0f) },Matrix(),300,400))
        assertNull(PersonGeometry.liveTransform(300,400,45,Matrix(),Matrix(),300,400))
        assertNull(PersonGeometry.liveTransform(300,400,0,Matrix(),Matrix(),0,0))
    }
    @Test fun visibleEnvelopeIncludesNormalizedMargins() {
        val f = PersonGeometry.extract(landmarks(),Matrix().apply { setScale(1f/300,1f/400) })!!
        assertEquals(.5f,f.centerX,.0001f)
        assertEquals(.6f,f.height,.0001f)
        assertEquals(.3f,f.margins[0],.0001f)
        assertEquals(.2f,f.margins[3],.0001f)
    }
    @Test fun lowConfidenceMissingAndOffscreenTorsoAreRejected() {
        val normalize = Matrix().apply { setScale(1f/300,1f/400) }
        assertNull(PersonGeometry.extract(emptyList(),normalize))
        assertNull(PersonGeometry.extract(landmarks().map { if(it.type==PoseLandmark.LEFT_HIP) it.copy(confidence=.3f) else it },normalize))
        assertNull(PersonGeometry.extract(landmarks().map { if(it.type==PoseLandmark.RIGHT_SHOULDER) it.copy(x=-1f) else it },normalize))
        assertNull(PersonGeometry.extract(landmarks().map { it.copy(x=Float.NaN) },normalize))
    }
}
