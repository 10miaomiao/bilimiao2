package com.a10miaomiao.bilimiao.comm.utils

actual object UrlUtil {
    actual fun autoHttps(url: String): String {
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://") -> "https://${url.removePrefix("http://")}"
            else -> url
        }
    }

    actual fun replaceHost(url: String, host: String): String {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return url
        val hostStart = schemeEnd + 3
        val pathStart = url.indexOf('/', hostStart)
        return if (pathStart < 0) {
            "${url.substring(0, hostStart)}$host"
        } else {
            "${url.substring(0, hostStart)}$host${url.substring(pathStart)}"
        }
    }
}
