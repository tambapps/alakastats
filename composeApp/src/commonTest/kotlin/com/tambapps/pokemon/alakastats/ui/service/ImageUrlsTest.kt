package com.tambapps.pokemon.alakastats.ui.service

import com.tambapps.pokemon.ItemName
import com.tambapps.pokemon.PokemonName
import kotlin.test.Test
import kotlin.test.assertEquals

class ImageUrlsTest {

    private val baseUrl = "https://alakastats.com"

    @Test
    fun aPlainNameIsKeptAsIs() {
        assertEquals("$baseUrl/images/pokemons/sprite/rotom-wash.png",
            pokemonImageUrl(baseUrl, ImageType.SPRITE, PokemonName("Rotom-Wash")))
        assertEquals("$baseUrl/images/pokemons/artwork/charizard-mega-x.png",
            pokemonImageUrl(baseUrl, ImageType.ARTWORK, PokemonName("Mega Charizard X")))
        assertEquals("$baseUrl/images/items/choice-band.png", itemImageUrl(baseUrl, ItemName("Choice Band")))
    }

    // a % starts an escape code in a URL: the server answers 400 to zygarde-10%.png
    @Test
    fun aPercentSignIsEncoded() {
        assertEquals("$baseUrl/images/pokemons/sprite/zygarde-10%25.png",
            pokemonImageUrl(baseUrl, ImageType.SPRITE, PokemonName("Zygarde-10%")))
    }

    // the characters a URL path can have are kept, the file names have them
    @Test
    fun theCharactersAllowedInAPathAreKept() {
        assertEquals("$baseUrl/images/pokemons/artwork/oricorio-pa'u.png",
            pokemonImageUrl(baseUrl, ImageType.ARTWORK, PokemonName("Oricorio-Pa'u")))
        assertEquals("$baseUrl/images/pokemons/sprite/mr.-mime-galar.png",
            pokemonImageUrl(baseUrl, ImageType.SPRITE, PokemonName("Mr. Mime-Galar")))
        assertEquals("$baseUrl/images/pokemons/sprite/type:-null.png",
            pokemonImageUrl(baseUrl, ImageType.SPRITE, PokemonName("Type: Null")))
        assertEquals("$baseUrl/images/items/king's-rock.png", itemImageUrl(baseUrl, ItemName("King's Rock")))
    }

    @Test
    fun aNonAsciiCharacterIsEncodedInUtf8() {
        assertEquals("$baseUrl/images/pokemons/sprite/nidoran%E2%99%80.png",
            pokemonImageUrl(baseUrl, ImageType.SPRITE, PokemonName("Nidoran♀")))
        assertEquals("$baseUrl/images/pokemons/artwork/flab%C3%A9b%C3%A9.png",
            pokemonImageUrl(baseUrl, ImageType.ARTWORK, PokemonName("Flabébé")))
    }

    @Test
    fun aFlagIsNamedAfterItsCountryCode() {
        assertEquals("$baseUrl/images/flags/jp.png", flagImageUrl(baseUrl, "jp"))
        assertEquals("$baseUrl/images/flags/gb.png", flagImageUrl(baseUrl, "GB"))
    }

    @Test
    fun aCodeThatIsNotACountrysHasNoFlag() {
        assertEquals(null, flagImageUrl(baseUrl, ""))
        assertEquals(null, flagImageUrl(baseUrl, "gb-eng"))
        assertEquals(null, flagImageUrl(baseUrl, "../x"))
    }
}
