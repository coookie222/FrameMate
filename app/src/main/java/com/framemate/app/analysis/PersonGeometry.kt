package com.framemate.app.analysis

import android.graphics.Matrix
import android.graphics.RectF
import com.google.mlkit.vision.pose.PoseLandmark

/** ML Kit's upright image coordinates, with confidence preserved. */
data class Landmark(val type: Int, val x: Float, val y: Float, val confidence: Float)

internal object PersonGeometry {
    /**
     * Crown height above the top face landmark, as a fraction of the face-to-shoulder distance.
     * Raised from .5 after real-device review: .5 placed the crown below the hairline (PR #13).
     */
    internal const val CROWN_FACE_RATIO = .65f

    private val torso = setOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER,
        PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)

    private val shoulders = setOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER)
    private val eyes = setOf(PoseLandmark.LEFT_EYE, PoseLandmark.RIGHT_EYE)
    private val hips = setOf(PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)
    private val knees = setOf(PoseLandmark.LEFT_KNEE, PoseLandmark.RIGHT_KNEE)
    private val feet = setOf(PoseLandmark.LEFT_ANKLE, PoseLandmark.RIGHT_ANKLE, PoseLandmark.LEFT_HEEL,
        PoseLandmark.RIGHT_HEEL, PoseLandmark.LEFT_FOOT_INDEX, PoseLandmark.RIGHT_FOOT_INDEX)
    private val face = setOf(PoseLandmark.NOSE, PoseLandmark.LEFT_EYE, PoseLandmark.RIGHT_EYE,
        PoseLandmark.LEFT_EAR, PoseLandmark.RIGHT_EAR)

    fun extract(points: List<Landmark>, toNormalized: Matrix): PersonFrame? {
        val visible = points.filter { it.confidence.isFinite() && it.confidence >= .65f }
            .distinctBy { it.type }
            .mapNotNull {
                val xy = floatArrayOf(it.x, it.y)
                toNormalized.mapPoints(xy)
                if (xy.all { value -> value.isFinite() && value in 0f..1f })
                    it.copy(x = xy[0], y = xy[1]) else null
            }
        val types = visible.map { it.type }.toSet()
        val facePoints = visible.filter { it.type in face }
        val hasTorso = visible.size >= 8 && types.containsAll(torso)
        // Upper-body fallback still requires both shoulders and three distinct facial anchors.
        val hasUpperBody = types.containsAll(shoulders) && facePoints.size >= 3
        if (!hasTorso && !hasUpperBody) return null
        val l = visible.minOf { it.x }
        val r = visible.maxOf { it.x }
        val jointTop = visible.minOf { it.y }
        val shoulderY = visible.filter { it.type in shoulders }.map { it.y }.average().toFloat()
        val faceY = facePoints.map { it.y }.average().toFloat()
        // A conservative crown estimate, applied identically to still/live normalized points.
        // Face below shoulders (e.g. extreme pose) does not produce a fabricated extension.
        val faceCrown = hasUpperBody && shoulderY > faceY
        val crown = if (faceCrown)
            (facePoints.minOf { it.y } - CROWN_FACE_RATIO * (shoulderY - faceY)).coerceAtLeast(0f)
        else jointTop
        val t = minOf(jointTop, crown)
        val b = visible.maxOf { it.y }
        if (r - l < .02f || b - t < .05f) return null
        // Shoulder midpoint/width for upper-body comparison (travel-mode silhouette).
        // Only when the crown came from the face: otherwise the crown is the highest joint
        // (e.g. a raised wrist), and head-to-shoulder length would be overestimated (PR #33 review).
        val shoulderPoints = visible.filter { it.type in shoulders }
        val shoulderInfo = if (faceCrown && shoulderPoints.size == 2) Shoulders(
            shoulderPoints.map { it.x }.average().toFloat(), shoulderY,
            kotlin.math.abs(shoulderPoints[0].x - shoulderPoints[1].x),
        ) else null
        // Body lines for full-body framing (learning camera). Points outside the frame were dropped above,
        // so feet cut off by the frame edge read as null while the knees stay visible.
        fun averageY(types: Set<Int>) = visible.filter { it.type in types }.takeIf { it.isNotEmpty() }
            ?.map { it.y }?.average()?.toFloat()
        val body = BodyLines(
            eyeY = averageY(eyes),
            hipY = averageY(hips),
            kneeY = visible.filter { it.type in knees }.maxOfOrNull { it.y },
            feetY = visible.filter { it.type in feet }.maxOfOrNull { it.y },
        )
        return PersonFrame(l, t, r, b, headroom = crown, shoulders = shoulderInfo, body = body)
    }

    /** upright buffer → sensor → actual PreviewView → normalized viewport. */
    fun liveTransform(width: Int, height: Int, rotation: Int, sensorToBuffer: Matrix,
                      sensorToView: Matrix, viewWidth: Int, viewHeight: Int): Matrix? {
        if (width <= 0 || height <= 0 || viewWidth <= 0 || viewHeight <= 0 ||
            rotation !in listOf(0, 90, 180, 270)) return null
        val bufferToUpright = Matrix().apply { setRotate(rotation.toFloat()) }
        val rotatedBounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
        bufferToUpright.mapRect(rotatedBounds)
        bufferToUpright.postTranslate(-rotatedBounds.left, -rotatedBounds.top)
        val sensorToUpright = Matrix().apply { setConcat(bufferToUpright, sensorToBuffer) }
        val uprightToSensor = Matrix()
        if (!sensorToUpright.invert(uprightToSensor)) return null
        return Matrix().apply {
            setConcat(sensorToView, uprightToSensor)
            postScale(1f / viewWidth, 1f / viewHeight)
        }
    }
}

internal fun PersonFrame.toRect() = RectF(left, top, right, bottom)
