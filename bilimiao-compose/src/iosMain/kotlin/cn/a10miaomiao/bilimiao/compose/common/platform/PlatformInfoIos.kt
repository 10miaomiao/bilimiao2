package cn.a10miaomiao.bilimiao.compose.common.platform

import platform.UIKit.UIDevice

actual val platformInfo: PlatformInfo = object : PlatformInfo {
    override val model: String get() = UIDevice.currentDevice.model
    override val osVersion: String get() = UIDevice.currentDevice.systemVersion
    override val sdkInt: Int = 0
    override val platform: Platform = Platform.IOS
}
