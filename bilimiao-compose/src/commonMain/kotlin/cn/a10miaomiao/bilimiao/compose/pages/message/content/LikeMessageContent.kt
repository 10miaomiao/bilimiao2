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
import com.a10miaomiao.bilimiao.comm.entity.ResultInfo
import com.a10miaomiao.bilimiao.comm.entity.message.LikeMessageInfo
import com.a10miaomiao.bilimiao.comm.entity.message.LikeMessageResponseInfo
import com.a10miaomiao.bilimiao.comm.entity.message.MessageCursorInfo
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.json
import com.a10miaomiao.bilimiao.comm.store.MessageStore
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

private class LikeMessageContentModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val pageNavigation by instance<PageNavigation>()
    private val messageStore by instance<MessageStore>()

    val pagination = PaginationState<MessageCursorInfo?, LikeMessageInfo>(
        scope = viewModelScope,
        initialPageKey = null,
    ) { cursor ->
        val res = BiliApiService.messageApi
            .like(cursor?.id ?: 0L, cursor?.time ?: 0L)
            .awaitCall()
            .json<ResultInfo<LikeMessageResponseInfo>>()
        if (!res.isSuccess) {
            throw RuntimeException(res.message)
        }
        messageStore.clearLikeUnread()
        val total = res.data.total
        PageData(
            items = total.items,
            nextPageKey = total.cursor,
            isLastPage = total.items.isEmpty(),
        )
    }

    fun toUserPage(item: LikeMessageInfo) {
        val mid = item.users[0].mid
        pageNavigation.navigate(UserSpacePage(id = mid.toString()))
    }

    fun toDetailPage(item: LikeMessageInfo) {
        val type = item.item.type
        if (type == "reply") {
            // 评论
            var enterUrl = ""
            val id = item.item.item_id
            if (item.item.uri.startsWith("https://www.bilibili.com/video/")) {
                val bvID = item.item.uri.substring(31, item.item.uri.length)
                enterUrl = "bilimiao://video/${bvID}"
            }
            pageNavigation.navigate(ReplyDetailListPage(id = id.toString(), enterUrl = enterUrl))
        } else if (type == "album") {
            // 动态
        } else if (type == "danmu") {
            // 弹幕
        } else if (type == "video") {
            // 视频
            val aid = item.item.item_id
            pageNavigation.navigateToVideoInfo(aid.toString())
        } else {
            BilibiliNavigation.navigationTo(pageNavigation, item.item.uri)
        }
    }
}


@Composable
internal fun LikeMessageContent(
    isActive: Boolean,
) {
    val viewModel: LikeMessageContentModel = diViewModel { LikeMessageContentModel(it) }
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
                    val business = item.item.business
                    val (nickname, actionText) = when(item.users.size) {
                        0 -> Pair("", "零人赞了我的${business}")
                        1 ->  Pair(
                            item.users[0].nickname,
                            "赞了我的${business}"
                        )
                        2 ->  Pair(
                            "${item.users[0].nickname}、${item.users[1].nickname}",
                            "赞了我的${business}"
                        )
                        else -> Pair(
                            "${item.users[0].nickname}、${item.users[1].nickname}",
                            "等总计${item.counts}人赞了我的${business}"
                        )
                    }
                    MessageItemBox(
                        avatar = item.users[0]?.avatar ?: "",
                        nickname = nickname,
                        actionText = actionText,
                        title = item.item.title,
                        sourceContent = "",
                        time = item.like_time,
                        onUserClick = {
                            viewModel.toUserPage(item)
                        },
                        onDetailClick = {
                            viewModel.toDetailPage(item)
                        },
                        onMessageClick = {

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