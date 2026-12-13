package cn.a10miaomiao.bilimiao.compose.common.foundation

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock

@Composable
fun combinedTabDoubleClick(
    pagerState: PagerState,
    onDoubleClick: (Int) -> Unit,
): (Int) -> Unit {
    val scope = rememberCoroutineScope()
    val lastClickTime = remember { arrayOf(0L) }
    fun tabClick(index: Int) {
        if (pagerState.currentPage == index) {
            val nowTime = Clock.System.now().toEpochMilliseconds()
            if (nowTime - lastClickTime[0] < 2000L) {
                lastClickTime[0] = 0L
                onDoubleClick(index)
            } else {
                lastClickTime[0] = nowTime
            }
        } else {
            scope.launch {
                pagerState.animateScrollToPage(index)
            }
        }
    }
    return ::tabClick
}