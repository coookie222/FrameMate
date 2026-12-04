package com.framemate.app.travel

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 화면을 가로 [w] × 세로 [h] 칸으로 나눈 윤곽선 세기 (행 우선).
 * 값은 밝기 변화 크기의 제곱근이라, 강한 선 몇 개가 비교를 독차지하지 않는다.
 */
class EdgeMap(val w: Int, val h: Int, val v: FloatArray) {
    init {
        require(w >= 3 && h >= 3 && v.size == w * h)
    }

    operator fun get(x: Int, y: Int): Float = v[y * w + x]
}

/**
 * 배경 맞춤 결과. 정규화(0~1) 화면 기준.
 *
 * 참고 사진의 점 p가 지금 화면에서는 `c + scale * (p - c) + (dx, dy)`에 보인다 (c = 화면 가운데).
 * - dx > 0: 배경이 참고 사진보다 오른쪽에 있음 → 카메라를 오른쪽으로 돌리면 맞춰짐
 * - dy > 0: 배경이 아래쪽에 있음 → 카메라를 아래로 내리면 맞춰짐
 * - scale > 1: 배경이 크게 보임 → 뒤로 물러나면 맞춰짐
 */
data class Alignment(val dx: Float, val dy: Float, val scale: Float, val similarity: Float)

/**
 * 참고 사진과 카메라 화면의 **윤곽선 모양**을 비교해서 배경이 어긋난 방향·거리·크기를 찾는다.
 * 인물이 없어도 동작하고, 밝기·색이 조금 달라도 건물·산·지평선 같은 모양은 남는다는 점을 이용한다.
 *
 * 안드로이드 기능을 쓰지 않는 순수 계산이라 단위 테스트로 검증한다.
 */
object SceneMatcher {
    /** 격자 크기 (세로 2:3 화면 기준) */
    const val W = 32
    const val H = 48

    /**
     * 이보다 비슷하지 않으면 "배경을 못 찾음"으로 본다.
     * 실제 여행지 사진으로 써 보면서 조정이 필요할 수 있다.
     */
    const val MIN_SIMILARITY = 0.3f

    /** 찾아보는 크기 배율 후보 (참고 사진 대비 0.8~1.25배) */
    private val SCALES = floatArrayOf(0.8f, 0.89f, 1f, 1.12f, 1.25f)

    /** 찾아보는 최대 이동 거리 (화면의 30%) */
    private const val MAX_SHIFT = 0.3f

    /** 비교에 쓸 수 있는 겹친 칸이 이 비율보다 적으면 그 후보는 버린다 */
    private const val MIN_OVERLAP = 0.45f

    /** 밝기 격자([w]×[h], 0~255) → 윤곽선 세기 (Sobel) */
    fun edges(gray: FloatArray, w: Int = W, h: Int = H): EdgeMap {
        require(gray.size == w * h)
        val out = FloatArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = y * w + x
                val gx = (gray[i - w + 1] + 2 * gray[i + 1] + gray[i + w + 1]) -
                    (gray[i - w - 1] + 2 * gray[i - 1] + gray[i + w - 1])
                val gy = (gray[i + w - 1] + 2 * gray[i + w] + gray[i + w + 1]) -
                    (gray[i - w - 1] + 2 * gray[i - w] + gray[i - w + 1])
                out[i] = sqrt(sqrt(gx * gx + gy * gy))
            }
        }
        return EdgeMap(w, h, out)
    }

    /**
     * [ref](참고 사진)가 [live](지금 화면)에서 어디에 보이는지 찾는다.
     * 대충 넓게 찾은 뒤(2칸 간격) 가장 좋은 곳 주변을 1칸 간격으로 다시 찾는다.
     * 충분히 비슷한 곳이 없으면 null.
     */
    fun align(ref: EdgeMap, live: EdgeMap): Alignment? {
        require(ref.w == live.w && ref.h == live.h)
        val stepX = 1f / live.w
        val stepY = 1f / live.h
        val rangeX = (MAX_SHIFT / stepX).toInt()
        val rangeY = (MAX_SHIFT / stepY).toInt()

        var bestS = 1f
        var bestX = 0f
        var bestY = 0f
        var bestR = -2f
        for (s in SCALES) {
            for (ix in -rangeX..rangeX step 2) {
                for (iy in -rangeY..rangeY step 2) {
                    val r = correlation(ref, live, s, ix * stepX, iy * stepY, stride = 2)
                    if (r > bestR) {
                        bestR = r; bestS = s; bestX = ix * stepX; bestY = iy * stepY
                    }
                }
            }
        }
        if (bestR <= -1f) return null

        val coarseS = bestS
        val coarseX = bestX
        val coarseY = bestY
        bestR = -2f
        for (s in floatArrayOf(coarseS / 1.05f, coarseS, coarseS * 1.05f)) {
            for (ix in -2..2) {
                for (iy in -2..2) {
                    val sx = coarseX + ix * stepX
                    val sy = coarseY + iy * stepY
                    val r = correlation(ref, live, s, sx, sy, stride = 1)
                    if (r > bestR) {
                        bestR = r; bestS = s; bestX = sx; bestY = sy
                    }
                }
            }
        }
        return if (bestR >= MIN_SIMILARITY) Alignment(bestX, bestY, bestS, bestR) else null
    }

    /**
     * 후보 변환(배율 [s], 이동 [sx], [sy])에서 두 윤곽선 격자가 얼마나 닮았는지 (-1~1, 피어슨 상관).
     * 겹치는 칸이 너무 적거나 한쪽이 무늬가 없으면(하늘, 벽) -1.
     */
    internal fun correlation(ref: EdgeMap, live: EdgeMap, s: Float, sx: Float, sy: Float, stride: Int): Float {
        val w = live.w
        val h = live.h
        var n = 0
        var sa = 0.0
        var sb = 0.0
        var saa = 0.0
        var sbb = 0.0
        var sab = 0.0
        var cells = 0
        for (y in 1 until h - 1 step stride) {
            val v = (y + 0.5f) / h
            val ry = 0.5f + (v - 0.5f - sy) / s
            val iy = (ry * h - 0.5f).roundToInt()
            for (x in 1 until w - 1 step stride) {
                cells++
                if (iy < 1 || iy > h - 2) continue
                val u = (x + 0.5f) / w
                val rx = 0.5f + (u - 0.5f - sx) / s
                val ix = (rx * w - 0.5f).roundToInt()
                if (ix < 1 || ix > w - 2) continue
                val a = ref[ix, iy].toDouble()
                val b = live[x, y].toDouble()
                n++
                sa += a; sb += b; saa += a * a; sbb += b * b; sab += a * b
            }
        }
        if (n < cells * MIN_OVERLAP || n < 2) return -1f
        val cov = sab - sa * sb / n
        val va = saa - sa * sa / n
        val vb = sbb - sb * sb / n
        if (va <= 1e-6 || vb <= 1e-6) return -1f
        return (cov / sqrt(va * vb)).toFloat()
    }
}

/**
 * 지평선(바다·땅과 하늘처럼 화면을 가로지르는 경계선) 찾기. 참고 사진이 없을 때 쓴다.
 *
 * 행마다 위아래 밝기 변화를 더해서, 화면 가로의 대부분에 걸쳐 이어지고
 * 다른 행보다 뚜렷하게 강한 행을 지평선으로 본다. 없으면 null.
 */
object HorizonFinder {
    /** 이 비율 이상의 칸에서 위아래 밝기 차이가 있어야 가로로 이어진 선으로 본다 */
    private const val MIN_COVERAGE = 0.6f
    /** 칸 하나에서 이 값보다 밝기 변화가 커야 선의 일부로 센다 (Sobel 값, 밝기 0~255 기준) */
    private const val MIN_STEP = 60f
    /** 지평선 행이 행 평균보다 이만큼은 강해야 한다 */
    private const val MIN_CONTRAST = 2.5f

    fun find(gray: FloatArray, w: Int = SceneMatcher.W, h: Int = SceneMatcher.H): Float? {
        require(gray.size == w * h)
        val strength = FloatArray(h)
        val coverage = FloatArray(h)
        for (y in 1 until h - 1) {
            var sum = 0f
            var count = 0
            for (x in 1 until w - 1) {
                val i = y * w + x
                val gy = (gray[i + w - 1] + 2 * gray[i + w] + gray[i + w + 1]) -
                    (gray[i - w - 1] + 2 * gray[i - w] + gray[i - w + 1])
                val a = kotlin.math.abs(gy)
                sum += a
                if (a > MIN_STEP) count++
            }
            strength[y] = sum
            coverage[y] = count.toFloat() / (w - 2)
        }
        var best = -1
        for (y in 1 until h - 1) {
            if (coverage[y] >= MIN_COVERAGE && (best < 0 || strength[y] > strength[best])) best = y
        }
        if (best < 0) return null
        val mean = (1 until h - 1).map { strength[it] }.average().toFloat()
        if (strength[best] < MIN_CONTRAST * mean) return null
        // 경계는 두 행 사이에 걸치므로 이웃 행과 세기로 가중 평균
        var weight = 0f
        var pos = 0f
        for (y in (best - 1)..(best + 1)) {
            if (y < 1 || y > h - 2) continue
            weight += strength[y]
            pos += strength[y] * (y + 0.5f)
        }
        return pos / weight / h
    }
}
