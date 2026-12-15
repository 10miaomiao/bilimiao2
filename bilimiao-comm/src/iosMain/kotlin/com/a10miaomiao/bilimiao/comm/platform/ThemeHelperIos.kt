package com.a10miaomiao.bilimiao.comm.platform

actual fun setDarkMode(mode: Int) {
    // iOS 主题由 Compose MaterialTheme 状态驱动
}

actual val isMaterialYouSupported: Boolean = false

actual fun getMaterialYouColor(): Int = 0xFFFB7299.toInt()
