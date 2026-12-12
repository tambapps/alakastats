package com.tambapps.pokemon.alakastats

import platform.Foundation.NSProcessInfo
import platform.Foundation.iOSAppOnMac
import platform.UIKit.UIDevice

/** Whether it's the iPad app run on a Mac (Apple silicon, "Designed for iPad"): see IosApp for its size */
internal val isIosAppOnMac: Boolean = NSProcessInfo.processInfo.iOSAppOnMac

object IOSPlatform: Platform {
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
    override val type: PlatformType = PlatformType.Ios
    // on a Mac, used with a mouse or a trackpad like the desktop web: e.g. with scrollbars
    override val deviceType: DeviceType = if (isIosAppOnMac) DeviceType.Desktop else DeviceType.Ios
}

actual val platform: Platform = IOSPlatform
