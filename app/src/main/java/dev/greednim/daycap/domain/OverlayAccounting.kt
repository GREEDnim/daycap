package dev.greednim.daycap.domain

/**
 * Pure overlay accounting used when turning raw UsageStats foreground
 * segments into tracked app usage.
 *
 * Only overlay time that actually overlaps a foreground segment of the same
 * package is removed. Since normal blocks now send the blocked app Home, the
 * overlay usually sits above the launcher and must not reduce the blocked
 * app's usage; if Home fails and the app stays foreground under the overlay,
 * the overlap covers all of it.
 */
object OverlayAccounting {
    data class Interval(
        val packageName: String,
        val startMs: Long,
        val endMs: Long,
    )

    fun overlapMs(
        packageName: String,
        segmentStartMs: Long,
        segmentEndMs: Long,
        overlays: List<Interval>,
    ): Long {
        if (segmentEndMs <= segmentStartMs) return 0L
        val clipped = overlays.asSequence()
            .filter { it.packageName == packageName }
            .map { maxOf(segmentStartMs, it.startMs) to minOf(segmentEndMs, it.endMs) }
            .filter { (start, end) -> end > start }
            .sortedBy { (start, _) -> start }
            .toList()
        if (clipped.isEmpty()) return 0L
        var covered = 0L
        var cursor = segmentStartMs
        for ((start, end) in clipped) {
            val effectiveStart = maxOf(start, cursor)
            if (end > effectiveStart) {
                covered += end - effectiveStart
                cursor = end
            }
        }
        return covered.coerceAtMost(segmentEndMs - segmentStartMs)
    }

    fun effectiveDurationMs(
        packageName: String,
        segmentStartMs: Long,
        segmentEndMs: Long,
        overlays: List<Interval>,
    ): Long {
        if (segmentEndMs <= segmentStartMs) return 0L
        val duration = segmentEndMs - segmentStartMs
        return (duration - overlapMs(packageName, segmentStartMs, segmentEndMs, overlays))
            .coerceAtLeast(0L)
    }
}
