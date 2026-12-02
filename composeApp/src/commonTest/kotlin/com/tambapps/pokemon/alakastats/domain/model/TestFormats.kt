package com.tambapps.pokemon.alakastats.domain.model

import com.tambapps.pokemon.Mechanic

val REGULATION_MD = Format("REGULATION_MD")
val REGULATION_MC = Format("REGULATION_MC")
val REGULATION_MB = Format("REGULATION_MB")
val REGULATION_MA = Format("REGULATION_MA")

private fun champions(format: Format, name: String, showdownId: String) =
    FormatDeclaration(format, name, listOf(Mechanic.MEGA_EVOLUTION), 50, showdownId)

/**
 * The regulations of the bundled index (files/formats/index.json), for the tests on the formats without reading it.
 * The registry being global, each test reading it declares them
 */
val TEST_FORMAT_INDEX = FormatIndex(
    declarations = listOf(
        champions(REGULATION_MD, "Regulation M-D", "gen9championsvgc2026regmd"),
        champions(REGULATION_MC, "Regulation M-C", "gen9championsvgc2026regmc"),
        champions(REGULATION_MB, "Regulation M-B", "gen9championsvgc2026regmb"),
        champions(REGULATION_MA, "Regulation M-A", "gen9championsvgc2026regma"),
    ),
    current = REGULATION_MD,
)

fun declareTestFormats() = FormatRegistry.set(TEST_FORMAT_INDEX)
