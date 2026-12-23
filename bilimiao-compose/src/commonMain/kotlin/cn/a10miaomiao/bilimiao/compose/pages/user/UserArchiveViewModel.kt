package cn.a10miaomiao.bilimiao.compose.pages.user

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.a10miaomiao.bilimiao.compose.common.entity.PageData
import cn.a10miaomiao.bilimiao.compose.common.entity.PaginationState
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigation
import com.a10miaomiao.bilimiao.comm.entity.ResponseData
import com.a10miaomiao.bilimiao.comm.entity.archive.ArchiveCursorInfo
import com.a10miaomiao.bilimiao.comm.entity.archive.ArchiveInfo
import com.a10miaomiao.bilimiao.comm.entity.archive.SeriesInfo
import com.a10miaomiao.bilimiao.comm.entity.archive.SeriesListInfo
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.json
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

class UserArchiveViewModel(
    override val di: DI,
    private val vmid: String,
) : ViewModel(), DIAware {

    private val pageNavigation by instance<PageNavigation>()

    val rankOrder = MutableStateFlow("pubdate")

    val pagination = PaginationState<String, ArchiveInfo>(
        scope = viewModelScope,
        initialPageKey = "",
    ) { aid ->
        val res = BiliApiService.userApi
            .upperVideoList(
                vmid = vmid,
                order = rankOrder.value,
                aid = aid,
                pageSize = 20,
            )
            .awaitCall()
            .json<ResponseData<ArchiveCursorInfo>>()
        if (res.code != 0) {
            GlobalToaster.show(res.message)
            throw RuntimeException(res.message)
        }
        val data = res.requireData()
        val items: List<ArchiveInfo> = data.item ?: emptyList()
        PageData(
            items = items,
            nextPageKey = items.lastOrNull()?.param ?: "",
            isLastPage = !data.has_next,
        )
    }

    private val _seriesList = MutableStateFlow<List<SeriesInfo>>(listOf())
    val seriesList: StateFlow<List<SeriesInfo>> = _seriesList

    private val _seriesTotal = MutableStateFlow(0)
    val seriesTotal: StateFlow<Int> = _seriesTotal

    init {
        loadSeriesList()
    }

    fun changeRankOrder(value: String) {
        if (rankOrder.value == value) return
        rankOrder.value = value
        pagination.reset()
        pagination.loadIfIdle()
    }

    private fun loadSeriesList() = viewModelScope.launch(Dispatchers.IO) {
        try {
            val res = BiliApiService.userApi.upperSeriesList(
                vmid,
                pageNum = 1,
                pageSize = 5,
            ).awaitCall().json<ResponseData<SeriesListInfo>>()
            if (res.code == 0) {
                val result = res.requireData()
                _seriesList.value = result.items
                _seriesTotal.value = result.page.total
            } else {
                GlobalToaster.show(res.message)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun toSeriesList() {
        pageNavigation.navigate(UserMedialistPage(vmid))
    }

    fun toSeriesDetail(item: SeriesInfo) {
        pageNavigation.navigate(
            UserMedialistPage(
                mid = vmid,
                bizId = item.param,
                bizType = item.type,
                bizTitle = item.title,
            )
        )
    }

    fun toVideoDetail(item: ArchiveInfo) {
        pageNavigation.navigateToVideoInfo(item.param)
    }
}
