package cn.a10miaomiao.bilimiao.compose.common.entity

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 分页加载状态（互斥状态机）
 */
sealed interface PaginationLoadState {
    /** 初始未加载（适合懒加载 Tab） */
    data object Idle : PaginationLoadState

    /** 加载中（首屏或加载更多） */
    data object Loading : PaginationLoadState

    /** 本页加载完成，还可继续加载下一页 */
    data object Ready : PaginationLoadState

    /** 全部加载完成，没有更多数据 */
    data object Finished : PaginationLoadState

    /** 加载失败，保留原始异常对象交由 UI 决定展示方式 */
    data class Error(val error: Throwable) : PaginationLoadState
}

/**
 * 分页列表的单次不可变快照
 */
@Immutable
data class PaginationSnapshot<T>(
    val items: List<T> = emptyList(),
    val loadState: PaginationLoadState = PaginationLoadState.Idle,
    val isRefreshing: Boolean = false,
) {
    val isEmpty: Boolean get() = items.isEmpty() && loadState is PaginationLoadState.Finished
    val canLoadMore: Boolean get() = loadState is PaginationLoadState.Ready
}

/**
 * 单页请求返回结果
 */
data class PageData<KEY, T>(
    val items: List<T>,
    val nextPageKey: KEY? = null,
    val isLastPage: Boolean = items.isEmpty(),
)

/**
 * 轻量级分页状态控制器，支持页码与游标分页、懒加载、下拉刷新、失败重试及竞态取消。
 */
class PaginationState<KEY, T>(
    private val scope: CoroutineScope,
    private val initialPageKey: KEY,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onRequestPage: suspend (pageKey: KEY) -> PageData<KEY, T>,
) {
    private val _state = MutableStateFlow(PaginationSnapshot<T>())
    val state: StateFlow<PaginationSnapshot<T>> = _state.asStateFlow()

    private var currentPageKey: KEY = initialPageKey
    private var failedPageKey: KEY? = null
    private var isPendingRefresh: Boolean = false
    private var loadJob: Job? = null

    /** 懒加载专用：仅在 Idle 状态下触发首次请求 */
    fun loadIfIdle() {
        if (_state.value.loadState !is PaginationLoadState.Idle) return
        requestPage(initialPageKey, isRefresh = false)
    }

    /** 触底加载下一页 */
    fun loadNextPage() {
        if (!_state.value.canLoadMore) return
        requestPage(currentPageKey, isRefresh = false)
    }

    /** 下拉刷新：取消进行中的请求并保留现有数据，避免白屏 */
    fun refresh() {
        requestPage(initialPageKey, isRefresh = true)
    }

    /** 重试上次失败的请求（支持首屏失败和下一页失败） */
    fun retry() {
        val key = failedPageKey ?: return
        requestPage(key, isRefresh = isPendingRefresh)
    }

    /** 原地更新列表项（适用于点赞、删除、过滤等场景） */
    fun updateItems(transform: (List<T>) -> List<T>) {
        _state.update { it.copy(items = transform(it.items)) }
    }

    /** 重置到初始未加载状态 */
    fun reset() {
        loadJob?.cancel()
        loadJob = null
        currentPageKey = initialPageKey
        failedPageKey = null
        isPendingRefresh = false
        _state.value = PaginationSnapshot()
    }

    private fun requestPage(key: KEY, isRefresh: Boolean) {
        loadJob?.cancel()
        failedPageKey = key
        isPendingRefresh = isRefresh
        _state.update { current ->
            if (isRefresh) {
                current.copy(isRefreshing = true)
            } else {
                current.copy(loadState = PaginationLoadState.Loading)
            }
        }
        loadJob = scope.launch(dispatcher) {
            try {
                val page = onRequestPage(key)
                ensureActive()
                if (page.nextPageKey != null) {
                    currentPageKey = page.nextPageKey
                }
                val replaceAll = isPendingRefresh
                failedPageKey = null
                isPendingRefresh = false
                _state.update { current ->
                    PaginationSnapshot(
                        items = if (replaceAll) page.items else current.items + page.items,
                        loadState = if (page.isLastPage) {
                            PaginationLoadState.Finished
                        } else {
                            PaginationLoadState.Ready
                        },
                        isRefreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { current ->
                    current.copy(
                        loadState = PaginationLoadState.Error(e),
                        isRefreshing = false,
                    )
                }
            }
        }
    }
}
