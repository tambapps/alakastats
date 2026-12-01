package com.tambapps.pokemon.alakastats.ui.screen.showdownreplays

import com.tambapps.pokemon.alakastats.domain.model.declareTestFormats
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ShowdownFormatLabelTest {

    @BeforeTest
    fun declareFormats() = declareTestFormats()

    @Test
    fun aKnownFormatIsShownByItsNameAndBestOf() {
        assertEquals("Regulation M-C Bo1", showdownFormatLabel("gen9championsvgc2026regmc"))
        assertEquals("Regulation M-C Bo3", showdownFormatLabel("gen9championsvgc2026regmcbo3"))
    }

    // e.g. a removed regulation
    @Test
    fun anUnknownFormatIsShownByItsId() {
        assertEquals("gen9vgc2025regi", showdownFormatLabel("gen9vgc2025regi"))
    }

    @Test
    fun theKnownFormatsComeFirstInTheirOrder() {
        assertEquals(
            listOf("gen9championsvgc2026regmc", "gen9championsvgc2026regmcbo3", "gen9championsvgc2026regma", "gen9vgc2025regh", "gen9vgc2025regi"),
            sortedShowdownFormatIds(listOf("gen9vgc2025regi", "gen9championsvgc2026regma", "gen9vgc2025regh", "gen9championsvgc2026regmcbo3", "gen9championsvgc2026regmc")),
        )
    }
}
