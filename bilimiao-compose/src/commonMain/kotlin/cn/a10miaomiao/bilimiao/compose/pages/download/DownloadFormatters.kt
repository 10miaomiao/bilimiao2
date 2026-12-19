package cn.a10miaomiao.bilimiao.compose.pages.download

import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import kotlin.math.floor

/**
 * 将底层下载条目安全转换为 UI 使用的 [DownloadItemInfo]。
 */
internal fun BiliDownloadEntryAndPathInfo.toDownloadItemInfo(): DownloadItemInfo {
    val biliEntry = entry
    val pageData = biliEntry.page_data
    val ep = biliEntry.ep
    val source = biliEntry.source
    val updateStamp = maxOf(biliEntry.time_update_stamp, biliEntry.time_create_stamp)

    if (ep != null && source != null) {
        val seasonId = biliEntry.season_id?.toLongOrNull() ?: ep.av_id
        val formattedTitle = formatBangumiTitle(ep.index, ep.index_title)
        return DownloadItemInfo(
            dir_path = entryDirPath,
            media_type = biliEntry.media_type,
            has_dash_audio = biliEntry.has_dash_audio,
            is_completed = biliEntry.is_completed,
            total_bytes = biliEntry.total_bytes,
            downloaded_bytes = biliEntry.downloaded_bytes,
            title = formattedTitle,
            cover = ep.cover.ifBlank { biliEntry.cover },
            id = seasonId,
            type = DownloadType.BANGUMI,
            index_title = ep.index_title,
            cid = source.cid,
            epid = ep.episode_id,
            page = ep.page,
            sort_index = ep.sort_index,
            index = ep.index,
            quality_description = biliEntry.quality_pithy_description,
            total_time_milli = biliEntry.total_time_milli,
            danmaku_count = biliEntry.danmaku_count,
            time_update_stamp = updateStamp,
        )
    }

    val avid = biliEntry.avid ?: 0L
    return DownloadItemInfo(
        dir_path = entryDirPath,
        media_type = biliEntry.media_type,
        has_dash_audio = biliEntry.has_dash_audio,
        is_completed = biliEntry.is_completed,
        total_bytes = biliEntry.total_bytes,
        downloaded_bytes = biliEntry.downloaded_bytes,
        title = pageData?.part?.takeIf { it.isNotBlank() } ?: biliEntry.title,
        cover = biliEntry.cover,
        id = avid,
        type = DownloadType.VIDEO,
        index_title = pageData?.download_title ?: "",
        cid = pageData?.cid ?: 0L,
        epid = 0L,
        page = pageData?.page ?: 0,
        sort_index = 0,
        index = "",
        quality_description = biliEntry.quality_pithy_description,
        total_time_milli = biliEntry.total_time_milli,
        danmaku_count = biliEntry.danmaku_count,
        time_update_stamp = updateStamp,
    )
}

/**
 * 统一格式化番剧分集标题，避免 "1第一话" 粘连。
 */
internal fun formatBangumiTitle(index: String, indexTitle: String): String {
    val idx = index.trim()
    val title = indexTitle.trim()
    val idxLabel = when {
        idx.isBlank() -> ""
        idx.all { it.isDigit() || it == '.' } -> "第${idx}话"
        else -> idx
    }
    return when {
        idxLabel.isNotBlank() && title.isNotBlank() -> "$idxLabel $title"
        idxLabel.isNotBlank() -> idxLabel
        title.isNotBlank() -> title
        else -> "未知剧集"
    }
}

/**
 * 统一下载分P/分集正序比较器。
 */
internal val downloadItemComparator: Comparator<DownloadItemInfo> = Comparator { a, b ->
    compareDownloadItem(a, b)
}

internal fun compareDownloadItem(a: DownloadItemInfo, b: DownloadItemInfo): Int {
    if (a.type == DownloadType.VIDEO && b.type == DownloadType.VIDEO) {
        val pageCmp = a.page.compareTo(b.page)
        if (pageCmp != 0) return pageCmp
        return a.cid.compareTo(b.cid)
    }

    if (a.type == DownloadType.BANGUMI && b.type == DownloadType.BANGUMI) {
        if (a.sort_index > 0 && b.sort_index > 0 && a.sort_index != b.sort_index) {
            return a.sort_index.compareTo(b.sort_index)
        }
        if (a.page > 0 && b.page > 0 && a.page != b.page) {
            return a.page.compareTo(b.page)
        }
        val indexCmp = compareNaturalIndex(a.index, b.index)
        if (indexCmp != 0) return indexCmp
        return a.epid.compareTo(b.epid)
    }

    return a.cid.compareTo(b.cid)
}

/**
 * 自然序比较番剧集号（如 "1" < "2" < "10" < "12.5" < "PV" < "SP1" < "SP2"）。
 */
internal fun compareNaturalIndex(a: String, b: String): Int {
    val sa = a.trim()
    val sb = b.trim()
    if (sa == sb) return 0

    val numA = sa.toDoubleOrNull()
    val numB = sb.toDoubleOrNull()
    if (numA != null && numB != null) {
        return numA.compareTo(numB)
    }
    if (numA != null) return -1
    if (numB != null) return 1

    var i = 0
    var j = 0
    while (i < sa.length && j < sb.length) {
        val ca = sa[i]
        val cb = sb[j]
        if (ca.isDigit() && cb.isDigit()) {
            var iEnd = i
            while (iEnd < sa.length && sa[iEnd].isDigit()) iEnd++
            var jEnd = j
            while (jEnd < sb.length && sb[jEnd].isDigit()) jEnd++
            val partA = sa.substring(i, iEnd).trimStart('0')
            val partB = sb.substring(j, jEnd).trimStart('0')
            if (partA.length != partB.length) {
                return partA.length.compareTo(partB.length)
            }
            val numStrCmp = partA.compareTo(partB)
            if (numStrCmp != 0) return numStrCmp
            i = iEnd
            j = jEnd
        } else {
            val charCmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (charCmp != 0) return charCmp
            i++
            j++
        }
    }
    return sa.length.compareTo(sb.length)
}

/**
 * 格式化文件大小（跨平台，不依赖 JVM String.format）。
 */
internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> "${(bytes / gb).formatDecimal(2)} GB"
        bytes >= mb -> "${(bytes / mb).formatDecimal(1)} MB"
        bytes >= kb -> "${(bytes / kb).formatDecimal(0)} KB"
        else -> "$bytes B"
    }
}

/**
 * 格式化毫秒时长为 `mm:ss` 或 `hh:mm:ss`。
 */
internal fun formatDuration(millis: Long): String {
    if (millis <= 0L) return ""
    val totalSeconds = millis / 1000L
    val seconds = totalSeconds % 60L
    val minutes = (totalSeconds / 60L) % 60L
    val hours = totalSeconds / 3600L
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}

private fun Double.formatDecimal(decimals: Int): String {
    if (decimals <= 0) return floor(this + 0.5).toLong().toString()
    var factor = 1.0
    repeat(decimals) { factor *= 10.0 }
    val rounded = floor(this * factor + 0.5) / factor
    val str = rounded.toString()
    val dotIndex = str.indexOf('.')
    return if (dotIndex < 0) {
        str + "." + "0".repeat(decimals)
    } else {
        val decimalsPresent = str.length - dotIndex - 1
        if (decimalsPresent >= decimals) {
            str.substring(0, dotIndex + decimals + 1)
        } else {
            str + "0".repeat(decimals - decimalsPresent)
        }
    }
}
