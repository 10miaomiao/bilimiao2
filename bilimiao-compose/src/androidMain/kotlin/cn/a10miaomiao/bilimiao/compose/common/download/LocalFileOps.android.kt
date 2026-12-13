package cn.a10miaomiao.bilimiao.compose.common.download

import java.io.File

internal actual fun localFileExists(path: String): Boolean = File(path).exists()

internal actual fun localDirExists(path: String): Boolean {
    val file = File(path)
    return file.exists() && file.isDirectory
}

internal actual fun localReadText(path: String): String = File(path).readText()

internal actual fun localReadBytes(path: String): ByteArray = File(path).readBytes()

internal actual fun localPathToFileUri(path: String): String {
    val uri = File(path).toURI().toString()
    return if (uri.startsWith("file:/") && !uri.startsWith("file://")) {
        "file:///" + uri.removePrefix("file:/")
    } else {
        uri
    }
}
