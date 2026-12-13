package com.a10miaomiao.bilimiao.comm.utils

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal actual fun md5Bytes(data: ByteArray): ByteArray {
    return MessageDigest.getInstance("MD5").digest(data)
}

internal actual fun rsaEncryptByPublicKey(data: ByteArray, publicKeyBytes: ByteArray): ByteArray {
    val keySpec = X509EncodedKeySpec(publicKeyBytes)
    val pubKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, pubKey)
    return cipher.doFinal(data)
}

internal actual fun aesEncryptEcbPkcs5(content: ByteArray, keyBytes: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
    return cipher.doFinal(content)
}

internal actual fun aesDecryptEcbPkcs5(content: ByteArray, keyBytes: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
    return cipher.doFinal(content)
}
