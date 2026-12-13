package app.bilimiao.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.jetbrains.skia.Image
import app.bilimiao.desktop.window.HandleWindowsWindowProc
import app.bilimiao.desktop.window.WindowFrame
import app.bilimiao.desktop.window.WindowsWindowUtils
import app.bilimiao.desktop.window.rememberLayoutHitTestOwner
import cn.a10miaomiao.bilimiao.compose.MainComposeHost
import cn.a10miaomiao.bilimiao.compose.MainComposeNavigator
import cn.a10miaomiao.bilimiao.compose.StartViewState
import cn.a10miaomiao.bilimiao.compose.base.BottomSheetState
import cn.a10miaomiao.bilimiao.compose.common.emitter.SharedFlowEmitter
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfigState
import cn.a10miaomiao.bilimiao.compose.components.dialogs.MessageDialogState
import cn.a10miaomiao.bilimiao.compose.common.auth.GeetestVerifier
import cn.a10miaomiao.bilimiao.compose.common.auth.GeetestVerifierDesktop
import cn.a10miaomiao.bilimiao.compose.common.proxy.ProxyRepository
import cn.a10miaomiao.bilimiao.compose.common.proxy.ProxyRepositoryDesktop
import cn.a10miaomiao.bilimiao.compose.common.platform.AppInfo
import cn.a10miaomiao.bilimiao.compose.common.platform.FileStorage
import cn.a10miaomiao.bilimiao.compose.common.platform.FileStorageDesktop
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManager
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManagerDesktop
import cn.a10miaomiao.bilimiao.compose.platform.DesktopPlatformContext
import cn.a10miaomiao.bilimiao.compose.store.RegionStore
import com.a10miaomiao.bilimiao.comm.BilimiaoCommCore
import com.a10miaomiao.bilimiao.comm.platform.JvmBase64Provider
import com.a10miaomiao.bilimiao.comm.platform.JvmCookieProvider
import com.a10miaomiao.bilimiao.comm.platform.JvmDeviceInfoProvider
import com.a10miaomiao.bilimiao.comm.platform.JvmPlatformContext
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.delegate.player.DesktopFullscreenMode
import com.a10miaomiao.bilimiao.comm.delegate.player.PlayerDelegateImpl
import cn.a10miaomiao.bilimiao.compose.components.player.BiliVideoScaffold
import com.a10miaomiao.bilimiao.comm.store.AppStore
import com.a10miaomiao.bilimiao.comm.store.DesktopSettingsProvider
import com.a10miaomiao.bilimiao.comm.store.FilterStore
import com.a10miaomiao.bilimiao.comm.store.MessageStore
import com.a10miaomiao.bilimiao.comm.store.PlayListStore
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import com.a10miaomiao.bilimiao.comm.store.SettingsProvider
import com.a10miaomiao.bilimiao.comm.store.TimeSettingStore
import com.a10miaomiao.bilimiao.comm.store.UserLibraryStore
import com.a10miaomiao.bilimiao.comm.store.UserStateProvider
import com.a10miaomiao.bilimiao.comm.store.UserStore
import kotlinx.coroutines.launch
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.bindSingleton
import org.kodein.di.instance
import java.io.File

fun main() {
    val appIcon = BitmapPainter(
        Image.makeFromEncoded(
            object {}.javaClass.getResourceAsStream("/bilimiao.png")!!.readAllBytes()
        ).toComposeImageBitmap()
    )

    // MPV native libraries are loaded automatically by mediamp-native-loader
    // from the classpath (included in mediamp-mpv JAR)

    // Initialize platform providers
    PlatformProviders.context = JvmPlatformContext()
    PlatformProviders.cookieProvider = JvmCookieProvider()
    PlatformProviders.deviceInfo = JvmDeviceInfoProvider()
    PlatformProviders.base64 = JvmBase64Provider()

    BilimiaoCommCore().onCreate()

    // Create DI container
    val di = DI.lazy {
        bindSingleton<SettingsProvider> {
            DesktopSettingsProvider(File(PlatformProviders.context.filesDirPath, "settings.properties"))
        }
        bindSingleton<GeetestVerifier> { GeetestVerifierDesktop() }
        bindSingleton<ProxyRepository> { ProxyRepositoryDesktop() }
        bindSingleton<AppInfo> { AppInfoDesktop() }
        bindSingleton<FileStorage> { FileStorageDesktop(File(PlatformProviders.context.filesDirPath)) }
        bindSingleton<DownloadManager> { DownloadManagerDesktop() }
        bindSingleton<BasePlayerDelegate> { PlayerDelegateImpl(instance(), instance()) }
        bindSingleton { AppStore(di) }
        bindSingleton { PlayListStore(di) }
        bindSingleton { PlayerStore(di) }
        bindSingleton { UserStore(di) }
        bindSingleton<UserStateProvider> { instance<UserStore>() }
        bindSingleton { UserLibraryStore(di) }
        bindSingleton { MessageStore(di) }
        bindSingleton { TimeSettingStore(di) }
        bindSingleton { FilterStore(di) }
        bindSingleton { RegionStore(di) }
    }

    // Create player instance
    val storeHolderForPlayer = object : DIAware {
        override val di = di
        val playerDelegate: BasePlayerDelegate by instance()
    }
    val playerDelegate = storeHolderForPlayer.playerDelegate as PlayerDelegateImpl
    playerDelegate.createPlayer()

    // Initialize stores
    val storeHolder = object : DIAware {
        override val di = di
        val appStore: AppStore by instance()
        val playerStore: PlayerStore by instance()
        val userStore: UserStore by instance()
        val userLibraryStore: UserLibraryStore by instance()
        val messageStore: MessageStore by instance()
        val timeSettingStore: TimeSettingStore by instance()
        val filterStore: FilterStore by instance()
        val regionStore: RegionStore by instance()
    }
    storeHolder.appStore.init()
    storeHolder.playerStore.init()
    storeHolder.userStore.init()
    storeHolder.userLibraryStore.init()
    storeHolder.messageStore.init()
    storeHolder.timeSettingStore.init()
    storeHolder.filterStore.init()
    storeHolder.regionStore.init()

    application {
        val windowState = rememberWindowState(
            width = 1100.dp,
            height = 700.dp,
            position = WindowPosition(Alignment.Center),
        )

        // 桌面端没有系统返回键：返回链路与 Android 完全相同（AppBackHandler），
        // 入口换成 app bar 返回按钮和 Esc。导航器提到 Window 之外，供窗口级按键回调使用。
        val platformContext = remember { DesktopPlatformContext() }
        val composeNavigator = remember {
            MainComposeNavigator(
                launchUrl = { url -> platformContext.openUrl(url) },
            )
        }

        @OptIn(ExperimentalComposeUiApi::class)
        Window(
            onCloseRequest = ::exitApplication,
            title = "bilimiao",
            state = windowState,
            icon = appIcon,
            onPreviewKeyEvent = { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    if (playerDelegate.fullscreenController.isFullscreen.value) {
                        // 播放器全屏时 Esc 先退出全屏，而不是导航返回
                        playerDelegate.fullscreenController.toggleFullscreen()
                        true
                    } else {
                        // Esc 等价于系统返回：无路可退时不消费按键（allowExit = false），
                        // 避免在首页按 Esc 直接进入「再按一次退出」流程
                        composeNavigator.handleBack(allowExit = false)
                    }
                } else {
                    false
                }
            },
        ) {
            val composeWindow = this.window
            val windowHandle = remember { composeWindow.windowHandle }
            LaunchedEffect(windowHandle) {
                GeetestVerifierDesktop.mainWindowHandle = windowHandle
            }

            val desktopWindow = remember {
                DesktopWindowState(
                    windowHandle = windowHandle,
                    windowState = windowState,
                )
            }

            val layoutHitTestOwner = rememberLayoutHitTestOwner()
            LaunchedEffect(layoutHitTestOwner) {
                desktopWindow.layoutHitTestOwner = layoutHitTestOwner
            }

            // Handle Windows window proc
            HandleWindowsWindowProc(desktopWindow, this)

            // Setup borderless window (DWM shadow)
            LaunchedEffect(Unit) {
                WindowsWindowUtils.instance.setupBorderlessWindow(windowHandle)
            }

            val scope = rememberCoroutineScope()
            val startViewState = remember {
                StartViewState(
                    fullScreenPlayer = playerDelegate.fullscreenController.isFullscreen,
                    scope = scope,
                )
            }
            playerDelegate.onShowPlayerChanged = { show ->
                startViewState.playerState.setShowPlayer(show)
            }

            CompositionLocalProvider(
                LocalDesktopWindow provides desktopWindow,
            ) {
                WindowFrame(
                    desktopWindow = desktopWindow,
                    windowState = windowState,
                    onCloseRequest = ::exitApplication,
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            val pageConfigState = remember { PageConfigState() }
                            val emitter = remember { SharedFlowEmitter() }
                            val messageDialogState = remember { MessageDialogState() }
                            val bottomSheetState = remember { BottomSheetState() }

                            val hostDi = remember {
                                DI {
                                    extend(di)
                                    bindSingleton { messageDialogState }
                                    bindSingleton { emitter }
                                    bindSingleton { composeNavigator.pageNavigation }
                                    bindSingleton<cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigator> {
                                        composeNavigator.pageNavigation
                                    }
                                    bindSingleton { bottomSheetState }
                                }
                            }

                            val appState by storeHolder.appStore.stateFlow.collectAsState()

                            // 标题栏配色由窗口框架统一处理：ComposeScaffold 请求的“状态栏前景色”
                            // 经 SystemBarsControllerDesktop 转发给框架的 TitleBarThemeController
                            MainComposeHost(
                                navigator = composeNavigator,
                                hostDi = hostDi,
                                startViewState = startViewState,
                                appState = appState,
                                pageConfigState = pageConfigState,
                                emitter = emitter,
                                messageDialogState = messageDialogState,
                                bottomSheetState = bottomSheetState,
                                platformContext = platformContext,
                                playerDelegate = playerDelegate,
                                playerContent = {
                                    // 观察全屏状态变化，同步到桌面窗口
                                    val isFullscreen by startViewState.playerState.fullScreenPlayer.collectAsState()
                                    // 全屏方式：铺满屏幕时窗口进入全屏；铺满窗口时窗口保持不变，
                                    // 只有播放器铺满窗口内容区（布局由 BiliVideoScaffold 负责）。
                                    // 只以「窗口是否该全屏」为 LaunchedEffect 的 key：切换全屏方式但窗口
                                    // 形态不变时（如未播放时在设置里切换）不重复调用窗口接口。
                                    val fullMode by playerDelegate.fullscreenController.desktopFullscreenMode.collectAsState()
                                    val windowFullscreen = isFullscreen && fullMode == DesktopFullscreenMode.SCREEN
                                    LaunchedEffect(windowFullscreen) {
                                        WindowsWindowUtils.instance.setUndecoratedFullscreen(
                                            desktopWindow, windowState, windowFullscreen
                                        )
                                    }
                                    BiliVideoScaffold(
                                        delegate = playerDelegate,
                                        modifier = Modifier.fillMaxSize(),
                                        onBack = { playerDelegate.closePlayer() },
                                        onToggleFullscreen = { playerDelegate.fullscreenController.toggleFullscreen() },
                                    )
                                },
                                onExitApp = ::exitApplication,
                            )
                        }
                    }
                }
            }
        }
    }
}
