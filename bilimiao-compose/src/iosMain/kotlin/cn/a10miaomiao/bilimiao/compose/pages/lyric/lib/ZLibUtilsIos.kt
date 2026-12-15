package cn.a10miaomiao.bilimiao.compose.pages.lyric.lib

import com.a10miaomiao.bilimiao.comm.utils.CompressionTools

actual fun decompressZlib(data: ByteArray): ByteArray {
    return CompressionTools.decompress(data)
}
