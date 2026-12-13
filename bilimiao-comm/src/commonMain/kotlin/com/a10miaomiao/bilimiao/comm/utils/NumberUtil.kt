package com.a10miaomiao.bilimiao.comm.utils

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

object NumberUtil {
    private fun formatOneDecimal(value: Double): String {
        val scaled = (value * 10.0).roundToLong()
        val whole = scaled / 10L
        val frac = kotlin.math.abs(scaled % 10L)
        return "$whole.$frac"
    }

    fun converString(num: Long): String {
        if (num < 10000) {
            return num.toString()
        }
        var unit = "万"
        var newNum = num / 10000.0
        if (num > 9999_9999) {
            unit = "亿"
            newNum = num / 10000_0000.0
        }
        return formatOneDecimal(newNum) + unit
    }

    fun converString(num: Int): String {
        if (num < 10000) {
            return num.toString()
        }
        var unit = "万"
        var newNum = num / 10000.0
        if (num > 9999_9999) {
            unit = "亿"
            newNum = num / 10000_0000.0
        }
        return formatOneDecimal(newNum) + unit
    }

    fun converString(num: String): String {
        return try {
            converString(num.toInt())
        } catch (e: NumberFormatException) {
            num
        }
    }

    fun converStringOrNull(num: Long?): String? {
        if (num == null) return null
        return converString(num)
    }

    fun converStringOrNull(num: Int?): String? {
        if (num == null) return null
        return converString(num)
    }

    fun converStringOrNull(num: String?): String? {
        if (num == null) return null
        return converString(num)
    }

    fun converDuration(duration: Long): String {
        var s = (duration % 60).toString()
        var min = (duration / 60).toString()
        if (s.length == 1)
            s = "0$s"
        if (min.length == 1)
            min = "0$min"
        return "$min:$s"
    }

    fun converDuration(duration: String): String {
        return try {
            converDuration(duration.toInt())
        } catch (e: NumberFormatException) {
            duration
        }
    }

    fun converDuration(duration: Int): String {
        var s = (duration % 60).toString()
        var min = (duration / 60).toString()
        if (s.length == 1)
            s = "0$s"
        if (min.length == 1)
            min = "0$min"
        return "$min:$s"
    }

    fun converCTime(ctime: Long?): String {
        if (ctime == null) {
            return ""
        }
        val nowSeconds = Clock.System.now().epochSeconds
        val deltime = nowSeconds - ctime
        return when {
            deltime > 30 * 24 * 60 * 60 -> {
                val dt = Instant.fromEpochSeconds(ctime)
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                val year = dt.year.toString().padStart(4, '0')
                val month = dt.month.number.toString().padStart(2, '0')
                val day = dt.day.toString().padStart(2, '0')
                val hour = dt.hour.toString().padStart(2, '0')
                val minute = dt.minute.toString().padStart(2, '0')
                "$year-$month-$day $hour:$minute"
            }
            deltime > 24 * 60 * 60 -> (deltime / (24 * 60 * 60)).toInt().toString() + "天前"
            deltime > 60 * 60 -> (deltime / (60 * 60)).toInt().toString() + "小时前"
            deltime > 60 -> (deltime / 60).toInt().toString() + "分钟前"
            else -> deltime.toString() + "秒前"
        }
    }

    fun isNumber(text: String): Boolean {
        return text.matches(Regex("^[0-9]+$"))
    }
}