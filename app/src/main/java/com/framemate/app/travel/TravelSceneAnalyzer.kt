package com.framemate.app.travel

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.CompositionResult
import com.framemate.app.analysis.PersonFrame
import com.framemate.app.analysis.ShootingGoal
import com.framemate.app.analysis.TravelMode
import com.framemate.app.analysis.UpperBody
import com.framemate.app.analysis.upperBody
import kotlin.math.exp
import kotlin.math.ln

/**
 * 여행지 모드 분석기. 인물 분석기([inner], 분석 모듈 그대로)를 감싸서
 * 참고 사진과 **배경 윤곽선**을 비교하고, 수평·인물 어울림을 더해 여행지 점수를 만든다.
 *
 * - 인물 분석 결과는 그대로 받고, [CompositionResult.score]만 여행지 점수로 바꾸고
 *   [CompositionResult.scene]에 판단 내용을 담는다. (점수 배지·자동 촬영·결과 화면이 그대로 동작)
 * - 참고 사진이 있으면 배경 윤곽선 비교, 없으면 수평·지평선·인물 자리로 배경과의 조화를 본다.
 * - "풍경만" / "인물과 함께" 모드와 상반신 실루엣 자리는 [setPersonGuide]로 받는다.
 * - 목표가 "참고 비교"(기본)가 아니면(인물 중심, 삼분할 등을 직접 고른 경우) 인물 분석 결과를 그대로 돌려준다.
 * - 프레임 밝기는 [inner]가 이미지를 닫기 전에 먼저 읽는다.
 */
class TravelSceneAnalyzer(private val inner: CompositionAnalyzer) : CompositionAnalyzer {

    private val lock = Any()
    private var goal = ShootingGoal.REFERENCE
    private var sensorToView: Matrix? = null
    private var viewWidth = 0
    private var viewHeight = 0

    @Volatile private var reference: EdgeMap? = null
    @Volatile private var referenceVersion = 0L
    @Volatile private var rollDegrees: Float? = null

    // 인물 안내 설정 (화면에서 바꿈). modeChoice가 null이면 자동:
    // 참고 사진에 인물이 있으면 "인물과 함께", 없으면 "풍경만"
    @Volatile private var modeChoice: TravelMode? = null
    @Volatile private var silhouetteVisible = true
    @Volatile private var silhouetteOffsetX = 0f
    @Volatile private var silhouetteOffsetY = 0f
    @Volatile private var silhouetteScale = 1f
    // 포토스팟에 저장된 인물 위치 (참고 사진 원본 기준)와 그 사진의 세로 ÷ 가로
    @Volatile private var placement: PersonPlacement? = null
    @Volatile private var placementPhotoAspect: Float? = null

    // 모드·실루엣 표시·포토스팟 위치가 바뀌면 올라간다. 이전 설정으로 만든 결과는 isCurrent에서 거른다.
    // 실루엣을 끌어 옮기거나 크기를 바꾸는 중에는 올리지 않는다 (드래그 중 결과가 계속 버려지지 않게).
    @Volatile private var guideVersion = 0L
    // 화면 크기·변환이 바뀌면 올라간다. 흔들림 보정 상태를 비우는 데 쓴다.
    @Volatile private var viewVersion = 0L
    private var smoothViewVersion = 0L

    // 분석 스레드에서만 쓰는 흔들림 줄이기 상태
    private var smoothVersion = -1L
    private var smoothed: Alignment? = null
    private var misses = 0

    /** 휴대폰 기울기(도). 화면 쪽 센서에서 계속 넣어 준다. */
    fun setDeviceRoll(degrees: Float?) {
        rollDegrees = degrees
    }

    /**
     * 인물 안내 설정.
     * @param mode 촬영 모드. null이면 자동 (참고 사진에 인물이 있으면 "인물과 함께")
     * @param showSilhouette "인물과 함께"에서 실루엣 자리를 안내할지
     * @param scale 사용자가 두 손가락으로 조절한 실루엣 크기 배율
     * @param offsetX 사용자가 실루엣을 옮긴 거리 (화면 비율)
     */
    fun setPersonGuide(mode: TravelMode?, showSilhouette: Boolean, scale: Float, offsetX: Float, offsetY: Float) {
        val changed = mode != modeChoice || showSilhouette != silhouetteVisible
        modeChoice = mode
        silhouetteVisible = showSilhouette
        silhouetteScale = scale
        silhouetteOffsetX = offsetX
        silhouetteOffsetY = offsetY
        if (changed) guideVersion++
    }

    /**
     * 포토스팟에 저장된 인물 위치. 있으면 실루엣 자동 위치보다 먼저 쓴다.
     * @param photoAspect 참고 사진 **원본**의 세로 ÷ 가로 (아직 모르면 null → 자동 위치)
     */
    fun setPlacement(placement: PersonPlacement?, photoAspect: Float?) {
        val changed = placement != this.placement || photoAspect != placementPhotoAspect
        this.placement = placement
        placementPhotoAspect = photoAspect
        if (changed) guideVersion++
    }

    override fun setGoal(goal: ShootingGoal) {
        synchronized(lock) { this.goal = goal }
        inner.setGoal(goal)
    }

    override fun setViewport(width: Int, height: Int) {
        synchronized(lock) {
            if (viewWidth != width || viewHeight != height) viewVersion++
            viewWidth = width; viewHeight = height
        }
        inner.setViewport(width, height)
    }

    override fun updateViewTransform(sensorToView: Matrix?) {
        synchronized(lock) {
            if (sensorToView != this.sensorToView) viewVersion++
            this.sensorToView = sensorToView?.let(::Matrix)
        }
        inner.updateViewTransform(sensorToView)
    }

    override fun isCurrent(result: CompositionResult): Boolean =
        inner.isCurrent(result) && (result.scene == null || result.scene.guideVersion == guideVersion)

    override fun referencePerson(): PersonFrame? = inner.referencePerson()

    override fun setReference(bitmap: Bitmap?) {
        reference = bitmap?.let { runCatching { SceneMatcher.edges(SceneImages.grayFromBitmap(it)) }.getOrNull() }
        referenceVersion++
        inner.setReference(bitmap)
    }

    override fun analyze(image: ImageProxy, onResult: (CompositionResult) -> Unit) {
        val ref = reference
        val version = referenceVersion
        val (useScene, viewToBuffer, vw, vh) = synchronized(lock) {
            val matrix = sensorToView?.let { toView ->
                val viewToSensor = Matrix()
                if (!toView.invert(viewToSensor)) null
                else Matrix().apply { setConcat(image.imageInfo.sensorToBufferTransformMatrix, viewToSensor) }
            }
            Prepared(goal == ShootingGoal.REFERENCE, matrix, viewWidth, viewHeight)
        }

        var gray: FloatArray? = null
        var alignment: Alignment? = null
        var horizon: Float? = null
        // 화면 크기·변환이 바뀌면 이전 화면 기준으로 맞춰 둔 흔들림 보정 값을 버린다 (분석 스레드)
        val view = viewVersion
        if (view != smoothViewVersion) {
            smoothViewVersion = view
            smoothed = null
            misses = 0
            smoothedHorizon = null
            horizonMisses = 0
        }
        if (useScene) {
            gray = if (viewToBuffer != null && vw > 0 && vh > 0) {
                runCatching { SceneImages.grayFromFrame(image, viewToBuffer, vw, vh) }.getOrNull()
            } else null
            if (ref != null) {
                alignment = gray?.let { smooth(version, SceneMatcher.align(ref, SceneMatcher.edges(it))) }
            } else {
                horizon = gray?.let { smoothHorizon(HorizonFinder.find(it)) }
            }
        }
        val prepared = gray != null
        val roll = rollDegrees
        // 미리보기 세로 ÷ 가로 (자동 실루엣 어깨 폭 계산용)
        val aspect = if (vw > 0 && vh > 0) vh.toFloat() / vw else 1.5f

        inner.analyze(image) { result ->
            onResult(
                when {
                    !useScene -> result
                    ref != null -> withScene(result, ref, prepared, alignment, roll, aspect)
                    else -> withFreeScene(result, horizon, roll, aspect)
                }
            )
        }
    }

    /** 지금 적용할 모드와 실루엣 (자동 자리 / 옮긴 자리) */
    private class PersonGuide(val mode: TravelMode, val base: UpperBody?, val target: UpperBody?)

    private fun personGuide(referencePerson: PersonFrame?, ref: EdgeMap?, aspect: Float): PersonGuide {
        val mode = modeChoice ?: if (referencePerson != null) TravelMode.WITH_PERSON else TravelMode.SCENERY
        if (mode == TravelMode.SCENERY) return PersonGuide(mode, null, null)
        // 포토스팟 인물 위치는 참고 사진이 있을 때만 (원본 기준 → 화면 기준으로 변환, aspect는 화면 세로 ÷ 가로)
        val fromSpot = if (ref != null) {
            val p = placement
            val photoAspect = placementPhotoAspect
            if (p != null && photoAspect != null) SilhouettePlanner.fromPlacement(p, photoAspect, aspect) else null
        } else null
        val base = SilhouettePlanner.plan(referencePerson?.upperBody(), ref, aspect, placement = fromSpot)
        val target = if (silhouetteVisible) {
            SilhouettePlanner.adjusted(base, silhouetteScale, silhouetteOffsetX, silhouetteOffsetY)
        } else null
        return PersonGuide(mode, base, target)
    }

    /** 참고 사진 없음: 수평·지평선, "인물과 함께"면 인물 자리(실루엣 또는 3분의 1 선)로 판단 */
    private fun withFreeScene(result: CompositionResult, horizon: Float?, roll: Float?, aspect: Float): CompositionResult {
        val version = guideVersion
        val guide = personGuide(null, null, aspect)
        val person = result.subject?.takeIf { result.personDetected && guide.mode == TravelMode.WITH_PERSON }
        val scene = TravelScorer.evaluateFree(
            rollDegrees = roll,
            horizonY = horizon,
            person = person,
            target = guide.target,
            requirePerson = guide.target != null,
            mode = guide.mode,
            silhouetteBase = guide.base,
        ).copy(guideVersion = version)
        return result.copy(score = scene.score, scene = scene)
    }

    // 지평선 위치 흔들림 줄이기 (분석 스레드 전용)
    private var smoothedHorizon: Float? = null
    private var horizonMisses = 0

    private fun smoothHorizon(next: Float?): Float? {
        if (next == null) {
            horizonMisses++
            if (horizonMisses >= 3) smoothedHorizon = null
            return smoothedHorizon
        }
        horizonMisses = 0
        val previous = smoothedHorizon
        // 갑자기 크게 바뀌면(다른 선을 잡음) 새 값으로 바로 바꿈
        val merged = if (previous == null || kotlin.math.abs(previous - next) > 0.15f) next else blend(previous, next)
        smoothedHorizon = merged
        return merged
    }

    private fun withScene(
        result: CompositionResult,
        ref: EdgeMap,
        prepared: Boolean,
        alignment: Alignment?,
        roll: Float?,
        aspect: Float,
    ): CompositionResult {
        val referencePerson = inner.referencePerson()
        val version = guideVersion
        val guide = personGuide(referencePerson, ref, aspect)
        // "풍경만"이면 화면에 사람이 있어도 점수에 넣지 않는다
        val person = result.subject?.takeIf { result.personDetected && guide.mode == TravelMode.WITH_PERSON }
        val occlusion = if (alignment != null && person != null) {
            SceneOcclusion.check(ref, alignment, person, referencePerson)
        } else null
        val scene = TravelScorer.evaluate(
            prepared = prepared,
            alignment = alignment,
            rollDegrees = roll,
            person = person,
            target = guide.target,
            personBlocks = occlusion?.blocks == true,
            moveSubjectLeft = occlusion?.moveLeft == true,
            requirePerson = guide.target != null,
            mode = guide.mode,
            silhouetteBase = guide.base,
        ).copy(guideVersion = version)
        return result.copy(score = scene.score, scene = scene)
    }

    /** 프레임마다 조금씩 흔들리는 결과를 부드럽게. 두 번 연속 못 찾으면 "못 찾음"으로 본다. */
    private fun smooth(version: Long, next: Alignment?): Alignment? {
        if (version != smoothVersion) {
            smoothVersion = version
            smoothed = null
            misses = 0
        }
        val previous = smoothed
        if (next == null) {
            misses++
            if (misses >= 2) smoothed = null
            return smoothed
        }
        misses = 0
        val merged = if (previous == null) next else Alignment(
            dx = blend(previous.dx, next.dx),
            dy = blend(previous.dy, next.dy),
            scale = exp(blend(ln(previous.scale), ln(next.scale))),
            similarity = next.similarity,
        )
        smoothed = merged
        return merged
    }

    private fun blend(old: Float, new: Float) = old * 0.5f + new * 0.5f

    override fun close() = inner.close()

    private data class Prepared(val useScene: Boolean, val viewToBuffer: Matrix?, val width: Int, val height: Int)
}

/** 참고 사진·카메라 프레임 → [SceneMatcher.W]×[SceneMatcher.H] 밝기 격자 (칸마다 3×3 점 평균) */
internal object SceneImages {
    private const val SUB = 3

    fun grayFromBitmap(bitmap: Bitmap): FloatArray {
        val sw = SceneMatcher.W * SUB
        val sh = SceneMatcher.H * SUB
        val small = Bitmap.createScaledBitmap(bitmap, sw, sh, true)
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        // 호출한 쪽의 사진은 건드리지 않고, 새로 만든 작은 사진만 정리
        if (small !== bitmap) small.recycle()
        val out = FloatArray(SceneMatcher.W * SceneMatcher.H)
        for (y in 0 until sh) {
            for (x in 0 until sw) {
                val c = px[y * sw + x]
                val lum = ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000f
                out[(y / SUB) * SceneMatcher.W + x / SUB] += lum / (SUB * SUB)
            }
        }
        return out
    }

    /** YUV 프레임의 밝기(Y)만 읽는다. [viewToBuffer]: 미리보기 화면 픽셀 → 프레임 픽셀 */
    fun grayFromFrame(image: ImageProxy, viewToBuffer: Matrix, viewWidth: Int, viewHeight: Int): FloatArray? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val sw = SceneMatcher.W * SUB
        val sh = SceneMatcher.H * SUB
        val points = FloatArray(sw * sh * 2)
        for (y in 0 until sh) {
            for (x in 0 until sw) {
                val i = (y * sw + x) * 2
                points[i] = (x + 0.5f) / sw * viewWidth
                points[i + 1] = (y + 0.5f) / sh * viewHeight
            }
        }
        viewToBuffer.mapPoints(points)
        val maxX = image.width - 1
        val maxY = image.height - 1
        val limit = buffer.limit()
        val out = FloatArray(SceneMatcher.W * SceneMatcher.H)
        for (y in 0 until sh) {
            for (x in 0 until sw) {
                val i = (y * sw + x) * 2
                val bx = points[i].toInt().coerceIn(0, maxX)
                val by = points[i + 1].toInt().coerceIn(0, maxY)
                val index = (by * rowStride + bx * pixelStride).coerceAtMost(limit - 1)
                val lum = (buffer.get(index).toInt() and 0xFF).toFloat()
                out[(y / SUB) * SceneMatcher.W + x / SUB] += lum / (SUB * SUB)
            }
        }
        return out
    }
}
