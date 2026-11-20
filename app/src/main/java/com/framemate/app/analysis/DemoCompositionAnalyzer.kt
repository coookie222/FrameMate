package com.framemate.app.analysis

import android.graphics.Bitmap
import android.graphics.RectF
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * **화면 테스트용 가짜 분석기.** 실제로 인물을 인식하지 않는다.
 *
 * 정수영 님의 분석 모듈이 완성되기 전까지 점수 배지·코칭 카드·인물 박스가
 * 제대로 표시되는지 확인하는 용도. 완성되면 MainActivity에서 교체하면 된다.
 */
class DemoCompositionAnalyzer : CompositionAnalyzer {

    @Volatile private var hasReference = false
    private val startTime = SystemClock.elapsedRealtime()

    override fun setReference(bitmap: Bitmap?) {
        hasReference = bitmap != null
    }

    override fun analyze(image: ImageProxy, onResult: (CompositionResult) -> Unit) {
        image.close() // 실제 분석기도 반드시 close!

        val t = (SystemClock.elapsedRealtime() - startTime) / 1000.0

        // 점수가 천천히 오르내리게
        val score = if (hasReference) (65 + 30 * sin(t / 2)).roundToInt() else null

        // 3초마다 팁이 바뀌게
        val tip = DEMO_TIPS[(t / 3).toInt() % DEMO_TIPS.size]

        // 인물 박스가 좌우로 살짝 움직이게
        val cx = 0.5f + 0.15f * sin(t / 1.5).toFloat()
        val subject = RectF(cx - 0.18f, 0.25f, cx + 0.18f, 0.9f)
        val target = if (hasReference) RectF(0.32f, 0.2f, 0.68f, 0.88f) else null

        onResult(
            CompositionResult(
                personDetected = true,
                score = score,
                tips = listOf(tip),
                subjectBox = subject,
                targetBox = target,
            )
        )
    }

    private companion object {
        val DEMO_TIPS = listOf(
            CoachingTip("인물이 너무 작게 보여요! 조금 더 가까이 찍어 보세요.", Direction.CLOSER),
            CoachingTip("인물을 화면 오른쪽으로 옮기면 삼분할 구도가 돼요.", Direction.RIGHT),
            CoachingTip("머리 위 여백이 너무 넓어요. 카메라를 조금 내려 보세요.", Direction.DOWN),
            CoachingTip("좋아요! 지금 구도 그대로 찍어 보세요."),
        )
    }
}
