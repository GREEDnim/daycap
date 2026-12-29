package dev.greednim.daycap.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayAccountingTest {
    private val app = "com.instagram.android"
    private val launcher = "com.nothing.launcher"

    @Test
    fun `overlay over the blocked app is subtracted`() {
        // Old-style block: app stays foreground under the overlay.
        val segmentStart = 1_000L
        val segmentEnd = 31_000L
        val intervals = listOf(
            OverlayAccounting.Interval(app, 11_000L, 21_000L),
        )
        assertEquals(10_000L, OverlayAccounting.overlapMs(app, segmentStart, segmentEnd, intervals))
        assertEquals(
            20_000L,
            OverlayAccounting.effectiveDurationMs(app, segmentStart, segmentEnd, intervals),
        )
    }

    @Test
    fun `overlay above launcher after auto-home does not subtract from the app`() {
        // App foreground 0..60s; overlay starts when app is sent Home at 60s
        // and stays up for 20s while the launcher is foreground.
        val intervals = listOf(
            OverlayAccounting.Interval(app, 60_000L, 80_000L),
            OverlayAccounting.Interval(launcher, 60_000L, 80_000L),
        )
        assertEquals(
            0L,
            OverlayAccounting.overlapMs(app, 0L, 60_000L, intervals),
        )
        assertEquals(
            60_000L,
            OverlayAccounting.effectiveDurationMs(app, 0L, 60_000L, intervals),
        )
    }

    @Test
    fun `only the part of the overlay overlapping the app is subtracted`() {
        // App foreground 0..60s; overlay shown at 55s, Home at 60s, overlay stays 15s.
        val intervals = listOf(OverlayAccounting.Interval(app, 55_000L, 75_000L))
        assertEquals(5_000L, OverlayAccounting.overlapMs(app, 0L, 60_000L, intervals))
        assertEquals(
            55_000L,
            OverlayAccounting.effectiveDurationMs(app, 0L, 60_000L, intervals),
        )
    }

    @Test
    fun `overlay for another package is ignored`() {
        val intervals = listOf(
            OverlayAccounting.Interval("com.android.chrome", 0L, 30_000L),
        )
        assertEquals(0L, OverlayAccounting.overlapMs(app, 0L, 30_000L, intervals))
    }

    @Test
    fun `overlapping overlay intervals are not double counted`() {
        val intervals = listOf(
            OverlayAccounting.Interval(app, 5_000L, 15_000L),
            OverlayAccounting.Interval(app, 10_000L, 20_000L),
            OverlayAccounting.Interval(app, 12_000L, 14_000L),
        )
        // Union is 5..20 = 15s.
        assertEquals(15_000L, OverlayAccounting.overlapMs(app, 0L, 30_000L, intervals))
        assertEquals(
            15_000L,
            OverlayAccounting.effectiveDurationMs(app, 0L, 30_000L, intervals),
        )
    }

    @Test
    fun `empty or inverted segments yield zero`() {
        val intervals = listOf(OverlayAccounting.Interval(app, 0L, 30_000L))
        assertEquals(0L, OverlayAccounting.overlapMs(app, 10_000L, 10_000L, intervals))
        assertEquals(0L, OverlayAccounting.overlapMs(app, 20_000L, 10_000L, intervals))
        assertEquals(0L, OverlayAccounting.effectiveDurationMs(app, 20_000L, 10_000L, intervals))
    }
}
