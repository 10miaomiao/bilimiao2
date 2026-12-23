package cn.a10miaomiao.bilimiao.compose.components.layout

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import cn.a10miaomiao.bilimiao.compose.PlayerFloatingLayoutState
import cn.a10miaomiao.bilimiao.compose.PlayerPortraitLayoutState
import cn.a10miaomiao.bilimiao.compose.common.ContentInsets
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarConfig
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarOrientation
import cn.a10miaomiao.bilimiao.compose.components.appbar.AppBarState
import kotlin.math.min

internal data class ComposeScaffoldGeometryResult(
    val contentBounds: Rect,
    val appBarVerticalBounds: Rect?,
    val appBarHorizontalBounds: Rect?,
    val playerBounds: Rect?,
) {
    val hasVerticalAppBar: Boolean
        get() = appBarVerticalBounds != null

    val hasHorizontalAppBar: Boolean
        get() = appBarHorizontalBounds != null
}

internal data class ComposeScaffoldLayoutResult(
    val contentInsets: ContentInsets,
    val geometry: ComposeScaffoldGeometryResult,
) {
    val contentBounds: Rect
        get() = geometry.contentBounds

    val appBarVerticalBounds: Rect?
        get() = geometry.appBarVerticalBounds

    val appBarHorizontalBounds: Rect?
        get() = geometry.appBarHorizontalBounds

    val hasVerticalAppBar: Boolean
        get() = geometry.hasVerticalAppBar

    val hasHorizontalAppBar: Boolean
        get() = geometry.hasHorizontalAppBar
}

internal fun Density.calculateComposeScaffoldLayout(
    viewportWidth: Dp,
    viewportHeight: Dp,
    rawWindowInsets: ContentInsets,
    appBarState: AppBarState?,
    playerState: ComposeScaffoldPlayerLayoutState,
    anchorBounds: Rect? = null,
): ComposeScaffoldLayoutResult {
    val geometry = calculateComposeScaffoldGeometry(
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        rawWindowInsets = rawWindowInsets,
        appBarState = appBarState,
        playerState = playerState,
        anchorBounds = anchorBounds,
    )
    val contentInsets = calculateComposeScaffoldContentInsets(
        rawWindowInsets = rawWindowInsets,
        playerState = playerState,
        geometry = geometry,
    )
    return ComposeScaffoldLayoutResult(
        contentInsets = contentInsets,
        geometry = geometry,
    )
}

private fun Density.calculateComposeScaffoldGeometry(
    viewportWidth: Dp,
    viewportHeight: Dp,
    rawWindowInsets: ContentInsets,
    appBarState: AppBarState?,
    playerState: ComposeScaffoldPlayerLayoutState,
    anchorBounds: Rect?,
): ComposeScaffoldGeometryResult {
    val viewportWidthPx = viewportWidth.roundToPx()
    val viewportHeightPx = viewportHeight.roundToPx()
    // 画中画：窗口本身就是小窗，appbar 若照常布局会占据小窗下半部分（视频被其挤占），
    // 因此画中画下不布置 appbar，播放器独占整个窗口
    val isPictureInPicture = playerState.displayMode == PlayerDisplayMode.PictureInPicture
    val hasHorizontalAppBar = !isPictureInPicture &&
        appBarState?.visible == true &&
        appBarState.orientation == AppBarOrientation.Horizontal
    val hasVerticalAppBar = !isPictureInPicture &&
        appBarState?.visible == true &&
        appBarState.orientation == AppBarOrientation.Vertical

    val horizontalAppBarWidth = if (hasHorizontalAppBar) {
        AppBarConfig.MenuWidth + AppBarConfig.DividerHeight
    } else {
        0.dp
    }

    val playerBounds = calculatePlayerBounds(
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        playerState = playerState,
        anchorBounds = anchorBounds,
    )

    val embeddedPortraitContentTopPx = if (
        playerState.displayMode == PlayerDisplayMode.EmbeddedPortrait &&
        playerBounds != null
    ) {
        rawWindowInsets.top.toPx() + playerBounds.height
    } else {
        0f
    }
    val contentBounds = Rect(
        left = (rawWindowInsets.left + horizontalAppBarWidth).toPx(),
        top = embeddedPortraitContentTopPx,
        right = viewportWidthPx.toFloat(),
        bottom = embeddedPortraitContentTopPx + viewportHeightPx.toFloat(),
    )

    val appBarVerticalBounds = if (hasVerticalAppBar) {
        val appBarHeightPx = (AppBarConfig.Height + rawWindowInsets.bottom).roundToPx()
        Rect(
            left = 0f,
            top = (viewportHeightPx - appBarHeightPx).toFloat(),
            right = viewportWidthPx.toFloat(),
            bottom = viewportHeightPx.toFloat(),
        )
    } else {
        null
    }

    val appBarHorizontalBounds = if (hasHorizontalAppBar) {
        Rect(
            left = 0f,
            top = 0f,
            right = (rawWindowInsets.left + horizontalAppBarWidth).toPx(),
            bottom = viewportHeightPx.toFloat(),
        )
    } else {
        null
    }

    return ComposeScaffoldGeometryResult(
        contentBounds = contentBounds,
        appBarVerticalBounds = appBarVerticalBounds,
        appBarHorizontalBounds = appBarHorizontalBounds,
        playerBounds = playerBounds,
    )
}

private fun Density.calculateComposeScaffoldContentInsets(
    rawWindowInsets: ContentInsets,
    playerState: ComposeScaffoldPlayerLayoutState,
    geometry: ComposeScaffoldGeometryResult,
): ContentInsets {
    val verticalAppBarInset = if (geometry.hasVerticalAppBar) {
        AppBarConfig.Height
    } else {
        0.dp
    }
    val embeddedPortraitPlayerInset = if (
        playerState.displayMode == PlayerDisplayMode.EmbeddedPortrait &&
        geometry.playerBounds != null
    ) {
        geometry.playerBounds.height.toDp() + rawWindowInsets.top
    } else {
        0.dp
    }
    return ContentInsets(
        left = 0.dp,
        top = if (playerState.displayMode == PlayerDisplayMode.EmbeddedPortrait) {
            0.dp
        } else {
            rawWindowInsets.top
        },
        right = rawWindowInsets.right,
        bottom = rawWindowInsets.bottom + verticalAppBarInset + embeddedPortraitPlayerInset,
    )
}

/**
 * 计算竖屏小屏播放器高度范围（minHeight, maxHeight）。
 *
 * maxHeight 根据视频真实宽高比推导，并限制不超过视口高度的一半；
 * minHeight 不低于 200.dp。
 */
internal fun Density.calculateEmbeddedPortraitHeightRange(
    viewportWidth: Dp,
    viewportHeight: Dp,
    portraitState: PlayerPortraitLayoutState,
    playerVideoRatio: Float,
): Pair<Dp, Dp> {
    val minHeight = portraitState.minHeightPx.toDp().coerceAtLeast(200.dp)
    val ratio = playerVideoRatio.takeIf { it > 0f && !it.isNaN() } ?: (16f / 9f)
    val maxHeightByRatio = viewportWidth.value / ratio
    val maxHeight = min(maxHeightByRatio, viewportHeight.value / 2f).dp.coerceAtLeast(minHeight)
    return minHeight to maxHeight
}

/**
 * 计算播放器矩形。
 *
 * @param anchorBounds 播放器落点矩形。组合阶段判定显示模式时可能还不知道落点位置，
 *   此时传 null，`AnchorOverlay` 仅用于占位（播放器实际几何在测量阶段用最新落点重算）
 */
internal fun Density.calculatePlayerBounds(
    viewportWidth: Dp,
    viewportHeight: Dp,
    playerState: ComposeScaffoldPlayerLayoutState,
    anchorBounds: Rect?,
): Rect? {
    return when (playerState.displayMode) {
        PlayerDisplayMode.Hidden -> null
        PlayerDisplayMode.Fullscreen,
        PlayerDisplayMode.PictureInPicture,
        -> Rect(
            left = 0f,
            top = 0f,
            right = viewportWidth.roundToPx().toFloat(),
            bottom = viewportHeight.roundToPx().toFloat(),
        )
        PlayerDisplayMode.AnchorOverlay -> anchorBounds ?: Rect.Zero
        PlayerDisplayMode.EmbeddedPortrait -> {
            val (minHeight, maxHeight) = calculateEmbeddedPortraitHeightRange(
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                portraitState = playerState.portraitState,
                playerVideoRatio = playerState.playerVideoRatio,
            )
            // 默认按视频比例展开（collapseFraction = 0f），随内容区滚动逐步收缩到 minHeight（1f）
            val collapseFraction = playerState.portraitCollapseFraction.coerceIn(0f, 1f)
            val targetHeight = lerp(maxHeight, minHeight, collapseFraction)
            Rect(
                left = 0f,
                top = 0f,
                right = viewportWidth.roundToPx().toFloat(),
                bottom = targetHeight.roundToPx().toFloat(),
            )
        }
        PlayerDisplayMode.FloatingLandscape -> {
            val widthPx = when {
                playerState.floatingState.initialized && playerState.floatingState.widthPx > 0f -> playerState.floatingState.widthPx
                playerState.floatingState.defaultWidthPx > 0f -> playerState.floatingState.defaultWidthPx
                else -> 480.dp.toPx()
            }
            val heightPx = when {
                playerState.floatingState.initialized && playerState.floatingState.heightPx > 0f -> playerState.floatingState.heightPx
                playerState.floatingState.defaultHeightPx > 0f -> playerState.floatingState.defaultHeightPx
                else -> 270.dp.toPx()
            }
            Rect(
                left = 0f,
                top = 0f,
                right = widthPx,
                bottom = heightPx,
            )
        }
    }
}
