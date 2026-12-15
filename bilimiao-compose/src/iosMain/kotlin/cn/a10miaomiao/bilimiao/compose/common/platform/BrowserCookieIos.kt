package cn.a10miaomiao.bilimiao.compose.common.platform

import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders

actual fun getBrowserCookie(url: String): String {
    return PlatformProviders.cookieProvider.getCookie(url)
}
