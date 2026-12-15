package cn.a10miaomiao.bilimiao.danmaku.platform

import platform.Foundation.NSRecursiveLock
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

actual class PlatformLock actual constructor() {
    @PublishedApi
    internal val nativeLock = NSRecursiveLock()
}

actual inline fun <R> platformSynchronized(lock: PlatformLock, block: () -> R): R {
    lock.nativeLock.lock()
    return try {
        block()
    } finally {
        lock.nativeLock.unlock()
    }
}

@OptIn(ExperimentalNativeApi::class)
actual class PlatformWeakRef<T : Any> actual constructor(referred: T) {
    private val ref = WeakReference(referred)
    actual fun get(): T? = ref.get()
}
