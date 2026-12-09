package com.kotlin_compose_minimal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PulseMonitoringTest {
    @Test
    fun pulseScoresActiveSignalsAndLeavesMissingDataUnknown() {
        val stable = PulseSnapshot.stableDemo
        assertEquals(60, stable.bpm)
        assertTrue(requireNotNull(PulseSnapshot.dumpDemo.bpm) >= PulseSnapshot.ALERT_BPM)
        assertNull(stable.copy(change1h = null).bpm)
        assertNull(stable.copy(sellShare5m = 1.1).bpm)
        val live = stable.copy(observedAtMs = 1_000L)
        assertTrue(live.isFresh(91_000L))
        assertFalse(live.isFresh(91_001L))
        assertTrue(live.isFresh(999L))
        assertFalse(stable.copy(observedAtMs = 10_000L).isFresh(0L))
    }

    @Test
    fun shakeRequiresSeparatedPeaksAndHasACooldown() {
        val detector = PulseShakeDetector()
        assertFalse(detector.sample(30f, 1000))
        assertFalse(detector.sample(30f, 1220))
        assertFalse(detector.sample(10f, 1260))
        assertTrue(detector.sample(30f, 1300))
        assertFalse(detector.sample(10f, 1550))
        assertFalse(detector.sample(30f, 1620))
        assertFalse(detector.sample(10f, 3800))
        assertFalse(detector.sample(30f, 3900))
        assertFalse(detector.sample(10f, 4030))
        assertTrue(detector.sample(30f, 4200))
    }

    @Test
    fun detectsDeclineAcrossPoolsWithoutTreatingMissingPoolsAsZero() {
        val monitor = PulseMonitor()
        val first = 1_000_000L
        fun pool(id: String, usd: Double) = PulsePool(id, id, usd, false, null)
        val start = PulseSnapshot.stableDemo.copy(
            mint = "tracked", observedAtMs = first, pools = listOf(pool("a", 20_000.0), pool("b", 8_000.0), pool("c", 4_000.0)),
        )
        val baseline = monitor.observe(start)
        assertTrue(baseline.pools.all { it.declineUsd == null })
        val active = monitor.observe(start.copy(observedAtMs = first + 58_000,
            pools = listOf(pool("a", 15_000.0), pool("b", 9_000.0), pool("d", 1_000.0))))
        assertEquals(listOf("a", "b", "d"), active.pools.map { it.pool.address })
        assertEquals(5_000.0, active.pools[0].declineUsd)
        assertEquals(25.0, active.pools[0].declinePercent)
        assertEquals(first, active.pools[0].baselineAtMs)
        assertTrue(active.isAlert(140))
        assertEquals(0.0, active.pools[1].declineUsd)
        assertNull(active.pools[2].declineUsd)
        val expired = monitor.observe(start.copy(observedAtMs = first + 400_000))
        assertTrue(expired.pools.all { it.declineUsd == null })
    }

    @Test
    fun replayStartsAtBaselineAndAvoidsDuplicateCachedFrames() {
        val monitor = PulseMonitor()
        val (baseline, demoAlert) = simulatedPulseFrames(2_000_000)
        assertTrue(monitor.journal("token", baseline, 140, emptyList()).isEmpty())
        val initial = monitor.journal("token", demoAlert, 140, emptyList())
        assertEquals(listOf(baseline, demoAlert), initial.single().frames)
        assertEquals(initial, monitor.journal("token", demoAlert, 140, initial))
        val recovery = baseline.copy(atMs = demoAlert.atMs + 35_000)
        val closed = monitor.journal("token", recovery, 140, initial)
        assertEquals(listOf(baseline, demoAlert, recovery), closed.single().frames)
        assertFalse(closed.single().simulated)
    }

    @Test
    fun hapticsUseFiniteBurstsAndStrengthProfiles() {
        val (timing, soft) = pulseVibration(166, 1)
        val (_, strong) = pulseVibration(166, 3)
        assertEquals(3, soft.count { it == 75 })
        assertEquals(3, strong.count { it == 235 })
        assertEquals(60_000 / 166 * 2L + 105L, timing.sum())
    }
}
