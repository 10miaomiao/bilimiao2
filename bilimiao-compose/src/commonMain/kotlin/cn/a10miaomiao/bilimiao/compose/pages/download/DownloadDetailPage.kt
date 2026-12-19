package cn.a10miaomiao.bilimiao.compose.pages.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bilimiao.bilimiao_compose.generated.resources.Res
import bilimiao.bilimiao_compose.generated.resources.bili_default_placeholder_img_tv
import bilimiao.bilimiao_compose.generated.resources.bili_fail_placeholder_img_tv
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.download.DownloadManager
import cn.a10miaomiao.bilimiao.compose.common.download.createLocalPlayerSource
import cn.a10miaomiao.bilimiao.compose.common.download.entry.CurrentDownloadInfo
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import cn.a10miaomiao.bilimiao.compose.pages.bangumi.BangumiDetailPage
import cn.a10miaomiao.bilimiao.compose.pages.download.components.DownloadDetailItem
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage
import coil3.compose.AsyncImage
import com.a10miaomiao.bilimiao.comm.delegate.player.BasePlayerDelegate
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.painterResource
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

@Serializable
data class DownloadDetailPage(
    private val path: String,
) : ComposePage {

    @Composable
    override fun Content() {
        val viewModel: DownloadDetailPageViewModel = diViewModel { DownloadDetailPageViewModel(it) }
        DownloadDetailPageContent(path, viewModel)
    }

}

internal class DownloadDetailPageViewModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val downloadManager by instance<DownloadManager>()
    private val pageNavigation by instance<PageNavigation>()
    private val basePlayerDelegate by instance<BasePlayerDelegate>()

    val downloadInfo = MutableStateFlow<DownloadInfo?>(null)
    val downloadItems = MutableStateFlow(emptyList<DownloadItemInfo>())
    val curDownload = MutableStateFlow<CurrentDownloadInfo?>(null)

    fun loadDownloadDetail(
        dirPath: String,
    ) = viewModelScope.launch {
        _loadDownloadDetail(dirPath)
        if (downloadInfo.value == null) {
            GlobalToaster.show("缓存文件错误")
        }
        launch {
            downloadManager.downloadListVersion.collect {
                _loadDownloadDetail(dirPath)
            }
        }
        downloadManager.curDownload.collect {
            curDownload.value = it
        }
    }

    private fun _loadDownloadDetail(
        dirPath: String,
    ) {
        val list = downloadManager.readDownloadDirectory(dirPath)
        if (list.isEmpty()) {
            downloadInfo.value = null
            downloadItems.value = emptyList()
            return
        }
        val items = list
            .map { it.toDownloadItemInfo() }
            .sortedWith(downloadItemComparator)
            .toMutableList()
        val firstEntry = list[0]
        val firstItem = items[0]
        val isCompleted = items.all { it.is_completed }
        val totalBytes = items.sumOf { it.total_bytes }
        val downloadedBytes = items.sumOf { it.downloaded_bytes }
        val latestUpdate = items.maxOfOrNull { it.time_update_stamp } ?: 0L

        downloadInfo.value = DownloadInfo(
            dir_path = firstEntry.pageDirPath,
            media_type = firstEntry.entry.media_type,
            has_dash_audio = firstEntry.entry.has_dash_audio,
            is_completed = isCompleted,
            total_bytes = totalBytes,
            downloaded_bytes = downloadedBytes,
            title = firstEntry.entry.title,
            cover = firstEntry.entry.cover,
            cid = firstItem.cid,
            id = firstItem.id,
            type = firstItem.type,
            items = items,
            time_update_stamp = latestUpdate,
            bvid = firstEntry.entry.bvid,
        )
        downloadItems.value = items
    }

    fun itemClick(item: DownloadItemInfo) {
        if (item.is_completed) {
            basePlayerDelegate.openPlayer(
                createLocalPlayerSource(
                    entryDirPath = item.dir_path,
                    id = item.id.toString(),
                    title = item.title,
                    coverUrl = item.cover,
                )
            )
        } else {
            GlobalToaster.show("尚未下载完成，可点击右侧按钮继续下载")
        }
    }

    fun startClick(item: DownloadItemInfo) {
        downloadManager.startDownload(item.dir_path)
    }

    fun pauseClick(taskId: Long) {
        downloadManager.cancelDownload(taskId)
    }

    fun startNextPending() {
        val pending = downloadItems.value.firstOrNull { !it.is_completed } ?: return
        downloadManager.startDownload(pending.dir_path)
    }

    fun openOriginPage(info: DownloadInfo) {
        when (info.type) {
            DownloadType.BANGUMI -> {
                pageNavigation.navigate(BangumiDetailPage(id = info.id.toString()))
            }
            DownloadType.VIDEO -> {
                val targetId = info.bvid?.takeIf { it.isNotBlank() } ?: info.id.toString()
                pageNavigation.navigate(VideoDetailPage(id = targetId))
            }
        }
    }

    fun deleteDownload(
        item: DownloadItemInfo,
        dirPath: String,
    ) {
        val info = downloadInfo.value ?: return
        val currentTask = curDownload.value
        if (currentTask != null && currentTask.id == item.cid && currentTask.parentId == info.id.toString()) {
            downloadManager.cancelDownload(currentTask.taskId)
        }
        downloadManager.deleteDownload(info.dir_path, item.dir_path)
        GlobalToaster.show("已删除：${info.title} - ${item.title}")
        _loadDownloadDetail(dirPath)
        if (downloadInfo.value == null) {
            pageNavigation.popBackStack()
        }
    }

    fun deleteAll() {
        val info = downloadInfo.value ?: return
        val currentTask = curDownload.value
        if (currentTask != null && currentTask.parentId == info.id.toString()) {
            downloadManager.cancelDownload(currentTask.taskId)
        }
        downloadItems.value.forEach { item ->
            downloadManager.deleteDownload(info.dir_path, item.dir_path)
        }
        GlobalToaster.show("已删除合集：${info.title}")
        pageNavigation.popBackStack()
    }
}

@Composable
internal fun DownloadDetailPageContent(
    dirPath: String,
    viewModel: DownloadDetailPageViewModel,
) {
    PageConfig(
        title = "下载详情"
    )

    val windowInsets = localContentInsets()

    val downloadInfo by viewModel.downloadInfo.collectAsState()
    val downloadItems by viewModel.downloadItems.collectAsState()
    val curDownload by viewModel.curDownload.collectAsState()

    var isReverseOrder by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<DownloadItemInfo?>(null) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }

    val displayItems = remember(downloadItems, isReverseOrder) {
        if (isReverseOrder) downloadItems.asReversed() else downloadItems
    }

    LaunchedEffect(viewModel, dirPath) {
        viewModel.loadDownloadDetail(dirPath)
    }

    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text(text = "删除下载") },
            text = { Text(text = "确定要删除「${item.title}」的本地缓存吗？此操作无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDownload(item, dirPath)
                        pendingDeleteItem = null
                    }
                ) {
                    Text(
                        text = "删除",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showDeleteAllDialog) {
        val title = downloadInfo?.title ?: ""
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(text = "删除合集") },
            text = {
                Text(text = "确定要删除「$title」的全部 ${downloadItems.size} 个本地缓存吗？此操作无法撤销。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllDialog = false
                        viewModel.deleteAll()
                    }
                ) {
                    Text(
                        text = "删除",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = windowInsets.leftDp.dp, end = windowInsets.rightDp.dp)
    ) {
        item(key = "top_inset") {
            Spacer(modifier = Modifier.height(windowInsets.topDp.dp))
        }
        downloadInfo?.let { info ->
            item(key = "detail_header") {
                DownloadDetailHeader(
                    info = info,
                    curDownload = curDownload,
                    onOpenOriginClick = { viewModel.openOriginPage(info) },
                    onStartOrPauseClick = {
                        val activeTask = curDownload?.takeIf {
                            it.parentId == info.id.toString() && it.status in 100 until 200
                        }
                        if (activeTask != null) {
                            viewModel.pauseClick(activeTask.taskId)
                        } else {
                            viewModel.startNextPending()
                        }
                    },
                    onDeleteAllClick = { showDeleteAllDialog = true },
                )
            }
        }
        if (downloadItems.isNotEmpty()) {
            item(key = "section_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (downloadInfo?.type == DownloadType.BANGUMI) {
                            "分集列表 (${downloadItems.size})"
                        } else {
                            "分P列表 (${downloadItems.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (downloadItems.size > 1) {
                        TextButton(
                            onClick = { isReverseOrder = !isReverseOrder },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isReverseOrder) "倒序" else "正序",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
        items(
            items = displayItems,
            key = { it.dir_path },
        ) { item ->
            DownloadDetailItem(
                curDownload = curDownload,
                item = item,
                onClick = {
                    viewModel.itemClick(item)
                },
                onStartClick = {
                    viewModel.startClick(item)
                },
                onPauseClick = {
                    viewModel.pauseClick(it)
                },
                onDeleteClick = {
                    pendingDeleteItem = item
                }
            )
        }
        item(key = "bottom_inset") {
            Spacer(modifier = Modifier.height(windowInsets.bottom))
        }
    }
}

@Composable
private fun DownloadDetailHeader(
    info: DownloadInfo,
    curDownload: CurrentDownloadInfo?,
    onOpenOriginClick: () -> Unit,
    onStartOrPauseClick: () -> Unit,
    onDeleteAllClick: () -> Unit,
) {
    val isActiveDownloading = !info.is_completed &&
        curDownload?.parentId == info.id.toString() &&
        curDownload.status in 100 until 200
    val sizeText = formatFileSize(info.total_bytes)
    val summaryText = listOf(
        "已完成 ${info.completedCount}/${info.items.size}",
        sizeText,
    ).filter { it.isNotBlank() }.joinToString(" • ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 128.dp, height = 72.dp)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    AsyncImage(
                        model = UrlUtil.autoHttps(info.cover) + "@672w_378h_1c_",
                        contentScale = ContentScale.Crop,
                        contentDescription = null,
                        placeholder = painterResource(Res.drawable.bili_default_placeholder_img_tv),
                        error = painterResource(Res.drawable.bili_fail_placeholder_img_tv),
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = if (info.type == DownloadType.BANGUMI) "番剧" else "视频",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = info.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!info.is_completed) {
                        val progressValue = if (isActiveDownloading) {
                            (curDownload?.rate ?: info.progress).coerceIn(0f, 1f)
                        } else {
                            info.progress
                        }
                        LinearProgressIndicator(
                            progress = { progressValue },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onOpenOriginClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (info.type == DownloadType.BANGUMI) "原番剧" else "原视频",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (!info.is_completed) {
                    FilledTonalButton(
                        onClick = onStartOrPauseClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Icon(
                            imageVector = if (isActiveDownloading) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isActiveDownloading) "暂停" else "继续下载",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(
                    onClick = onDeleteAllClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "删除合集",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
