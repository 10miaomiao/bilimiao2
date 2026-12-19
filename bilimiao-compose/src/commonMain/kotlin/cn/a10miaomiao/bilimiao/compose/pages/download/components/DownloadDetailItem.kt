package cn.a10miaomiao.bilimiao.compose.pages.download.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import bilimiao.bilimiao_compose.generated.resources.Res
import bilimiao.bilimiao_compose.generated.resources.bili_default_placeholder_img_tv
import bilimiao.bilimiao_compose.generated.resources.bili_fail_placeholder_img_tv
import cn.a10miaomiao.bilimiao.compose.common.download.entry.CurrentDownloadInfo
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadItemInfo
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadType
import cn.a10miaomiao.bilimiao.compose.pages.download.formatDuration
import cn.a10miaomiao.bilimiao.compose.pages.download.formatFileSize
import coil3.compose.AsyncImage
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import org.jetbrains.compose.resources.painterResource

@Composable
fun DownloadDetailItem(
    curDownload: CurrentDownloadInfo?,
    item: DownloadItemInfo,
    onClick: () -> Unit,
    onStartClick: () -> Unit,
    onPauseClick: (taskId: Long) -> Unit,
    onDeleteClick: () -> Unit,
) {
    var expandedMoreMenu by remember { mutableStateOf(false) }

    val isCurrent = !item.is_completed && item.cid == curDownload?.id
    val isDownloading = isCurrent && (curDownload?.status ?: 0) in 100 until 200
    val isFailed = isCurrent && (curDownload?.status ?: 0) < 0
    val isPreparing = isCurrent && (
        curDownload?.status == CurrentDownloadInfo.STATUS_GET_DANMAKU ||
            curDownload?.status == CurrentDownloadInfo.STATUS_GET_PLAYURL
        )

    val statusText = when {
        item.is_completed -> "已完成"
        isCurrent -> curDownload?.statusText ?: "下载中"
        else -> "暂停中"
    }
    val statusColor = when {
        item.is_completed -> MaterialTheme.colorScheme.primary
        isFailed -> MaterialTheme.colorScheme.error
        isCurrent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }

    val durationText = formatDuration(item.total_time_milli)
    val sizeText = if (isCurrent && (curDownload?.size ?: 0L) > 0L) {
        "${formatFileSize(curDownload.progress)} / ${formatFileSize(curDownload.size)}"
    } else {
        formatFileSize(item.total_bytes)
    }
    val metaText = listOf(item.quality_description, sizeText)
        .filter { it.isNotBlank() }
        .joinToString(" • ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 96.dp, height = 54.dp)
                        .clip(RoundedCornerShape(6.dp))
                ) {
                    AsyncImage(
                        model = UrlUtil.autoHttps(item.cover) + "@672w_378h_1c_",
                        contentScale = ContentScale.Crop,
                        contentDescription = null,
                        placeholder = painterResource(Res.drawable.bili_default_placeholder_img_tv),
                        error = painterResource(Res.drawable.bili_fail_placeholder_img_tv),
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.type == DownloadType.VIDEO && item.page > 0) {
                        Text(
                            text = "P${item.page}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(3.dp)
                                .background(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    if (durationText.isNotBlank()) {
                        Text(
                            text = durationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .background(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp, end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (metaText.isNotBlank()) {
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!item.is_completed) {
                    if (isDownloading) {
                        IconButton(
                            onClick = { curDownload?.let { onPauseClick(it.taskId) } },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "暂停下载",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onStartClick,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "继续下载",
                                tint = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { expandedMoreMenu = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(
                        expanded = expandedMoreMenu,
                        onDismissRequest = { expandedMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            onClick = {
                                expandedMoreMenu = false
                                onDeleteClick()
                            },
                            text = {
                                Text(
                                    text = "删除下载",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        )
                    }
                }
            }

            if (!item.is_completed) {
                val indicatorColor = when {
                    isFailed -> MaterialTheme.colorScheme.error
                    isCurrent -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                }
                if (isPreparing && (curDownload?.rate ?: 0f) <= 0f) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = indicatorColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                } else {
                    val progressValue = if (isCurrent) {
                        (curDownload?.rate ?: 0f).coerceIn(0f, 1f)
                    } else if (item.total_bytes > 0L) {
                        (item.downloaded_bytes.toFloat() / item.total_bytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progressValue },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = indicatorColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
        }
    }
}
