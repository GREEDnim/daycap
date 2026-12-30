package dev.greednim.daycap.enforcement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundEventReducerTest {
    private fun reducer(own: String = "dev.greednim.daycap", ime: Set<String> = emptySet()) =
        ForegroundEventReducer(own) { it in ime }

    private fun resumed(pkg: String, className: String? = "$pkg.MainActivity") =
        ForegroundEvent(ForegroundEventKind.RESUMED, pkg, className)

    @Test
    fun `foreground resume becomes the current package`() {
        val r = reducer()
        assertNull(r.current())
        assertEquals("com.instagram.android", r.reduce(resumed("com.instagram.android")))
        assertEquals("com.instagram.android", r.current())
    }

    @Test
    fun `same package resume is accepted again so reopening re-blocks`() {
        val r = reducer()
        assertEquals("com.instagram.android", r.reduce(resumed("com.instagram.android")))
        assertEquals("com.instagram.android", r.reduce(resumed("com.instagram.android")))
        assertEquals("com.instagram.android", r.current())
    }

    @Test
    fun `switching apps updates current package`() {
        val r = reducer()
        r.reduce(resumed("com.instagram.android"))
        assertEquals("com.android.chrome", r.reduce(resumed("com.android.chrome")))
        assertEquals("com.android.chrome", r.current())
    }

    @Test
    fun `own main activity is accepted but own overlay activities are ignored`() {
        val r = reducer()
        r.reduce(resumed("com.instagram.android"))
        assertNull(r.reduce(resumed("dev.greednim.daycap", "dev.greednim.daycap.enforcement.BlockActivity")))
        assertEquals("com.instagram.android", r.current())
        assertEquals("dev.greednim.daycap", r.reduce(resumed("dev.greednim.daycap", "dev.greednim.daycap.MainActivity")))
        assertEquals("dev.greednim.daycap", r.current())
    }

    @Test
    fun `system ui android and ime packages are ignored`() {
        val r = reducer(ime = setOf("com.google.android.inputmethod.latin"))
        r.reduce(resumed("com.android.chrome"))
        assertNull(r.reduce(resumed(ForegroundEventReducer.SYSTEM_UI_PACKAGE)))
        assertNull(r.reduce(resumed(ForegroundEventReducer.ANDROID_PACKAGE)))
        assertNull(r.reduce(resumed("com.google.android.inputmethod.latin")))
        assertEquals("com.android.chrome", r.current())
    }

    @Test
    fun `pause and background events do not clear the foreground app`() {
        val r = reducer()
        r.reduce(resumed("com.instagram.android"))
        assertNull(
            r.reduce(
                ForegroundEvent(
                    ForegroundEventKind.OTHER,
                    "com.instagram.android",
                    "com.instagram.android.MainActivity",
                ),
            ),
        )
        assertEquals("com.instagram.android", r.current())
    }

    @Test
    fun `payment apps are accepted as foreground packages`() {
        val r = reducer()
        assertEquals("com.phonepe.app", r.reduce(resumed("com.phonepe.app")))
        assertEquals("com.google.android.apps.nbu.paisa.user", r.reduce(resumed("com.google.android.apps.nbu.paisa.user")))
        assertEquals("com.google.android.apps.nbu.paisa.user", r.current())
    }

    @Test
    fun `first poll uses a long catch-up lookback then short rolling window`() {
        assertEquals(
            ForegroundAppPoller.INITIAL_LOOKBACK_MS,
            ForegroundAppPoller.lookbackMs(initialPollDone = false),
        )
        assertEquals(
            ForegroundAppPoller.LOOKBACK_MS,
            ForegroundAppPoller.lookbackMs(initialPollDone = true),
        )
    }
}
