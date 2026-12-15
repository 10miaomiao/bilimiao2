package cn.a10miaomiao.bilimiao.compose.common.download

import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.stringWithContentsOfFile
import platform.posix.memcpy

internal actual fun localFileExists(path: String): Boolean {
    return NSFileManager.defaultManager.fileExistsAtPath(path)
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun localDirExists(path: String): Boolean = memScoped {
    val isDir = alloc<BooleanVar>()
    val exists = NSFileManager.defaultManager.fileExistsAtPath(path, isDirectory = isDir.ptr)
    exists && isDir.value
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun localReadText(path: String): String {
    return NSString.stringWithContentsOfFile(
        path = path,
        encoding = NSUTF8StringEncoding,
        error = null,
    ) ?: ""
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun localReadBytes(path: String): ByteArray {
    val data: NSData = NSData.dataWithContentsOfFile(path) ?: return ByteArray(0)
    val size = data.length.toInt()
    if (size == 0) return ByteArray(0)
    val bytes = ByteArray(size)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return bytes
}

internal actual fun localPathToFileUri(path: String): String {
    return NSURL.fileURLWithPath(path).absoluteString ?: "file://$path"
}
