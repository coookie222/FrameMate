package com.framemate.app.analysis

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

internal interface PoseBackend : AutoCloseable {
    fun detect(image: InputImage): Task<List<Landmark>>
}

private val directExecutor = Executor { it.run() }

private class MlKitPoseBackend(mode: Int) : PoseBackend {
    private val detector = PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(mode).build())
    override fun detect(image: InputImage): Task<List<Landmark>> =
        detector.process(image).continueWith(directExecutor) { task ->
            val pose = task.getResult(Exception::class.java)
            pose.allPoseLandmarks.map { Landmark(it.landmarkType, it.position.x, it.position.y, it.inFrameLikelihood) }
        }
    override fun close() = detector.close()
}

/** Single rear-camera person; estimates a visible-joint envelope, not a silhouette. */
class MlKitCompositionAnalyzer internal constructor(
    private val live: PoseBackend,
    private val still: PoseBackend,
    private val liveInput: (ImageProxy) -> InputImage?,
) : CompositionAnalyzer {
    constructor() : this(
        MlKitPoseBackend(PoseDetectorOptions.STREAM_MODE),
        MlKitPoseBackend(PoseDetectorOptions.SINGLE_IMAGE_MODE),
        ::cameraInput,
    )

    private val lock = Any()
    private var closed = false
    private var revision = 0L
    private var referenceId = 0L
    private var reference: PersonFrame? = null
    private var referenceMessage = "참고 사진을 선택하거나 학습 목표를 골라 주세요"
    private var goal = ShootingGoal.REFERENCE
    private var sensorToView: Matrix? = null
    private var viewWidth = 0
    private var viewHeight = 0
    private val smoother = FrameSmoother()
    private val busy = AtomicBoolean(false)

    private fun resetLocked() { revision++; smoother.reset() }

    override fun setGoal(goal: ShootingGoal) = synchronized(lock) {
        if (!closed && this.goal != goal) { this.goal = goal; resetLocked() }
    }

    override fun setViewport(width: Int, height: Int) = synchronized(lock) {
        if (!closed && (viewWidth != width || viewHeight != height)) {
            viewWidth = width; viewHeight = height; resetLocked()
        }
    }

    override fun updateViewTransform(sensorToView: Matrix?) = synchronized(lock) {
        val previous = this.sensorToView?.let { FloatArray(9).also(it::getValues) }
        val next = sensorToView?.let { FloatArray(9).also(it::getValues) }
        if (!closed && !java.util.Arrays.equals(previous, next)) {
            this.sensorToView = sensorToView?.let(::Matrix)
            resetLocked()
        }
    }

    override fun isCurrent(result: CompositionResult): Boolean = synchronized(lock) {
        !closed && result.revision == revision
    }

    override fun referencePerson(): PersonFrame? = synchronized(lock) { if (closed) null else reference }

    override fun setReference(bitmap: Bitmap?) {
        synchronized(lock) {
            if (closed) return
            val request = ++referenceId
            resetLocked()
            reference = null
            referenceMessage = if (bitmap == null) "참고 사진을 선택하거나 학습 목표를 골라 주세요" else "참고 사진의 인물을 분석하고 있어요"
            if (bitmap == null) return
            try {
                val input = InputImage.fromBitmap(bitmap, 0)
                val normalize = Matrix().apply { setScale(1f / bitmap.width, 1f / bitmap.height) }
                // No recycling: ML Kit may still be reading a superseded bitmap.
                still.detect(input).addOnCompleteListener(directExecutor) { task ->
                    synchronized(lock) {
                        if (closed || request != referenceId) return@addOnCompleteListener
                        reference = if (task.isSuccessful) PersonGeometry.extract(task.result, normalize) else null
                        referenceMessage = if (!task.isSuccessful) "참고 사진 분석에 실패했어요. 다른 사진을 선택하세요"
                            else if (reference == null) "참고 사진에서 인물을 찾지 못했어요. 양쪽 어깨와 얼굴 또는 골반이 보이는 사진을 선택하세요"
                            else "참고 사진 분석 완료"
                        resetLocked()
                    }
                }
            } catch (_: Exception) {
                referenceMessage = "참고 사진 분석에 실패했어요. 다른 사진을 선택하세요"
            }
        }
    }

    override fun analyze(image: ImageProxy, onResult: (CompositionResult) -> Unit) {
        val ownsBusy = busy.compareAndSet(false, true)
        val finished = AtomicBoolean(false)
        fun finish(result: CompositionResult) {
            if (!finished.compareAndSet(false, true)) return
            try { image.close() } finally {
                if (ownsBusy) busy.set(false)
                onResult(result)
            }
        }
        fun unavailable(message: String): CompositionResult = synchronized(lock) {
            CompositionResult(false, tips = listOf(CoachingTip(message)), revision = revision)
        }
        if (!ownsBusy) { finish(unavailable("분석 중이에요")); return }
        val prepared = try {
            synchronized(lock) {
                if (closed) { finish(unavailable("분석이 종료되었어요")); return }
                revision to sensorToView?.let {
                    PersonGeometry.liveTransform(image.width, image.height, image.imageInfo.rotationDegrees,
                        image.imageInfo.sensorToBufferTransformMatrix, it, viewWidth, viewHeight)
                }
            }
        } catch (_: Exception) {
            synchronized(lock) { smoother.reset() }
            finish(unavailable("카메라 좌표를 읽지 못했어요"))
            return
        }
        val (startRevision, transform) = prepared
        if (transform == null) { finish(unavailable("카메라 화면을 준비하고 있어요")); return }
        try {
            val input = liveInput(image)
            if (input == null) {
                synchronized(lock) { smoother.reset() }
                finish(unavailable("카메라 이미지를 읽지 못했어요"))
                return
            }
            live.detect(input).addOnCompleteListener(directExecutor) { task ->
                val result = try { synchronized(lock) {
                    when {
                        closed || revision != startRevision -> CompositionResult.NONE.copy(revision = startRevision)
                        !task.isSuccessful -> {
                            smoother.reset()
                            unavailable("인물 분석에 실패했어요. 카메라를 다시 열어 주세요")
                        }
                        else -> {
                            val frame = PersonGeometry.extract(task.result, transform)
                            if (frame == null) {
                                smoother.reset()
                                unavailable("한 명의 양쪽 어깨와 얼굴 또는 골반이 화면 안에 보이도록 담아 주세요")
                            } else {
                                val current = smoother.update(frame)
                                val evaluated = CompositionScorer.evaluate(current, reference, goal)
                                CompositionResult(true, evaluated?.score,
                                    listOf(evaluated?.tip ?: CoachingTip(referenceMessage)),
                                    current.toRect(), evaluated?.target?.toRect(), revision,
                                    current, evaluated?.target)
                            }
                        }
                    }
                }
                } catch (_: Exception) {
                    synchronized(lock) { smoother.reset() }
                    unavailable("인물 분석 결과를 읽지 못했어요")
                }
                finish(result)
            }
        } catch (_: Exception) {
            synchronized(lock) { smoother.reset() }
            finish(unavailable("인물 분석에 실패했어요. 카메라를 다시 열어 주세요"))
        }
    }

    override fun close() = synchronized(lock) {
        if (!closed) {
            closed = true
            referenceId++
            resetLocked()
            try { live.close() } finally { still.close() }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun cameraInput(image: ImageProxy): InputImage? =
    image.image?.let { InputImage.fromMediaImage(it, image.imageInfo.rotationDegrees) }
