package com.a10miaomiao.bilimiao.comm.utils

actual class MiaoLogger actual constructor(private val tag: String) {
    private fun formatMessage(vararg msg: Any?): String {
        return msg.joinToString(", ") { item ->
            when (item) {
                is Pair<*, *> -> "${item.first}=${item.second}"
                else -> item.toString()
            }
        }
    }

    actual fun i(vararg msg: Any?): MiaoLogger {
        println("[$tag] INFO: ${formatMessage(*msg)}")
        return this
    }

    actual fun d(vararg msg: Any?): MiaoLogger {
        println("[$tag] DEBUG: ${formatMessage(*msg)}")
        return this
    }

    actual fun e(vararg msg: Any?): MiaoLogger {
        println("[$tag] ERROR: ${formatMessage(*msg)}")
        return this
    }

    actual infix fun info(msg: Any?): MiaoLogger = i(msg)
    actual infix fun debug(msg: Any?): MiaoLogger = d(msg)
    actual infix fun error(msg: Any?): MiaoLogger = e(msg)
}

actual fun Any.miaoLogger(): MiaoLogger = MiaoLogger(this::class.simpleName ?: "Bilimiao")
