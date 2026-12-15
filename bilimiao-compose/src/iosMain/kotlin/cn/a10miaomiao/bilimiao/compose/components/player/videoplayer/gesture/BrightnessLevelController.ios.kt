package cn.a10miaomiao.bilimiao.compose.components.player.videoplayer.gesture

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIScreen

@Composable
actual fun rememberBrightnessLevelController(): LevelController {
    return remember {
        object : LevelController {
            override val level: Float
                get() = UIScreen.mainScreen.brightness.toFloat().coerceIn(0f, 1f)

            override val range: ClosedRange<Float> = 0f..1f

            override fun setLevel(level: Float) {
                UIScreen.mainScreen.brightness = level.coerceIn(0f, 1f).toDouble()
            }
        }
    }
}
