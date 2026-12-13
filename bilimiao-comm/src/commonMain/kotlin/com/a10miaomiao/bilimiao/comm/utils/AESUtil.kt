package com.a10miaomiao.bilimiao.comm.utils

import com.a10miaomiao.bilimiao.comm.platform.Base64Provider
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders

object AESUtil {
    private val algorithm = "RuaiqMUBBA"
    private val opmode = 64
    private val key = "+d8HjZ"

    fun mykey(): String {
        val m = "My"
        val mr = m + algorithm
        val e = (opmode - 3).toChar()
        val mr6 = mr + e
        return mr6 + e
    }

    fun messageWordKey(key: String): String {
        return charArrayOf(key[0], key[5], key[8], key[11]).concatToString()
    }

    fun getKey(key: String): ByteArray {
        val k = mykey()
        val m = messageWordKey(key)
        return PlatformProviders.base64.decode(this.key + m + k, Base64Provider.DEFAULT)
    }

    fun decrypt(content: ByteArray, secretKey: ByteArray): ByteArray {
        return aesDecryptEcbPkcs5(content, secretKey)
    }

    fun encrypt(content: ByteArray, secretKey: ByteArray): ByteArray {
        return aesEncryptEcbPkcs5(content, secretKey)
    }
}
