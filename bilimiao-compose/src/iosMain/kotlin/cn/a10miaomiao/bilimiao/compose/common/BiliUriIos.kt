package cn.a10miaomiao.bilimiao.compose.common

import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem

actual class BiliUri actual constructor(private val rawUri: String) {
    private val nsUrl = NSURL.URLWithString(rawUri)
    private val components = NSURLComponents.componentsWithString(rawUri)

    actual val scheme: String? get() = components?.scheme ?: nsUrl?.scheme
    actual val host: String? get() = components?.host ?: nsUrl?.host
    actual val path: String? get() = components?.path ?: nsUrl?.path

    actual val queryParameterNames: Set<String>
        get() {
            val items = components?.queryItems ?: return emptySet()
            return items.mapNotNull { (it as? NSURLQueryItem)?.name }.toSet()
        }

    actual fun getQueryParameter(key: String): String? {
        val items = components?.queryItems ?: return null
        return items.mapNotNull { it as? NSURLQueryItem }
            .firstOrNull { it.name == key }
            ?.value
    }

    actual override fun toString(): String = rawUri
}

actual fun parseUri(uriString: String): BiliUri = BiliUri(uriString)
