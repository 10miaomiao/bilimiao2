package com.a10miaomiao.bilimiao.comm.platform

import android.app.Application
import java.io.File

class AndroidPlatformContext(private val app: Application) : PlatformContext {
    val filesDir: File get() = app.filesDir
    val cacheDir: File get() = app.cacheDir

    override val filesDirPath: String get() = app.filesDir.absolutePath
    override val cacheDirPath: String get() = app.cacheDir.absolutePath
    override val appName: String = "bilimiao"
    override val platformContext: Any get() = app

    override fun readFileText(relativePath: String): String? {
        val file = File(app.filesDir, relativePath)
        return if (file.exists()) file.readText() else null
    }

    override fun writeFileText(relativePath: String, content: String) {
        val file = File(app.filesDir, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    override fun readFileBytes(relativePath: String): ByteArray? {
        val file = File(app.filesDir, relativePath)
        return if (file.exists()) file.readBytes() else null
    }

    override fun writeFileBytes(relativePath: String, bytes: ByteArray) {
        val file = File(app.filesDir, relativePath)
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }

    override fun deleteFile(relativePath: String): Boolean {
        return File(app.filesDir, relativePath).delete()
    }
}
