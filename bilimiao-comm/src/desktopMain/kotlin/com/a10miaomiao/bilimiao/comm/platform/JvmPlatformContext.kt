package com.a10miaomiao.bilimiao.comm.platform

import com.a10miaomiao.bilimiao.comm.platform.storage.AppFolderResolver
import com.a10miaomiao.bilimiao.comm.platform.storage.AppInfo
import java.io.File

class JvmPlatformContext : PlatformContext {
    private val appDataDirectories = AppFolderResolver.INSTANCE.resolve(
        AppInfo(
            qualifier = "cn.10miaomiao",
            organization = "10miaomiao",
            name = "bilimiao",
        )
    )

    val filesDir: File = appDataDirectories.data
    val cacheDir: File = appDataDirectories.cache

    override val filesDirPath: String = filesDir.absolutePath
    override val cacheDirPath: String = cacheDir.absolutePath
    override val appName: String = "bilimiao"
    override val platformContext: Any get() = this

    override fun readFileText(relativePath: String): String? {
        val file = File(filesDir, relativePath)
        return if (file.exists()) file.readText() else null
    }

    override fun writeFileText(relativePath: String, content: String) {
        val file = File(filesDir, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    override fun readFileBytes(relativePath: String): ByteArray? {
        val file = File(filesDir, relativePath)
        return if (file.exists()) file.readBytes() else null
    }

    override fun writeFileBytes(relativePath: String, bytes: ByteArray) {
        val file = File(filesDir, relativePath)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }

    override fun deleteFile(relativePath: String): Boolean {
        return File(filesDir, relativePath).delete()
    }
}
