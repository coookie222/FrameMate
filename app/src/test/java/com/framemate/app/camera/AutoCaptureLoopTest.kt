package com.framemate.app.camera

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoCaptureLoopTest {
    private class Recorder {
        val countdowns = mutableListOf<Int?>()
        var waited = 0L
        var freshWaits = 0
        var shots = 0
    }

    private fun run(canShootAnswers: List<Boolean>): Recorder = runBlocking {
        val r = Recorder()
        val answers = ArrayDeque(canShootAnswers)
        runAutoCapture(
            steps = 2,
            stepMs = 300L,
            wait = { r.waited += it },
            onCountdown = { r.countdowns += it },
            canShoot = { answers.removeFirst() },
            awaitFreshResult = { r.freshWaits++ },
            shoot = { r.shots++ },
        )
        r
    }

    @Test fun freshResultShootsAfterCountdown() {
        val r = run(listOf(true))
        assertEquals(listOf(2, 1, null), r.countdowns)
        assertEquals(600L, r.waited)
        assertEquals(0, r.freshWaits)
        assertEquals(1, r.shots)
    }

    @Test fun staleResultWaitsForFreshOneAndRestartsCountdown() {
        // 분석이 잠깐 늦어 첫 카운트다운 끝에 결과가 오래됨 → 새 결과가 오면 다시 카운트다운 후 촬영
        val r = run(listOf(false, true))
        assertEquals(1, r.freshWaits)
        assertEquals(listOf(2, 1, null, 2, 1, null), r.countdowns)
        assertEquals(1, r.shots)
    }

    @Test fun keepsRecoveringUntilResultIsFresh() {
        val r = run(listOf(false, false, false, true))
        assertEquals(3, r.freshWaits)
        assertEquals(1, r.shots)
    }
}
