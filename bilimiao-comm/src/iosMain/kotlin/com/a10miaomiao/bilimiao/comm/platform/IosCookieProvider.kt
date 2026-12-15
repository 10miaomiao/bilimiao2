package com.a10miaomiao.bilimiao.comm.platform

import platform.Foundation.NSHTTPCookie
import platform.Foundation.NSHTTPCookieDomain
import platform.Foundation.NSHTTPCookieName
import platform.Foundation.NSHTTPCookiePath
import platform.Foundation.NSHTTPCookieStorage
import platform.Foundation.NSHTTPCookieValue
import platform.Foundation.NSURL

class IosCookieProvider : CookieProvider {
    private val storage: NSHTTPCookieStorage
        get() = NSHTTPCookieStorage.sharedHTTPCookieStorage

    override fun getCookie(url: String?): String {
        val nsUrl = url?.let { NSURL.URLWithString(it) } ?: return ""
        val cookies = storage.cookiesForURL(nsUrl) ?: return ""
        return cookies.mapNotNull { it as? NSHTTPCookie }
            .joinToString("; ") { "${it.name}=${it.value}" }
    }

    override fun setCookie(domain: String, cookie: String) {
        val parts = cookie.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        val nameValue = parts.firstOrNull() ?: return
        val eqIdx = nameValue.indexOf('=')
        if (eqIdx <= 0) return
        val name = nameValue.substring(0, eqIdx).trim()
        val value = nameValue.substring(eqIdx + 1).trim()
        val properties = mutableMapOf<Any?, Any>(
            NSHTTPCookieName to name,
            NSHTTPCookieValue to value,
            NSHTTPCookieDomain to domain,
            NSHTTPCookiePath to "/",
        )
        NSHTTPCookie.cookieWithProperties(properties)?.let {
            storage.setCookie(it)
        }
    }

    override fun removeAll() {
        val cookies = storage.cookies ?: return
        for (item in cookies) {
            (item as? NSHTTPCookie)?.let { storage.deleteCookie(it) }
        }
    }

    override fun removeSessionCookies() {
        val cookies = storage.cookies ?: return
        for (item in cookies) {
            val cookie = item as? NSHTTPCookie ?: continue
            if (cookie.isSessionOnly()) {
                storage.deleteCookie(cookie)
            }
        }
    }

    override fun flush() {
        // NSHTTPCookieStorage 自动持久化
    }
}
