package cn.a10miaomiao.bilimiao.compose.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import cn.a10miaomiao.bilimiao.compose.common.back.LocalBackDispatcher

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    val dispatcher = LocalBackDispatcher.current ?: return
    val currentOnBack by rememberUpdatedState(onBack)
    val currentEnabled by rememberUpdatedState(enabled)
    DisposableEffect(dispatcher) {
        val unregister = dispatcher.register(
            isEnabled = { currentEnabled },
            onBack = { currentOnBack() },
        )
        onDispose { unregister() }
    }
}
