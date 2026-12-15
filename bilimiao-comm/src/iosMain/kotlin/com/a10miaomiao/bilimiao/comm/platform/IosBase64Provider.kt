package com.a10miaomiao.bilimiao.comm.platform

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
class IosBase64Provider : Base64Provider {
    private val noPaddingCodec = Base64.Default.withPadding(Base64.PaddingOption.ABSENT)

    override fun encodeToString(data: ByteArray, flags: Int): String {
        val noPadding = (flags and Base64Provider.NO_PADDING) != 0
        return if (noPadding) {
            noPaddingCodec.encode(data)
        } else {
            Base64.Default.encode(data)
        }
    }

    override fun decode(str: String, flags: Int): ByteArray {
        val cleaned = str.replace("\n", "").replace("\r", "").trim()
        return Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(cleaned)
    }
}
