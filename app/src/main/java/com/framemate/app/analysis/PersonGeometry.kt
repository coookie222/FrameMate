package com.framemate.app.analysis

import android.graphics.Matrix
import android.graphics.RectF
import com.google.mlkit.vision.pose.PoseLandmark

/** ML Kit's upright image coordinates, with confidence preserved. */
data class Landmark(val type: Int, val x: Float, val y: Float, val confidence: Float)

internal object PersonGeometry {
    private val torso = setOf(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER,
        PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP)

    fun extract(points: List<Landmark>, toNormalized: Matrix): PersonFrame? {
        val visible = points.filter { it.confidence.isFinite() && it.confidence >= .65f }
            .mapNotNull {
                val xy = floatArrayOf(it.x, it.y)
                toNormalized.mapPoints(xy)
                if (xy.all { value -> value.isFinite() && value in 0f..1f })
                    it.copy(x = xy[0], y = xy[1]) else null
            }
        if (visible.size < 8 || !visible.map { it.type }.containsAll(torso)) return null
        val l = visible.minOf { it.x }
        val r = visible.maxOf { it.x }
        val t = visible.minOf { it.y }
        val b = visible.maxOf { it.y }
        if (r - l < .02f || b - t < .05f) return null
        return PersonFrame(l, t, r, b)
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
