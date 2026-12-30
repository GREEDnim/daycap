package dev.greednim.daycap.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test
    fun isNewerVersion_handlesPlainVersions() {
        assertTrue(isNewerVersion("0.3.0", "0.2.1"))
        assertTrue(isNewerVersion("1.0.0", "0.9.9"))
        assertTrue(isNewerVersion("0.2.2", "0.2.1"))
        assertFalse(isNewerVersion("0.2.1", "0.2.1"))
        assertFalse(isNewerVersion("0.2.0", "0.2.1"))
    }

    @Test
    fun isNewerVersion_handlesLeadingV() {
        assertTrue(isNewerVersion("v0.3.0", "0.2.1"))
        assertTrue(isNewerVersion("v1.0.0", "v0.9.0"))
        assertFalse(isNewerVersion("v0.2.1", "0.2.1"))
    }

    @Test
    fun isNewerVersion_comparesNumericallyNotLexically() {
        // 10 > 2 even though "2" > "10" as a string.
        assertTrue(isNewerVersion("0.10.0", "0.2.1"))
        assertFalse(isNewerVersion("0.2.1", "0.10.0"))
    }

    @Test
    fun isNewerVersion_treatsMissingSegmentsAsZero() {
        assertTrue(isNewerVersion("0.2.1", "0.2"))
        assertFalse(isNewerVersion("0.2", "0.2.1"))
        assertFalse(isNewerVersion("1", "1.0.0"))
    }

    @Test
    fun parseVersionComponents_stripsNonNumericSuffixes() {
        assertEquals(listOf(0, 2, 1), parseVersionComponents("v0.2.1"))
        assertEquals(listOf(1, 0, 0), parseVersionComponents("1.0.0-beta"))
    }
}
