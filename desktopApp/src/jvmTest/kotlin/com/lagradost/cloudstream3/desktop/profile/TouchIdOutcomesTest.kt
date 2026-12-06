package com.lagradost.cloudstream3.desktop.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TouchIdOutcomesTest {
    @Test
    fun exitCodesMatchTheHelper() {
        assertIs<TouchIdOutcome.Success>(TouchIdOutcomes.fromExit(0, ""))
        assertIs<TouchIdOutcome.UsePin>(TouchIdOutcomes.fromExit(4, ""))
        assertIs<TouchIdOutcome.Cancelled>(TouchIdOutcomes.fromExit(3, ""))
        assertIs<TouchIdOutcome.Unavailable>(TouchIdOutcomes.fromExit(2, ""))
        val failed = TouchIdOutcomes.fromExit(1, "Touch ID failed")
        assertIs<TouchIdOutcome.Failed>(failed)
        assertEquals("Touch ID failed", failed.message)
        assertIs<TouchIdOutcome.Failed>(TouchIdOutcomes.fromExit(9, "  "))
    }
}

class FakeTouchId(private val outcome: TouchIdOutcome) : TouchIdGate {
    var calls: Int = 0
    override fun available() = true
    override fun cancel() {}
    override fun authenticate(reason: String): TouchIdOutcome {
        calls++
        return outcome
    }
}
