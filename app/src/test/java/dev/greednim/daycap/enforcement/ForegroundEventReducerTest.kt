package dev.greednim.daycap.enforcement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertTrue(r.reduce(resumed("com.instagram.android")))
        assertEquals("com.instagram.android", r.current())
        assertFalse(r.reduce(resumed("com.instagram.android")))
    }

    @Test
    fun `switching apps updates current package`() {
        val r = reducer()
        r.reduce(resumed("com.instagram.android"))
        assertTrue(r.reduce(resumed("com.android.chrome")))
        assertEquals("com.android.chrome", r.current())
    }

    @Test
    fun `own main activity is accepted but own overlay activities are ignored`() {
        val r = reducer()
        r.reduce(resumed("com.instagram.android"))
        assertFalse(r.reduce(resumed("dev.greednim.daycap", "dev.greednim.daycap.enforcement.BlockActivity")))
        assertEquals("com.instagram.android", r.current())
        assertTrue(r.reduce(resumed("dev.greednim.daycap", "dev.greednim.daycap.MainActivity")))
        assertEquals("dev.greednim.daycap", r.current())
    }

    @Test
    fun `system ui android and ime packages are ignored`() {
        val r = reducer(ime = setOf("com.google.android.inputmethod.latin"))
        r.reduce(resumed("com.android.chrome"))
        assertFalse(r.reduce(resumed(ForegroundEventReducer.SYSTEM_UI_PACKAGE)))
        assertFalse(r.reduce(resumed(ForegroundEventReducer.ANDROID_PACKAGE)))
        assertFalse(r.reduce(resumed("com.google.android.inputmethod.latin")))
        assertEquals("com.android.chrome", r.current())
    }

    @Test
    fun `pause and background events do not clear the foreground app`() {
        val r = reducer()
        r.reduce(resumed("com.instagram.android"))
        assertFalse(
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
        assertTrue(r.reduce(resumed("com.phonepe.app")))
        assertTrue(r.reduce(resumed("com.google.android.apps.nbu.paisa.user")))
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
