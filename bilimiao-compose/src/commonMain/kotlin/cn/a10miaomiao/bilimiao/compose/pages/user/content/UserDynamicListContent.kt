package cn.a10miaomiao.bilimiao.compose.pages.user.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bilibili.app.dynamic.v2.DynamicGRPC
import cn.a10miaomiao.bilimiao.compose.common.addPaddingValues
import cn.a10miaomiao.bilimiao.compose.common.constant.PageTabIds
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.emitter.EmitterAction
import cn.a10miaomiao.bilimiao.compose.common.entity.PageData
import cn.a10miaomiao.bilimiao.compose.common.entity.PaginationState
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.localEmitter
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import cn.a10miaomiao.bilimiao.compose.components.dyanmic.DynamicItemCard
import cn.a10miaomiao.bilimiao.compose.components.list.ListStateBox
import cn.a10miaomiao.bilimiao.compose.components.list.SwipeToRefresh
import com.a10miaomiao.bilimiao.comm.network.BiliGRPCHttp
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

private data class DynamicPageKey(
    val page: Long = 1L,
    val historyOffset: String = "",
)

private class UserDynamicListContentViewModel(
    override val di: DI,
    private val vmid: String,
) : ViewModel(), DIAware {

    private val pageNavigation: PageNavigation by instance()

    val pagination = PaginationState<DynamicPageKey, bilibili.app.dynamic.v2.DynamicItem>(
        scope = viewModelScope,
        initialPageKey = DynamicPageKey(),
    ) { key ->
        val req = bilibili.app.dynamic.v2.DynSpaceReq(
            hostUid = vmid.toLong(),
            historyOffset = key.historyOffset,
            page = key.page,
        )
        val res = BiliGRPCHttp.request {
            DynamicGRPC.dynSpace(req)
        }.awaitCall()
        PageData(
            items = res.list,
            nextPageKey = DynamicPageKey(
                page = key.page + 1L,
                historyOffset = res.historyOffset,
            ),
            isLastPage = !res.hasMore,
        )
    }

    fun toDetailPage(
        item: bilibili.app.dynamic.v2.DynamicItem
    ) {
        val extend = item.extend ?: return
        val toUrl = extend.cardUrl
        try {
            pageNavigation.navigateByUri(toUrl)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

@Composable
fun UserDynamicListContent(
    vmid: String,
) {
    val viewModel = diViewModel(key = "dynamic-$vmid") {
        UserDynamicListContentViewModel(it, vmid)
    }
    val windowInsets = localContentInsets()

    LaunchedEffect(Unit) {
        viewModel.pagination.loadIfIdle()
    }

    val paginationState by viewModel.pagination.state.collectAsState()
    val list = paginationState.items

    val listState = rememberLazyListState()
    val emitter = localEmitter()
    LaunchedEffect(Unit) {
        emitter.collectAction<EmitterAction.DoubleClickTab> {
            if (it.tab == PageTabIds.UserDynamic) {
                if (listState.firstVisibleItemIndex == 0) {
                    viewModel.pagination.refresh()
                } else {
                    listState.animateScrollToItem(0)
                }
            }
        }
    }
    SwipeToRefresh(
        refreshing = paginationState.isRefreshing,
        onRefresh = { viewModel.pagination.refresh() },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = windowInsets.addPaddingValues(
                addTop = -windowInsets.topDp.dp + 10.dp,
                addBottom = 10.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(list) {
                DynamicItemCard(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    item = it,
                    isJumpToUser = false,
                    onClick = {
                        viewModel.toDetailPage(it)
                    },
                )
            }
            item {
                ListStateBox(
                    state = paginationState,
                    onLoadMore = { viewModel.pagination.loadNextPage() },
                    onRetry = { viewModel.pagination.retry() },
                )
            }
        }
    }
}
