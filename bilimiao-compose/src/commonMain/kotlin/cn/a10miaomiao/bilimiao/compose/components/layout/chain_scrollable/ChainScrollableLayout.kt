package cn.a10miaomiao.bilimiao.compose.components.layout.chain_scrollable

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 链条折叠滚动布局。
 *
 * 使用自定义 `Layout` 自动测量并协同摆放 [header]、可选的 [stickyHeader] 与 [content]：
 * - [header] 由布局自动测量真实高度，无需调用方手动 `onGloballyPositioned` 或传入 `maxScrollPosition`
 * - [stickyHeader] 随 [header] 上移并在 [minScrollPosition] 下方吸顶
 * - [content] 自动按折叠后的剩余可视高度（`maxHeight - minScrollPosition - stickyHeight`）测量，
 *   无需手动补 `padding(bottom = minScrollPosition)`
 * - [header] 与 [stickyHeader] 区域通过 `NestedScrollDispatcher` 支持直接拖动和惯性滚动
 */
@Composable
fun ChainScrollableLayout(
    modifier: Modifier = Modifier,
    state: ChainScrollableLayoutState = rememberChainScrollableLayoutState(),
    minScrollPosition: Dp = 0.dp,
    headerAlphaEffect: Boolean = true,
    headerParallaxFactor: Float = 0f,
    header: @Composable () -> Unit,
    stickyHeader: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val minHeightPx = density.run { minScrollPosition.toPx() }
    val hasStickyHeader = stickyHeader != null

    // 头部 / 吸顶栏直接拖动时，把滚动增量交给 nestedScroll 体系统一分发：
    // 事件会先向上冒泡到外层 Layout 的 state.nestedScroll（折叠/展开头部），
    // 未消费的部分再继续冒泡给更外层容器（如 SwipeToRefresh）
    val headerScrollableState = rememberScrollableState { delta ->
        val preConsumed = state.headerNestedScrollDispatcher.dispatchPreScroll(
            available = Offset(0f, delta),
            source = NestedScrollSource.UserInput,
        )
        val postConsumed = state.headerNestedScrollDispatcher.dispatchPostScroll(
            consumed = preConsumed,
            available = Offset(0f, delta - preConsumed.y),
            source = NestedScrollSource.UserInput,
        )
        preConsumed.y + postConsumed.y
    }

    val headerDragModifier = Modifier
        .nestedScroll(
            connection = NoOpNestedScrollConnection,
            dispatcher = state.headerNestedScrollDispatcher,
        )
        .scrollable(
            state = headerScrollableState,
            orientation = Orientation.Vertical,
        )

    Layout(
        modifier = modifier
            .clipToBounds()
            .nestedScroll(state.nestedScroll),
        content = {
            // Slot 0: Header
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        if (headerAlphaEffect) {
                            alpha = state.headerFraction
                        }
                        if (headerParallaxFactor != 0f) {
                            translationY = state.heightOffsetPx * headerParallaxFactor
                        }
                    }
                    .then(headerDragModifier),
            ) {
                header()
            }

            // Slot 1: Sticky Header（可选）
            if (stickyHeader != null) {
                Box(modifier = headerDragModifier) {
                    stickyHeader()
                }
            }

            // Slot 2: Content
            Box {
                content()
            }
        },
    ) { measurables, constraints ->
        val headerMeasurable = measurables[0]
        val stickyMeasurable = if (hasStickyHeader) measurables[1] else null
        val contentMeasurable = measurables[if (hasStickyHeader) 2 else 1]

        // 1. 头部自由测量自身真实高度
        val headerPlaceable = headerMeasurable.measure(
            constraints.copy(
                minWidth = constraints.minWidth,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            )
        )
        val headerHeight = headerPlaceable.height.toFloat()

        // 2. 吸顶栏测量
        val stickyPlaceable = stickyMeasurable?.measure(
            constraints.copy(
                minHeight = 0,
            )
        )
        val stickyHeight = stickyPlaceable?.height ?: 0

        // 3. 同步可折叠范围给 state（基于真实测量高度）
        state.updateMeasuredRange(
            headerHeightPx = headerHeight,
            minHeightPx = minHeightPx,
        )

        // 4. 内容区按折叠后的最大可视高度测量，避免内容底部越界
        val maxContentHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - minHeightPx.roundToInt() - stickyHeight).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }
        val contentPlaceable = contentMeasurable.measure(
            constraints.copy(
                minHeight = 0,
                maxHeight = maxContentHeight,
            )
        )

        val layoutWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            maxOf(
                headerPlaceable.width,
                stickyPlaceable?.width ?: 0,
                contentPlaceable.width,
            )
        }
        val layoutHeight = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            (headerPlaceable.height + stickyHeight + contentPlaceable.height)
        }

        layout(layoutWidth, layoutHeight) {
            val offsetPx = state.heightOffsetPx
            val headerBottomY = (headerHeight - offsetPx).roundToInt()

            // 先放 content，确保向上滚动时 header / stickyHeader 在上层不被遮挡
            contentPlaceable.placeRelative(
                x = 0,
                y = headerBottomY + stickyHeight,
            )
            headerPlaceable.placeRelative(
                x = 0,
                y = (-offsetPx).roundToInt(),
            )
            stickyPlaceable?.placeRelative(
                x = 0,
                y = headerBottomY,
            )
        }
    }
}

private object NoOpNestedScrollConnection : NestedScrollConnection
