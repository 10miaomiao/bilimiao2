package cn.a10miaomiao.bilimiao.compose.common.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

@Composable
actual fun rememberMaterialYouColorScheme(isDarkTheme: Boolean): ColorScheme {
    return if (isDarkTheme) darkColorScheme() else lightColorScheme()
}
