package com.lagradost.cloudstream3.desktop.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PinSecurityTest {
    private val hasher = PinHasher(iterations = 1_000)

    @Test
    fun hashIsSaltedAndVerifies() {
        val a = hasher.hash("1234")
        val b = hasher.hash("1234")
        assertNotEquals(a, b, "same PIN must produce different salted hashes")
        assertFalse("1234" in a)
        assertTrue(hasher.verify("1234", a))
        assertTrue(hasher.verify("1234", b))
        assertFalse(hasher.verify("1235", a))
    }

    @Test
    fun tamperedOrForeignEncodingIsRejected() {
        val encoded = hasher.hash("2468")
        assertFalse(hasher.verify("2468", encoded.replaceFirst("pbkdf2-sha256", "md5")))
        assertFalse(hasher.verify("2468", "garbage"))
        assertFalse(hasher.verify("2468", encoded.dropLast(4) + "AAAA"))
    }

    @Test
    fun pinFormat() {
        assertTrue(PinHasher.isValidFormat("1234"))
        assertTrue(PinHasher.isValidFormat("12345678"))
        assertFalse(PinHasher.isValidFormat("123"))
        assertFalse(PinHasher.isValidFormat("123456789"))
        assertFalse(PinHasher.isValidFormat("12a4"))
    }

    @Test
    fun lockoutAfterRepeatedFailuresThenRecovers() {
        var now = 0L
        val auth = ProfileAuthService(InMemorySecretStore(), hasher) { now }
        auth.setProfilePin("p", "1111")

        repeat(ProfileAuthService.MAX_FAILURES - 1) {
            assertIs<AuthResult.Incorrect>(auth.verifyProfilePin("p", "0000"))
        }
        assertIs<AuthResult.LockedOut>(auth.verifyProfilePin("p", "0000"))
        assertIs<AuthResult.LockedOut>(auth.verifyProfilePin("p", "1111"), "correct PIN is refused during lockout")

        now += ProfileAuthService.BASE_LOCKOUT_SECONDS * 1000
        assertEquals(AuthResult.Success, auth.verifyProfilePin("p", "1111"))
    }

    @Test
    fun parentAndProfilePinsAreIndependent() {
        val secrets = InMemorySecretStore()
        val auth = ProfileAuthService(secrets, hasher)
        auth.setParentPin("9999")
        auth.setProfilePin("kid", "1234")
        assertEquals(AuthResult.Success, auth.verifyParentPin("9999"))
        assertIs<AuthResult.Incorrect>(auth.verifyParentPin("1234"))
        assertIs<AuthResult.Incorrect>(auth.verifyProfilePin("kid", "9999"))
        assertFalse(secrets.get("parent")!!.contains("9999"))
    }
}
