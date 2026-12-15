package com.a10miaomiao.bilimiao.comm.utils

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.zlib.Z_BEST_COMPRESSION
import platform.zlib.Z_FINISH
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateEnd
import platform.zlib.deflateInit
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2
import platform.zlib.z_stream

@OptIn(ExperimentalForeignApi::class)
actual object CompressionTools {

    actual fun compress(value: ByteArray, offset: Int, length: Int, compressionLevel: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        return memScoped {
            val stream = alloc<z_stream>()
            if (deflateInit(stream.ptr, compressionLevel) != Z_OK) {
                return ByteArray(0)
            }
            val output = mutableListOf<ByteArray>()
            val chunk = ByteArray(4096)
            try {
                value.usePinned { inputPinned ->
                    stream.next_in = inputPinned.addressOf(offset).reinterpret()
                    stream.avail_in = length.toUInt()
                    var status: Int = Z_OK
                    do {
                        chunk.usePinned { outPinned ->
                            stream.next_out = outPinned.addressOf(0).reinterpret()
                            stream.avail_out = chunk.size.toUInt()
                            status = deflate(stream.ptr, Z_FINISH)
                            val produced = chunk.size - stream.avail_out.toInt()
                            if (produced > 0) {
                                output.add(chunk.copyOf(produced))
                            }
                        }
                    } while (status == Z_OK)
                }
            } finally {
                deflateEnd(stream.ptr)
            }
            concatChunks(output)
        }
    }

    actual fun compress(value: ByteArray, offset: Int, length: Int): ByteArray {
        return compress(value, offset, length, Z_BEST_COMPRESSION)
    }

    actual fun compress(value: ByteArray): ByteArray {
        return compress(value, 0, value.size, Z_BEST_COMPRESSION)
    }

    actual fun decompress(value: ByteArray): ByteArray {
        return inflateWithWindowBits(value, windowBits = 15)
    }

    actual fun decompressXML(data: ByteArray): ByteArray {
        // B站弹幕 XML 使用 raw deflate（无 zlib 头），windowBits = -15
        return inflateWithWindowBits(data, windowBits = -15)
    }

    actual fun decompressGzip(data: ByteArray): ByteArray {
        // windowBits = 16 + 15 表示自动解析 gzip 头
        return inflateWithWindowBits(data, windowBits = 16 + 15)
    }

    private fun inflateWithWindowBits(data: ByteArray, windowBits: Int): ByteArray {
        if (data.isEmpty()) return ByteArray(0)
        return memScoped {
            val stream = alloc<z_stream>()
            if (inflateInit2(stream.ptr, windowBits) != Z_OK) {
                return ByteArray(0)
            }
            val output = mutableListOf<ByteArray>()
            val chunk = ByteArray(4096)
            try {
                data.usePinned { inputPinned ->
                    stream.next_in = inputPinned.addressOf(0).reinterpret()
                    stream.avail_in = data.size.toUInt()
                    var status: Int = Z_OK
                    do {
                        chunk.usePinned { outPinned ->
                            stream.next_out = outPinned.addressOf(0).reinterpret()
                            stream.avail_out = chunk.size.toUInt()
                            status = inflate(stream.ptr, Z_NO_FLUSH)
                            val produced = chunk.size - stream.avail_out.toInt()
                            if (produced > 0) {
                                output.add(chunk.copyOf(produced))
                            }
                        }
                    } while (status == Z_OK)
                    if (status != Z_STREAM_END && output.isEmpty()) {
                        return ByteArray(0)
                    }
                }
            } finally {
                inflateEnd(stream.ptr)
            }
            concatChunks(output)
        }
    }

    private fun concatChunks(chunks: List<ByteArray>): ByteArray {
        val totalSize = chunks.sumOf { it.size }
        val result = ByteArray(totalSize)
        var pos = 0
        for (c in chunks) {
            c.copyInto(result, destinationOffset = pos)
            pos += c.size
        }
        return result
    }
}
