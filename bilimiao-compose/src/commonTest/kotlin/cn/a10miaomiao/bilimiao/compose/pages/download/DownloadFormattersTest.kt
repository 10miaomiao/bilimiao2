package cn.a10miaomiao.bilimiao.compose.pages.download

import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadFormattersTest {

    private fun videoItem(page: Int, cid: Long, title: String = "P$page") = DownloadItemInfo(
        dir_path = "/video/$cid",
        media_type = 1,
        has_dash_audio = true,
        is_completed = true,
        total_bytes = 100L,
        downloaded_bytes = 100L,
        title = title,
        cover = "",
        id = 1L,
        type = DownloadType.VIDEO,
        index_title = "",
        cid = cid,
        epid = 0L,
        page = page,
    )

    private fun bangumiItem(
        index: String,
        sortIndex: Int = 0,
        page: Int = 0,
        epid: Long = 1L,
    ) = DownloadItemInfo(
        dir_path = "/ep/$epid",
        media_type = 2,
        has_dash_audio = true,
        is_completed = true,
        total_bytes = 100L,
        downloaded_bytes = 100L,
        title = index,
        cover = "",
        id = 10L,
        type = DownloadType.BANGUMI,
        index_title = "",
        cid = epid,
        epid = epid,
        page = page,
        sort_index = sortIndex,
        index = index,
    )

    @Test
    fun sortVideoPagesByPageNumber() {
        val shuffled = listOf(videoItem(10, 100), videoItem(2, 200), videoItem(1, 300), videoItem(3, 150))
        val sorted = shuffled.sortedWith(downloadItemComparator)
        assertEquals(listOf(1, 2, 3, 10), sorted.map { it.page })
    }

    @Test
    fun sortBangumiBySortIndexFirst() {
        val shuffled = listOf(
            bangumiItem("1", sortIndex = 3, page = 1, epid = 1),
            bangumiItem("2", sortIndex = 1, page = 2, epid = 2),
            bangumiItem("PV", sortIndex = 2, page = 3, epid = 3),
        )
        val sorted = shuffled.sortedWith(downloadItemComparator)
        assertEquals(listOf("2", "PV", "1"), sorted.map { it.index })
    }

    @Test
    fun sortBangumiByNaturalIndexFallback() {
        val shuffled = listOf(
            bangumiItem("SP10", epid = 1),
            bangumiItem("10", epid = 2),
            bangumiItem("2", epid = 3),
            bangumiItem("SP2", epid = 4),
            bangumiItem("12.5", epid = 5),
            bangumiItem("PV", epid = 6),
            bangumiItem("1", epid = 7),
        )
        val sorted = shuffled.sortedWith(downloadItemComparator)
        assertEquals(listOf("1", "2", "10", "12.5", "PV", "SP2", "SP10"), sorted.map { it.index })
    }

    @Test
    fun formatBangumiTitleAvoidsConcatenation() {
        assertEquals("第1话 相遇", formatBangumiTitle("1", "相遇"))
        assertEquals("第12.5话 总集篇", formatBangumiTitle("12.5", "总集篇"))
        assertEquals("PV1 先导预告", formatBangumiTitle("PV1", "先导预告"))
        assertEquals("第3话", formatBangumiTitle("3", ""))
    }

    @Test
    fun formatFileSizeAndDuration() {
        assertEquals("500 B", formatFileSize(500))
        assertEquals("10 KB", formatFileSize(10 * 1024))
        assertEquals("12.5 MB", formatFileSize((12.5 * 1024 * 1024).toLong()))
        assertEquals("1.25 GB", formatFileSize((1.25 * 1024 * 1024 * 1024).toLong()))
        assertEquals("03:45", formatDuration(225_000))
        assertEquals("1:05:09", formatDuration(3_909_000))
    }
}
