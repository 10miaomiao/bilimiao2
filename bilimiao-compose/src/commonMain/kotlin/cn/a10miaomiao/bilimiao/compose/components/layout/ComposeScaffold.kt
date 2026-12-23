package cn.a10miaomiao.bilimiao.compose.components.layout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import cn.a10miaomiao.bilimiao.compose.ORIENTATION_LANDSCAPE
import cn.a10miaomiao.bilimiao.compose.ORIENTATION_PORTRAIT
import cn.a10miaomiao.bilimiao.compose.LocalAppDarkTheme
import cn.a10miaomiao.bilimiao.compose.PlayerState
import cn.a10miaomiao.bilimiao.compose.StartViewState

import cn.a10miaomiao.bilimiao.compose.common.LocalContentInsets
import cn.a10miaomiao.bilimiao.compose.common.LocalContentVisibleSize
import cn.a10miaomiao.bilimiao.compose.common.LocalPlayerState
import cn.a10miaomiao.bilimiao.compose.common.LocalPlayerDisplayMode
import cn.a10miaomiao.bilimiao.compose.common.isCompactWindow
import cn.a10miaomiao.bilimiao.compose.common.ContentInsets
import cn.a10miaomiao.bilimiao.compose.common.toContentInsets
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBar
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarConfig
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarHorizontal
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarOrientation
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarState
import cn.a10miaomiao.bilimiao.compose.platform.LocalSystemBarsController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DrawerMaxWidth = 400
private const val DrawerScrimMaxAlpha = 0.4f
private const val DrawerSettleDurationMillis = 250
private const val DrawerVelocityThresholdFraction = 0.1f

/** 播放器开启/关闭动画时长（与内容区 contentOffsetY 动画同步） */
private const val PlayerVisibilityDurationMillis = 300
private val PlayerVisibilityEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** 播放器层渲染快照：供退场动画期间保留最后一次有效的显示模式与几何信息 */
private class PlayerLayerSnapshot(
    val displayMode: PlayerDisplayMode,
    val baseBounds: Rect,
)

private enum class ComposeDrawerValue {
    Closed,
    Open,
}

/** 跨帧记录用的可变持有对象：只在测量/组合阶段读写，不参与重组通知 */
private class MeasuredFlag(var value: Boolean = false)

/** 内容区在非全屏状态下的布局快照，供全屏切方向期间复用以避免内容区重新布局 */
private class FrozenContentLayout(
    val orientation: Int,
    val layoutResult: ComposeScaffoldLayoutResult,
    val contentVisibleSize: DpSize,
)

private class FrozenHolder<T>(var value: T)

/** 退出全屏后等待窗口方向恢复的宽限时长（毫秒） */
private const val FullscreenExitFreezeGraceMillis = 500L

/**
 * 判断当前是否应冻结内容区布局。
 *
 * - 进入全屏（且非画中画）时立即冻结，避免全屏切换屏幕方向导致内容区重新测量/布局；
 * - 退出全屏后，若窗口方向与冻结前不一致（如系统正在从横屏转回竖屏），
 *   继续保持冻结最多 [FullscreenExitFreezeGraceMillis]，避免退出瞬间内容区先按横屏重排再按竖屏重排；
 * - 一旦窗口方向恢复一致或宽限时长结束（或进入画中画），立即解除冻结。
 */
@Composable
internal fun rememberContentLayoutFrozen(
    fullScreenPlayer: Boolean,
    pictureInPicture: Boolean,
    currentOrientation: Int,
    frozenOrientation: Int,
): Boolean {
    val lastFullscreen = remember { FrozenHolder(fullScreenPlayer) }
    var waitingForRestore by remember { mutableStateOf(false) }

    val justExitedFullscreen = lastFullscreen.value &&
        !fullScreenPlayer &&
        !pictureInPicture &&
        currentOrientation != frozenOrientation
    val isFrozen = !pictureInPicture && (
        fullScreenPlayer ||
            ((waitingForRestore || justExitedFullscreen) && currentOrientation != frozenOrientation)
        )

    SideEffect {
        lastFullscreen.value = fullScreenPlayer
    }

    LaunchedEffect(fullScreenPlayer, pictureInPicture, currentOrientation, frozenOrientation) {
        if (fullScreenPlayer || pictureInPicture || currentOrientation == frozenOrientation) {
            waitingForRestore = false
        } else if (justExitedFullscreen) {
            waitingForRestore = true
            delay(FullscreenExitFreezeGraceMillis)
            waitingForRestore = false
        }
    }

    return isFrozen
}

/**
 * 返回供内容区与 AppBar 使用的窗口方向：全屏切换屏幕方向期间冻结为进入全屏前的值。
 */
@Composable
internal fun rememberContentOrientation(
    fullScreenPlayer: Boolean,
    pictureInPicture: Boolean,
    currentOrientation: Int,
): Int {
    val frozenOrientation = remember { FrozenHolder(currentOrientation) }
    val isFrozen = rememberContentLayoutFrozen(
        fullScreenPlayer = fullScreenPlayer,
        pictureInPicture = pictureInPicture,
        currentOrientation = currentOrientation,
        frozenOrientation = frozenOrientation.value,
    )
    if (!isFrozen) {
        frozenOrientation.value = currentOrientation
    }
    return if (isFrozen) frozenOrientation.value else currentOrientation
}

@Composable
fun ComposeScaffold(
    startViewState: StartViewState,
    playerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    appBarState: AppBarState? = null,
    allowDrawerOpenGesture: Boolean = true,
    drawerContent: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val playerState = startViewState.playerState
    val showPlayer = playerState.showPlayer
    val fullScreenPlayer by playerState.fullScreenPlayer.collectAsState()
    // 画中画（应用外小窗）：由平台层注入的状态流，BiliVideoScaffold 内的画中画按钮触发；
    // 本组件据此让出整个窗口（隐藏 appbar/内容区），交由播放器独占小窗
    val pictureInPicture by playerState.pictureInPicture.collectAsState()
    val orientation = if (isCompactWindow()) ORIENTATION_PORTRAIT else ORIENTATION_LANDSCAPE
    val frozenContentHolder = remember { FrozenHolder<FrozenContentLayout?>(null) }
    val isContentLayoutFrozen = rememberContentLayoutFrozen(
        fullScreenPlayer = fullScreenPlayer,
        pictureInPicture = pictureInPicture,
        currentOrientation = orientation,
        frozenOrientation = frozenContentHolder.value?.orientation ?: orientation,
    )
    val contentOrientation = if (isContentLayoutFrozen) {
        frozenContentHolder.value?.orientation ?: orientation
    } else {
        orientation
    }
    val portraitPlayerLayoutState = playerState.portraitPlayerLayoutState
    val floatingPlayerLayoutState = playerState.floatingPlayerLayoutState
    val playerVideoRatio = playerState.playerVideoRatio
    // 播放器落点：启用位 + 矩形一并交给显示模式判定，
    // 由判定函数结合宿主视口判断落点是否还在屏幕内（滚出屏幕后不再按锚点布局）
    val anchorEnabled = if (showPlayer) playerState.anchorEnabled else false
    val anchorBounds = if (anchorEnabled) playerState.anchorBounds else null
    val drawerState = startViewState.drawerState
    // 宿主布局在根坐标系中的可视矩形：内容区按其判断落点是否还在屏幕内。
    // 不用 maxWidth/maxHeight 直接换算，是因为窗口可能有自绘边框/标题栏，
    // 锚点容器上报的是 positionInRoot，两者必须用同一坐标系
    var viewportRect by remember { mutableStateOf(Rect.Zero) }

    // 播放器显示模式（唯一判定源，与 ComposeScaffoldPlayerLayoutState/PlayerLayer 共用，
    // 见 calculatePlayerDisplayMode）
    val playerDisplayMode = calculatePlayerDisplayMode(
        showPlayer = showPlayer,
        fullScreenPlayer = fullScreenPlayer,
        pictureInPicture = pictureInPicture,
        anchorEnabled = anchorEnabled,
        anchorBounds = anchorBounds,
        viewport = viewportRect,
        orientation = orientation,
    )
    // 状态栏前景色统一由本组件控制，平台实现经 LocalSystemBarsController 注入；
    // 全屏播放器（BiliVideoScaffold）只经由同一控制器控制系统栏显隐，不触碰前景色：
    // - 深色模式：始终白色图标；
    // - 浅色模式：仅 EmbeddedPortrait / Fullscreen / PictureInPicture（播放器画面为深色底）
    //   为白色图标，其余黑色图标。
    val systemBarsController = LocalSystemBarsController.current
    val isDarkTheme = LocalAppDarkTheme.current
    LaunchedEffect(playerDisplayMode, isDarkTheme) {
        val lightIcons = !isDarkTheme &&
            playerDisplayMode != PlayerDisplayMode.EmbeddedPortrait &&
            playerDisplayMode != PlayerDisplayMode.Fullscreen &&
            playerDisplayMode != PlayerDisplayMode.PictureInPicture
        systemBarsController.setLightStatusBar(lightIcons)
    }

    val density = LocalDensity.current
    // AppBar 收缩/展开动画统一由组合期 scope 驱动（滚动吸附、点击标题条、切页复位共用）
    val appBarAnimationScope = rememberCoroutineScope()
    DisposableEffect(appBarState, appBarAnimationScope) {
        appBarState?.attachAnimationScope(appBarAnimationScope)
        onDispose {
            appBarState?.detachAnimationScope(appBarAnimationScope)
        }
    }
    // 竖屏小屏滚动收缩进度：0f = 按视频比例完全展开，1f = 收缩至最小高度
    var portraitCollapseFraction by remember { mutableFloatStateOf(0f) }
    var isPortraitScrollCollapsing by remember { mutableStateOf(false) }
    val portraitCollapseRangePxHolder = remember { FrozenHolder(0f) }
    val portraitExpandJobHolder = remember { FrozenHolder<Job?>(null) }
    val portraitExpandScope = rememberCoroutineScope()

    val isEmbeddedPortraitMode = playerDisplayMode == PlayerDisplayMode.EmbeddedPortrait
    val latestIsEmbeddedPortrait = remember { FrozenHolder(isEmbeddedPortraitMode) }
    SideEffect {
        latestIsEmbeddedPortrait.value = isEmbeddedPortraitMode
    }

    fun animateExpandPortraitPlayer() {
        portraitExpandJobHolder.value?.cancel()
        isPortraitScrollCollapsing = false
        val startFraction = portraitCollapseFraction
        if (startFraction <= 0f) {
            portraitCollapseFraction = 0f
            return
        }
        portraitExpandJobHolder.value = portraitExpandScope.launch {
            animate(
                initialValue = startFraction,
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = PlayerVisibilityDurationMillis,
                    easing = PlayerVisibilityEasing,
                ),
            ) { value, _ ->
                portraitCollapseFraction = value.coerceIn(0f, 1f)
            }
        }
    }

    LaunchedEffect(portraitCollapseFraction, isEmbeddedPortraitMode) {
        playerState.setPortraitCollapsed(isEmbeddedPortraitMode && portraitCollapseFraction > 0.01f)
    }

    // 切换显示模式时复位收缩状态（退出竖屏小屏立即归零）
    LaunchedEffect(isEmbeddedPortraitMode) {
        if (!isEmbeddedPortraitMode) {
            portraitExpandJobHolder.value?.cancel()
            isPortraitScrollCollapsing = false
            portraitCollapseFraction = 0f
        }
    }

    // 视频比例变化（如切到竖屏视频）或播放器重新打开时，自动按新比例展开
    LaunchedEffect(playerVideoRatio, showPlayer) {
        if (isEmbeddedPortraitMode && portraitCollapseFraction > 0f) {
            animateExpandPortraitPlayer()
        }
    }

    // 用户点击播放器请求展开
    val portraitExpandRequestId = playerState.portraitExpandRequestId
    LaunchedEffect(portraitExpandRequestId) {
        if (portraitExpandRequestId > 0 && isEmbeddedPortraitMode) {
            animateExpandPortraitPlayer()
        }
    }

    val scaffoldNestedScrollConnection = remember(appBarState, density, contentOrientation) {
        val appBarCollapseRangePx = with(density) { AppBarConfig.MenuHeight.toPx() }
        object : NestedScrollConnection {
            // 横屏 AppBar 是侧边栏，不参与滚动收缩
            private val appBarEnabled: Boolean
                get() = appBarState != null &&
                    appBarState.visible &&
                    appBarState.orientation == AppBarOrientation.Vertical

            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                // 竖屏小屏内容区向上滚动时，优先消费滚动量收缩播放器
                val rangePx = portraitCollapseRangePxHolder.value
                if (latestIsEmbeddedPortrait.value &&
                    available.y < 0f &&
                    rangePx > 0f &&
                    portraitCollapseFraction < 1f
                ) {
                    portraitExpandJobHolder.value?.cancel()
                    val currentCollapsedPx = portraitCollapseFraction * rangePx
                    val consumePx = (-available.y).coerceAtMost(rangePx - currentCollapsedPx)
                    if (consumePx > 0f) {
                        isPortraitScrollCollapsing = true
                        portraitCollapseFraction = ((currentCollapsedPx + consumePx) / rangePx).coerceIn(0f, 1f)
                        return androidx.compose.ui.geometry.Offset(0f, -consumePx)
                    }
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (!appBarEnabled) {
                    return androidx.compose.ui.geometry.Offset.Zero
                }
                // consumed、available 之和即本次用户滑动位移：内容向上滑（y < 0）收起 AppBar。
                // 这里不消费滚动量，列表照常滚动，AppBar 只是跟随位移联动
                val scrollDelta = consumed.y + available.y
                if (scrollDelta == 0f) {
                    return androidx.compose.ui.geometry.Offset.Zero
                }
                appBarState?.scrollCollapse(-scrollDelta, appBarCollapseRangePx)
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity {
                isPortraitScrollCollapsing = false
                if (appBarEnabled) {
                    // 惯性结束后按速度/过半阈值吸附到展开或收起
                    appBarState?.settleCollapse(available.y, appBarCollapseRangePx)
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(appBarState?.orientation) {
        // 切到横屏或返回竖屏时恢复展开状态（竖屏收缩只在滚动中产生）
        appBarState?.expandAppBar()
    }

    val rawWindowInsets = WindowInsets.safeDrawing.toContentInsets()
    val densityFloat = density.density
    // 播放器上一帧是否在显示：测量阶段据此区分「首次出现」与「切换落点」——
    // 首次出现才需要等落点上报，已显示时保持原几何以便播放模式切换动画。
    // 普通持有对象，不触发重组
    val playerVisible = remember { MeasuredFlag() }
    // 播放器开启/关闭过渡进度：0f = 完全隐藏，1f = 完全显示。
    // 首次组合时若已处于打开状态（如 Activity 重建），直接从 1f 开始，避免误播入场动画。
    val playerVisibilityProgress = remember { Animatable(if (showPlayer) 1f else 0f) }
    var keepPlayerMounted by remember { mutableStateOf(showPlayer) }
    val playerLayerSnapshot = remember { FrozenHolder<PlayerLayerSnapshot?>(null) }

    LaunchedEffect(showPlayer, pictureInPicture) {
        val lastMode = playerLayerSnapshot.value?.displayMode
        // 画中画窗口由系统瞬时创建/销毁，不做开启/关闭过渡动画
        if (pictureInPicture || lastMode == PlayerDisplayMode.PictureInPicture) {
            playerVisibilityProgress.snapTo(if (showPlayer) 1f else 0f)
            keepPlayerMounted = showPlayer
            if (!showPlayer) {
                playerLayerSnapshot.value = null
            }
            return@LaunchedEffect
        }
        if (showPlayer) {
            keepPlayerMounted = true
            playerVisibilityProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = PlayerVisibilityDurationMillis,
                    easing = PlayerVisibilityEasing,
                ),
            )
        } else if (keepPlayerMounted) {
            try {
                playerVisibilityProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = PlayerVisibilityDurationMillis,
                        easing = PlayerVisibilityEasing,
                    ),
                )
            } finally {
                if (!showPlayer) {
                    keepPlayerMounted = false
                    playerLayerSnapshot.value = null
                }
            }
        }
    }
    val playerLayoutState = remember(
        showPlayer,
        fullScreenPlayer,
        pictureInPicture,
        orientation,
        portraitPlayerLayoutState,
        floatingPlayerLayoutState,
        playerVideoRatio,
        anchorEnabled,
        anchorBounds,
        viewportRect,
        portraitCollapseFraction,
    ) {
        ComposeScaffoldPlayerLayoutState(
            showPlayer = showPlayer,
            fullScreenPlayer = fullScreenPlayer,
            orientation = orientation,
            portraitState = portraitPlayerLayoutState,
            floatingState = floatingPlayerLayoutState,
            playerVideoRatio = playerVideoRatio,
            anchorEnabled = anchorEnabled,
            anchorBounds = anchorBounds,
            viewport = viewportRect,
            pictureInPicture = pictureInPicture,
            portraitCollapseFraction = portraitCollapseFraction,
        )
    }
    val drawerController = rememberComposeDrawerController(initialState = drawerState)
    var drawerMeasuredWidthPx by remember(contentOrientation) { mutableIntStateOf(0) }

    LaunchedEffect(drawerMeasuredWidthPx) {
        drawerController.updateDrawerWidth(drawerMeasuredWidthPx.toFloat())
    }

    // 状态镜像：抽屉真实状态 → StartViewState，供返回键等组合外逻辑判断
    // 用 snapshotFlow（而不是按派生值取 key 的 LaunchedEffect）：
    // settled / isAnimationRunning 也参与订阅，手势松手后没有位移帧也能收到终态
    LaunchedEffect(drawerController, startViewState) {
        snapshotFlow { drawerController.deriveState() }
            .distinctUntilChanged()
            .collect { startViewState.setDrawerState(it) }
    }
    // 程序化开合：只对外部请求（EXPANDED / COLLAPSED）驱动动画；
    // 动画在控制器 scope 内启动，本 effect 因镜像回写（SETTLING/DRAGGING）重启也不会取消它
    LaunchedEffect(drawerState, drawerMeasuredWidthPx) {
        if (drawerMeasuredWidthPx <= 0) {
            return@LaunchedEffect
        }
        when (drawerState) {
            StartViewState.DRAWER_STATE_EXPANDED -> drawerController.requestTarget(ComposeDrawerValue.Open)
            StartViewState.DRAWER_STATE_COLLAPSED -> drawerController.requestTarget(ComposeDrawerValue.Closed)
        }
    }

    // 宿主布局在根坐标系中的可视矩形：内容区据此判断播放器落点是否还在屏幕内
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInRoot()
                val size = coordinates.size
                val rect = Rect(
                    left = position.x,
                    top = position.y,
                    right = position.x + size.width,
                    bottom = position.y + size.height,
                )
                if (viewportRect != rect) {
                    viewportRect = rect
                }
            }
    ) {
        val liveLayoutResult = with(density) {
            val (minH, maxH) = calculateEmbeddedPortraitHeightRange(
                viewportWidth = maxWidth,
                viewportHeight = maxHeight,
                portraitState = playerLayoutState.portraitState,
                playerVideoRatio = playerLayoutState.playerVideoRatio,
            )
            portraitCollapseRangePxHolder.value = (maxH - minH).toPx().coerceAtLeast(0f)
            calculateComposeScaffoldLayout(
                viewportWidth = maxWidth,
                viewportHeight = maxHeight,
                rawWindowInsets = rawWindowInsets,
                appBarState = appBarState,
                playerState = playerLayoutState,
            )
        }
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        val maxHeightPx = with(density) { maxHeight.toPx() }
        // 内容区可视尺寸：页面上「不超过一屏」的内容（如详情页封面）据此限制高度
        val liveContentVisibleSize = DpSize(
            width = (maxWidth - liveLayoutResult.contentInsets.left - liveLayoutResult.contentInsets.right)
                .coerceAtLeast(0.dp),
            height = (maxHeight - liveLayoutResult.contentInsets.top - liveLayoutResult.contentInsets.bottom)
                .coerceAtLeast(0.dp),
        )
        // 全屏切方向期间复用进入全屏前的内容区布局快照，避免背景页面与 AppBar 重新布局；
        // 播放器层仍使用实时的 viewportWidth/viewportHeight/rawWindowInsets。
        val frozenSnapshot = frozenContentHolder.value
        val layoutResult = if (isContentLayoutFrozen && frozenSnapshot != null) {
            frozenSnapshot.layoutResult
        } else {
            liveLayoutResult
        }
        val contentVisibleSize = if (isContentLayoutFrozen && frozenSnapshot != null) {
            frozenSnapshot.contentVisibleSize
        } else {
            liveContentVisibleSize
        }
        if (!isContentLayoutFrozen) {
            frozenContentHolder.value = FrozenContentLayout(
                orientation = orientation,
                layoutResult = liveLayoutResult,
                contentVisibleSize = liveContentVisibleSize,
            )
        }
        val leftEdgeWidthPx = with(density) { 40.dp.toPx() }
        val appBarGestureRect = layoutResult.appBarHorizontalBounds ?: layoutResult.appBarVerticalBounds
        val drawerWidth = if (maxWidth > DrawerMaxWidth.dp) DrawerMaxWidth.dp else maxWidth
        val scrimAlpha = drawerController.openFraction * DrawerScrimMaxAlpha
        val contentOffsetY = remember { Animatable(0f) }

        LaunchedEffect(layoutResult.contentBounds.top, isPortraitScrollCollapsing) {
            if (isPortraitScrollCollapsing) {
                // 滚动收缩期间 1:1 紧跟手指，不叠加以 300ms 动画导致的滞后
                contentOffsetY.snapTo(layoutResult.contentBounds.top)
            } else {
                contentOffsetY.animateTo(
                    targetValue = layoutResult.contentBounds.top,
                    animationSpec = tween(
                        durationMillis = 300,
                        easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
                    ),
                )
            }
        }
        val drawerGestureModifier = Modifier.anchoredDraggable(
            state = drawerController.state,
            orientation = Orientation.Horizontal,
            enabled = true,
            flingBehavior = AnchoredDraggableDefaults.flingBehavior(
                state = drawerController.state,
                positionalThreshold = { distance -> distance * 0.5f },
            ),
        )
        val appBarDrawerGestureModifier = if (
            allowDrawerOpenGesture && drawerController.settledValue == ComposeDrawerValue.Closed
        ) {
            Modifier
                .pointerInput(startViewState) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        startViewState.setTouchStartTop(down.position.y, maxHeightPx.toInt(), densityFloat)
                    }
                }
                .then(drawerGestureModifier)
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    allowDrawerOpenGesture,
                    drawerController.settledValue,
                    leftEdgeWidthPx,
                    appBarGestureRect,
                ) {
                    if (!allowDrawerOpenGesture || drawerController.settledValue != ComposeDrawerValue.Closed) {
                        return@pointerInput
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!isDrawerOpenGestureStart(down.position, leftEdgeWidthPx, appBarGestureRect)) {
                            return@awaitEachGesture
                        }
                        startViewState.setTouchStartTop(down.position.y, maxHeightPx.toInt(), densityFloat)
                        val pointerId = down.id
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        var dragging = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                if (dragging) {
                                    drawerController.scope.launch {
                                        drawerController.settle(velocityTracker.calculateVelocity().x)
                                    }
                                }
                                break
                            }
                            if (!change.positionChanged()) {
                                continue
                            }
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val deltaX = change.position.x - down.position.x
                            val deltaY = change.position.y - down.position.y
                            if (!dragging) {
                                if (kotlin.math.abs(deltaY) > kotlin.math.abs(deltaX) || deltaX <= 0f) {
                                    break
                                }
                                dragging = true
                            }
                            val consumed = drawerController.state.dispatchRawDelta(deltaX - drawerController.dragConsumedDelta)
                            drawerController.dragConsumedDelta += consumed
                            if (consumed != 0f) {
                                change.consume()
                            }
                        }
                        drawerController.dragConsumedDelta = 0f
                    }
                }
        ) {
            SubcomposeLayout(modifier = Modifier.fillMaxSize()) { constraints ->
                val contentPlaceable = subcompose("content") {
                    CompositionLocalProvider(
                        LocalContentInsets provides layoutResult.contentInsets,
                        LocalPlayerState provides playerState,
                        LocalContentVisibleSize provides contentVisibleSize,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(scaffoldNestedScrollConnection)
                                .background(MaterialTheme.colorScheme.background)
                        ) {
                            content()
                        }
                    }
                }.single().measure(contentConstraints(constraints, layoutResult.contentBounds))

                val verticalAppBarPlaceable = if (layoutResult.hasVerticalAppBar && appBarState != null) {
                    subcompose("appBarVertical") {
                        AppBar(
                            title = appBarState.title,
                            canBack = appBarState.canBack,
                            showPointer = appBarState.showPointer,
                            pointerOrientation = appBarState.pointerOrientation,
                            showExchange = appBarState.showExchange,
                            menus = appBarState.menus,
                            isNavigationMenu = appBarState.isNavigationMenu,
                            checkedKey = appBarState.checkedKey,
                            appBarState = appBarState,
                            onBackClick = { appBarState._onBackClick?.invoke() },
                            onMenuClick = { appBarState._onMenuClick?.invoke() },
                            onMenuItemClick = { appBarState._onMenuItemClick?.invoke(it) },
                            onPointerClick = { appBarState._onPointerClick?.invoke() },
                            onExchangeClick = { appBarState._onExchangeClick?.invoke() },
                            // 返回键长按：有动作时弹网格面板，无动作时回调宿主（例如直接回首页）
                            onBackLongClick = { appBarState._onBackLongClick?.invoke() },
                            backLongPressActions = appBarState.backLongPressActions,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(appBarDrawerGestureModifier),
                        )
                    }.single().measure(boundsConstraints(layoutResult.appBarVerticalBounds!!))
                } else {
                    null
                }

                val horizontalAppBarPlaceable = if (layoutResult.hasHorizontalAppBar && appBarState != null) {
                    subcompose("appBarHorizontal") {
                        AppBarHorizontal(
                            title = appBarState.title,
                            showBack = appBarState.canBack,
                            showPointer = appBarState.showPointer,
                            pointerOrientation = appBarState.pointerOrientation,
                            showExchange = appBarState.showExchange,
                            menus = appBarState.menus,
                            isNavigationMenu = appBarState.isNavigationMenu,
                            checkedKey = appBarState.checkedKey,
                            appBarState = appBarState,
                            onBackClick = { appBarState._onBackClick?.invoke() },
                            onMenuClick = { appBarState._onMenuClick?.invoke() },
                            onMenuItemClick = { appBarState._onMenuItemClick?.invoke(it) },
                            onPointerClick = { appBarState._onPointerClick?.invoke() },
                            onExchangeClick = { appBarState._onExchangeClick?.invoke() },
                            // 返回键长按：有动作时弹网格面板（横屏向右弹），无动作时回调宿主
                            onBackLongClick = { appBarState._onBackLongClick?.invoke() },
                            backLongPressActions = appBarState.backLongPressActions,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }.single().measure(boundsConstraints(layoutResult.appBarHorizontalBounds!!))
                } else {
                    null
                }

                // 锚点容器在组合时已上报「落点是否启用」，矩形要等本帧布局结束才上报，因此：
                // - 已启用且有矩形：直接按锚点算几何（落点是否在屏幕内由判定函数处理）；
                // - 已启用但矩形还没到：只有「播放器当前没显示」时才等（如详情页加载完立即自动播放），
                //   保持不显示、下一帧直接落在锚点；播放器已经在显示（如悬浮窗）时保持原样，
                //   等矩形到了再滑过去——否则会先把播放器销毁重建，模式切换动画就丢了；
                // - 未启用（本页没有落点容器，或当前播放的不是本页视频）：照常按窗口方向布局。
                val measuredAnchorEnabled = if (showPlayer) playerState.anchorEnabled else false
                val measuredAnchorBounds = if (measuredAnchorEnabled) playerState.anchorBounds else null
                val anchorPending = measuredAnchorEnabled &&
                    measuredAnchorBounds == null &&
                    !playerVisible.value &&
                    !fullScreenPlayer &&
                    !pictureInPicture &&
                    orientation == ORIENTATION_LANDSCAPE
                val measuredPlayerState = playerLayoutState.copy(
                    anchorEnabled = measuredAnchorEnabled,
                    anchorBounds = measuredAnchorBounds,
                    showPlayer = showPlayer && !anchorPending,
                )
                val measuredPlayerBounds = with(density) {
                    calculatePlayerBounds(
                        viewportWidth = viewportWidth,
                        viewportHeight = viewportHeight,
                        playerState = measuredPlayerState,
                        anchorBounds = measuredAnchorBounds,
                    )
                }
                playerVisible.value = measuredPlayerBounds != null

                if (measuredPlayerBounds != null) {
                    playerLayerSnapshot.value = PlayerLayerSnapshot(
                        displayMode = measuredPlayerState.displayMode,
                        baseBounds = measuredPlayerBounds,
                    )
                }
                val isPlayerExiting = measuredPlayerBounds == null &&
                    keepPlayerMounted &&
                    playerLayerSnapshot.value != null
                val effectiveSnapshot = if (measuredPlayerBounds != null) {
                    playerLayerSnapshot.value
                } else if (isPlayerExiting) {
                    playerLayerSnapshot.value
                } else {
                    null
                }

                val playerPlaceable = if (effectiveSnapshot != null) {
                    subcompose("player") {
                        PlayerLayer(
                            playerState = playerState,
                            displayMode = effectiveSnapshot.displayMode,
                            playerContent = playerContent,
                            baseBounds = effectiveSnapshot.baseBounds,
                            portraitTopInset = rawWindowInsets.top,
                            safeDrawingInsets = rawWindowInsets,
                            viewportWidth = viewportWidth,
                            viewportHeight = viewportHeight,
                            visibilityProgressProvider = { playerVisibilityProgress.value },
                            isExiting = isPlayerExiting,
                        )
                    }.single().measure(
                        constraints.copy(
                            minWidth = 0,
                            minHeight = 0,
                        )
                    )
                } else {
                    null
                }

                layout(constraints.maxWidth, constraints.maxHeight) {
                    val contentRect = layoutResult.contentBounds
                    contentPlaceable.placeRelative(
                        contentRect.left.toInt(),
                        contentOffsetY.value.toInt(),
                    )

                    layoutResult.appBarHorizontalBounds?.let { rect ->
                        horizontalAppBarPlaceable?.placeRelative(rect.left.toInt(), rect.top.toInt())
                    }
                    layoutResult.appBarVerticalBounds?.let { rect ->
                        verticalAppBarPlaceable?.placeRelative(rect.left.toInt(), rect.top.toInt())
                    }
                    // 播放器始终铺满 viewport 测量并放在 (0, 0)，
                    // 实际位置/尺寸由 PlayerLayer 内部动画 offset 控制，模式切换时可平滑滑行
                    playerPlaceable?.placeRelative(0, 0)
                }
            }

            if (drawerController.isOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(drawerGestureModifier)
                        .background(Color.Black.copy(alpha = scrimAlpha))
                        .pointerInput(Unit) {
                            detectTapGestures {
                                drawerController.requestTarget(ComposeDrawerValue.Closed)
                            }
                        }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(drawerWidth)
                    .offset {
                        IntOffset(drawerController.currentOffset.roundToInt(), 0)
                    }
                    .then(
                        if (drawerMeasuredWidthPx == 0) Modifier.graphicsLayer { alpha = 0f } else Modifier
                    )
                    .onSizeChanged {
                        drawerMeasuredWidthPx = it.width
                    }
                    .then(drawerGestureModifier)
            ) {
                drawerContent()
            }
        }
    }
}

private fun isDrawerOpenGestureStart(
    position: Offset,
    leftEdgeWidthPx: Float,
    appBarGestureRect: Rect?,
): Boolean {
    return position.x <= leftEdgeWidthPx || appBarGestureRect?.contains(position) == true
}

/**
 * 抽屉对外状态推导（唯一推导源）
 *
 * 只依赖真实的拖拽/吸附状态，因此「松手刚好停在锚点上、之后没有任何位移帧」也能收敛到终态：
 * settled 的写入本身就是一次快照变更，snapshotFlow 会重新求值。
 *
 * @param settledOpen 已吸附的位是否展开
 * @param targetOpen 动画目标位是否展开（无动画时按 settledOpen 传即可）
 * @param openFraction 抽屉可见比例，0 = 完全收起，1 = 完全展开；几何尚未测量时传 Float.NaN（视为未知，只按 settled 判定）
 * @param isAnimationRunning 是否正在执行开合动画
 */
internal fun deriveDrawerWrapperState(
    settledOpen: Boolean,
    targetOpen: Boolean,
    openFraction: Float,
    isAnimationRunning: Boolean,
): Int {
    // 朝关闭的过渡不算「打开」：抽屉正在消失，返回键不该为它让路（否则会静默吞掉一次返回）。
    // 只覆盖带目标位的动画（程序化开合、settle 吸附）；Modifier 手势松手后的 fling 走无目标位的拖拽，
    // isAnimationRunning 为 false，落在下面的 DRAGGING 分支（算打开），这是有意的保守处理
    if (isAnimationRunning) {
        return if (targetOpen) StartViewState.DRAWER_STATE_SETTLING else StartViewState.DRAWER_STATE_COLLAPSED
    }
    val fractionKnown = !openFraction.isNaN()
    return when {
        settledOpen && (!fractionKnown || openFraction >= 1f) -> StartViewState.DRAWER_STATE_EXPANDED
        !settledOpen && (!fractionKnown || openFraction <= 0f) -> StartViewState.DRAWER_STATE_COLLAPSED
        else -> StartViewState.DRAWER_STATE_DRAGGING
    }
}

private class ComposeDrawerController(
    initialState: Int,
    val scope: CoroutineScope,
) {
    private var drawerWidthPx by mutableFloatStateOf(0f)
    var dragConsumedDelta by mutableFloatStateOf(0f)

    val state = AnchoredDraggableState(
        initialValue = initialState.toDrawerValue(),
    )

    val targetValue: ComposeDrawerValue
        get() = state.targetValue

    val settledValue: ComposeDrawerValue
        get() = state.settledValue

    val isAnimationRunning: Boolean
        get() = state.isAnimationRunning

    val currentOffset: Float
        get() = if (drawerWidthPx <= 0f || state.offset.isNaN()) -drawerWidthPx else state.requireOffset()

    val openFraction: Float
        get() = if (drawerWidthPx <= 0f) 0f else ((drawerWidthPx + currentOffset) / drawerWidthPx).coerceIn(0f, 1f)

    val isOpen: Boolean
        get() = openFraction > 0f || settledValue == ComposeDrawerValue.Open || isAnimationRunning

    /** 真实状态 → 对外状态：读到 settled/offset/isAnimationRunning，全部参与 snapshotFlow 订阅 */
    fun deriveState(): Int = deriveDrawerWrapperState(
        settledOpen = settledValue == ComposeDrawerValue.Open,
        targetOpen = targetValue == ComposeDrawerValue.Open,
        openFraction = if (drawerWidthPx <= 0f || state.offset.isNaN()) Float.NaN else openFraction,
        isAnimationRunning = isAnimationRunning,
    )

    suspend fun updateDrawerWidth(widthPx: Float) {
        if (widthPx <= 0f || drawerWidthPx == widthPx) {
            return
        }
        drawerWidthPx = widthPx
        state.updateAnchors(
            DraggableAnchors {
                ComposeDrawerValue.Closed at -drawerWidthPx
                ComposeDrawerValue.Open at 0f
            }
        )
    }

    /**
     * 请求开合到 [target]（供外部状态驱动）
     *
     * 动画必须在本控制器自己的 scope 里启动：调用方（组合期 effect）重启不会取消它，
     * 新的动画由 [AnchoredDraggableState] 自身的 MutatorMutex 取消旧的。
     */
    fun requestTarget(target: ComposeDrawerValue) {
        if (drawerWidthPx <= 0f || targetValue == target) {
            return
        }
        scope.launch {
            state.animateTo(
                target,
                animationSpec = tween(durationMillis = DrawerSettleDurationMillis),
            )
        }
    }

    suspend fun settle(velocity: Float) {
        if (drawerWidthPx <= 0f) {
            return
        }
        val threshold = drawerWidthPx * DrawerVelocityThresholdFraction
        val target = when {
            velocity >= threshold -> ComposeDrawerValue.Open
            velocity <= -threshold -> ComposeDrawerValue.Closed
            openFraction >= 0.5f -> ComposeDrawerValue.Open
            else -> ComposeDrawerValue.Closed
        }
        state.animateTo(
            target,
            animationSpec = tween(durationMillis = DrawerSettleDurationMillis),
        )
    }
}

@Composable
private fun rememberComposeDrawerController(
    initialState: Int,
): ComposeDrawerController {
    val scope = rememberCoroutineScope()
    return remember(scope) {
        ComposeDrawerController(
            initialState = initialState,
            scope = scope,
        )
    }
}

private fun Int.toDrawerValue(): ComposeDrawerValue {
    return if (this == StartViewState.DRAWER_STATE_EXPANDED) {
        ComposeDrawerValue.Open
    } else {
        ComposeDrawerValue.Closed
    }
}

private fun boundsConstraints(bounds: Rect): Constraints {
    val width = bounds.width.toInt().coerceAtLeast(0)
    val height = bounds.height.toInt().coerceAtLeast(0)
    return Constraints.fixed(width, height)
}

private fun contentConstraints(rootConstraints: Constraints, bounds: Rect): Constraints {
    val width = bounds.width.toInt().coerceAtLeast(0)
    val height = bounds.height.toInt().coerceAtLeast(0)
    return rootConstraints.copy(
        minWidth = width,
        maxWidth = width,
        minHeight = height,
        maxHeight = height,
    )
}

@Composable
internal fun PlayerLayer(
    playerState: PlayerState,
    displayMode: PlayerDisplayMode,
    playerContent: (@Composable () -> Unit)?,
    baseBounds: Rect,
    portraitTopInset: Dp,
    safeDrawingInsets: ContentInsets = ContentInsets(),
    viewportWidth: Dp = 0.dp,
    viewportHeight: Dp = 0.dp,
    visibilityProgressProvider: () -> Float = { 1f },
    isExiting: Boolean = false,
) {
    val density = LocalDensity.current

    if (playerContent == null) {
        return
    }

    val screenWidth = viewportWidth
    val screenHeight = viewportHeight

    fun clampFloatingOffset(
        ox: Dp,
        oy: Dp,
        w: Dp,
        h: Dp,
    ): Pair<Dp, Dp> {
        val minX = safeDrawingInsets.left
        val minY = safeDrawingInsets.top
        val maxX = (screenWidth - safeDrawingInsets.right - w).coerceAtLeast(minX)
        val maxY = (screenHeight - safeDrawingInsets.bottom - h).coerceAtLeast(minY)
        return ox.coerceIn(minX, maxX) to oy.coerceIn(minY, maxY)
    }

    // 本次显示模式对应的目标矩形。
    // 几何状态的初值直接取它：落位若只放在 LaunchedEffect 里（组合提交后才执行），
    // 首帧会先按初始 offset (0,0) 绘制，表现为播放器从左上角闪一下再跳到锚点位置。
    val floatingLayoutState = playerState.floatingPlayerLayoutState
    val targetRect = when (displayMode) {
        PlayerDisplayMode.FloatingLandscape -> {
            if (floatingLayoutState.initialized) {
                val width = with(density) { floatingLayoutState.widthPx.toDp() }
                val height = with(density) { floatingLayoutState.heightPx.toDp() }
                val (left, top) = clampFloatingOffset(
                    with(density) { floatingLayoutState.offsetXPx.toDp() },
                    with(density) { floatingLayoutState.offsetYPx.toDp() },
                    width,
                    height,
                )
                DpRect(left, top, left + width, top + height)
            } else {
                // 尚未初始化：先用内容区默认尺寸贴右上角
                val width = with(density) { baseBounds.width.toDp() }
                val height = with(density) { baseBounds.height.toDp() }
                val (left, top) = clampFloatingOffset(screenWidth - width, 0.dp, width, height)
                DpRect(left, top, left + width, top + height)
            }
        }
        else -> {
            val width = with(density) { baseBounds.width.toDp() }
            val height = with(density) { baseBounds.height.toDp() }
            val left = with(density) { baseBounds.left.toDp() }
            val top = with(density) { baseBounds.top.toDp() }
            DpRect(left, top, left + width, top + height)
        }
    }

    // 目标矩形的最新值：动画只插值进度、每帧读取这里的目标，
    // 这样动画期间页面滚动改变了落点，动画目标也能实时跟随
    val liveTargetRect = remember { mutableStateOf(targetRect) }
    SideEffect {
        if (liveTargetRect.value != targetRect) {
            liveTargetRect.value = targetRect
        }
    }

    var currentWidth by remember { mutableStateOf(targetRect.right - targetRect.left) }
    var currentHeight by remember { mutableStateOf(targetRect.bottom - targetRect.top) }
    val scope = rememberCoroutineScope()
    var offsetX by remember { mutableStateOf(targetRect.left) }
    var offsetY by remember { mutableStateOf(targetRect.top) }
    var isDragging by remember { mutableStateOf(false) }

    // 上次生效的显示模式：仅当模式真正切换时才播放几何滑行动画；
    // 初次组合或同模式内几何变化（窗口尺寸、封面位移等）直接落位，避免误动画
    var lastDisplayMode by remember { mutableStateOf(displayMode) }
    // 滑行动画进行中：期间不做直接落位，避免把动画跳到终点
    var isAnimating by remember { mutableStateOf(false) }

    // 立即落位到目标矩形（不播放动画）
    fun applyTargetRect() {
        val target = liveTargetRect.value
        currentWidth = target.right - target.left
        currentHeight = target.bottom - target.top
        offsetX = target.left
        offsetY = target.top
    }

    fun updateFloatingState() {
        playerState.updateFloatingPlayerLayoutState(
            playerState.floatingPlayerLayoutState.copy(
                widthPx = with(density) { currentWidth.toPx() },
                heightPx = with(density) { currentHeight.toPx() },
                offsetXPx = with(density) { offsetX.toPx() },
                offsetYPx = with(density) { offsetY.toPx() },
                initialized = true,
            )
        )
    }

    suspend fun animateToSafeArea() {
        val (targetX, targetY) = clampFloatingOffset(offsetX, offsetY, currentWidth, currentHeight)
        if (targetX == offsetX && targetY == offsetY) return
        val targetOffsetXPx = with(density) { targetX.toPx() }
        val targetOffsetYPx = with(density) { targetY.toPx() }
        val startOffsetXPx = with(density) { offsetX.toPx() }
        val startOffsetYPx = with(density) { offsetY.toPx() }
        coroutineScope {
            launch {
                animate(
                    initialValue = startOffsetXPx,
                    targetValue = targetOffsetXPx,
                    animationSpec = tween(
                        durationMillis = 300,
                        easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
                    ),
                ) { value, _ ->
                    offsetX = with(density) { value.toDp() }
                }
            }
            launch {
                animate(
                    initialValue = startOffsetYPx,
                    targetValue = targetOffsetYPx,
                    animationSpec = tween(
                        durationMillis = 300,
                        easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
                    ),
                ) { value, _ ->
                    offsetY = with(density) { value.toDp() }
                }
            }
        }
        updateFloatingState()
    }

    /**
     * 从当前几何滑行到目标矩形。
     *
     * 只对「动画进度」做插值，每帧重新读取最新目标：页面滚动会让落点不断移动，
     * 动画期间目标必须实时跟随，否则动画结束时会停在启动那一刻的旧目标上（表现为卡住）。
     */
    suspend fun animatePlayerRectTo() {
        val startLeftPx = with(density) { offsetX.toPx() }
        val startTopPx = with(density) { offsetY.toPx() }
        val startWidthPx = with(density) { currentWidth.toPx() }
        val startHeightPx = with(density) { currentHeight.toPx() }
        val startRect = DpRect(offsetX, offsetY, offsetX + currentWidth, offsetY + currentHeight)
        if (startRect == liveTargetRect.value) {
            return
        }
        val progress = Animatable(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 350,
                easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
            ),
        ) {
            val target = liveTargetRect.value
            val targetLeftPx = with(density) { target.left.toPx() }
            val targetTopPx = with(density) { target.top.toPx() }
            val targetWidthPx = with(density) { (target.right - target.left).toPx() }
            val targetHeightPx = with(density) { (target.bottom - target.top).toPx() }
            offsetX = with(density) { lerp(startLeftPx, targetLeftPx, value).toDp() }
            offsetY = with(density) { lerp(startTopPx, targetTopPx, value).toDp() }
            currentWidth = with(density) { lerp(startWidthPx, targetWidthPx, value).toDp() }
            currentHeight = with(density) { lerp(startHeightPx, targetHeightPx, value).toDp() }
        }
        // 进度走完后可能仍有残差（动画期间目标又变了），补一次精确落位
        applyTargetRect()
    }

    /**
     * 把悬浮窗的目标几何回写到状态。
     *
     * 首次确定尺寸/位置、或位置被安全区 clamp 修正时写入，供持久化与下次切回悬浮窗使用；
     * 几何未变化时不写入，避免反复触发防抖持久化。
     */
    fun syncFloatingLayoutState() {
        val floatingState = playerState.floatingPlayerLayoutState
        val leftPx = with(density) { targetRect.left.toPx() }
        val topPx = with(density) { targetRect.top.toPx() }
        val widthPx = with(density) { (targetRect.right - targetRect.left).toPx() }
        val heightPx = with(density) { (targetRect.bottom - targetRect.top).toPx() }
        if (floatingState.widthPx == widthPx &&
            floatingState.heightPx == heightPx &&
            floatingState.offsetXPx == leftPx &&
            floatingState.offsetYPx == topPx
        ) {
            return
        }
        playerState.updateFloatingPlayerLayoutState(
            floatingState.copy(
                defaultWidthPx = widthPx,
                defaultHeightPx = heightPx,
                widthPx = widthPx,
                heightPx = heightPx,
                offsetXPx = leftPx,
                offsetYPx = topPx,
                initialized = true,
            )
        )
    }

    // 同一种显示模式内的几何跟随（页面滚动让落点移动、窗口尺寸变化等）：直接落位。
    // 放在 SideEffect 里同步执行，保证本帧测量/绘制前就用上最新几何；
    // 拖动与动画期间跳过——否则会在滑行动画中途把矩形跳到终点。
    SideEffect {
        if (isDragging || isAnimating || isExiting || lastDisplayMode != displayMode) {
            return@SideEffect
        }
        applyTargetRect()
    }

    // 只有显示模式真正切换时才播放滑行动画。
    // key 只绑定 displayMode：落点随滚动变化、浮窗状态回写、竖屏布局状态更新都会让
    // 目标矩形变化，若把它们放进 key，动画刚起步就会被重启，重启后模式已相同而直接落位，
    // 表现就是「没有位移动画、瞬间跳到目标」。
    LaunchedEffect(displayMode, isExiting) {
        if (isExiting) {
            return@LaunchedEffect
        }
        val previousMode = lastDisplayMode
        lastDisplayMode = displayMode
        if (isDragging) {
            return@LaunchedEffect
        }
        // 画中画：小窗由系统瞬时创建/销毁，窗口尺寸同时跳变，几何直接落位；
        // 若照常播放滑行动画，小窗内会先出现上一个大窗口尺寸的裁切画面。
        // 首次组合（模式未变）同样直接落位
        if (previousMode == displayMode || displayMode == PlayerDisplayMode.PictureInPicture) {
            applyTargetRect()
            return@LaunchedEffect
        }
        // 模式切换：从旧模式矩形滑行到新模式目标矩形（如封面锚点 ↔ 悬浮窗、悬浮窗 ↔ 全屏）
        isAnimating = true
        try {
            animatePlayerRectTo()
        } finally {
            isAnimating = false
        }
    }

    // 悬浮窗几何回写：首次确定尺寸、越界被 clamp 修正、切回悬浮窗时同步到状态，供持久化
    LaunchedEffect(displayMode, targetRect, isDragging, isExiting) {
        if (isExiting || isDragging || displayMode != PlayerDisplayMode.FloatingLandscape) {
            return@LaunchedEffect
        }
        syncFloatingLayoutState()
    }

    val modifier = if (displayMode == PlayerDisplayMode.FloatingLandscape && !isExiting) {
        // 位置与尺寸已统一由外层 root Box 的 offset/size 承担（所有模式一致，可做切换动画），
        // 这里只挂悬浮窗的拖动/缩放手势
        Modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position

                    val bottomEdgePx = 12.dp.toPx()
                    val isBottomEdge = currentHeight.toPx() - downPos.y <= bottomEdgePx

                    val startOffsetX = offsetX
                    val startWidth = currentWidth
                    val startHeight = currentHeight
                    val startWidthPx = startWidth.toPx()
                    val startHeightPx = startHeight.toPx()
                    val aspectRatio = startWidthPx / startHeightPx

                    val pointerId = down.id
                    var dragging = false
                    isDragging = true

                    val minWidthPx = 200.dp.toPx()
                    val maxWidthPx = 800.dp.toPx()
                    val minHeightPx = 112.dp.toPx()
                    val maxHeightPx = 450.dp.toPx()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            isDragging = false
                            if (dragging) {
                                scope.launch { animateToSafeArea() }
                            }
                            break
                        }
                        if (!change.positionChanged()) continue

                        val deltaX = change.position.x - downPos.x
                        val deltaY = change.position.y - downPos.y

                        if (!dragging) {
                            if (abs(deltaX) < 2f && abs(deltaY) < 2f) continue
                            dragging = true
                        }

                        if (isBottomEdge) {
                            val newHeightPx = (startHeightPx + deltaY).coerceIn(minHeightPx, maxHeightPx)
                            val newWidthPx = (newHeightPx * aspectRatio).coerceIn(minWidthPx, maxWidthPx)
                            val clampedHeightPx = newWidthPx / aspectRatio
                            val deltaWPx = newWidthPx - startWidthPx

                            currentWidth = newWidthPx.toDp()
                            currentHeight = clampedHeightPx.toDp()
                            val zoneWidth = startWidthPx / 3
                            offsetX = when {
                                downPos.x < zoneWidth -> startOffsetX - deltaWPx.toDp()
                                downPos.x < zoneWidth * 2 -> startOffsetX - (deltaWPx / 2).toDp()
                                else -> startOffsetX
                            }
                            updateFloatingState()
                            change.consume()
                        } else {
                            val pan = change.position - change.previousPosition
                            offsetX += pan.x.toDp()
                            offsetY += pan.y.toDp()
                            updateFloatingState()
                            change.consume()
                        }
                    }
                }
            }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            // 播放器在 Scaffold 中的最终位置（所有模式统一由动画 offset 承担，
            // 使模式切换时可以平滑滑行；layout 层已把本层固定在 (0, 0)）
            .offset { IntOffset(offsetX.roundToPx(), offsetY.roundToPx()) }
            // 开启/关闭过渡变换：按显示模式分别采用滑入/滑出、缩放或淡入淡出，
            // 放在 graphicsLayer 中避免触发重新测量与布局。
            .graphicsLayer {
                val p = visibilityProgressProvider().coerceIn(0f, 1f)
                when (displayMode) {
                    PlayerDisplayMode.EmbeddedPortrait -> {
                        // 竖屏顶部嵌入式播放器：从屏幕上方滑入/滑出，与 contentOffsetY 同步推拉内容区
                        translationY = -size.height * (1f - p)
                    }
                    PlayerDisplayMode.FloatingLandscape -> {
                        val scale = lerp(0.88f, 1f, p)
                        scaleX = scale
                        scaleY = scale
                        alpha = p
                    }
                    PlayerDisplayMode.Fullscreen -> {
                        val scale = lerp(0.94f, 1f, p)
                        scaleX = scale
                        scaleY = scale
                        alpha = p
                    }
                    PlayerDisplayMode.AnchorOverlay -> {
                        // 封面锚点覆盖模式：仅淡入淡出，与 PlayerAnchorBox 的封面透明度变化无缝衔接
                        alpha = p
                    }
                    PlayerDisplayMode.PictureInPicture,
                    PlayerDisplayMode.Hidden,
                    -> Unit
                }
            }
            .then(
                if (baseBounds.width == Float.POSITIVE_INFINITY || baseBounds.height == Float.POSITIVE_INFINITY) {
                    Modifier.fillMaxSize()
                } else if (displayMode == PlayerDisplayMode.EmbeddedPortrait) {
                    Modifier
                        .background(Color.Black)
                        .padding(top = portraitTopInset)
                        .size(currentWidth, currentHeight)
                } else if (displayMode == PlayerDisplayMode.AnchorOverlay) {
                    Modifier
                        .background(Color.Black)
                        .size(currentWidth, currentHeight)
                } else if (displayMode == PlayerDisplayMode.PictureInPicture) {
                    // 画中画窗口内只有播放器画面：补黑底，避免画面未铺满时透出应用内容
                    Modifier
                        .background(Color.Black)
                        .size(currentWidth, currentHeight)
                } else {
                    // 悬浮窗 / 全屏：播放器容器补不透明黑底。
                    // 视频层（AndroidView 里的 SurfaceView）的画面靠"在窗口上打洞"露出，
                    // 画面比例「全屏裁减」时画面框会被撑大到超出容器，超出部分只能靠容器外的
                    // 不透明像素遮住；其余显示模式（嵌入竖屏 / 落点浮层 / 画中画）已经各自补了黑底，
                    // 这里补齐最后两个，避免浮窗宽高不是精确 16:9（历史持久化值、dp↔px 取整）时
                    // 出现「画面框外的带透出页面色」或漏 1px 视频。
                    Modifier
                        .background(Color.Black)
                        .size(currentWidth, currentHeight)
                }
            )
            .then(modifier)
    ) {
        CompositionLocalProvider(
            LocalPlayerState provides playerState,
            LocalPlayerDisplayMode provides displayMode,
        ) {
            playerContent()
        }
    }
}
