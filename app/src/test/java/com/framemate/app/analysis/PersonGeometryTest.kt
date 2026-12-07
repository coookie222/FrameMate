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

internal fun upperBodyLandmarks(faceY: Float = .2f, shoulderY: Float = .4f): List<Landmark> = listOf(
    Landmark(PoseLandmark.LEFT_SHOULDER,90f,shoulderY*400,.99f),
    Landmark(PoseLandmark.RIGHT_SHOULDER,210f,shoulderY*400,.99f),
    Landmark(PoseLandmark.NOSE,150f,faceY*400,.99f),
    Landmark(PoseLandmark.LEFT_EYE,135f,faceY*400,.99f),
    Landmark(PoseLandmark.RIGHT_EYE,165f,faceY*400,.99f),
)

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

    private fun normalized(points: List<Landmark>) =
        PersonGeometry.extract(points,Matrix().apply { setScale(1f/300,1f/400) })

    @Test fun upperBodyWithoutHipsIncludesEstimatedCrownAndHeadroom() {
        val result = normalized(upperBodyLandmarks())!!
        assertEquals(.07f,result.top,.0001f)
        assertEquals(.07f,result.headroom,.0001f)
        assertEquals(.33f,result.height,.0001f)
        assertEquals(.4f,result.width,.0001f)
    }
    @Test fun upperBodyRequiresBothShouldersAndThreeReliableDistinctFaceAnchors() {
        val points = upperBodyLandmarks()
        assertNull(normalized(points.filter { it.type != PoseLandmark.LEFT_SHOULDER }))
        assertNull(normalized(points.map { if(it.type == PoseLandmark.LEFT_EYE) it.copy(confidence=.3f) else it }))
        assertNull(normalized(points.map { if(it.type == PoseLandmark.NOSE) it.copy(y=-5f) else it }))
        val incomplete = points.filter { it.type != PoseLandmark.LEFT_EYE }
        assertNull(normalized(incomplete + incomplete.last()))
    }
    @Test fun estimatedCrownClipsAtScreenEdge() {
        val result = normalized(upperBodyLandmarks(faceY=.02f,shoulderY=.3f))!!
        assertEquals(0f,result.top,0f)
        assertEquals(0f,result.headroom,0f)
    }
    @Test fun faceBelowShouldersDoesNotExtendBoundsUpwards() {
        val result = normalized(upperBodyLandmarks(faceY=.5f,shoulderY=.4f))!!
        assertEquals(.4f,result.top,.0001f)
    }

    @Test fun upperBodyShouldersGiveCenterLineAndWidth() {
        // 어깨 x 90, 210 (/300) → 가운데 .5, 폭 .4, 어깨선 .4
        val s = normalized(upperBodyLandmarks())!!.shoulders!!
        assertEquals(.5f,s.centerX,.0001f)
        assertEquals(.4f,s.y,.0001f)
        assertEquals(.4f,s.width,.0001f)
    }

    @Test fun raisedHandKeepsShouldersWhenCrownComesFromFace() {
        // 얼굴 점 3개로 정수리를 추정하면 손을 들어도 어깨 정보는 그대로
        val result = normalized(upperBodyLandmarks() +
            Landmark(PoseLandmark.LEFT_WRIST,100f,20f,.99f))!!
        val s = result.shoulders!!
        assertEquals(.5f,s.centerX,.0001f)
        assertEquals(.4f,s.width,.0001f)
    }

    @Test fun shouldersAreOmittedWhenCrownFallsBackToHighestJoint() {
        // 얼굴 점이 코 하나뿐이면 정수리가 가장 높은 관절(들어 올린 손목)이 되므로
        // 머리~어깨 길이가 부풀지 않게 어깨 정보를 비운다
        val body = landmarks() + Landmark(PoseLandmark.LEFT_WRIST,100f,10f,.99f)
        val result = normalized(body)!!
        assertEquals(result.top,result.headroom,.0001f)
        assertNull(result.shoulders)
    }

    @Test fun bodyLinesComeFromEyesHipsKneesAndFeet() {
        // landmarks(): 9점이 위에서 아래로 .2 ~ .8 사이에 고르게 놓임 (골반 .35/.425, 무릎 .575/.65, 발목 .725/.8)
        val body = normalized(landmarks())!!.body
        assertNull(body.eyeY) // 눈 점이 없음 (코만 있음)
        assertEquals(.3875f,body.hipY!!,.0001f)
        assertEquals(.65f,body.kneeY!!,.0001f)
        assertEquals(.8f,body.feetY!!,.0001f)
    }

    @Test fun upperBodyHasEyesButNoFeet() {
        val body = normalized(upperBodyLandmarks())!!.body
        assertEquals(.2f,body.eyeY!!,.0001f)
        assertNull(body.hipY)
        assertNull(body.kneeY)
        assertNull(body.feetY)
    }

    @Test fun feetOutsideTheFrameReadAsCutWhileKneesStay() {
        // 발목이 화면 아래 밖(y > 1)이면 버려져서 발은 null, 무릎은 남음 → 학습 코칭이 "발이 잘렸어요"로 안내
        // 발목 2점이 빠져도 인물로 인식되도록 눈 2점을 더한다 (어깨 + 얼굴 점 3개)
        val points = landmarks().map {
            if (it.type == PoseLandmark.LEFT_ANKLE || it.type == PoseLandmark.RIGHT_ANKLE) it.copy(y = 420f) else it
        } + listOf(Landmark(PoseLandmark.LEFT_EYE,135f,60f,.99f), Landmark(PoseLandmark.RIGHT_EYE,165f,60f,.99f))
        val body = normalized(points)!!.body
        assertNull(body.feetY)
        assertNotNull(body.kneeY)
    }

    @Test fun smootherBlendsShouldersAndRestartsAfterAGap() {
        val a = PersonFrame(.3f,.2f,.7f,.8f,shoulders = Shoulders(.5f,.4f,.4f))
        val b = PersonFrame(.3f,.2f,.7f,.8f,shoulders = Shoulders(.6f,.4f,.2f))
        val none = PersonFrame(.3f,.2f,.7f,.8f)
        val smoother = FrameSmoother()
        smoother.update(a)
        // 값 → 값: 이전 .65 + 새 .35
        val blended = smoother.update(b).shoulders!!
        assertEquals(.535f,blended.centerX,.0001f)
        assertEquals(.33f,blended.width,.0001f)
        // 값 → null: 어깨를 못 찾은 프레임은 null
        assertNull(smoother.update(none).shoulders)
        // null → 값: 섞지 않고 새 값으로 다시 시작
        val restarted = smoother.update(b).shoulders!!
        assertEquals(.6f,restarted.centerX,.0001f)
        assertEquals(.2f,restarted.width,.0001f)
    }

    @Test fun raisedHandDoesNotReplaceHeadroomWithHandMargin() {
        val result = normalized(upperBodyLandmarks() +
            Landmark(PoseLandmark.LEFT_WRIST,100f,20f,.99f))!!
        assertEquals(.05f,result.top,.0001f)
        assertEquals(.07f,result.headroom,.0001f)
    }
}
