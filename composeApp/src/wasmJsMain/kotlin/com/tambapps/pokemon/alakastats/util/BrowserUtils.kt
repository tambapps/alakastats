package com.tambapps.pokemon.alakastats.util

import kotlinx.browser.document

/**
 * The URL the app's files are relative to. It's the document's base URI, not the page's URL: the page sets the app's
 * root as base, whatever the URL of the screen (e.g. pokedex/metagross)
 */
fun getCurrentBaseUrl(): String {
    val base = document.baseURI.substringBeforeLast('/')
    return if (base.endsWith("index.html")) {
        base.substringBeforeLast('/')
    } else {
        base
    }
}