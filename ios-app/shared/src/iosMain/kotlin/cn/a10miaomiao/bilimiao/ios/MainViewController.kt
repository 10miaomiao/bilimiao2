package cn.a10miaomiao.bilimiao.ios

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import cn.a10miaomiao.bilimiao.compose.MainComposeHost
import cn.a10miaomiao.bilimiao.compose.MainComposeNavigator
import cn.a10miaomiao.bilimiao.compose.StartViewState
import cn.a10miaomiao.bilimiao.compose.base.BottomSheetState
import cn.a10miaomiao.bilimiao.compose.common.auth.GeetestVerifier
import cn.a10miaomiao.bilimiao.compose.common.auth.GeetestVerifierIos
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManager
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManagerIos
import cn.a10miaomiao.bilimiao.compose.common.emitter.SharedFlowEmitter
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfigState
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigator
import cn.a10miaomiao.bilimiao.compose.common.platform.AppInfo
import cn.a10miaomiao.bilimiao.compose.common.platform.AppInfoIos
import cn.a10miaomiao.bilimiao.compose.common.platform.FileStorage
import cn.a10miaomiao.bilimiao.compose.common.platform.FileStorageIos
import cn.a10miaomiao.bilimiao.compose.common.proxy.ProxyRepository
import cn.a10miaomiao.bilimiao.compose.common.proxy.ProxyRepositoryIos
import cn.a10miaomiao.bilimiao.compose.components.dialogs.MessageDialogState
import cn.a10miaomiao.bilimiao.compose.components.player.BiliVideoScaffold
import cn.a10miaomiao.bilimiao.compose.platform.IosComposePlatformContext
import cn.a10miaomiao.bilimiao.compose.platform.IosOrientationManager
import cn.a10miaomiao.bilimiao.compose.platform.IosSystemBarsManager
import cn.a10miaomiao.bilimiao.compose.platform.LocalSystemBarsController
import cn.a10miaomiao.bilimiao.compose.platform.SystemBarsControllerIos
import cn.a10miaomiao.bilimiao.compose.store.RegionStore
import com.a10miaomiao.bilimiao.comm.BilimiaoCommCore
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.delegate.player.PlayerDelegateImpl
import com.a10miaomiao.bilimiao.comm.delegate.player.ScreenOrientationRequest
import com.a10miaomiao.bilimiao.comm.platform.IosBase64Provider
import com.a10miaomiao.bilimiao.comm.platform.IosCookieProvider
import com.a10miaomiao.bilimiao.comm.platform.IosDeviceInfoProvider
import com.a10miaomiao.bilimiao.comm.platform.IosPlatformContext
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import com.a10miaomiao.bilimiao.comm.store.AppStore
import com.a10miaomiao.bilimiao.comm.store.FilterStore
import com.a10miaomiao.bilimiao.comm.store.IosSettingsProvider
import com.a10miaomiao.bilimiao.comm.store.MessageStore
import com.a10miaomiao.bilimiao.comm.store.PlayListStore
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import com.a10miaomiao.bilimiao.comm.store.SettingsProvider
import com.a10miaomiao.bilimiao.comm.store.TimeSettingStore
import com.a10miaomiao.bilimiao.comm.store.UserLibraryStore
import com.a10miaomiao.bilimiao.comm.store.UserStateProvider
import com.a10miaomiao.bilimiao.comm.store.UserStore
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.bindSingleton
import org.kodein.di.instance
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private object BilimiaoIosBootstrap {
    private var initialized = false

    lateinit var di: DI
        private set

    lateinit var playerDelegate: PlayerDelegateImpl
        private set

    lateinit var appStore: AppStore
        private set

    val platformContext = IosComposePlatformContext()

    fun ensureInitialized() {
        if (initialized) return
        initialized = true

        PlatformProviders.context = IosPlatformContext()
        PlatformProviders.cookieProvider = IosCookieProvider()
        PlatformProviders.deviceInfo = IosDeviceInfoProvider()
        PlatformProviders.base64 = IosBase64Provider()

        BilimiaoCommCore().onCreate()

        di = DI.lazy {
            bindSingleton<SettingsProvider> { IosSettingsProvider() }
            bindSingleton<GeetestVerifier> { GeetestVerifierIos() }
            bindSingleton<ProxyRepository> { ProxyRepositoryIos() }
            bindSingleton<AppInfo> {
                AppInfoIos(
                    versionName = IosBuildConfig.VERSION_NAME,
                    versionCode = IosBuildConfig.VERSION_CODE,
                )
            }
            bindSingleton<FileStorage> { FileStorageIos() }
            bindSingleton<DownloadManager> { DownloadManagerIos() }
            bindSingleton<BasePlayerDelegate> {
                PlayerDelegateImpl(
                    playerStore = instance(),
                    playListStore = instance(),
                    isLockScreenOrientationPortraitProvider = { instance<AppStore>().state.isLockScreenOrientationPortrait },
                    setRequestedOrientation = { platformContext.setRequestedOrientation(it) },
                )
            }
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

        val holder = object : DIAware {
            override val di: DI = this@BilimiaoIosBootstrap.di
            val playerDelegate: BasePlayerDelegate by instance()
            val appStore: AppStore by instance()
            val playerStore: PlayerStore by instance()
            val userStore: UserStore by instance()
            val userLibraryStore: UserLibraryStore by instance()
            val messageStore: MessageStore by instance()
            val timeSettingStore: TimeSettingStore by instance()
            val filterStore: FilterStore by instance()
            val regionStore: RegionStore by instance()
        }

        playerDelegate = holder.playerDelegate as PlayerDelegateImpl
        playerDelegate.createPlayer()

        appStore = holder.appStore
        dispatch_async(dispatch_get_main_queue()) {
            holder.appStore.init()
            holder.playerStore.init()
            holder.userStore.init()
            holder.userLibraryStore.init()
            holder.messageStore.init()
            holder.timeSettingStore.init()
            holder.filterStore.init()
            holder.regionStore.init()
        }
    }
}

/**
 * 提供给 iOS Swift 侧 `UIApplicationDelegate.application(_:supportedInterfaceOrientationsFor:)` 调用，
 * 返回当前允许的屏幕方向掩码。
 */
@Suppress("FunctionName")
fun SupportedInterfaceOrientationsMask(): ULong =
    IosOrientationManager.supportedInterfaceOrientations

@Suppress("FunctionName")
fun IsStatusBarHidden(): Boolean = !IosSystemBarsManager.statusBarVisible

@Suppress("FunctionName")
fun IsNavigationBarHidden(): Boolean = !IosSystemBarsManager.navigationBarVisible

@Suppress("FunctionName")
fun IsLightStatusBar(): Boolean = IosSystemBarsManager.lightStatusBar

@Suppress("FunctionName")
fun SetOnSystemBarsChangedListener(listener: (() -> Unit)?) {
    IosSystemBarsManager.onSystemBarsChanged = listener
}

/**
 * iOS SwiftUI 壳工程（ios-app/Sources/Bilimiao/ComposeRootView.swift）调用的统一入口。
 *
 * 完整挂载 Bilimiao Compose Multiplatform 应用（MainComposeHost + Kodein DI + Store + 播放器容器）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("FunctionName")
fun MainViewController(): UIViewController {
    BilimiaoIosBootstrap.ensureInitialized()
    return ComposeUIViewController(
        configure = {
            parallelRendering = false
        },
    ) {
        val platformContext = BilimiaoIosBootstrap.platformContext
        val composeNavigator = remember {
            MainComposeNavigator(
                launchUrl = { url -> platformContext.openUrl(url) },
            )
        }
        val scope = rememberCoroutineScope()
        val playerDelegate = BilimiaoIosBootstrap.playerDelegate
        val startViewState = remember {
            StartViewState(
                fullScreenPlayer = playerDelegate.fullscreenController.isFullscreen,
                scope = scope,
            )
        }
        playerDelegate.onShowPlayerChanged = { show ->
            startViewState.playerState.setShowPlayer(show)
        }

        val pageConfigState = remember { PageConfigState() }
        val emitter = remember { SharedFlowEmitter() }
        val messageDialogState = remember { MessageDialogState() }
        val bottomSheetState = remember { BottomSheetState() }

        val hostDi = remember {
            DI {
                extend(BilimiaoIosBootstrap.di)
                bindSingleton { messageDialogState }
                bindSingleton { emitter }
                bindSingleton { composeNavigator.pageNavigation }
                bindSingleton<PageNavigator> { composeNavigator.pageNavigation }
                bindSingleton { bottomSheetState }
            }
        }

        val appState by BilimiaoIosBootstrap.appStore.stateFlow.collectAsState()
        val isFullscreen by playerDelegate.fullscreenController.isFullscreen.collectAsState()
        val systemBarsController = remember { SystemBarsControllerIos() }

        LaunchedEffect(appState.isLockScreenOrientationPortrait, isFullscreen) {
            if (!isFullscreen) {
                platformContext.setRequestedOrientation(
                    if (appState.isLockScreenOrientationPortrait) {
                        ScreenOrientationRequest.PORTRAIT
                    } else {
                        ScreenOrientationRequest.UNSPECIFIED
                    },
                )
            }
        }

        CompositionLocalProvider(
            LocalSystemBarsController provides systemBarsController,
        ) {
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
                    BiliVideoScaffold(
                        delegate = playerDelegate,
                        modifier = Modifier.fillMaxSize(),
                        onBack = { playerDelegate.closePlayer() },
                        onToggleFullscreen = { playerDelegate.fullscreenController.toggleFullscreen() },
                    )
                },
                onExitApp = {},
            )
        }
    }
}
