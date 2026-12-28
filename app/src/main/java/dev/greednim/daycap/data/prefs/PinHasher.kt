package dev.greednim.daycap.data.prefs

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2-HMAC-SHA256 for the optional strict-mode PIN. Pure JVM so it
 * can be unit-tested without Android; callers should invoke it off the main
 * thread because the production iteration count is deliberately expensive.
 */
object PinHasher {
    const val DEFAULT_ITERATIONS = 600_000
    const val SALT_BYTES = 16
    private const val KEY_LENGTH_BITS = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private val PIN_PATTERN = Regex("[0-9]{4,6}")

    fun isValidPin(pin: String): Boolean = PIN_PATTERN.matches(pin)

    fun generateSalt(byteCount: Int = SALT_BYTES): ByteArray {
        require(byteCount > 0) { "Salt length must be positive" }
        return ByteArray(byteCount).also { SecureRandom().nextBytes(it) }
    }

    fun hash(
        pin: String,
        salt: ByteArray,
        iterations: Int = DEFAULT_ITERATIONS,
    ): ByteArray {
        require(isValidPin(pin)) { "PIN must be 4-6 ASCII digits" }
        require(salt.isNotEmpty()) { "Salt must not be empty" }
        require(iterations > 0) { "Iterations must be positive" }
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun verify(
        pin: String,
        salt: ByteArray,
        expectedHash: ByteArray,
        iterations: Int,
    ): Boolean {
        if (!isValidPin(pin) || salt.isEmpty() || expectedHash.isEmpty() || iterations <= 0) return false
        return MessageDigest.isEqual(hash(pin, salt, iterations), expectedHash)
    }

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
}
