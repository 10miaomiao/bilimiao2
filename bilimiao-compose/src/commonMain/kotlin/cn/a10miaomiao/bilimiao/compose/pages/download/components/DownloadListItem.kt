package cn.a10miaomiao.bilimiao.compose.pages.download.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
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
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadInfo
import cn.a10miaomiao.bilimiao.compose.pages.download.DownloadType
import cn.a10miaomiao.bilimiao.compose.pages.download.formatFileSize
import coil3.compose.AsyncImage
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun DownloadListItem(
    curDownload: CurrentDownloadInfo?,
    item: DownloadInfo,
    onClick: () -> Unit,
    onOpenOriginClick: (() -> Unit)? = null,
    onDeleteClick: (() -> Unit)? = null,
) {
    val isActive = !item.is_completed && item.id.toString() == curDownload?.parentId
    val isFailed = isActive && (curDownload?.status ?: 0) < 0
    val isPreparing = isActive && (
        curDownload?.status == CurrentDownloadInfo.STATUS_GET_DANMAKU ||
            curDownload?.status == CurrentDownloadInfo.STATUS_GET_PLAYURL
        )
    var expandedMoreMenu by remember { mutableStateOf(false) }

    val statusText = when {
        item.is_completed -> "已完成"
        isActive -> curDownload?.statusText ?: "下载中"
        else -> "暂停中"
    }
    val statusColor = when {
        item.is_completed -> MaterialTheme.colorScheme.primary
        isFailed -> MaterialTheme.colorScheme.error
        isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val sizeText = formatFileSize(item.total_bytes)
    val countText = if (item.items.size > 1) {
        if (item.is_completed) {
            "共${item.items.size}P"
        } else {
            "${item.completedCount}/${item.items.size} 已完成"
        }
    } else {
        if (item.type == DownloadType.BANGUMI) "番剧" else "视频"
    }
    val metaText = listOf(countText, sizeText).filter { it.isNotBlank() }.joinToString(" • ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 128.dp, height = 72.dp)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    AsyncImage(
                        model = UrlUtil.autoHttps(item.cover) + "@672w_378h_1c_",
                        contentScale = ContentScale.Crop,
                        contentDescription = null,
                        placeholder = painterResource(Res.drawable.bili_default_placeholder_img_tv),
                        error = painterResource(Res.drawable.bili_fail_placeholder_img_tv),
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.type == DownloadType.BANGUMI) {
                        Text(
                            text = "番剧",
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
                    if (item.items.size > 1) {
                        Text(
                            text = "${item.items.size}P",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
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
                        .height(72.dp)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (onOpenOriginClick != null || onDeleteClick != null) {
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
                            if (onOpenOriginClick != null) {
                                DropdownMenuItem(
                                    text = { Text(if (item.type == DownloadType.BANGUMI) "打开番剧详情" else "打开视频详情") },
                                    onClick = {
                                        expandedMoreMenu = false
                                        onOpenOriginClick()
                                    }
                                )
                            }
                            if (onDeleteClick != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "删除合集",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        expandedMoreMenu = false
                                        onDeleteClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (!item.is_completed) {
                val indicatorColor = when {
                    isFailed -> MaterialTheme.colorScheme.error
                    isActive -> MaterialTheme.colorScheme.primary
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
                    val progressValue = if (isActive) {
                        (curDownload?.rate ?: 0f).coerceIn(0f, 1f)
                    } else {
                        item.progress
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

@Preview
@Composable
fun DownloadListItemPreview() {
    DownloadListItem(
        null,
        DownloadInfo(
            dir_path = "",
            media_type = 1,
            has_dash_audio = true,
            is_completed = true,
            total_bytes = 128_000_000L,
            downloaded_bytes = 128_000_000L,
            title = "示例视频标题",
            cover = "",
            id = 0L,
            cid = 0L,
            type = DownloadType.VIDEO,
            items = mutableListOf(),
        ),
        onClick = {},
    )
}
