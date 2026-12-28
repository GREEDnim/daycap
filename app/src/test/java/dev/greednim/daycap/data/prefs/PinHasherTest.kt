package dev.greednim.daycap.data.prefs

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    private val testIterations = 1_000

    @Test
    fun `pin accepts four to six ascii digits and rejects everything else`() {
        assertTrue(PinHasher.isValidPin("1234"))
        assertTrue(PinHasher.isValidPin("123456"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("1234567"))
        assertFalse(PinHasher.isValidPin("12a4"))
        assertFalse(PinHasher.isValidPin(""))
        assertFalse(PinHasher.isValidPin("١٢٣٤"))
    }

    @Test
    fun `hash verifies with the same pin salt and iterations`() {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hash("2468", salt, testIterations)
        assertTrue(PinHasher.verify("2468", salt, hash, testIterations))
    }

    @Test
    fun `wrong pin fails verification`() {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hash("2468", salt, testIterations)
        assertFalse(PinHasher.verify("2469", salt, hash, testIterations))
        assertFalse(PinHasher.verify("24680", salt, hash, testIterations))
    }

    @Test
    fun `same pin with a different salt produces a different hash`() {
        val saltA = PinHasher.generateSalt()
        val saltB = PinHasher.generateSalt()
        val hashA = PinHasher.hash("1357", saltA, testIterations)
        val hashB = PinHasher.hash("1357", saltB, testIterations)
        assertFalse(hashA.contentEquals(hashB))
        assertFalse(saltA.contentEquals(saltB))
    }

    @Test
    fun `tampered hash or wrong iteration count fails verification`() {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hash("1357", salt, testIterations)
        val tampered = hash.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }
        assertFalse(PinHasher.verify("1357", salt, tampered, testIterations))
        assertFalse(PinHasher.verify("1357", salt, hash, testIterations + 1))
    }

    @Test
    fun `base64 encoding round trips hash and salt bytes`() {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hash("8642", salt, testIterations)
        assertArrayEquals(salt, PinHasher.decode(PinHasher.encode(salt)))
        assertArrayEquals(hash, PinHasher.decode(PinHasher.encode(hash)))
    }

    @Test
    fun `hashing rejects invalid pins and empty salts`() {
        assertThrows(IllegalArgumentException::class.java) {
            PinHasher.hash("12", PinHasher.generateSalt(), testIterations)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PinHasher.hash("1234", ByteArray(0), testIterations)
        }
    }

    @Test
    fun `generated salt has requested length`() {
        org.junit.Assert.assertEquals(PinHasher.SALT_BYTES, PinHasher.generateSalt().size)
        org.junit.Assert.assertEquals(8, PinHasher.generateSalt(8).size)
    }
}
