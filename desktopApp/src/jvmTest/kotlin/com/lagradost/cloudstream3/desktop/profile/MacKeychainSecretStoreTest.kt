package com.lagradost.cloudstream3.desktop.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Round-trips the real login Keychain under a throwaway service name (macOS only). */
class MacKeychainSecretStoreTest {
    @Test
    fun roundTrip() {
        if (!System.getProperty("os.name").lowercase().contains("mac")) return
        val store = MacKeychainSecretStore(service = "com.arish.enzone.desktop.tests.${System.nanoTime()}")
        val secret = PinHasher(iterations = 1_000).hash("1234")
        try {
            assertNull(store.get("profile:x"))
            store.set("profile:x", secret)
            assertEquals(secret, store.get("profile:x"))
            store.set("profile:x", "$secret-updated")
            assertEquals("$secret-updated", store.get("profile:x"))
        } finally {
            store.delete("profile:x")
        }
        assertNull(store.get("profile:x"))
        store.delete("profile:x")
    }
}
