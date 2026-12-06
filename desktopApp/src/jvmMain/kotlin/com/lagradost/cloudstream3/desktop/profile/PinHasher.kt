package com.lagradost.cloudstream3.desktop.profile

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2-HMAC-SHA256 with a per-PIN random salt. Encoded as
 * `pbkdf2-sha256$<iterations>$<salt b64>$<hash b64>` so the cost can be raised later
 * without breaking existing PINs.
 */
class PinHasher(private val iterations: Int = DEFAULT_ITERATIONS) {

    fun hash(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val derived = derive(pin, salt, iterations)
        return listOf(PREFIX, iterations.toString(), b64.encodeToString(salt), b64.encodeToString(derived))
            .joinToString("$")
    }

    fun verify(pin: String, encoded: String): Boolean {
        val parts = encoded.split("$")
        if (parts.size != 4 || parts[0] != PREFIX) return false
        val iter = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { b64d.decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { b64d.decode(parts[3]) }.getOrNull() ?: return false
        return MessageDigest.isEqual(derive(pin, salt, iter), expected)
    }

    private fun derive(pin: String, salt: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iter, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val DEFAULT_ITERATIONS = 310_000
        private const val PREFIX = "pbkdf2-sha256"
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
        private val random = SecureRandom()
        private val b64 = Base64.getEncoder()
        private val b64d = Base64.getDecoder()

        /** Every PIN is exactly this many digits. */
        const val LENGTH = 4

        fun isValidFormat(pin: String): Boolean =
            pin.length == LENGTH && pin.all { it in '0'..'9' }
    }
}
