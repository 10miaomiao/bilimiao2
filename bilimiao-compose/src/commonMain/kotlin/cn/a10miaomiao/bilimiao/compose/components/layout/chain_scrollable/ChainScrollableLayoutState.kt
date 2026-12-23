package cn.a10miaomiao.bilimiao.compose.components.layout.chain_scrollable

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlin.math.abs

/**
 * 创建并记住 [ChainScrollableLayoutState]。
 *
 * 状态以 `collapsedFraction`（0f..1f）持久化保存，不依赖像素高度或密度，
 * 因此在页面返回、横竖屏切换、动态头部高度变化时都能稳定恢复折叠状态。
 */
@Composable
fun rememberChainScrollableLayoutState(
    initialCollapsedFraction: Float = 0f,
    snapEnabled: Boolean = false,
    flingDecay: DecayAnimationSpec<Float>? = rememberSplineBasedDecay(),
    snapAnimationSpec: AnimationSpec<Float>? = spring(stiffness = Spring.StiffnessMediumLow),
): ChainScrollableLayoutState {
    val collapsedFractionState = rememberSaveable {
        mutableFloatStateOf(initialCollapsedFraction.coerceIn(0f, 1f))
    }
    return remember(collapsedFractionState, snapEnabled, flingDecay, snapAnimationSpec) {
        ChainScrollableLayoutState(
            collapsedFractionState = collapsedFractionState,
            snapEnabled = snapEnabled,
            flingDecay = flingDecay,
            snapAnimationSpec = snapAnimationSpec,
        )
    }
}

/**
 * 链条折叠滚动布局状态。
 *
 * 参考 Material 3 `TopAppBarState` / `ComposeCollapsingTopBar` / `ComposeParallaxToolbar` 的设计：
 * - 以 [collapsedFraction] 作为唯一持久化真值（0f = 完全展开，1f = 完全折叠）
 * - 由 [ChainScrollableLayout] 的自定义 `Layout` 自动测量并同步可折叠范围
 * - 完整支持 `onPreScroll` / `onPostScroll` / `onPostFling` 惯性衰减与可选 snap 吸附
 * - 通过 [headerNestedScrollDispatcher] 支持在头部 / 吸顶栏区域直接拖动和甩动
 */
@Stable
class ChainScrollableLayoutState internal constructor(
    private val collapsedFractionState: MutableFloatState,
    val snapEnabled: Boolean = false,
    private val flingDecay: DecayAnimationSpec<Float>? = null,
    private val snapAnimationSpec: AnimationSpec<Float>? = spring(stiffness = Spring.StiffnessMediumLow),
) {
    /**
     * 当前头部实际高度（px），由 [ChainScrollableLayout] 测量阶段更新
     */
    private val headerHeightPxState = mutableFloatStateOf(0f)

    /**
     * 折叠后头部至少保留的高度（px，通常是状态栏高度）
     */
    private val minHeightPxState = mutableFloatStateOf(0f)

    /**
     * 用于头部 / 吸顶栏区域的拖动事件派发到 [nestedScroll]
     */
    internal val headerNestedScrollDispatcher = NestedScrollDispatcher()

    /**
     * 头部完整高度（px）
     */
    val headerHeightPx: Float get() = headerHeightPxState.floatValue

    /**
     * 折叠后保留的最小高度（px）
     */
    val minHeightPx: Float get() = minHeightPxState.floatValue

    /**
     * 可折叠的总高度（px）
     */
    val maxCollapsiblePx: Float get() = (headerHeightPx - minHeightPx).coerceAtLeast(0f)

    /**
     * 当前折叠比例：0f = 完全展开，1f = 完全折叠
     */
    val collapsedFraction: Float get() = collapsedFractionState.floatValue.coerceIn(0f, 1f)

    /**
     * 当前头部可见比例：1f = 完全展开，0f = 完全折叠
     */
    val headerFraction: Float get() = 1f - collapsedFraction

    /**
     * 当前头部折叠偏移量（px）：0f = 完全展开，[maxCollapsiblePx] = 完全折叠
     */
    val heightOffsetPx: Float get() = collapsedFraction * maxCollapsiblePx

    /**
     * 是否已完全展开
     */
    val isExpanded: Boolean get() = collapsedFraction <= 0.001f

    /**
     * 是否已完全折叠
     */
    val isCollapsed: Boolean get() = maxCollapsiblePx > 0f && collapsedFraction >= 0.999f

    /**
     * 由 [ChainScrollableLayout] 测量阶段调用，同步头部高度与最小保留高度。
     * 因为状态以 [collapsedFraction] 保存，范围变化时无需清零偏移量。
     */
    internal fun updateMeasuredRange(headerHeightPx: Float, minHeightPx: Float) {
        val safeHeader = headerHeightPx.coerceAtLeast(0f)
        val safeMin = minHeightPx.coerceAtLeast(0f)
        if (headerHeightPxState.floatValue != safeHeader) {
            headerHeightPxState.floatValue = safeHeader
        }
        if (minHeightPxState.floatValue != safeMin) {
            minHeightPxState.floatValue = safeMin
        }
    }

    /**
     * 直接跳转到指定折叠偏移量（px）
     */
    fun snapToOffsetPx(offsetPx: Float) {
        val collapsible = maxCollapsiblePx
        if (collapsible <= 0f) return
        collapsedFractionState.floatValue = (offsetPx / collapsible).coerceIn(0f, 1f)
    }

    /**
     * 直接跳转到指定折叠比例（0f = 展开，1f = 折叠）
     */
    fun snapTo(targetFraction: Float) {
        collapsedFractionState.floatValue = targetFraction.coerceIn(0f, 1f)
    }

    /**
     * 平滑动画到指定折叠比例
     */
    suspend fun animateTo(
        targetFraction: Float,
        animationSpec: AnimationSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow),
    ) {
        val target = targetFraction.coerceIn(0f, 1f)
        val start = collapsedFraction
        if (abs(target - start) < 0.001f) {
            snapTo(target)
            return
        }
        Animatable(start).animateTo(
            targetValue = target,
            animationSpec = animationSpec,
        ) {
            collapsedFractionState.floatValue = value.coerceIn(0f, 1f)
        }
    }

    /**
     * 展开头部
     */
    suspend fun scrollToExpanded(animate: Boolean = true) {
        if (animate) {
            animateTo(0f)
        } else {
            snapTo(0f)
        }
    }

    /**
     * 折叠头部
     */
    suspend fun scrollToCollapsed(animate: Boolean = true) {
        if (animate) {
            animateTo(1f)
        } else {
            snapTo(1f)
        }
    }

    /**
     * 消费垂直滚动增量（delta < 0 为手指上滑/折叠，delta > 0 为手指下滑/展开）
     * 返回实际消费的 y 增量
     */
    internal fun consumeScrollDelta(deltaY: Float): Float {
        val collapsible = maxCollapsiblePx
        if (collapsible <= 0f || deltaY == 0f) return 0f
        val currentOffset = heightOffsetPx
        val newOffset = (currentOffset - deltaY).coerceIn(0f, collapsible)
        val consumedDelta = currentOffset - newOffset
        if (consumedDelta != 0f) {
            collapsedFractionState.floatValue = (newOffset / collapsible).coerceIn(0f, 1f)
        }
        return consumedDelta
    }

    /**
     * 对头部区域执行惯性衰减或吸附（参考 Material 3 `settleAppBar`）
     */
    private suspend fun settleHeader(
        velocity: Float,
    ): Velocity {
        val collapsible = maxCollapsiblePx
        if (collapsible <= 0f || (collapsedFraction <= 0f && velocity >= 0f) ||
            (collapsedFraction >= 1f && velocity <= 0f)
        ) {
            return Velocity.Zero
        }

        var remainingVelocity = velocity
        val decaySpec = flingDecay
        if (decaySpec != null && abs(velocity) > 1f) {
            var lastValue = 0f
            try {
                AnimationState(
                    initialValue = 0f,
                    initialVelocity = velocity,
                ).animateDecay(decaySpec) {
                    val delta = value - lastValue
                    val initialOffset = heightOffsetPx
                    val consumed = consumeScrollDelta(delta)
                    lastValue = value
                    remainingVelocity = this.velocity
                    // 到达边界或未继续消费时提前终止衰减
                    if (abs(delta - consumed) > 0.5f || abs(heightOffsetPx - initialOffset) < 0.01f && abs(delta) > 0.5f) {
                        cancelAnimation()
                    }
                }
            } catch (_: CancellationException) {
                // 被新的手势中断，直接返回已消耗速度
            }
        }

        // 可选的吸附：停在中间位置时自动吸附到完全展开或完全折叠
        if (snapEnabled && snapAnimationSpec != null && collapsedFraction > 0f && collapsedFraction < 1f) {
            val targetFraction = if (collapsedFraction < 0.5f) 0f else 1f
            try {
                animateTo(targetFraction, snapAnimationSpec)
            } catch (_: CancellationException) {
                // 被新的手势中断
            }
        }

        return Velocity(0f, velocity - remainingVelocity)
    }

    val nestedScroll = object : NestedScrollConnection {
        override fun onPreScroll(
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            // 向上滑动时，优先将头部折叠
            if (available.y < 0f && maxCollapsiblePx > 0f && collapsedFraction < 1f) {
                val consumedY = consumeScrollDelta(available.y)
                if (consumedY != 0f) {
                    return Offset(0f, consumedY)
                }
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            // 向下滑动且内容已滚到顶部时，展开头部
            if (available.y > 0f && maxCollapsiblePx > 0f && collapsedFraction > 0f) {
                val consumedY = consumeScrollDelta(available.y)
                if (consumedY != 0f) {
                    return Offset(0f, consumedY)
                }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity,
        ): Velocity {
            return settleHeader(available.y)
        }
    }
}
