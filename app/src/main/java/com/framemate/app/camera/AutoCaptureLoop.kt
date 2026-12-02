package com.framemate.app.camera

/**
 * 자동 촬영 카운트다운. 화면 코드와 떼어 내서 단위 테스트로 확인한다.
 *
 * 1. [steps]부터 1까지 [stepMs] 간격으로 [onCountdown]을 부른다.
 * 2. 끝나면 [canShoot]으로 지금 찍어도 되는지(화면이 켜져 있고, 최신 결과가 기준 이상인지) 다시 확인한다.
 * 3. 찍어도 되면 [shoot]을 한 번 부르고 끝낸다.
 * 4. 결과가 오래돼서 못 찍었으면 [awaitFreshResult]로 새 결과를 기다렸다가 1번부터 다시 한다.
 *    (분석이 잠깐 늦어졌다가 돌아와도 자동 촬영이 멈추지 않게)
 *
 * 점수가 떨어지거나 화면을 벗어나면 호출한 쪽(LaunchedEffect)이 이 함수를 취소한다.
 */
internal suspend fun runAutoCapture(
    steps: Int,
    stepMs: Long,
    wait: suspend (Long) -> Unit,
    onCountdown: (Int?) -> Unit,
    canShoot: () -> Boolean,
    awaitFreshResult: suspend () -> Unit,
    shoot: () -> Unit,
) {
    while (true) {
        for (n in steps downTo 1) {
            onCountdown(n)
            wait(stepMs)
        }
        onCountdown(null)
        if (canShoot()) {
            shoot()
            return
        }
        awaitFreshResult()
    }
}
