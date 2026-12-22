package cn.a10miaomiao.bilimiao.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.runtime.DisposableEffect
import cn.a10miaomiao.bilimiao.compose.common.BackHandler
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser as ComposePathParser
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.animateFloatAsState
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.addPaddingValues
import cn.a10miaomiao.bilimiao.compose.common.foundation.ScaleIndication
import cn.a10miaomiao.bilimiao.compose.components.miao.MiaoCard
import cn.a10miaomiao.bilimiao.compose.components.start.StartLibraryCard
import cn.a10miaomiao.bilimiao.compose.components.start.StartPlayerCard
import cn.a10miaomiao.bilimiao.compose.components.start.StartSearchCard
import cn.a10miaomiao.bilimiao.compose.components.start.StartUserCard
import cn.a10miaomiao.bilimiao.compose.pages.auth.LoginPage
import cn.a10miaomiao.bilimiao.compose.pages.bangumi.BangumiDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadListPage
import cn.a10miaomiao.bilimiao.compose.pages.lyric.LyricPage
import cn.a10miaomiao.bilimiao.compose.pages.message.MessagePage
import cn.a10miaomiao.bilimiao.compose.pages.mine.HistoryPage
import cn.a10miaomiao.bilimiao.compose.pages.mine.MyBangumiPage
import cn.a10miaomiao.bilimiao.compose.pages.mine.MyFollowPage
import cn.a10miaomiao.bilimiao.compose.pages.mine.WatchLaterPage
import cn.a10miaomiao.bilimiao.compose.pages.playlist.PlayListPage
import cn.a10miaomiao.bilimiao.compose.pages.setting.AutoStopTimerPage
import cn.a10miaomiao.bilimiao.compose.pages.setting.SettingPage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserBangumiPage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserFavouritePage
import cn.a10miaomiao.bilimiao.compose.pages.user.UserSpacePage
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.web.WebPage
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.entity.user.UserInfo
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import com.a10miaomiao.bilimiao.comm.store.UserStore
import com.a10miaomiao.bilimiao.comm.utils.NumberUtil
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.kodein.di.compose.rememberInstance
import cn.a10miaomiao.bilimiao.compose.common.localPageNavigation
import cn.a10miaomiao.bilimiao.compose.common.navigation.BilibiliNavigation
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeGestures
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.GenericShape
import cn.a10miaomiao.bilimiao.compose.common.foundation.add
import cn.a10miaomiao.bilimiao.compose.components.miao.MiaoOutlinedCard
import cn.a10miaomiao.bilimiao.compose.pages.search.SearchResultPage

@Composable
fun StartViewContent(
    modifier: Modifier = Modifier,
    startTopHeight: Dp = 200.dp,
    openSearch: () -> Unit,
    closeDrawer: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    StartIndexList(
        modifier = modifier,
        listState = listState,
        startTopHeight = startTopHeight,
        openSearch = openSearch,
        closeDrawer = closeDrawer,
    )
}

@Composable
private fun StartIndexList(
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    startTopHeight: Dp = 200.dp,
    openSearch: () -> Unit,
    closeDrawer: () -> Unit = {},
) {
    val userStore by rememberInstance<UserStore>()
    val userState by userStore.stateFlow.collectAsState()
    val playerStore by rememberInstance<PlayerStore>()
    val playerState by playerStore.stateFlow.collectAsState()
    val autoStopDuration by playerStore.autoStopDurationFlow.collectAsState()
    val autoStopRemaining by playerStore.autoStopRemainingFlow.collectAsState()
    val playerDelegate by rememberInstance<BasePlayerDelegate>()
    val pageNavigation = localPageNavigation()

    var showScannerDownloadDialog by remember { mutableStateOf(false) }
    var showScannerResultTips by remember { mutableStateOf("") }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = WindowInsets
            .safeDrawing
            .asPaddingValues()
            .add(PaddingValues(10.dp)),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .padding(top = startTopHeight)
                    .fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .size(80.dp, 8.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            color = Color.White.copy(alpha = 0.8f)
                        ),
                )
            }
        }
        item {
            AnimatedVisibility(
                visible = playerState.title.isNotEmpty(),
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .fillMaxWidth()
            ) {
                StartPlayerCard(
                    aid = playerState.aid,
                    title = playerState.title,
                    cover = playerState.cover,
                    autoStopDuration = autoStopDuration,
                    autoStopRemaining = autoStopRemaining,
                    onClick = {
                        if (playerState.type === "video") {
                            pageNavigation.navigate(
                                VideoDetailPage(
                                    id = playerState.aid,
                                )
                            )
                        } else if (playerState.type === "bangumi") {
                            pageNavigation.navigate(
                                BangumiDetailPage(
                                    id = playerState.sid,
                                    epId = playerState.epid,
                                )
                            )
                        }
                        closeDrawer()
                    },
                    onLyricClick = {
                        pageNavigation.navigate(LyricPage())
                        closeDrawer()
                    },
                    onPlayListClick = {
                        pageNavigation.navigate(PlayListPage())
                        closeDrawer()
                    },
                    onAutoStopTimerClick = {
                        pageNavigation.navigate(AutoStopTimerPage())
                        closeDrawer()
                    },
                    onCloseClick = playerDelegate::closePlayer,
                )
            }
        }

        item {
            StartUserCard(
                userInfo = userState.info,
                onUserClick = {
                    val userInfo = userState.info
                    if (userInfo != null) {
                        pageNavigation.navigate(UserSpacePage(
                            id = userInfo.mid.toString(),
                        ))
                    } else {
                        pageNavigation.navigate(LoginPage())
                    }
                    closeDrawer()
                },
                onUserDynamicClick = {
                    val userInfo = userState.info
                    if (userInfo != null) {
                        pageNavigation.navigate(UserSpacePage(
                            id = userInfo.mid.toString(),
                        ))
                    }
                    closeDrawer()
                },
                onUserFollowerClick = {
                    pageNavigation.navigate(WebPage(
                        url = "https://space.bilibili.com/h5/follow?type=fans",
                    ))
                    closeDrawer()
                },
                onUserFollowingClick = {
                    pageNavigation.navigate(MyFollowPage())
                    closeDrawer()
                },
                onMessageClick = {
                    pageNavigation.navigate(MessagePage())
                    closeDrawer()
                }
            )
        }
        item {
            StartSearchCard(
                onClick = {
                    openSearch()
                },
                onScannerClick = {
                    pageNavigation.openScanner { result ->
                        if (result.startsWith("https://")
                            || result.startsWith("http://")
                            || result.startsWith("bilimiao:")
                            || result.startsWith("bilibili://")) {
                            BilibiliNavigation.navigationTo(pageNavigation,result)
                        } else {
                            showScannerResultTips = result
                        }
                    }.let {
                        if (!it) {
                            // 打开失败
                            showScannerDownloadDialog = true
                        } else {
                            closeDrawer()
                        }
                    }
                },
            )
        }
        item {
            StartLibraryCard(
                userId = userState.info?.mid,
                navigateTo = {
                    pageNavigation.navigate(it)
                    closeDrawer()
                },
            )
        }
        item {
            StartFooterCard(
                onDownloadClick = {
                    pageNavigation.navigate(DownloadListPage())
                    closeDrawer()
                },
                onSettingClick = {
                    pageNavigation.navigate(SettingPage())
                    closeDrawer()
                },
            )
        }
    }

    if (showScannerDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showScannerDownloadDialog = false },
            title = { Text(text = "未安装扫码插件") },
            text = {
                Text(text = "请前往Github/Gitee下载并安装bilimiao扫码器插件")
            },
            confirmButton = {
                Row() {
                    TextButton(
                        onClick = {
                            BilibiliNavigation.navigationTo(pageNavigation,"https://github.com/10miaomiao/bilimiao_scanner/releases")
                            showScannerDownloadDialog = false
                        },
                    ) {
                        Text("前往GitHub下载")
                    }
                    TextButton(
                        onClick = {
                            BilibiliNavigation.navigationTo(pageNavigation,"https://gitee.com/10miaomiao/bilimiao_scanner/releases")
                            showScannerDownloadDialog = false
                        },
                    ) {
                        Text("前往Gitee下载")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showScannerDownloadDialog = false
                    },
                ) {
                    Text("取消")
                }
            }
        )
    }
    if (showScannerResultTips.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showScannerResultTips = "" },
            title = { Text(text = "扫码结果") },
            text = {
                Text(text = showScannerResultTips)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pageNavigation.navigate(
                            SearchResultPage(
                                keyword = showScannerResultTips,
                            )
                        )
                        showScannerResultTips = ""
                        closeDrawer()
                    },
                ) {
                    Text("前往搜索")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showScannerResultTips = ""
                    },
                ) {
                    Text("取消")
                }
            }
        )
    }

}


@Composable
private fun StartFooterCard(
    onDownloadClick: () -> Unit,
    onSettingClick: () -> Unit
) {
    MiaoOutlinedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onDownloadClick)
                    .padding(vertical = 10.dp),
                text = "视频下载",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            VerticalDivider(
                modifier = Modifier
                    .height(20.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
            )
            Text(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onSettingClick)
                    .padding(vertical = 10.dp),
                text = "设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}
