package com.lagradost.cloudstream3.desktop.profile

/** What the system Touch ID sheet decided. The profile PIN is not involved. */
sealed class TouchIdOutcome {
    object Success : TouchIdOutcome()
    /** User tapped "Use PIN", or Touch ID locked itself after repeated failures. */
    object UsePin : TouchIdOutcome()
    object Cancelled : TouchIdOutcome()
    object Unavailable : TouchIdOutcome()
    data class Failed(val message: String) : TouchIdOutcome()
}

/**
 * Result of trying to open a profile with Touch ID. Activation happens only
 * for [SignedIn], and only after [TouchIdGate.authenticate] returns success.
 */
sealed class TouchIdUnlock {
    data class SignedIn(val profile: UserProfile) : TouchIdUnlock()
    object ChoosePin : TouchIdUnlock()
    object Cancelled : TouchIdUnlock()
    object Unavailable : TouchIdUnlock()
    data class Failed(val message: String) : TouchIdUnlock()
    data class Blocked(val message: String) : TouchIdUnlock()
}

/** macOS LocalAuthentication, or a test double. [authenticate] blocks until the sheet closes. */
interface TouchIdGate {
    fun available(): Boolean
    fun authenticate(reason: String): TouchIdOutcome
    fun cancel()
}

/** Maps the helper process exit codes. Exit codes live in TouchIdPrompt.swift. */
object TouchIdOutcomes {
    fun fromExit(code: Int, detail: String): TouchIdOutcome = when (code) {
        0 -> TouchIdOutcome.Success
        4 -> TouchIdOutcome.UsePin
        3 -> TouchIdOutcome.Cancelled
        2 -> TouchIdOutcome.Unavailable
        else -> TouchIdOutcome.Failed(detail.ifBlank { "Touch ID didn't recognize you." })
    }
}
