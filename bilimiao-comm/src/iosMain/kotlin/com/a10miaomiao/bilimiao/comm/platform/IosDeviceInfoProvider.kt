package com.a10miaomiao.bilimiao.comm.platform

import platform.UIKit.UIDevice

class IosDeviceInfoProvider : DeviceInfoProvider {
    private val currentDevice = UIDevice.currentDevice

    override val brand: String = "Apple"
    override val model: String get() = currentDevice.model
    override val osVersion: String get() = currentDevice.systemVersion
    override val device: String get() = currentDevice.name
    override val systemUserAgent: String
        get() = "Mozilla/5.0 (iPhone; CPU iPhone OS ${osVersion.replace('.', '_')} like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"
}
