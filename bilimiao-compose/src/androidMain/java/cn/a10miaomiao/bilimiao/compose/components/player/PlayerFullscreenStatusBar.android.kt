package cn.a10miaomiao.bilimiao.compose.components.player

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import cn.a10miaomiao.bilimiao.compose.platform.stableStatusBars
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal actual fun rememberShouldShowPlayerStatusBar(isLandscape: Boolean): Boolean {
    if (!isLandscape) return false
    val density = LocalDensity.current
    // 正常 Android 设备即使隐藏了状态栏，statusBarsIgnoringVisibility 仍返回系统状态栏高度；
    // 若为 0，说明当前系统/ROM（如 TV、车机、定制无状态栏系统）或窗口模式未提供系统状态栏。
    return WindowInsets.stableStatusBars.getTop(density) == 0
}

@Composable
internal actual fun rememberPlayerDeviceStatusInfo(enabled: Boolean): PlayerDeviceStatusInfo {
    var statusInfo by remember { mutableStateOf(PlayerDeviceStatusInfo()) }
    if (!enabled) return statusInfo

    val context = LocalContext.current
    LaunchedEffect(context) {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            val batteryIntent = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            )
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val batteryRatio = if (level >= 0 && scale > 0) {
                level.toFloat() / scale.toFloat()
            } else {
                -1f
            }
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            statusInfo = PlayerDeviceStatusInfo(
                timeText = formatter.format(Date()),
                batteryLevel = batteryRatio,
                isCharging = charging,
            )
            delay(10_000L)
        }
    }
    return statusInfo
}
