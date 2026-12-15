package org.kodein.di.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import org.kodein.di.Copy
import org.kodein.di.DI
import org.kodein.di.LazyDelegate
import org.kodein.di.instance
import org.kodein.di.subDI as kodeinSubDI

/**
 * 本地源码版 Kodein Compose 桥接层。
 *
 * 替代 `org.kodein.di:kodein-di-framework-compose` 预编译二进制，
 * 使用当前工程的 Compose Multiplatform 编译器直接编译，
 * 避免 Kotlin/Native (iOS) 下旧版 klib 访问 `ProvidedValue$stable` 私有字段触发 `IrLinkageError`。
 */
val LocalDI = compositionLocalOf<DI> { error("Missing DI container!") }

@Composable
fun localDI(): DI = LocalDI.current

@Composable
fun withDI(
    di: DI,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDI provides di) {
        content()
    }
}

@Composable
fun subDI(
    parentDI: DI = localDI(),
    allowSilentOverride: Boolean = false,
    copy: Copy = Copy.NonCached,
    diBuilder: DI.MainBuilder.() -> Unit,
    content: @Composable () -> Unit,
) {
    val sub = remember(parentDI) {
        kodeinSubDI(parentDI, allowSilentOverride, copy, init = diBuilder)
    }
    CompositionLocalProvider(LocalDI provides sub) {
        content()
    }
}

@Composable
fun rememberDI(
    diBuilder: DI.MainBuilder.() -> Unit,
): DI = remember { DI(init = diBuilder) }

@Composable
inline fun <reified T : Any> rememberInstance(
    tag: Any? = null,
): LazyDelegate<T> = with(localDI()) {
    remember(this, tag) { instance<T>(tag = tag) }
}
