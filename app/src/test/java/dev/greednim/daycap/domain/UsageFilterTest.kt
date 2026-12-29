package dev.greednim.daycap.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageFilterTest {
    private val excluded = setOf(
        "dev.greednim.daycap",
        "com.nothing.launcher",
        "com.android.systemui",
    )

    @Test
    fun `drops excluded system packages and keeps blockable apps`() {
        val input = mapOf(
            "com.instagram.android" to 120_000L,
            "com.nothing.launcher" to 300_000L,
            "com.android.systemui" to 40_000L,
        )

        assertEquals(
            mapOf("com.instagram.android" to 120_000L),
            UsageFilter.visibleUsage(input, excluded),
        )
    }

    @Test
    fun `drops zero and negative usage`() {
        val input = mapOf(
            "com.instagram.android" to 0L,
            "com.whatsapp" to -5L,
            "com.reddit.frontpage" to 1_000L,
        )

        assertEquals(
            mapOf("com.reddit.frontpage" to 1_000L),
            UsageFilter.visibleUsage(input, excluded),
        )
    }

    @Test
    fun `empty exclusion keeps all positive usage`() {
        val input = mapOf("app.a" to 10L, "app.b" to 20L)

        assertEquals(input, UsageFilter.visibleUsage(input, emptySet()))
    }
}
