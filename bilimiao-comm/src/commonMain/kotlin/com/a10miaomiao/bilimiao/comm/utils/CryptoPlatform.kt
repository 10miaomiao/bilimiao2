package com.a10miaomiao.bilimiao.comm.utils

/**
 * 跨平台加密/摘要原语：
 * - Android / Desktop：基于 JVM MessageDigest 与 javax.crypto.Cipher
 * - iOS：基于 CoreCrypto 与 Security.framework
 */
internal expect fun md5Bytes(data: ByteArray): ByteArray

internal expect fun rsaEncryptByPublicKey(data: ByteArray, publicKeyBytes: ByteArray): ByteArray

internal expect fun aesEncryptEcbPkcs5(content: ByteArray, keyBytes: ByteArray): ByteArray

internal expect fun aesDecryptEcbPkcs5(content: ByteArray, keyBytes: ByteArray): ByteArray
