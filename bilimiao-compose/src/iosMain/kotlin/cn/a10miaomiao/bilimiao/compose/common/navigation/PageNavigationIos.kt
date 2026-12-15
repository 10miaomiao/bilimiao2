package cn.a10miaomiao.bilimiao.compose.common.navigation

import androidx.navigation3.runtime.NavKey

internal actual fun navigateDeepLink(backStack: BottomBarBackStack, deepLink: String): Boolean {
    val page = BilibiliNavigation.resolveUri(deepLink) ?: return false
    backStack.navigate(page as NavKey)
    return true
}
