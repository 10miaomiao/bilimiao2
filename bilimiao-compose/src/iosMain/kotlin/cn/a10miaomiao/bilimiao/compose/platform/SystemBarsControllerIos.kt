package cn.a10miaomiao.bilimiao.compose.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable

class SystemBarsControllerIos : SystemBarsController {
    override fun setLightStatusBar(light: Boolean) {}

    override fun setSystemBarsVisible(
        statusBarVisible: Boolean,
        navigationBarVisible: Boolean,
    ) {}

    override fun restoreSystemBars() {}
}

actual val WindowInsets.Companion.stableStatusBars: WindowInsets
    @Composable @NonRestartableComposable
    get() = WindowInsets.statusBars
