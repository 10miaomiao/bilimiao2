package cn.a10miaomiao.bilimiao.compose.pages.download

enum class DownloadType {
    VIDEO,
    BANGUMI
}

data class DownloadInfo(
    val dir_path: String,
    val media_type: Int,
    val has_dash_audio: Boolean,
    var is_completed: Boolean,
    val total_bytes: Long,
    val downloaded_bytes: Long,
    val title: String,
    val cover: String,
    val id: Long,
    val cid: Long,
    val type: DownloadType,
    val items: MutableList<DownloadItemInfo>,
    val time_update_stamp: Long = 0L,
    val bvid: String? = null,
) {
    val completedCount: Int
        get() = items.count { it.is_completed }

    val progress: Float
        get() = if (total_bytes > 0L) {
            (downloaded_bytes.toFloat() / total_bytes.toFloat()).coerceIn(0f, 1f)
        } else if (items.isNotEmpty()) {
            completedCount.toFloat() / items.size.toFloat()
        } else {
            0f
        }
}

data class DownloadItemInfo(
    val dir_path: String,
    val media_type: Int,
    val has_dash_audio: Boolean,
    val is_completed: Boolean,
    val total_bytes: Long,
    val downloaded_bytes: Long,
    val title: String,
    val cover: String,
    val id: Long,
    val type: DownloadType,
    val index_title: String,
    val cid: Long,
    val epid: Long,
    val page: Int = 0,
    val sort_index: Int = 0,
    val index: String = "",
    val quality_description: String = "",
    val total_time_milli: Long = 0L,
    val danmaku_count: Int = 0,
    val time_update_stamp: Long = 0L,
)