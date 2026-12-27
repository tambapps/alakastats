package com.tambapps.pokemon.alakastats.infrastructure.showdown

import arrow.core.left
import arrow.core.right
import com.tambapps.pokemon.alakastats.domain.model.Format
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
        // whether the ladder may match them with a bot, from the settings
        assertEquals(
            ShowdownUser("Tambapps", true, allowsLadderBots = true),
            parseUpdateUser("|updateuser| Tambapps|1|102|{\"blockChallenges\":false,\"allowLadderBots\":true,\"hideLogins\":false}"),
        )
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

    @Test
    fun readsTheSavedReplaysLink() {
        // as server/rooms.ts uploadReplay sends it, through Connection.popup
        val url = "https://replay.pokemonshowdown.com/gen9championsvgc2026regmabo3-2512345678"
        val line = "|popup||html|<p>Your replay has been uploaded! It's available at:</p><p> " +
            "<a class=\"no-panel-intercept\" href=\"$url\" target=\"_blank\">$url</a> <copytext value=\"$url\">Copy</copytext>"
        assertEquals(ShowdownReplayUpload.Saved(url), parseReplayUpload(line))
    }

    @Test
    fun readsTheLinkOfAHiddenReplay() {
        val url = "https://replay.pokemonshowdown.com/gen9vgc2026regi-2512345678-abcdef0123456789abcdef012345678pw"
        val line = "|popup||html|<p>Your replay has been uploaded! It's available at:</p><p> <a href=\"$url\">$url</a>"
        assertEquals(ShowdownReplayUpload.Saved(url), parseReplayUpload(line))
    }

    @Test
    fun readsWhyTheReplayWasntSaved() {
        assertEquals(
            ShowdownReplayUpload.Failed("Showdown couldn't save the replay: Error: timeout\nretry"),
            parseReplayUpload("|popup|Your replay could not be saved: Error: timeout||retry"),
        )
        val noId = "|popup||html|<p>Your replay has been uploaded! It's available at:</p><p> " +
            "<a href=\"https://replay.pokemonshowdown.com/undefined\">https://replay.pokemonshowdown.com/undefined</a>"
        assertEquals(ShowdownReplayUpload.Failed("Showdown didn't give the replay's link"), parseReplayUpload(noId))
    }

    @Test
    fun otherPopupsArentReplayUploads() {
        assertNull(parseReplayUpload("|popup|Your team was rejected for the following reasons:||- Kyogre is banned."))
        assertNull(parseReplayUpload("|popup||html|<p>Something else</p>"))
        assertNull(parseReplayUpload("|c|~|Your replay has been uploaded"))
    }

    @Test
    fun readsTheGameOfABestOfSet() {
        val lines = listOf(
            "|init|battle",
            "|title|Alice vs. Bob",
            "|uhtml|bestof|<h2><strong>Game 2</strong> of <a href=\"/game-bestof3-gen9vgc2026regibo3-123\">a best-of-3</a></h2>",
            "|player|p1|Alice|1|",
        )
        assertEquals(BestOfGame("game-bestof3-gen9vgc2026regibo3-123", 2), parseBestOfGame(lines))
        assertNull(parseBestOfGame(listOf("|init|battle", "|title|Alice vs. Bob")))
    }

    @Test
    fun aSetMadePrivateIsTheSameSet() {
        val line = "|uhtmlchange|bestof|<h2><strong>Game 2</strong> of <a href=\"/game-bestof3-gen9vgc2026regibo3-123-abcpw\">a best-of-3</a></h2>"
        assertEquals(BestOfGame("game-bestof3-gen9vgc2026regibo3-123", 2), parseBestOfGame(listOf(line)))
    }

    @Test
    fun readsARoomRenamed() {
        val rename = parseShowdownMessage(">battle-gen9vgc2026regi-123\n|noinit|rename|battle-gen9vgc2026regi-123-abcpw|Alice vs. Bob")
        assertEquals("battle-gen9vgc2026regi-123-abcpw", parseRoomRename(rename))
        assertFalse(isJoinRefused(rename))
        assertNull(parseRoomRename(ShowdownMessage("battle-gen9vgc2026regi-123", listOf("|init|battle"))))
    }

    @Test
    fun readsARoomThatCantBeJoined() {
        val refusal = parseShowdownMessage(">battle-gen9vgc2026regi-123\n|noinit|nonexistent|The room \"battle-gen9vgc2026regi-123\" does not exist.")
        assertTrue(isJoinRefused(refusal))
        assertNull(parseRoomRename(refusal))
        assertFalse(isJoinRefused(ShowdownMessage("battle-gen9vgc2026regi-123", listOf("|init|battle"))))
    }

    @Test
    fun keepsTheFirstIdOfARoomRenamed() {
        val room = "battle-gen9vgc2026regi-123"
        val renamed = RenamedRooms().rename(room, "$room-abcpw")
        assertEquals("$room-abcpw", renamed.showdownId(room))
        assertEquals(room, renamed.appId("$room-abcpw"))
        // the other rooms, and the global one, are as they are
        assertEquals("battle-gen9vgc2026regi-124", renamed.showdownId("battle-gen9vgc2026regi-124"))
        assertEquals("", renamed.showdownId(""))
        // made public again
        assertEquals(RenamedRooms(), renamed.rename(room, room))
    }

    @Test
    fun givesThePublicIdOfARoom() {
        assertEquals("battle-gen9vgc2026regi-123", publicRoomId("battle-gen9vgc2026regi-123-abcpw"))
        assertEquals("battle-gen9vgc2026regi-123", publicRoomId("battle-gen9vgc2026regi-123"))
    }

    @Test
    fun tellsTheFormatOfARoom() {
        val format = Format.entries.first { it.showdownId != null }
        assertEquals(format, formatOfRoom("battle-${format.showdownId}-123"))
        assertEquals(format, formatOfRoom("battle-${format.showdownBo3Id}-123"))
        // private from the start
        assertEquals(format, formatOfRoom("battle-${format.showdownId}-123-abcpw"))
        assertEquals(format, formatOfRoom("battle-${format.showdownBo3Id}-123-abcpw"))
        assertEquals(Format.NONE, formatOfRoom("battle-gen1ou-123"))
    }

    @Test
    fun tellsTheReplayOfARoom() {
        val base = "https://replay.pokemonshowdown.com/"
        assertTrue(isReplayOfRoom("${base}gen9vgc2026regi-123", "battle-gen9vgc2026regi-123"))
        assertTrue(isReplayOfRoom("${base}gen9vgc2026regi-123-abcpw", "battle-gen9vgc2026regi-123"))
        // a private room's id has the password already
        assertTrue(isReplayOfRoom("${base}gen9vgc2026regi-123-abcpw", "battle-gen9vgc2026regi-123-abcpw"))
        assertTrue(isReplayOfRoom("${base}gen9vgc2026regi-123?p2", "battle-gen9vgc2026regi-123"))
        assertFalse(isReplayOfRoom("${base}gen9vgc2026regi-1234", "battle-gen9vgc2026regi-123"))
        assertFalse(isReplayOfRoom("${base}gen9vgc2026regi-124", "battle-gen9vgc2026regi-123"))
    }
}
