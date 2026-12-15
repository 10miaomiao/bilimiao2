package com.a10miaomiao.bilimiao.comm.utils

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.CC_MD5
import platform.CoreCrypto.CC_MD5_DIGEST_LENGTH
import platform.CoreCrypto.kCCAlgorithmAES
import platform.CoreCrypto.kCCBlockSizeAES128
import platform.CoreCrypto.kCCDecrypt
import platform.CoreCrypto.kCCEncrypt
import platform.CoreCrypto.kCCOptionECBMode
import platform.CoreCrypto.kCCOptionPKCS7Padding
import platform.CoreCrypto.kCCSuccess
import platform.posix.size_tVar
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFErrorRefVar
import platform.CoreFoundation.CFRelease
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecKeyCreateEncryptedData
import platform.Security.SecKeyCreateWithData
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPublic
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeRSA
import platform.Security.kSecKeyAlgorithmRSAEncryptionPKCS1
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal actual fun md5Bytes(data: ByteArray): ByteArray {
    val digest = UByteArray(CC_MD5_DIGEST_LENGTH)
    data.usePinned { inputPinned ->
        digest.usePinned { digestPinned ->
            val ptr = if (data.isEmpty()) null else inputPinned.addressOf(0)
            CC_MD5(ptr, data.size.toUInt(), digestPinned.addressOf(0))
        }
    }
    return digest.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun rsaEncryptByPublicKey(data: ByteArray, publicKeyBytes: ByteArray): ByteArray = memScoped {
    val keyData = publicKeyBytes.toNSData()
    val plainData = data.toNSData()
    val attributes = mapOf<Any?, Any?>(
        kSecAttrKeyType to kSecAttrKeyTypeRSA,
        kSecAttrKeyClass to kSecAttrKeyClassPublic,
    )
    val error = alloc<CFErrorRefVar>()
    val cfAttrs = CFBridgingRetain(attributes) as CFDictionaryRef
    val cfKeyData = CFBridgingRetain(keyData) as CFDataRef
    val cfPlainData = CFBridgingRetain(plainData) as CFDataRef
    try {
        val secKey = SecKeyCreateWithData(cfKeyData, cfAttrs, error.ptr)
            ?: error("SecKeyCreateWithData failed")
        try {
            val encrypted = SecKeyCreateEncryptedData(
                secKey,
                kSecKeyAlgorithmRSAEncryptionPKCS1,
                cfPlainData,
                error.ptr,
            ) ?: error("SecKeyCreateEncryptedData failed")
            val nsEncrypted = CFBridgingRelease(encrypted) as NSData
            nsEncrypted.toByteArray()
        } finally {
            CFRelease(secKey)
        }
    } finally {
        CFRelease(cfAttrs)
        CFRelease(cfKeyData)
        CFRelease(cfPlainData)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len == 0) return ByteArray(0)
    val result = ByteArray(len)
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), bytes, length)
    }
    return result
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun aesEncryptEcbPkcs5(content: ByteArray, keyBytes: ByteArray): ByteArray {
    return ccAesCrypt(kCCEncrypt, content, keyBytes)
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun aesDecryptEcbPkcs5(content: ByteArray, keyBytes: ByteArray): ByteArray {
    return ccAesCrypt(kCCDecrypt, content, keyBytes)
}

@OptIn(ExperimentalForeignApi::class)
private fun ccAesCrypt(operation: UInt, content: ByteArray, keyBytes: ByteArray): ByteArray = memScoped {
    val outCapacity = content.size + kCCBlockSizeAES128.toInt()
    val outBuffer = ByteArray(outCapacity)
    val dataOutMoved = alloc<size_tVar>()
    val status = keyBytes.usePinned { keyPinned ->
        content.usePinned { inPinned ->
            outBuffer.usePinned { outPinned ->
                CCCrypt(
                    op = operation,
                    alg = kCCAlgorithmAES,
                    options = kCCOptionECBMode or kCCOptionPKCS7Padding,
                    key = keyPinned.addressOf(0),
                    keyLength = keyBytes.size.toULong(),
                    iv = null,
                    dataIn = if (content.isEmpty()) null else inPinned.addressOf(0),
                    dataInLength = content.size.toULong(),
                    dataOut = outPinned.addressOf(0),
                    dataOutAvailable = outCapacity.toULong(),
                    dataOutMoved = dataOutMoved.ptr,
                )
            }
        }
    }
    check(status == kCCSuccess) { "CCCrypt failed with status=$status" }
    return outBuffer.copyOf(dataOutMoved.value.toInt())
}
