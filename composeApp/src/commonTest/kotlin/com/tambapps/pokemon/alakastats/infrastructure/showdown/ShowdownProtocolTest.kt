package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShowdownProtocolTest {

    @Test
    fun parsesAGlobalMessage() {
        val message = parseShowdownMessage("|challstr|4|abc123")
        assertEquals(ShowdownMessage("", listOf("|challstr|4|abc123")), message)
    }

    @Test
    fun parsesARoomMessage() {
        val message = parseShowdownMessage(">battle-gen9championsvgc2026regmd-42\n|init|battle\n|title|A vs. B\n")
        assertEquals("battle-gen9championsvgc2026regmd-42", message.roomId)
        assertEquals(listOf("|init|battle", "|title|A vs. B"), message.lines)
    }

    @Test
    fun parsesTheUserOfAnUpdate() {
        assertEquals(ShowdownUser("Guest 123456", false), parseUpdateUser("|updateuser| Guest 123456|0|170|{\"blockChallenges\":false}"))
        assertEquals(ShowdownUser("Tambapps", true), parseUpdateUser("|updateuser| Tambapps|1|102|{}"))
        // a voiced user's name starts with their rank
        assertEquals(ShowdownUser("Someone", true), parseUpdateUser("|updateuser|+Someone|1|1|{}"))
        assertNull(parseUpdateUser("|challstr|4|abc"))
    }

    @Test
    fun givesTheIdOfAName() {
        assertEquals("tambappsvgc2", showdownId("Tambapps VGC-2"))
    }
}
