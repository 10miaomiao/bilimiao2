package cn.a10miaomiao.bilimiao.compose.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * iOS 系统栏（状态栏与 Home Indicator）状态中心，供 [SystemBarsControllerIos] 与 Swift 侧共享。
 */
object IosSystemBarsManager {
    var statusBarVisible: Boolean = true
        private set
    var navigationBarVisible: Boolean = true
        private set
    var lightStatusBar: Boolean = true
        private set
    var onSystemBarsChanged: (() -> Unit)? = null

    fun setLightStatusBar(light: Boolean) {
        if (lightStatusBar == light) return
        lightStatusBar = light
        notifyChanged()
    }

    fun setSystemBarsVisible(
        statusBarVisible: Boolean,
        navigationBarVisible: Boolean,
    ) {
        if (this.statusBarVisible == statusBarVisible &&
            this.navigationBarVisible == navigationBarVisible
        ) {
            return
        }
        this.statusBarVisible = statusBarVisible
        this.navigationBarVisible = navigationBarVisible
        notifyChanged()
    }

    fun restoreSystemBars() {
        setSystemBarsVisible(
            statusBarVisible = true,
            navigationBarVisible = true,
        )
    }

    private fun notifyChanged() {
        val callback = onSystemBarsChanged ?: return
        if (NSThread.isMainThread) {
            callback()
        } else {
            dispatch_async(dispatch_get_main_queue()) {
                onSystemBarsChanged?.invoke()
            }
        }
    }
}

class SystemBarsControllerIos : SystemBarsController {
    override fun setLightStatusBar(light: Boolean) {
        IosSystemBarsManager.setLightStatusBar(light)
    }

    override fun setSystemBarsVisible(
        statusBarVisible: Boolean,
        navigationBarVisible: Boolean,
    ) {
        IosSystemBarsManager.setSystemBarsVisible(
            statusBarVisible = statusBarVisible,
            navigationBarVisible = navigationBarVisible,
        )
    }

    override fun restoreSystemBars() {
        IosSystemBarsManager.restoreSystemBars()
    }
}

actual val WindowInsets.Companion.stableStatusBars: WindowInsets
    @Composable @NonRestartableComposable
//    get() = WindowInsets.statusBars
    get() = WindowInsets(0, 0, 0, 0)