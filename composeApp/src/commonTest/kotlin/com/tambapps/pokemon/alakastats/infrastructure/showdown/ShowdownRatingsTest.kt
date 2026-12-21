package com.tambapps.pokemon.alakastats.infrastructure.showdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShowdownRatingsTest {

    @Test
    fun parsesTheRatingsOfAUser() {
        // as https://pokemonshowdown.com/users/USERID.json answers
        val ratings = parseUserRatings(
            """{"username":"ragtime randy","userid":"ragtimerandy","registertime":1762041600,"group":1,"ratings":{
            "gen9championsvgc2026regmcbo3":{"elo":1040,"gxe":55,"rpr":1540.16,"rprd":122.85,"w":1,"l":0,"coil":null},
            "gen9championsvgc2026regmd":{"elo":1855.1856751658,"gxe":75.1,"rpr":1707.85,"rprd":26.76,"w":188,"l":101,"coil":null}}}"""
        )
        assertEquals(
            mapOf(
                "gen9championsvgc2026regmcbo3" to ShowdownRating(1040, 55.0, 1, 0),
                "gen9championsvgc2026regmd" to ShowdownRating(1855, 75.1, 188, 101),
            ),
            ratings,
        )
    }

    @Test
    fun aUserWithoutRatingHasNone() {
        assertEquals(emptyMap(), parseUserRatings("""{"username":"Pokemon Showdown","userid":"pokemonshowdown","ratings":{}}"""))
        assertEquals(emptyMap(), parseUserRatings("""{"username":"A","userid":"a","ratings":[]}"""))
        assertNull(parseUserRatings("<html>"))
    }
}
