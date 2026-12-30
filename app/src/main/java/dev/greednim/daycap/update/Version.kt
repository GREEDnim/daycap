package dev.greednim.daycap.update

import kotlin.math.max

/** Splits a dotted version name like "v0.2.1" into comparable numeric components. */
fun parseVersionComponents(version: String): List<Int> {
    val cleaned = version.trim().removePrefix("v").removePrefix("V")
    return cleaned.split('.')
        .map { segment -> segment.takeWhile(Char::isDigit) }
        .map { digits -> digits.toIntOrNull() ?: 0 }
}

/** True when [latest] is strictly newer than [current], by dotted numeric version. */
fun isNewerVersion(latest: String, current: String): Boolean =
    compareVersions(latest, current) > 0

/** Dotted numeric comparison: 0.10.0 beats 0.2.1, missing segments count as zero. */
fun compareVersions(a: String, b: String): Int {
    val left = parseVersionComponents(a)
    val right = parseVersionComponents(b)
    for (index in 0 until max(left.size, right.size)) {
        val l = left.getOrElse(index) { 0 }
        val r = right.getOrElse(index) { 0 }
        if (l != r) return l.compareTo(r)
    }
    return 0
}
