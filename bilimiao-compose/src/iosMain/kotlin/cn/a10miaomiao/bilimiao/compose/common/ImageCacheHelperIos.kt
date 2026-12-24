package cn.a10miaomiao.bilimiao.compose.common

import cn.a10miaomiao.bilimiao.compose.pages.download.formatFileSize
import coil3.PlatformContext
import coil3.SingletonImageLoader

actual fun getImageCacheSize(): String {
    val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
    val diskCache = loader.diskCache ?: return "0Byte"
    val size = diskCache.size
    return if (size <= 0L) "0Byte" else formatFileSize(size)
}

actual fun clearImageCache() {
    val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
    loader.diskCache?.clear()
    loader.memoryCache?.clear()
}
