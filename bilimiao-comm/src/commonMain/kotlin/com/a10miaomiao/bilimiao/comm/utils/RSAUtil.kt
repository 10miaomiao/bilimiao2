package com.a10miaomiao.bilimiao.comm.utils

import com.a10miaomiao.bilimiao.comm.platform.Base64Provider
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders

object RSAUtil {

    fun rsaPassword(
        passport: String,
        key: String,
        rhash: String,
    ): String {
        val rsaKey = key.replace("-----BEGIN PUBLIC KEY-----\n", "")
            .replace("-----END PUBLIC KEY-----\n", "")
        val encrypt = RSAUtil.decryptByPublicKey(rhash + passport, rsaKey)
        return encrypt.replace("\n", "")
    }

    fun decryptByPublicKey(data: String, publicKey: String): String {
        val keyBytes = PlatformProviders.base64.decode(publicKey, Base64Provider.NO_WRAP)
        val encrypted = rsaEncryptByPublicKey(data.encodeToByteArray(), keyBytes)
        return PlatformProviders.base64.encodeToString(encrypted, Base64Provider.DEFAULT)
    }

}
