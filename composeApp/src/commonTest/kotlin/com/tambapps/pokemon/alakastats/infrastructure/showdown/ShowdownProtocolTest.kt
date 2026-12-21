package com.tambapps.pokemon.alakastats.infrastructure.showdown

import arrow.core.left
import arrow.core.right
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

    @Test
    fun parsesTheSearch() {
        assertEquals(
            ShowdownSearch(listOf("gen9championsvgc2026regmd"), emptyMap()),
            parseUpdateSearch("|updatesearch|{\"searching\":[\"gen9championsvgc2026regmd\"],\"games\":null}"),
        )
        assertEquals(
            ShowdownSearch(emptyList(), mapOf("battle-gen9championsvgc2026regmd-42" to "[Gen 9 Champions] VGC 2026 Reg M-D")),
            parseUpdateSearch(
                "|updatesearch|{\"searching\":[],\"games\":{\"battle-gen9championsvgc2026regmd-42\":\"[Gen 9 Champions] VGC 2026 Reg M-D\"}}"
            ),
        )
        assertEquals(false, parseUpdateSearch("|updatesearch|{\"searching\":[],\"games\":null}")?.isSearching)
        assertNull(parseUpdateSearch("|popup|hello"))
    }

    @Test
    fun parsesAPopup() {
        assertEquals(
            "Your team was rejected for the following reasons:\n\n- Incineroar's item Sitrus Berry is banned.",
            parsePopup("|popup|Your team was rejected for the following reasons:||||- Incineroar's item Sitrus Berry is banned."),
        )
        assertEquals("Replay saved\nOpen it", parsePopup("|popup||html|<p>Replay saved</p><br /><a href=\"x\">Open it</a>"))
        assertNull(parsePopup("|updatesearch|{}"))
    }

    @Test
    fun seesTheStartOfABattle() {
        val start = parseShowdownMessage(">battle-gen9championsvgc2026regmd-42\n|init|battle\n|title|A vs. B\n|j|☆A")
        assertEquals(true, isBattleInit(start))
        assertEquals(false, isBattleInit(parseShowdownMessage(">battle-gen9championsvgc2026regmd-42\n|turn|2")))
        assertEquals(true, isRoomDeinit(parseShowdownMessage(">battle-gen9championsvgc2026regmd-42\n|deinit|")))
    }

    @Test
    fun parsesTheLoginServersAnswers() {
        assertEquals(
            "abc;def".right(),
            parseLoginResponse("]{\"actionsuccess\":true,\"assertion\":\"abc;def\",\"curuser\":{\"loggedin\":true,\"username\":\"A\",\"userid\":\"a\"}}"),
        )
        assertEquals("Wrong password.".left(), parseLoginResponse("]{\"actionerror\":\"Wrong password.\"}"))
        assertEquals("Wrong name or password".left(), parseLoginResponse("]{\"actionsuccess\":false,\"assertion\":false}"))

        assertEquals(
            ShowdownUpkeep("Tambapps", "abc;def"),
            parseUpkeepResponse("]{\"assertion\":\"abc;def\",\"username\":\"Tambapps\",\"loggedin\":true}"),
        )
        // the answer without a valid session, checked with curl
        assertEquals(ShowdownUpkeep(null, null), parseUpkeepResponse("]{\"assertion\":\"\",\"username\":\"\",\"loggedin\":false}"))
        assertNull(parseUpkeepResponse("<html>"))
    }

    @Test
    fun readsTheSessionCookie() {
        // as Showdown's login server writes it
        assertEquals(
            "Tambapps VGC,123,f00d",
            parseSidCookie(listOf("sid=Tambapps%20VGC%2C123%2Cf00d; Max-Age=31363200; Domain=pokemonshowdown.com; Path=/; Secure; SameSite=None")),
        )
        // several cookies in one header
        assertEquals("A,1,b", parseSidCookie(listOf("other=1; Path=/, sid=A%2C1%2Cb; Path=/")))
        // the cookie deleting it
        assertNull(parseSidCookie(listOf("sid=%2C%2Cf00d; Max-Age=0; Domain=pokemonshowdown.com; Path=/; Secure; SameSite=None")))
        assertNull(parseSidCookie(emptyList()))
    }
}
