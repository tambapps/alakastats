package com.tambapps.pokemon.alakastats.infrastructure.security

/**
 * Small secrets kept by the platform's secure storage (the Keychain on iOS and in the Mac app, encrypted with a key of the Android
 * Keystore on Android), e.g. the session of the Showdown account. None on the web
 */
interface SecureStore {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun delete(key: String)
}
