package cn.a10miaomiao.bilimiao.danmaku.platform

import java.lang.ref.WeakReference

actual class PlatformLock actual constructor()

actual inline fun <R> platformSynchronized(lock: PlatformLock, block: () -> R): R {
    return kotlin.synchronized(lock, block)
}

actual class PlatformWeakRef<T : Any> actual constructor(referred: T) {
    private val ref = WeakReference(referred)
    actual fun get(): T? = ref.get()
}
