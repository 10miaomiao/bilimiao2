package com.a10miaomiao.bilimiao.comm.platform

interface PlatformContext {
    val filesDirPath: String
    val cacheDirPath: String
    val appName: String
    val platformContext: Any

    fun readFileText(relativePath: String): String?
    fun writeFileText(relativePath: String, content: String)
    fun readFileBytes(relativePath: String): ByteArray?
    fun writeFileBytes(relativePath: String, bytes: ByteArray)
    fun deleteFile(relativePath: String): Boolean
}
