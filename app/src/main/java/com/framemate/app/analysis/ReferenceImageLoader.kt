package com.framemate.app.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.framemate.app.camera.CAMERA_ASPECT_RATIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 참고 사진 Uri → 분석용 Bitmap.
 *
 * 화면 오버레이(ContentScale.Crop, 2:3)와 **똑같이 가운데를 2:3으로 잘라서** 돌려준다.
 * 그래서 분석 모듈은 참고 사진과 카메라 프레임을 같은 좌표 기준으로 비교할 수 있다.
 *
 * - EXIF 회전은 ImageDecoder가 자동으로 반영
 * - 긴 변 [maxSize]px로 줄여서 메모리·분석 시간 절약
 * - ML Kit이 읽을 수 있도록 소프트웨어 Bitmap(ARGB_8888)으로 만든다
 */
suspend fun loadReferenceBitmap(
    context: Context,
    uri: Uri,
    maxSize: Int = 1024,
    /** 자를 비율 (너비/높이). 실제 카메라 미리보기 비율을 넘기면 화면과 정확히 같게 잘린다. */
    aspect: Float = CAMERA_ASPECT_RATIO,
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val scale = maxSize.toFloat() / maxOf(w, h)
            if (scale < 1f) {
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
            }
        }
        centerCrop(decoded, aspect).also { if (it !== decoded) decoded.recycle() }
    }.getOrNull()
}

/** 사진 비율(너비/높이). EXIF 회전이 반영되도록 아주 작게 디코딩해서 잰다. */
suspend fun loadImageAspect(context: Context, uri: Uri): Float? = withContext(Dispatchers.IO) {
    runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 64))
        }
        (bitmap.width.toFloat() / bitmap.height).also { bitmap.recycle() }
    }.getOrNull()?.takeIf { it.isFinite() && it > 0f }
}

/** [bitmap]의 가운데를 너비/높이 = [aspect] 비율로 잘라낸다. */
private fun centerCrop(bitmap: Bitmap, aspect: Float): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    val current = w.toFloat() / h
    return if (current > aspect) {
        // 옆으로 넓음 → 좌우를 자름
        val newW = (h * aspect).roundToInt().coerceIn(1, w)
        Bitmap.createBitmap(bitmap, (w - newW) / 2, 0, newW, h)
    } else {
        // 위아래로 김 → 위아래를 자름
        val newH = (w / aspect).roundToInt().coerceIn(1, h)
        Bitmap.createBitmap(bitmap, 0, (h - newH) / 2, w, newH)
    }
}
