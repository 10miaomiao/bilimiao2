package cn.a10miaomiao.bilimiao.compose

import cn.a10miaomiao.bilimiao.compose.ORIENTATION_LANDSCAPE
import cn.a10miaomiao.bilimiao.compose.ORIENTATION_PORTRAIT
import cn.a10miaomiao.bilimiao.compose.common.isCompactWindow
import androidx.compose.animation.AnimatedContent
import cn.a10miaomiao.bilimiao.compose.animation.pageCloseTransition
import cn.a10miaomiao.bilimiao.compose.animation.pageOpenTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import cn.a10miaomiao.bilimiao.compose.base.BottomSheetState
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.pages.home.HomePage
import cn.a10miaomiao.bilimiao.compose.pages.dynamic.DynamicPage
import cn.a10miaomiao.bilimiao.compose.platform.LocalPlatformContext
import cn.a10miaomiao.bilimiao.compose.platform.PlatformContext
import cn.a10miaomiao.bilimiao.compose.common.LocalContentInsets
import cn.a10miaomiao.bilimiao.compose.common.LocalEmitter
import cn.a10miaomiao.bilimiao.compose.common.LocalPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.bottomSheetContentInsets
import cn.a10miaomiao.bilimiao.compose.common.back.AppBackHandler
import cn.a10miaomiao.bilimiao.compose.common.back.BackDispatcher
import cn.a10miaomiao.bilimiao.compose.common.back.LocalBackDispatcher
import cn.a10miaomiao.bilimiao.compose.common.emitter.SharedFlowEmitter
import cn.a10miaomiao.bilimiao.compose.common.navigation.BottomBarBackStack
import cn.a10miaomiao.bilimiao.compose.common.navigation.decorateEntries
import cn.a10miaomiao.bilimiao.compose.common.navigation.BilibiliNavigation
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import cn.a10miaomiao.bilimiao.compose.common.navigation.SheetPageNavigator
import cn.a10miaomiao.bilimiao.compose.common.navigation.rememberBottomBarBackStack
import cn.a10miaomiao.bilimiao.compose.common.mypage.LocalPageConfigState
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfigState
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarBackAction
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarState
import cn.a10miaomiao.bilimiao.compose.components.appbar.LocalAppBarState
import cn.a10miaomiao.bilimiao.compose.components.dialogs.AutoSheetDialogHost
import cn.a10miaomiao.bilimiao.compose.components.dialogs.MessageDialog
import cn.a10miaomiao.bilimiao.compose.components.dialogs.MessageDialogState
import cn.a10miaomiao.bilimiao.compose.components.image.MyImagePreviewer
import cn.a10miaomiao.bilimiao.compose.components.image.provider.ImagePreviewerProvider
import cn.a10miaomiao.bilimiao.compose.components.layout.ComposeScaffold
import cn.a10miaomiao.bilimiao.compose.components.layout.rememberContentOrientation
import cn.a10miaomiao.bilimiao.compose.components.start.SearchOverlay
import cn.a10miaomiao.bilimiao.compose.components.toast.MiaoToastHost
import cn.a10miaomiao.bilimiao.compose.components.toast.rememberMiaoToastState
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.store.AppStore
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import org.kodein.di.compose.rememberInstance
import org.kodein.di.compose.subDI
import org.kodein.di.compose.withDI

class MainComposeNavigator(
    internal val launchUrl: (String) -> Unit,
    internal val scannerLauncher: (callback: (result: String) -> Unit) -> Boolean = { false },
    internal val onClose: () -> Unit = {},
    val topLevelRoutes: Set<NavKey> = setOf<NavKey>(HomePage, DynamicPage()),
    val startRoute: NavKey = HomePage,
) {
    private var bottomBar: BottomBarBackStack? = null

    /**
     * PageNavigation 实例。在 MainComposeHost 组合期间通过 attach() 设置，
     * 保证 LocalPageNavigation provides 时已就绪（避免 by lazy 在 attach 前被访问）。
     */
    private var pageNavigationImpl: PageNavigation? = null

    val pageNavigation: PageNavigation
        get() = pageNavigationImpl ?: error("PageNavigation not attached; MainComposeHost must compose first")

    val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            if (!BilibiliNavigation.navigationTo(pageNavigation, uri)) {
                BilibiliNavigation.navigationToWeb(pageNavigation, uri)
            }
        }
    }

    internal fun attach(bottomBar: BottomBarBackStack, pageNavigation: PageNavigation) {
        this.bottomBar = bottomBar
        this.pageNavigationImpl = pageNavigation
    }

    /**
     * 统一返回链路。在 MainComposeHost 组合期间通过 attachBackHandler() 设置。
     */
    private var backHandlerImpl: AppBackHandler? = null

    internal fun attachBackHandler(backHandler: AppBackHandler) {
        backHandlerImpl = backHandler
    }

    /**
     * 覆盖层返回（BottomSheet / 全屏播放 / 搜索框 / 抽屉）
     *
     * @return 是否被覆盖层消费
     */
    fun handleOverlayBack(): Boolean {
        return backHandlerImpl?.handleOverlayBack() ?: false
    }

    /**
     * 导航返回与退出（页面导航后退 → 两次返回退出）
     *
     * @return 是否已消费
     */
    fun handleNavigationBack(): Boolean {
        return backHandlerImpl?.handleNavigationBack() ?: false
    }

    /**
     * 完整返回链路：覆盖层 → 应用返回栈 → 导航后退/退出
     *
     * 无系统返回通道的平台（桌面端）使用；Android 的页面级返回由系统分发器负责。
     *
     * @param allowExit 无路可退时是否进入两次返回退出流程；快捷键入口传 false
     * @return 是否已消费；false 表示无路可退或 Compose 侧尚未就绪
     */
    fun handleBack(allowExit: Boolean = true): Boolean {
        return backHandlerImpl?.handleBack(allowExit) ?: false
    }

    fun navigateByUri(deepLink: String): Boolean {
        return pageNavigation.navigateByUri(deepLink)
    }

    fun navigate(page: ComposePage) {
        pageNavigation.navigate(page)
    }

    fun canPopBackStack(): Boolean {
        return pageNavigation.canPopBackStack()
    }

    fun popBackStack(): Boolean {
        return pageNavigation.popBackStack()
    }

    fun goBackHome() {
        val bb = bottomBar ?: return
        if (bb.topLevelRoute != startRoute) {
            bb.topLevelRoute = startRoute
        }
    }
}

@Composable
fun MainComposeHost(
    navigator: MainComposeNavigator,
    hostDi: DI,
    startViewState: StartViewState,
    appState: AppStore.State,
    pageConfigState: PageConfigState,
    emitter: SharedFlowEmitter,
    messageDialogState: MessageDialogState,
    bottomSheetState: BottomSheetState,
    platformContext: PlatformContext,
    playerDelegate: BasePlayerDelegate,
    playerContent: (@Composable () -> Unit)? = null,
    /**
     * app bar 返回按钮的行为。默认走 [AppBackHandler.handleBack]（覆盖层 → 应用返回栈 → 导航后退）。
     *
     * 有系统返回通道的平台（Android）传入系统返回入口，让 app bar 返回与系统返回
     * 走同一条原生分发链路（含页面级 BackHandler、弹窗窗口内的返回）。
     */
    onBackClick: (() -> Unit)? = null,
    onExitApp: () -> Unit = {},
    initialDeepLink: String? = null,
    onInitialDeepLinkConsumed: () -> Unit = {},
    onReady: () -> Unit = {},
) {
    val bottomBar = rememberBottomBarBackStack(
        startRoute = navigator.startRoute,
        topLevelRoutes = navigator.topLevelRoutes,
    )
    val pageNavigation = remember(bottomBar) {
        PageNavigation(
            bottomBar = bottomBar,
            launchUrl = { url -> navigator.launchUrl(url) },
            scannerLauncher = navigator.scannerLauncher,
            onClose = navigator.onClose,
        ).also {
            // 组合期立即挂载：页面内容位于 ComposeScaffold 的 SubcomposeLayout 子组合中，
            // 会在同一帧的测量阶段、LaunchedEffect 执行之前组合（页面 ViewModel 也会在此时
            // 从 DI 取 PageNavigation）。若延后到 LaunchedEffect 挂载，页面 ViewModel 构造
            // 时会取到未挂载的实例并抛 "PageNavigation not attached"。
            navigator.attach(bottomBar, pageNavigation = it)
        }
    }
    LaunchedEffect(bottomBar, pageNavigation) {
        onReady()
    }
    // 跨平台返回：页面/组件统一注册到同一个返回栈，各平台的原生返回入口
    // （Android 系统返回、桌面端 Esc、app bar 返回按钮）全部收敛到 appBackHandler，
    // 从而保证 app bar 返回按钮在任何一个平台上都与系统返回完全等价。
    val backDispatcher = remember { BackDispatcher() }
    val currentOnExitApp by rememberUpdatedState(onExitApp)
    val appBackHandler = remember(backDispatcher, pageNavigation, bottomSheetState, startViewState, playerDelegate) {
        AppBackHandler(
            backDispatcher = backDispatcher,
            bottomSheetState = bottomSheetState,
            startViewState = startViewState,
            playerDelegate = playerDelegate,
            pageNavigation = pageNavigation,
            onExitApp = { currentOnExitApp() },
        ).also { navigator.attachBackHandler(it) }
    }
    val appBarState = remember { AppBarState() }
    val pageConfig = pageConfigState.collectConfigAsState().value
    val bottomSheetPage by bottomSheetState.page.collectAsState()
    val playerState = startViewState.playerState
    // 播放器是否正在显示。必须在组合期读取（snapshot state），这样播放器开关时会重组、
    // 重新算出下面的长按动作列表；若放到 effect 里读，播放器状态变化不会触发本层重组。
    val showPlayer = playerState.showPlayer
    // AppBar 返回键「长按」面板的动作列表（对齐老项目 bbmiao 语义）：
    // 播放中 → 弹网格面板（返回首页 / 退出播放）；未播放 → 空列表，长按直接回当前 Tab 的根页面。
    // 动作列表必须跟着 showPlayer 重建，所以以 (showPlayer, pageNavigation, playerDelegate, appBackHandler)
    // 为 remember 键缓存：同一状态下复用同一个 List 实例，避免每次重组都新建 lambda，
    // 进而避免 AppBarState 被反复赋「内容相同但引用不同」的列表而导致面板无谓重组。
    // appBackHandler 也要进键：动作 lambda 捕获它，漏掉键就可能捕获到已废弃的实例，导致收敛覆盖层失效。
    val backLongPressActions = remember(showPlayer, pageNavigation, playerDelegate, appBackHandler) {
        if (showPlayer) {
            listOf(
                AppBarBackAction(
                    icon = Icons.Filled.Home,
                    title = "返回首页",
                    // 先把覆盖层（BottomSheet 及其内部页 / 全屏播放 / 搜索框 / 抽屉）全部收敛，
                    // 再把当前 Tab 的页面栈回退到它的根页面——不切换 Tab、不动其它 Tab 的栈。
                    // 顺序不能颠倒：先改导航会让浮层留在新页面之上。
                    onClick = {
                        appBackHandler.closeOverlays()
                        pageNavigation.popToRoot()
                    },
                ),
                AppBarBackAction(
                    icon = Icons.Filled.Close,
                    title = "退出播放",
                    // 只关闭播放器，不改变当前页面
                    onClick = { playerDelegate.closePlayer() },
                ),
            )
        } else {
            emptyList()
        }
    }
    // 赋值是「写状态」，不能放在组合体里直接写（会触发「在组合中写状态」告警/额外重组），
    // 因此放进 SideEffect：组合成功提交后同步一次；列表内容相等时 snapshot 按结构相等判重，不会引起额外重组
    SideEffect {
        appBarState.backLongPressActions = backLongPressActions
    }
    val windowOrientation = if (isCompactWindow()) ORIENTATION_PORTRAIT else ORIENTATION_LANDSCAPE
    val fullScreenPlayer by playerState.fullScreenPlayer.collectAsState()
    val pictureInPicture by playerState.pictureInPicture.collectAsState()
    // 全屏切方向期间冻结内容区方向，避免 AppBar 在背景页切换横竖屏布局
    val orientation = rememberContentOrientation(
        fullScreenPlayer = fullScreenPlayer,
        pictureInPicture = pictureInPicture,
        currentOrientation = windowOrientation,
    )
    // 画中画窗口内不响应抽屉手势：窗口已被播放器铺满，抽屉只会被画在播放器下层而不可见
    val allowDrawerOpenGesture = bottomSheetPage == null && !fullScreenPlayer && !pictureInPicture
    LaunchedEffect(initialDeepLink, bottomBar) {
        initialDeepLink?.let {
            if (navigator.navigateByUri(it)) {
                onInitialDeepLinkConsumed()
            }
        }
    }
    LaunchedEffect(pageConfig, orientation) {
        val menus = pageConfig.menu?.items?.map { item ->
            cn.a10miaomiao.bilimiao.compose.components.appbar.MenuItemData.fromPropInfo(item)
        } ?: emptyList()
        appBarState.title = pageConfig.title
        appBarState.menus = menus
        appBarState.canBack = pageConfig.menu?.checkable != true
        appBarState.isNavigationMenu = pageConfig.menu?.checkable == true
        appBarState.checkedKey = pageConfig.menu?.takeIf { it.checkable }?.checkedKey
        appBarState.orientation = if (orientation == ORIENTATION_LANDSCAPE) {
            cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarOrientation.Horizontal
        } else {
            cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarOrientation.Vertical
        }
        appBarState.syncExpandedMenusWith(menus)
        appBarState.expandAppBar()
        val searchConfig = pageConfig.search
        startViewState.setPageSearchMethod(
            if (searchConfig?.name.isNullOrBlank()) {
                null
            } else {
                object : cn.a10miaomiao.bilimiao.compose.base.PageSearchMethod {
                    override val name: String
                        get() = searchConfig?.name ?: ""
                    override fun onSearch(keyword: String) {
                        pageConfigState.onSearchSelfPage(keyword)
                    }
                }
            }
        )
    }
    LaunchedEffect(appBarState, appBackHandler, onBackClick, pageNavigation) {
        appBarState.setOnBackClickListener {
            // 有系统返回通道的平台交给系统返回入口，其余平台走应用自己的返回链路
            onBackClick?.invoke() ?: appBackHandler.handleBack()
        }
        appBarState.setOnBackLongClickListener {
            // 未播放时（此时 backLongPressActions 为空）长按返回 = 回到「当前 Tab 的根页面」。
            // 同样先收敛覆盖层（BottomSheet / 全屏播放 / 搜索框 / 抽屉），再回退页面栈。
            // 两者都返回 false 表示已经在根页面且没有任何覆盖层，此时什么都不做
            // （与 bbmiao 一致：不提示、不退栈、不退出应用）。
            val overlayClosed = appBackHandler.closeOverlays()
            val poppedToRoot = pageNavigation.popToRoot()
            if (!overlayClosed && !poppedToRoot) return@setOnBackLongClickListener
        }
        appBarState.setOnMenuClickListener {
            startViewState.openDrawer()
        }
        appBarState.setOnMenuItemClickListener {
            pageConfigState.onMenuItemClick(it.toPropInfo())
        }
    }
    LaunchedEffect(startViewState, pageConfigState) {
        pageConfigState.openSearch = {
            val searchConfig = pageConfigState.currentConfig.search
            val keyword = searchConfig?.keyword ?: ""
            val mode = if (searchConfig?.name.isNullOrBlank()) 0 else 1
            startViewState.openSearchDialog(keyword, mode, false)
        }
    }

    CompositionLocalProvider(
        LocalPlatformContext provides platformContext,
        LocalPageConfigState provides pageConfigState,
        LocalPageNavigation provides pageNavigation,
        LocalEmitter provides emitter,
        LocalUriHandler provides navigator.uriHandler,
        LocalAppBarState provides appBarState,
        LocalBackDispatcher provides backDispatcher,
    ) {
        withDI(di = hostDi) {
            BilimiaoTheme(appState = appState) {
                // 每个宿主一份 toast state：换宿主自然得到空列表，不需要跨宿主的清理逻辑
                val toastState = rememberMiaoToastState()
                LaunchedEffect(toastState) {
                    GlobalToaster.init(toastState)
                }
                ImagePreviewerProvider(
                    previewer = { state, innerPadding ->
                        MyImagePreviewer(state, innerPadding)
                    }
                ) {
                    ComposeScaffold(
                        startViewState = startViewState,
                        playerContent = playerContent,
                        appBarState = appBarState,
                        allowDrawerOpenGesture = allowDrawerOpenGesture,
                        drawerContent = {
                            StartViewContent(
                                startTopHeight = startViewState.touchStart.dp,
                                openSearch = {
                                    startViewState.closeDrawer()
                                    startViewState.openSearchDialog("", 0, true)
                                },
                                closeDrawer = { startViewState.closeDrawer() },
                            )
                        }
                    ) {
                        MyNavHost(bottomBar)
                    }
                    SearchOverlay(
                        visible = startViewState.showSearchDialog,
                        searchAnimation = startViewState.searchAnimation,
                        initKeyword = startViewState.searchInitKeyword,
                        initMode = startViewState.searchInitMode,
                        pageSearchMethod = startViewState.pageSearchMethod,
                        onDismissRequest = startViewState::closeSearchDialog,
                    )
                    // 弹层自己负责「关闭动画结束后再卸载」，因此这里保持组合
                    MyBottomSheet(
                        bottomSheetState = bottomSheetState,
                        onClose = bottomSheetState::close,
                    )
                }
                MessageDialog(messageDialogState)
                // 自研 PopTip 风格轻提示；放在最后确保盖在脚手架/播放器/抽屉等组合内浮层之上
                // （MessageDialog 在 Android 上是独立窗口，toast 仍在它下方）
                MiaoToastHost(
                    state = toastState,
                )
            }
        }
    }
}

@Composable
fun MyNavHost(
    bottomBar: BottomBarBackStack,
) {
    val entryProvider = entryProvider {
        BilimiaoPageRoute.entries(this)
    }
    val entries = bottomBar.decorateEntries(entryProvider)
    NavDisplay(
        entries = entries,
        onBack = { bottomBar.pop() },
        transitionSpec = {
            // 前进导航：新页面由里扩到全屏，旧页面向外扩散消失
            pageOpenTransition()
        },
        popTransitionSpec = {
            // 返回导航：上一页由外缩回全屏，当前页向内缩小消失
            pageCloseTransition()
        },
    )
}

@Composable
fun MyBottomSheet(
    bottomSheetState: BottomSheetState,
    onClose: () -> Unit,
) {
    val parentPageNavigation by rememberInstance<PageNavigation>()
    // BottomSheet 使用独立导航栈：内部页面导航（navigate/popBackStack）全部作用于
    // BottomSheetState 内部栈，与主 backstack 互不影响，返回时先处理内部页面，
    // 直至最后一个内部页面关闭后再关闭整个 BottomSheet。
    val sheetPageNavigator = remember(bottomSheetState, parentPageNavigation) {
        SheetPageNavigator(bottomSheetState, parentPageNavigation)
    }
    val page by bottomSheetState.page.collectAsState()
    val innerPages by bottomSheetState.innerPages.collectAsState()
    val currentPage = innerPages.lastOrNull() ?: page
    // 关闭动画期间 page 已被清空，保留最后一次的内容，避免收起时内容突然消失
    var lastShownPage by remember { mutableStateOf(currentPage) }
    LaunchedEffect(currentPage) {
        if (currentPage != null) lastShownPage = currentPage
    }
    val contentPage = currentPage ?: lastShownPage
    val pageConfigState = remember { PageConfigState() }
    subDI(
        diBuilder = {
            bindSingleton<cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigator>(
                overrides = true
            ) { sheetPageNavigator }
        }
    ) {
        CompositionLocalProvider(
            LocalContentInsets provides bottomSheetContentInsets(),
            LocalPageConfigState provides pageConfigState,
            LocalPageNavigation provides sheetPageNavigator,
        ) {
            AutoSheetDialogHost(
                visible = page != null,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surface)
                    .heightIn(max = 500.dp),
                content = {
                    if (contentPage != null) {
                        contentPage.Content()
                    }
                    MyBottomSheetTitleBar(pageConfigState, onClose)
                },
                onDismiss = onClose,
                onPreDismiss = {
                    // 先处理 sheet 内部页面导航，直至最后一个页面关闭 BottomSheet
                    if (bottomSheetState.hasInnerPage) {
                        bottomSheetState.popInnerPage()
                        true
                    } else {
                        false
                    }
                },
            )
        }
    }
}

@Composable
fun MyBottomSheetTitleBar(
    state: PageConfigState,
    onClose: () -> Unit,
) {
    val config = state.collectConfigAsState()
    Box(
        modifier = Modifier
            .height(48.dp)
            .padding(horizontal = 10.dp)
            .fillMaxWidth(),
    ) {
        IconButton(
            onClick = onClose,
            colors = IconButtonDefaults.iconButtonColors()
                .copy(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                        .copy(alpha = 0.75f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
            modifier = Modifier
                .size(30.dp)
                .align(Alignment.CenterStart)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "close"
            )
        }

        AnimatedContent(
            modifier = Modifier
                .align(Alignment.Center),
            targetState = config.value.title,
            contentKey = { it },
            label = "BottomSheetTitle",
        ) { title ->
            Text(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer
                            .copy(alpha = 0.75f)
                    )
                    .padding(vertical = 2.dp, horizontal = 10.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                text = title.replace("\n", " "),
            )
        }
    }
}
