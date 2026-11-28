package com.framemate.app.analysis

/**
 * 여행지 모드(포토스팟에서 들어온 따라 찍기)의 배경 중심 판단 결과.
 * 일반 모드에서는 [CompositionResult.scene]이 null이다.
 *
 * 좌표는 모두 미리보기 화면을 0~1로 정규화한 값.
 */
data class SceneCheck(
    val status: Status,
    /** 여행지 점수 0~100. 배경을 아직 못 찾았으면 null */
    val score: Int? = null,
    /** 배경이 참고 사진보다 화면에서 오른쪽(+)·아래(+)로 밀려 보이는 정도 */
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    /** 배경 크기 배율. 1보다 크면 참고 사진보다 크게(가깝게) 보임 */
    val scale: Float = 1f,
    /** 휴대폰 기울기(도). 시계 방향으로 기울면 +. 센서가 없거나 판단할 수 없으면 null */
    val rollDegrees: Float? = null,
    /** 화면 속 인물 높이 비율. 인물이 없으면 null */
    val personHeight: Float? = null,
    /** 인물이 배경의 주요 부분(윤곽선이 많은 곳)을 가리는지 */
    val personBlocks: Boolean = false,
    /** 가릴 때 인물이 옮기면 좋은 쪽. true = 화면 왼쪽 */
    val moveSubjectLeft: Boolean = false,
    /** 참고 사진 속 인물 자리까지 남은 거리 (+면 화면 오른쪽·아래로). 둘 다 인물이 있을 때만 */
    val personDx: Float? = null,
    val personDy: Float? = null,
    /** 지평선(가로로 길게 이어진 경계선)의 세로 위치. 못 찾으면 null */
    val horizonY: Float? = null,
    /** 지평선이 인물의 머리·목을 지나가는지 (참고 사진 없을 때) */
    val horizonThroughHead: Boolean = false,
    /** 가까운 3분의 1 세로선까지 인물이 옮겨야 할 거리 (+면 화면 오른쪽으로). 참고 사진 없을 때 */
    val personThirdDx: Float? = null,
) {
    enum class Status {
        /** 카메라 화면을 아직 못 읽음 */
        PREPARING,
        /** 화면에서 참고 사진의 배경을 찾는 중 */
        SEARCHING,
        /** 배경을 찾아서 맞춰 보는 중 */
        MATCHED,
        /** 참고 사진 없이 수평·지평선·인물 자리로 배경과의 조화를 보는 중 */
        FREE,
    }
}
