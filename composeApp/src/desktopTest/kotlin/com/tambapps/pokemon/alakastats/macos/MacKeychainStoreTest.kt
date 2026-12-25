package com.tambapps.pokemon.alakastats.macos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.uuid.Uuid

class MacKeychainStoreTest {

    // in the Mac's real keychain, in a service of its own
    @Test
    fun keepsSecretsUntilDeleted() {
        if (!isMacOs) return
        val service = "com.tambapps.pokemon.alakastats.test.${Uuid.random()}"
        val store = MacKeychainStore(service)
        try {
            assertNull(store.get("sid"))
            store.set("sid", "first")
            store.set("sid", "Pokémon,🦊,%20")
            store.set("other", "")
            // another instance, as at the next launch
            assertEquals("Pokémon,🦊,%20", MacKeychainStore(service).get("sid"))
            assertEquals("", store.get("other"))
            store.delete("sid")
            assertNull(store.get("sid"))
        } finally {
            store.delete("sid")
            store.delete("other")
        }
    }
}
