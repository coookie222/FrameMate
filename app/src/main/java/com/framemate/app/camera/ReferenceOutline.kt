package com.framemate.app.camera

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

/**
 * 참고 사진을 **흰색 윤곽선만 남긴 투명 이미지**로 바꾼다 (Sobel 경계 검출).
 *
 * 사진을 통째로 겹치면 카메라 화면이 탁해지지만, 윤곽선만 겹치면
 * 실제 화면은 또렷하게 보이고 인물·배경의 모양만 따라 맞출 수 있다.
 *
 * @param source 2:3으로 잘린 참고 사진 ([com.framemate.app.analysis.loadReferenceBitmap] 결과)
 * @param threshold 이 값보다 밝기 변화가 큰 곳만 선으로 남김. 높일수록 선이 줄어듦.
 */
suspend fun makeReferenceOutline(
    source: Bitmap,
    threshold: Int = 90,
): Bitmap = withContext(Dispatchers.Default) {
    // 큰 사진은 줄여서 처리 (속도 + 선 굵기 적당하게)
    val maxSide = 640
    val scale = min(1f, maxSide.toFloat() / maxOf(source.width, source.height))
    val bmp = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt(),
            (source.height * scale).toInt(),
            true,
        )
    } else {
        source
    }

    val w = bmp.width
    val h = bmp.height
    val px = IntArray(w * h)
    bmp.getPixels(px, 0, w, 0, 0, w, h)

    // 밝기(그레이스케일)
    val g = IntArray(w * h) { i ->
        val c = px[i]
        ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
    }

    val out = IntArray(w * h) // 기본값 0 = 완전 투명
    for (y in 1 until h - 1) {
        for (x in 1 until w - 1) {
            val i = y * w + x
            val tl = g[i - w - 1]; val t = g[i - w]; val tr = g[i - w + 1]
            val l = g[i - 1]; val r = g[i + 1]
            val bl = g[i + w - 1]; val b = g[i + w]; val br = g[i + w + 1]
            val gx = (tr + 2 * r + br) - (tl + 2 * l + bl)
            val gy = (bl + 2 * b + br) - (tl + 2 * t + tr)
            val mag = abs(gx) + abs(gy)
            if (mag > threshold) {
                val a = min(255, (mag - threshold) * 3)
                out[i] = (a shl 24) or 0x00FFFFFF // 흰색, 세기만큼 불투명
            }
        }
    }
    Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
}
