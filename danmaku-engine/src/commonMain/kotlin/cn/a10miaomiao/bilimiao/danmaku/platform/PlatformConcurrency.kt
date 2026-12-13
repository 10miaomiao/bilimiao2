package cn.a10miaomiao.bilimiao.danmaku.platform

/**
 * 跨平台可重入互斥锁。
 * - Android / Desktop：基于 JVM 对象监视器（synchronized）
 * - iOS：基于 Foundation.NSRecursiveLock
 */
expect class PlatformLock()

/**
 * 在持锁状态下执行 [block]。
 */
expect inline fun <R> platformSynchronized(lock: PlatformLock, block: () -> R): R

/**
 * 跨平台弱引用包装。
 * - Android / Desktop：java.lang.ref.WeakReference
 * - iOS：kotlin.native.ref.WeakReference
 */
expect class PlatformWeakRef<T : Any>(referred: T) {
    fun get(): T?
}
