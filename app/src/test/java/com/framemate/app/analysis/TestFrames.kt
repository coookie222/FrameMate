package com.framemate.app.analysis

import android.graphics.Matrix
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import java.lang.reflect.Proxy

internal class TestFrame(val width: Int = 300, val height: Int = 400, rotation: Int = 0) {
    var closes = 0
    private val info = Proxy.newProxyInstance(ImageInfo::class.java.classLoader, arrayOf(ImageInfo::class.java)) { _, method, _ ->
        when (method.name) {
            "getRotationDegrees" -> rotation
            "getSensorToBufferTransformMatrix" -> Matrix()
            "getTimestamp" -> 0L
            else -> null
        }
    } as ImageInfo
    val image = Proxy.newProxyInstance(ImageProxy::class.java.classLoader, arrayOf(ImageProxy::class.java)) { _, method, _ ->
        when (method.name) {
            "getWidth" -> width
            "getHeight" -> height
            "getImageInfo" -> info
            "close" -> { closes++; null }
            else -> null
        }
    } as ImageProxy
}
