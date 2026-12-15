package cn.a10miaomiao.bilimiao.compose.common

import com.a10miaomiao.bilimiao.comm.network.MiaoHttp
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.bytes
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIImage
import platform.UIKit.UIPasteboard

actual suspend fun saveImageBytes(fileName: String, bytes: ByteArray): SaveImageResult {
    return runCatching {
        val safeName = fileName.ifBlank { "bilimiao_image.png" }
        PlatformProviders.context.writeFileBytes("images/$safeName", bytes)
        SaveImageResult.Success(safeName, "${PlatformProviders.context.filesDirPath}/images")
    }.getOrElse { e ->
        SaveImageResult.Failure(e.message ?: "保存图片失败")
    }
}

actual fun getImageFileName(url: String): String {
    val clean = url.substringBefore('?').substringAfterLast('/')
    return clean.ifBlank { "image.jpg" }
}

actual suspend fun fetchOriginalImageBytes(url: String): ByteArray? {
    return runCatching {
        MiaoHttp.request(url).awaitCall().bytes()
    }.getOrNull()
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun copyImageToClipboard(fileName: String, bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return false
    return runCatching {
        val data = bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
        val image = UIImage.imageWithData(data) ?: return false
        UIPasteboard.generalPasteboard.image = image
        true
    }.getOrDefault(false)
}
