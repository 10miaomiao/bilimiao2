package cn.a10miaomiao.bilimiao.compose.components.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceBatteryState
import platform.UIKit.UIUserInterfaceIdiomPhone

@Composable
internal actual fun rememberShouldShowPlayerStatusBar(isLandscape: Boolean): Boolean {
    return isLandscape && UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPhone
}

@Composable
internal actual fun rememberPlayerDeviceStatusInfo(enabled: Boolean): PlayerDeviceStatusInfo {
    var statusInfo by remember { mutableStateOf(PlayerDeviceStatusInfo()) }
    if (!enabled) return statusInfo

    DisposableEffect(Unit) {
        val device = UIDevice.currentDevice
        val previousEnabled = device.batteryMonitoringEnabled
        device.batteryMonitoringEnabled = true
        onDispose {
            device.batteryMonitoringEnabled = previousEnabled
        }
    }

    LaunchedEffect(Unit) {
        val formatter = NSDateFormatter().apply {
            dateFormat = "HH:mm"
        }
        while (true) {
            val device = UIDevice.currentDevice
            val state = device.batteryState
            val charging = state == UIDeviceBatteryState.UIDeviceBatteryStateCharging ||
                state == UIDeviceBatteryState.UIDeviceBatteryStateFull
            statusInfo = PlayerDeviceStatusInfo(
                timeText = formatter.stringFromDate(NSDate()),
                batteryLevel = device.batteryLevel,
                isCharging = charging,
            )
            delay(10_000L)
        }
    }
    return statusInfo
}
