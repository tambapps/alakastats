package com.tambapps.pokemon.alakastats.ui.screen.ladder

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LadderFormattingTest {

    @Test
    fun aFlagEmojiIsTheCountryCodeInRegionalIndicators() {
        assertEquals("🇯🇵", flagEmoji("jp"))
        assertEquals("🇬🇧", flagEmoji("GB"))
    }

    @Test
    fun aCodeThatIsNotACountrysHasNoFlagEmoji() {
        assertNull(flagEmoji(""))
        assertNull(flagEmoji("gb-eng"))
        assertNull(flagEmoji("j1"))
    }

    @Test
    fun aRatingHasItsThreeDecimals() {
        assertEquals("2098.709", formatRating(2098.709))
        assertEquals("1813.800", formatRating(1813.8))
        assertEquals("1782.005", formatRating(1782.005))
    }
}
