package cn.a10miaomiao.bilimiao.compose.components.layout

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.a10miaomiao.bilimiao.compose.components.layout.chain_scrollable.ChainScrollableLayout
import cn.a10miaomiao.bilimiao.compose.components.layout.chain_scrollable.ChainScrollableLayoutState
import cn.a10miaomiao.bilimiao.compose.components.layout.chain_scrollable.rememberChainScrollableLayoutState

@Composable
fun DoubleColumnAutofitLayout(
    modifier: Modifier = Modifier,
    innerPadding: PaddingValues = PaddingValues(),
    // 双栏展开断点：容器宽度大于该值时使用双栏布局
    twoColumnMinWidth: Dp,
    // 单栏布局时上方内容区域的高度；为 null 时由 leftContent 自身高度决定
    topContentHeight: Dp? = null,
    // 单栏布局折叠后顶部至少保留的高度（通常是状态栏高度）
    minScrollPosition: Dp = 0.dp,
    // 双栏布局时右栏的宽度上限，为 null 时右栏与左栏平分宽度
    rightColumnMaxWidth: Dp? = null,
    chainScrollableLayoutState: ChainScrollableLayoutState = rememberChainScrollableLayoutState(),
    leftContent: @Composable BoxScope.(Orientation, PaddingValues) -> Unit,
    content: @Composable BoxScope.(Orientation, PaddingValues) -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
    ) {
        val layoutDirection = LocalLayoutDirection.current
        val leftPadding = if (layoutDirection == LayoutDirection.Ltr) {
            innerPadding.calculateStartPadding(layoutDirection)
        } else {
            innerPadding.calculateEndPadding(layoutDirection)
        }
        val rightPadding = if (layoutDirection == LayoutDirection.Ltr) {
            innerPadding.calculateEndPadding(layoutDirection)
        } else {
            innerPadding.calculateStartPadding(layoutDirection)
        }
        val topPadding = innerPadding.calculateTopPadding()
        val bottomPadding = innerPadding.calculateBottomPadding()

        if (maxWidth > twoColumnMinWidth) {
            val containerWidth = maxWidth
            Row {
                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    leftContent(
                        Orientation.Horizontal,
                        PaddingValues.Absolute(
                            left = leftPadding,
                            top = topPadding,
                            bottom = bottomPadding,
                        )
                    )
                }
                Box(
                    modifier = if (rightColumnMaxWidth != null) {
                        // 右栏宽度不超过上限，剩余宽度由左栏填充
                        Modifier.width(minOf(containerWidth / 2, rightColumnMaxWidth))
                    } else {
                        Modifier.weight(1f)
                    }
                ) {
                    content(
                        Orientation.Horizontal,
                        PaddingValues.Absolute(
                            right = rightPadding,
                            top = topPadding,
                            bottom = bottomPadding,
                        )
                    )
                }
            }
        } else {
            ChainScrollableLayout(
                modifier = Modifier.matchParentSize(),
                state = chainScrollableLayoutState,
                minScrollPosition = minScrollPosition,
                header = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { mod ->
                                if (topContentHeight != null) mod.height(topContentHeight) else mod
                            },
                    ) {
                        leftContent(
                            Orientation.Vertical,
                            PaddingValues.Absolute(
                                top = topPadding,
                                left = leftPadding,
                                right = rightPadding,
                            )
                        )
                    }
                },
                content = {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        content(
                            Orientation.Vertical,
                            PaddingValues.Absolute(
                                bottom = bottomPadding,
                                left = leftPadding,
                                right = rightPadding,
                            )
                        )
                    }
                },
            )
        }
    }
}
