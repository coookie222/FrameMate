package com.framemate.app.analysis

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.camera.core.ImageProxy

/**
 * 카메라 ↔ 구도 분석 모듈 사이의 약속(인터페이스).
 *
 * - 카메라 담당(이지현): 프레임을 넘기고, 결과를 화면에 표시
 * - 분석 담당(정수영): 이 인터페이스를 구현 (ML Kit 인물 인식 + 구도 점수)
 *
 * ## 좌표 기준 (중요)
 * 모든 좌표는 **카메라 영역(세로 3:4)을 0~1로 정규화한 값**으로 통일한다.
 * - 왼쪽 위 = (0, 0), 오른쪽 아래 = (1, 1)
 * - 참고 사진은 [setReference]에 넘어올 때 이미 화면과 똑같이 3:4로 가운데 잘려 있음
 * - 카메라 프레임은 센서 기준(가로 4:3)이라 `image.imageInfo.rotationDegrees`만큼
 *   회전하면 세로 3:4가 됨. ML Kit `InputImage.fromMediaImage(image, rotation)`을 쓰면
 *   결과 좌표가 회전된 기준으로 나오므로, 회전 후 너비·높이로 나눠 정규화하면 된다.
 */
interface CompositionAnalyzer {

    /**
     * 참고 사진이 바뀔 때 호출된다 (메인 스레드 아님).
     * [analyze]와 다른 스레드에서 동시에 불릴 수 있으니, 참고 사진 분석 결과는
     * `@Volatile` 변수 등에 저장할 것.
     * @param bitmap 3:4로 가운데 잘린 참고 사진. 참고 사진이 없으면 null (학습 모드 등).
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
    /** 구도 일치도 0~100. 참고 사진이 없거나 계산할 수 없으면 null */
    val score: Int? = null,
    /** 코칭 문구들. 중요한 것부터 정렬 (화면에는 첫 번째만 크게 표시) */
    val tips: List<CoachingTip> = emptyList(),
    /** 현재 인물 영역 (0~1 정규화, 디버깅·가이드용). 없으면 null */
    val subjectBox: RectF? = null,
    /** 참고 사진의 인물 영역 (0~1 정규화). 목표 위치 표시용. 없으면 null */
    val targetBox: RectF? = null,
) {
    companion object {
        val NONE = CompositionResult(personDetected = false)
    }
}

data class CoachingTip(
    val message: String,
    val direction: Direction = Direction.NONE,
)

/** 사용자가 움직여야 할 방향. 화면에 화살표로 표시된다. */
enum class Direction(val arrow: String) {
    LEFT("←"),
    RIGHT("→"),
    UP("↑"),
    DOWN("↓"),
    CLOSER("⊕"),   // 더 가까이 / 인물을 크게
    FARTHER("⊖"),  // 더 멀리 / 인물을 작게
    NONE(""),
}
