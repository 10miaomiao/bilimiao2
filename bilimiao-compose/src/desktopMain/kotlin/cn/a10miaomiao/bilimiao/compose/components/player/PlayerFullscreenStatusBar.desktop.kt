package cn.a10miaomiao.bilimiao.compose.components.player

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberShouldShowPlayerStatusBar(isLandscape: Boolean): Boolean = false

@Composable
internal actual fun rememberPlayerDeviceStatusInfo(enabled: Boolean): PlayerDeviceStatusInfo =
    PlayerDeviceStatusInfo()
