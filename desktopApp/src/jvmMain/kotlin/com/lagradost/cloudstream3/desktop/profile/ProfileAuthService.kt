package com.lagradost.cloudstream3.desktop.profile

import java.util.concurrent.ConcurrentHashMap

sealed class AuthResult {
    object Success : AuthResult()
    data class Incorrect(val attemptsBeforeLockout: Int) : AuthResult()
    data class LockedOut(val retryInSeconds: Long) : AuthResult()
    object InvalidFormat : AuthResult()
}

/**
 * Sets and verifies profile PINs and the parent PIN. Verification is slow by design
 * (PBKDF2), so callers should run it off the UI thread.
 */
class ProfileAuthService(
    private val secrets: SecretStore,
    private val hasher: PinHasher = PinHasher(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class Attempts(var failures: Int = 0, var lockedUntil: Long = 0)

    private val attempts = ConcurrentHashMap<String, Attempts>()

    fun hasProfilePin(profileId: String): Boolean = secrets.get(profileAccount(profileId)) != null
    fun hasParentPin(): Boolean = secrets.get(PARENT_ACCOUNT) != null

    fun setProfilePin(profileId: String, pin: String) = store(profileAccount(profileId), pin)
    fun removeProfilePin(profileId: String) {
        secrets.delete(profileAccount(profileId))
        attempts.remove(profileAccount(profileId))
    }

    fun setParentPin(pin: String) = store(PARENT_ACCOUNT, pin)

    fun verifyProfilePin(profileId: String, pin: String): AuthResult = verify(profileAccount(profileId), pin)
    fun verifyParentPin(pin: String): AuthResult = verify(PARENT_ACCOUNT, pin)

    private fun store(account: String, pin: String) {
        require(PinHasher.isValidFormat(pin)) { "PIN must be ${PinHasher.MIN_LENGTH}-${PinHasher.MAX_LENGTH} digits" }
        secrets.set(account, hasher.hash(pin))
        attempts.remove(account)
    }

    private fun verify(account: String, pin: String): AuthResult {
        val state = attempts.getOrPut(account) { Attempts() }
        synchronized(state) {
            val now = clock()
            if (state.lockedUntil > now) {
                return AuthResult.LockedOut((state.lockedUntil - now + 999) / 1000)
            }
            if (!PinHasher.isValidFormat(pin)) return AuthResult.InvalidFormat
            val encoded = secrets.get(account)
            if (encoded != null && hasher.verify(pin, encoded)) {
                state.failures = 0
                return AuthResult.Success
            }
            state.failures++
            if (state.failures % MAX_FAILURES == 0) {
                val lockouts = state.failures / MAX_FAILURES
                val seconds = BASE_LOCKOUT_SECONDS shl (lockouts - 1).coerceAtMost(5)
                state.lockedUntil = now + seconds * 1000
                return AuthResult.LockedOut(seconds)
            }
            return AuthResult.Incorrect(MAX_FAILURES - state.failures % MAX_FAILURES)
        }
    }

    companion object {
        const val MAX_FAILURES = 5
        const val BASE_LOCKOUT_SECONDS = 30L
        private const val PARENT_ACCOUNT = "parent"
        private fun profileAccount(id: String) = "profile:$id"
    }
}
