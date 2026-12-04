package com.framemate.app.analysis

import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

/**
 * 카메라 ↔ 구도 분석 모듈 사이의 약속(인터페이스).
 *
 * - 카메라 담당(이지현): 프레임을 넘기고, 결과를 화면에 표시
 * - 분석 담당: 이 인터페이스를 구현 (ML Kit 인물 인식 + 구도 점수)
 *
 * ## 좌표 기준 (중요)
 * 모든 좌표는 **실제 미리보기 영역을 0~1로 정규화한 값**으로 통일한다.
 * 따라 찍기·학습 카메라 모두 미리보기가 남는 화면 전체를 쓴다(기본 세로 2:3). setViewport로 실제 크기를 전달한다.
 * - 왼쪽 위 = (0, 0), 오른쪽 아래 = (1, 1)
 * - 참고 사진은 [setReference]에 넘어올 때 이미 화면과 똑같이 2:3으로 가운데 잘려 있음
 * - 실시간 ML Kit 좌표에는 프레임 회전뿐 아니라 센서→화면 변환을 적용한다.
 *   FrameAnalyzer가 updateViewTransform을 전달하고 CameraScreen이 화면 크기를 전달한다.
 *   프레임 전체를 단순히 너비·높이로 나누면 PreviewView의 크롭과 어긋날 수 있다.
 */
interface CompositionAnalyzer : AutoCloseable {
    /** 기본 구현으로 기존 데모/다른 팀 분석기와 호환한다. */
    fun setGoal(goal: ShootingGoal) {}
    fun setViewport(width: Int, height: Int) {}
    fun updateViewTransform(sensorToView: Matrix?) {}
    fun isCurrent(result: CompositionResult): Boolean = true
    /** 참고 사진에서 찾은 인물 (분석 전이거나 없으면 null). 여행지 모드 실루엣 자리에 쓴다 */
    fun referencePerson(): PersonFrame? = null
    override fun close() {}


    /**
     * 참고 사진이 바뀔 때 호출된다 (메인/백그라운드 스레드 모두 가능).
     * [analyze]와 다른 스레드에서 동시에 불릴 수 있으니, 참고 사진 분석 결과는
     * 적절히 동기화하고 오래된 사진의 비동기 결과는 무시할 것.
     * @param bitmap 2:3으로 가운데 잘린 참고 사진. 참고 사진이 없으면 null (학습 모드 등).
     */
    fun setReference(bitmap: Bitmap?)

    /**
     * 카메라 프레임 1장을 분석한다 (백그라운드 스레드에서 호출됨).
     *
     * 반드시 지켜야 할 것:
     * 1. 분석이 끝나면 **`image.close()`** 를 호출할 것 (안 하면 카메라 분석이 멈춤)
     * 2. 성공·실패와 관계없이 **[onResult]를 정확히 한 번** 호출할 것
     *    (안 부르면 다음 프레임이 안 들어옴. 실패하면 [CompositionResult.NONE] 전달)
     */
    fun analyze(image: ImageProxy, onResult: (CompositionResult) -> Unit)
}

/** 분석 결과. 화면 표시에 필요한 것만 담는다. */
data class CompositionResult(
    /** 화면에 인물이 잡혔는지 */
    val personDetected: Boolean,
    /**
     * 구도 일치도 0~100. 목표의 기준이 없거나 계산할 수 없으면 null.
     * 여행지 모드에서 [scene]이 있으면 인물 점수가 아니라 여행지(배경 중심) 점수다.
     */
    val score: Int? = null,
    /** 코칭 문구들. 중요한 것부터 정렬 (화면에는 첫 번째만 크게 표시) */
    val tips: List<CoachingTip> = emptyList(),
    /** 현재 인물 영역 (0~1 정규화, 디버깅·가이드용). 없으면 null */
    val subjectBox: RectF? = null,
    /** 참고 사진의 인물 영역 (0~1 정규화). 목표 위치 표시용. 없으면 null */
    val targetBox: RectF? = null,
    /** 분석 설정이 바뀐 후 큐에 남은 이전 결과를 걸러내는 버전. */
    val revision: Long = 0,
    /** 분석에 사용한 정규화된 인물 중심·크기·여백. */
    val subject: PersonFrame? = null,
    val target: PersonFrame? = null,
    /** 여행지 모드의 배경 중심 판단. 일반 모드에서는 null (카메라 쪽 TravelSceneAnalyzer가 채움) */
    val scene: SceneCheck? = null,
) {
    companion object {
        val NONE = CompositionResult(personDetected = false)
    }
}

data class CoachingTip(
    val message: String,
    val direction: Direction = Direction.NONE,
)

/** LEFT/RIGHT/UP/DOWN은 화면 안에서 인물이 이동할 방향. 거리 안내는 촬영자 기준. */
enum class Direction(val arrow: String) {
    LEFT("←"),
    RIGHT("→"),
    UP("↑"),
    DOWN("↓"),
    CLOSER("⊕"),   // 더 가까이 / 인물을 크게
    FARTHER("⊖"),  // 더 멀리 / 인물을 작게
    NONE(""),
}
