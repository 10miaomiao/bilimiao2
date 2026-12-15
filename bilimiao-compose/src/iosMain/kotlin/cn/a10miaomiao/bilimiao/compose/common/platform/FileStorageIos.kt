package cn.a10miaomiao.bilimiao.compose.common.platform

import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders

class FileStorageIos : FileStorage {
    override fun readText(fileName: String): String? {
        return runCatching {
            PlatformProviders.context.readFileText(fileName)
        }.getOrNull()
    }

    override fun writeText(fileName: String, content: String) {
        runCatching {
            PlatformProviders.context.writeFileText(fileName, content)
        }
    }

    override fun readBytes(fileName: String): ByteArray? {
        return runCatching {
            PlatformProviders.context.readFileBytes(fileName)
        }.getOrNull()
    }

    override fun writeBytes(fileName: String, content: ByteArray) {
        runCatching {
            PlatformProviders.context.writeFileBytes(fileName, content)
        }
    }
}
