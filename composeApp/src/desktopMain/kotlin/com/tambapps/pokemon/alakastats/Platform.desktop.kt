package com.tambapps.pokemon.alakastats

object DesktopPlatform : Platform {
    override val name: String = "${System.getProperty("os.name")} ${System.getProperty("os.version")}"
    override val type: PlatformType = PlatformType.Desktop
    override val deviceType: DeviceType = DeviceType.Desktop
}

actual val platform: Platform = DesktopPlatform
