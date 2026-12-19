package cn.a10miaomiao.bilimiao.compose.components.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 播放器补充状态栏所需的设备状态快照。
 *
 * @param timeText 当前时间文本（如 `HH:mm`）
 * @param batteryLevel 电池电量比例（`0f..1f`），未知或无电池时为 `-1f`
 * @param isCharging 是否正在充电或已充满
 */
internal data class PlayerDeviceStatusInfo(
    val timeText: String = "",
    val batteryLevel: Float = -1f,
    val isCharging: Boolean = false,
)

/**
 * 判断当前平台与窗口状态是否需要在全屏控制器顶部补充自绘状态栏：
 * - iOS：iPhone 横屏模式下系统强制隐藏原生状态栏，需要补充显示；iPad 或竖屏由系统原生显示。
 * - Android：仅当横屏且系统未分配状态栏高度（如部分阉割状态栏的 ROM、车机、TV 或无状态栏窗口模式）时补充显示。
 * - Desktop：桌面窗口不显示。
 */
@Composable
internal expect fun rememberShouldShowPlayerStatusBar(isLandscape: Boolean): Boolean

/**
 * 订阅并读取当前设备的系统时间与电量信息。
 */
@Composable
internal expect fun rememberPlayerDeviceStatusInfo(enabled: Boolean): PlayerDeviceStatusInfo

/**
 * 全屏播放器控制器顶部的通用补充状态栏。
 *
 * 当系统本身未提供原生状态栏（如 iPhone 横屏或无状态栏的 Android 设备/ROM）时，
 * 在控制器顶部栏上方显示当前时间与电量，并跟随控制器同步显隐。
 */
@Composable
fun PlayerFullscreenStatusBar(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val containerSize = LocalWindowInfo.current.containerSize
    val isLandscape = containerSize.width > containerSize.height
    if (!rememberShouldShowPlayerStatusBar(isLandscape)) return

    val statusInfo = rememberPlayerDeviceStatusInfo(enabled = true)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = statusInfo.timeText,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val validBattery = statusInfo.batteryLevel in 0f..1f
            if (validBattery) {
                Text(
                    text = "${(statusInfo.batteryLevel * 100f).roundToInt()}%",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            val level = if (validBattery) statusInfo.batteryLevel else 1f
            val fillColor = when {
                statusInfo.isCharging -> Color(0xFF34C759)
                level <= 0.2f -> Color(0xFFFF3B30)
                else -> Color.White
            }
            Canvas(modifier = Modifier.size(width = 22.dp, height = 11.dp)) {
                val strokeWidth = 1.2.dp.toPx()
                val capWidth = 1.8.dp.toPx()
                val gap = 1.dp.toPx()
                val bodyWidth = size.width - capWidth - gap
                val bodyHeight = size.height
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.65f),
                    topLeft = Offset.Zero,
                    size = Size(bodyWidth, bodyHeight),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = Stroke(width = strokeWidth),
                )
                val innerPadding = 2.dp.toPx()
                val maxFillWidth = (bodyWidth - innerPadding * 2).coerceAtLeast(0f)
                val fillWidth = maxFillWidth * level.coerceIn(0f, 1f)
                if (fillWidth > 0f) {
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(innerPadding, innerPadding),
                        size = Size(fillWidth, (bodyHeight - innerPadding * 2).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
                    )
                }
                val capHeight = bodyHeight * 0.42f
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.65f),
                    topLeft = Offset(bodyWidth + gap, (bodyHeight - capHeight) / 2f),
                    size = Size(capWidth, capHeight),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                )
            }
        }
    }
}
