package cn.a10miaomiao.bilimiao.compose.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

@Composable
actual fun isImeVisible(): Boolean {
    return WindowInsets.ime.getBottom(LocalDensity.current) > 0
}
