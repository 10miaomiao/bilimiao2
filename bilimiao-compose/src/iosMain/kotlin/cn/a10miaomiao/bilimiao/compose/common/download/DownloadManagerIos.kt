package cn.a10miaomiao.bilimiao.compose.common.download

import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryAndPathInfo
import cn.a10miaomiao.bilimiao.compose.common.download.entry.BiliDownloadEntryInfo
import cn.a10miaomiao.bilimiao.compose.common.download.entry.CurrentDownloadInfo
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class DownloadManagerIos : DownloadManager {
    private val _downloadListVersion = MutableStateFlow(0)
    private val _curDownload = MutableStateFlow<CurrentDownloadInfo?>(null)

    override val downloadListVersion: StateFlow<Int> get() = _downloadListVersion
    override val curDownload: StateFlow<CurrentDownloadInfo?> get() = _curDownload
    override val downloadList: List<BiliDownloadEntryAndPathInfo> get() = emptyList()

    override fun getDownloadPath(): String = "${PlatformProviders.context.filesDirPath}/download"

    override fun readDownloadDirectory(dirPath: String): List<BiliDownloadEntryAndPathInfo> = emptyList()

    override fun createDownload(biliEntry: BiliDownloadEntryInfo) {
        GlobalToaster.show("iOS 端离线下载功能开发中")
    }

    override fun startDownload(entryDirPath: String) {}

    override fun cancelDownload(taskId: Long) {}

    override fun deleteDownload(pageDirPath: String, entryDirPath: String) {}
}
