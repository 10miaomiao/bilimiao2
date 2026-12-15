package com.a10miaomiao.bilimiao.comm.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
class IosPlatformContext : PlatformContext {
    private val fileManager = NSFileManager.defaultManager

    override val filesDirPath: String by lazy {
        val urls = fileManager.URLsForDirectory(NSDocumentDirectory, NSUserDomainMask)
        (urls.firstOrNull() as? platform.Foundation.NSURL)?.path ?: ""
    }

    override val cacheDirPath: String by lazy {
        val urls = fileManager.URLsForDirectory(NSCachesDirectory, NSUserDomainMask)
        (urls.firstOrNull() as? platform.Foundation.NSURL)?.path ?: ""
    }

    override val appName: String = "bilimiao"
    override val platformContext: Any get() = this

    private fun resolvePath(relativePath: String): String {
        val clean = relativePath.trimStart('/')
        return "$filesDirPath/$clean"
    }

    override fun readFileText(relativePath: String): String? {
        val path = resolvePath(relativePath)
        if (!fileManager.fileExistsAtPath(path)) return null
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
    }

    override fun writeFileText(relativePath: String, content: String) {
        val path = resolvePath(relativePath)
        val nsString = NSString.create(string = content)
        nsString.writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }

    override fun readFileBytes(relativePath: String): ByteArray? {
        val path = resolvePath(relativePath)
        if (!fileManager.fileExistsAtPath(path)) return null
        val data = NSData.dataWithContentsOfFile(path) ?: return null
        val len = data.length.toInt()
        if (len == 0) return ByteArray(0)
        val result = ByteArray(len)
        result.usePinned { pinned ->
            memcpy(pinned.addressOf(0), data.bytes, data.length)
        }
        return result
    }

    override fun writeFileBytes(relativePath: String, bytes: ByteArray) {
        val path = resolvePath(relativePath)
        val data = if (bytes.isEmpty()) {
            NSData()
        } else {
            bytes.usePinned { pinned ->
                NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
            }
        }
        data.writeToFile(path, atomically = true)
    }

    override fun deleteFile(relativePath: String): Boolean {
        val path = resolvePath(relativePath)
        return fileManager.removeItemAtPath(path, error = null)
    }
}
