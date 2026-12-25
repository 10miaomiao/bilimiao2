package cn.a10miaomiao.bilimiao.compose.common.navigation

import cn.a10miaomiao.bilimiao.compose.pages.search.SearchResultPage
import cn.a10miaomiao.bilimiao.compose.pages.video.VideoDetailPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class BilibiliNavigationTest {

    @Test
    fun resolveSearchUrlWithTrailingSlashAndExtraParams() {
        val page = BilibiliNavigation.resolveUri(
            "bilibili://search/?keyword=BLACKSOULS &from=app_dynamic_tag_search& direct_return=true"
        )
        assertIs<SearchResultPage>(page)
        assertEquals("BLACKSOULS", page.keyword)
    }

    @Test
    fun resolveSearchUrlWithTrailingSlash() {
        val page = BilibiliNavigation.resolveUri("bilibili://search/?keyword=BLACKSOULS")
        assertIs<SearchResultPage>(page)
        assertEquals("BLACKSOULS", page.keyword)
    }

    @Test
    fun resolveSearchUrlWithoutSlash() {
        val page = BilibiliNavigation.resolveUri("bilibili://search?keyword=BLACKSOULS")
        assertIs<SearchResultPage>(page)
        assertEquals("BLACKSOULS", page.keyword)
    }

    @Test
    fun resolveSearchUrlDecodesKeyword() {
        val encoded = BilibiliNavigation.resolveUri(
            "bilibili://search/?keyword=%E5%93%94%E5%93%A9%20%E5%93%94%E5%93%A9&from=app_dynamic_tag_search"
        )
        assertIs<SearchResultPage>(encoded)
        assertEquals("哔哩 哔哩", encoded.keyword)
    }

    @Test
    fun resolveSearchUrlWithEmptyKeywordReturnsNull() {
        assertNull(BilibiliNavigation.resolveUri("bilibili://search/?from=app_dynamic_tag_search"))
        assertNull(BilibiliNavigation.resolveUri("bilibili://search/?keyword= "))
    }

    @Test
    fun resolveVideoUrlStillWorks() {
        val page = BilibiliNavigation.resolveUri("bilibili://video/BV1xx411c7mu")
        assertIs<VideoDetailPage>(page)
        assertEquals("BV1xx411c7mu", page.id)
    }
}
