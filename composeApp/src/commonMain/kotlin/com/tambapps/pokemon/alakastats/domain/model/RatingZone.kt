package com.tambapps.pokemon.alakastats.domain.model

/**
 * Rating zones of Play! Pokémon, with the countries and territories each one has in the appendix A of its Tournament
 * Rules Handbook (revision of May 21, 2026). They aren't quite the continents: e.g. Puerto Rico is in North America,
 * Turkey in Europe, and Russia is a zone of its own. The countries of the zones that aren't here are in none
 *
 * @property countryIsos the ISO 3166-1 alpha-2 codes of its countries, in lowercase
 */
enum class RatingZone(val displayedName: String, private val countryIsos: Set<String>) {
    /** "US and Canada" in the handbook */
    NORTH_AMERICA("North America", isos("ca pr us")),

    // the handbook still has the Netherlands Antilles, which are now Curaçao, Sint Maarten and the Caribbean Netherlands
    LATIN_AMERICA(
        "Latin America",
        isos(
            "ag ai ar aw bb bo bq br bs bz cl co cr cw dm do ec gd gf gp gt gy hn ht jm kn ky lc mf mq ms mx ni pa pe " +
                "py sr sv sx tc tt uy vc ve vg vi"
        ),
    ),

    EUROPE(
        "Europe",
        isos(
            "ad al at ba be bg bm by ch cy cz de dk ee es fi fr gb gg gi gl gr hr hu ie im is it je li lt lu lv mc md " +
                "me mk mt nl no pl pt ro rs se si sk sm tr ua va xk"
        ),
    );

    /** @param countryIso null for the regions the game doesn't name, in no zone */
    operator fun contains(countryIso: String?): Boolean = countryIso?.lowercase() in countryIsos
}

private fun isos(codes: String): Set<String> = codes.split(' ').toSet()
