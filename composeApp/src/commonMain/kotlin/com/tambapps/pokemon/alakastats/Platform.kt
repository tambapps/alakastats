package com.tambapps.pokemon.alakastats

enum class PlatformType {
    Ios,
    Android,
    Web,
    /** The Mac app, on the JVM. Not the iOS app run on a Mac, which is [Ios] */
    Desktop
}

enum class DeviceType {
    Android, Ios, Desktop
}

interface Platform {
    val name: String
    val type: PlatformType
    val deviceType: DeviceType
}

expect val platform: Platform
