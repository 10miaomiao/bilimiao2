package cn.a10miaomiao.bilimiao.danmaku.platform

import kotlin.time.TimeSource

actual object PlatformClock {
    private val startMark = TimeSource.Monotonic.markNow()

    actual fun uptimeMillis(): Long = startMark.elapsedNow().inWholeMilliseconds
}
