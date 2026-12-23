package cn.a10miaomiao.bilimiao.compose.pages.message.content
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope


import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.a10miaomiao.bilimiao.compose.pages.community.ReplyDetailListPage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserSpacePage
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.entity.PageData
import cn.a10miaomiao.bilimiao.compose.common.entity.PaginationState
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.navigation.BilibiliNavigation
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import cn.a10miaomiao.bilimiao.compose.components.list.ListStateBox
import cn.a10miaomiao.bilimiao.compose.components.list.SwipeToRefresh
import cn.a10miaomiao.bilimiao.compose.pages.message.components.MessageItemBox
import com.a10miaomiao.bilimiao.comm.entity.ResponseData
import com.a10miaomiao.bilimiao.comm.entity.ResultInfo
import com.a10miaomiao.bilimiao.comm.entity.message.AtMessageInfo
import com.a10miaomiao.bilimiao.comm.entity.message.MessageCursorInfo
import com.a10miaomiao.bilimiao.comm.entity.message.MessageResponseInfo
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.json
import com.a10miaomiao.bilimiao.comm.store.MessageStore
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

private class AtMessageContentModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val pageNavigation by instance<PageNavigation>()
    private val messageStore by instance<MessageStore>()

    val pagination = PaginationState<MessageCursorInfo?, AtMessageInfo>(
        scope = viewModelScope,
        initialPageKey = null,
    ) { cursor ->
        val res = BiliApiService.messageApi
            .at(cursor?.id ?: 0L, cursor?.time ?: 0L)
            .awaitCall()
            .json<ResponseData<MessageResponseInfo<AtMessageInfo>>>()
        if (!res.isSuccess) {
            throw RuntimeException(res.message)
        }
        messageStore.clearAtUnread()
        val data = res.requireData()
        PageData(
            items = data.items,
            nextPageKey = data.cursor,
            isLastPage = data.items.isEmpty(),
        )
    }

    fun toUserPage(item: AtMessageInfo) {
        val mid = item.user.mid
        pageNavigation.navigate(UserSpacePage(id = mid.toString()))
    }

    fun toMessagePage(item: AtMessageInfo) {
        // 评论
        if (item.item.type == "reply") {
            val sourceId = item.item.source_id
            var enterUrl = ""
            if (item.item.business_id == 1) {
                val videoPageUrl = "bilimiao://video/${item.item.subject_id}"
                enterUrl = videoPageUrl
            }
            pageNavigation.navigate(ReplyDetailListPage(id = sourceId.toString(), enterUrl = enterUrl))
        } else {
            BilibiliNavigation.navigationTo(pageNavigation, item.item.uri)
        }
    }

    fun toDetailPage(item: AtMessageInfo) {
        val type = item.item.type
        if (item.item.business_id == 1) {
            val aid = item.item.subject_id
            val targetId = item.item.target_id
            val videoPageUrl = "bilimiao://video/$aid}"
            if (targetId == 0L) {
                pageNavigation.navigateToVideoInfo(aid.toString())
            } else {
                pageNavigation.navigate(ReplyDetailListPage(id = targetId.toString(), enterUrl = videoPageUrl))
            }
        } else {
            BilibiliNavigation.navigationTo(pageNavigation, item.item.uri)
        }
    }

}


@Composable
internal fun AtMessageContent(
    isActive: Boolean,
) {
    val viewModel: AtMessageContentModel = diViewModel { AtMessageContentModel(it) }
    val windowInsets = localContentInsets()

    LaunchedEffect(isActive) {
        if (isActive) {
            viewModel.pagination.loadIfIdle()
        }
    }

    val paginationState by viewModel.pagination.state.collectAsState()
    val list = paginationState.items

    SwipeToRefresh(
        modifier = Modifier.padding(
            start = windowInsets.leftDp.dp,
            end = windowInsets.rightDp.dp,
        ),
        refreshing = paginationState.isRefreshing,
        onRefresh = { viewModel.pagination.refresh() },
    ) {
        LazyColumn() {
            items(list.size, { list[it].id }) {
                val item = list[it]
                Column() {
                    if (it != 0) {
                        HorizontalDivider()
                    }
                    MessageItemBox(
                        avatar = item.user.avatar,
                        nickname = item.user.nickname,
                        actionText = "在${item.item.business}中@了我",
                        title = item.item.title,
                        sourceContent = item.item.source_content,
                        time = item.at_time,
                        onUserClick = {
                            viewModel.toUserPage(item)
                        },
                        onDetailClick = {
                            viewModel.toDetailPage(item)
                        },
                        onMessageClick = {
                            viewModel.toMessagePage(item)
                        }
                    )
                }
            }
            item() {
                ListStateBox(
                    modifier = Modifier.padding(
                        bottom = windowInsets.bottom
                    ),
                    state = paginationState,
                    onLoadMore = { viewModel.pagination.loadNextPage() },
                    onRetry = { viewModel.pagination.retry() },
                )
            }
        }
    }
}