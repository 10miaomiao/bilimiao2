package cn.a10miaomiao.bilimiao.compose.common.download

internal expect fun localFileExists(path: String): Boolean
internal expect fun localDirExists(path: String): Boolean
internal expect fun localReadText(path: String): String
internal expect fun localReadBytes(path: String): ByteArray
internal expect fun localPathToFileUri(path: String): String
