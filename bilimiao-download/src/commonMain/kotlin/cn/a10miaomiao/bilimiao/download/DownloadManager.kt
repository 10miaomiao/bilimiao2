package cn.a10miaomiao.bilimiao.download

import cn.a10miaomiao.bilimiao.download.entry.CurrentDownloadInfo
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.Volatile

class DownloadManager(
    val scope: CoroutineScope,
    val downloadInfo: CurrentDownloadInfo,
    val callback: Callback,
) {

    private val mClient = OkHttpClient.Builder()
        .connectTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cancelled = false

    @Volatile
    private var activeCall: Call? = null

    private var activeJob: Job? = null

    fun start(file: File, downloadedLength: Long = 0) {
        cancelled = false
        activeJob = scope.launch(Dispatchers.IO) {
            create(downloadInfo, file).run {
                throttleFirst(200)
            }.catch { e ->
                if (!cancelled && downloadInfo.status != CurrentDownloadInfo.STATUS_PAUSE) {
                    downloadInfo.status = CurrentDownloadInfo.STATUS_FAIL_DOWNLOAD
                    callback.onTaskError(downloadInfo, e)
                }
            }.onCompletion {
                if (!cancelled && downloadInfo.status == CurrentDownloadInfo.STATUS_COMPLETED) {
                    callback.onTaskComplete(downloadInfo)
                }
            }.collect {
                if (!cancelled && it.status == CurrentDownloadInfo.STATUS_DOWNLOADING) {
                    callback.onTaskRunning(it)
                }
            }
        }
    }

    private fun <T> Flow<T>.throttleFirst(periodMillis: Long): Flow<T> {
        return flow {
            var lastTime = 0L
            collect { value ->
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastTime >= periodMillis) {
                    lastTime = currentTime
                    emit(value)
                }
            }
        }
    }

    /**
     * 创建下载任务：
     * - 严格校验本地文件长度，超长/损坏文件直接删除重下；
     * - 断点续传使用 HTTP 闭区间 `bytes=start-(size-1)`，并校验 `206 Partial Content`；
     * - 若服务端忽略 Range 返回 `200 OK`，改为覆写模式从 0 开始，避免文件被拼坏；
     * - 完成时校验最终写入长度与预期 `size` 一致。
     */
    private fun create(info: CurrentDownloadInfo, file: File) = flow<CurrentDownloadInfo> {
        if (file.exists()) {
            val localLength = file.length()
            when {
                info.size == 0L -> {
                    file.delete()
                    info.progress = 0L
                }
                localLength > info.size -> {
                    // 本地文件已超长（通常是旧版本重复追加导致的损坏文件），删除重下
                    file.delete()
                    info.progress = 0L
                }
                localLength == info.size -> {
                    info.progress = localLength
                    downloadInfo.status = CurrentDownloadInfo.STATUS_COMPLETED
                    return@flow
                }
                else -> {
                    info.progress = localLength
                }
            }
        } else {
            info.progress = 0L
        }

        var downloadLength = info.progress
        val useRange = downloadLength > 0L && info.size > 0L
        val requestBuilder = Request.Builder()
            .url(UrlUtil.autoHttps(info.url))
        if (useRange) {
            // HTTP Range 结束偏移是闭区间，必须使用 size - 1
            requestBuilder.addHeader("RANGE", "bytes=$downloadLength-${info.size - 1}")
        }
        for ((key, value) in info.header) {
            requestBuilder.addHeader(key, value)
        }

        val call = mClient.newCall(requestBuilder.build())
        activeCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    if (useRange && response.code == 416) {
                        // Range 越界，清理异常本地文件，避免下次继续失败
                        file.delete()
                        info.progress = 0L
                    }
                    throw IOException("HTTP ${response.code} ${response.message}")
                }

                val appendMode = when {
                    useRange && response.code == 206 -> true
                    useRange && response.code == 200 -> {
                        // 服务端忽略 Range 返回全量内容，必须覆写，绝不能 append 拼坏文件
                        downloadLength = 0L
                        info.progress = 0L
                        false
                    }
                    useRange -> {
                        throw IOException("Unexpected HTTP status ${response.code} for range request")
                    }
                    else -> false
                }

                val body = response.body ?: throw IOException("Empty response body")
                if (info.size <= 0L) {
                    val contentLength = body.contentLength()
                    if (contentLength > 0L) {
                        info.size = contentLength
                        emit(info)
                    }
                }

                downloadInfo.status = CurrentDownloadInfo.STATUS_DOWNLOADING
                file.parentFile?.mkdirs()

                BufferedInputStream(body.byteStream()).use { bis ->
                    FileOutputStream(file, appendMode).use { fos ->
                        val buffer = ByteArray(8192)
                        while (!cancelled && downloadInfo.status == CurrentDownloadInfo.STATUS_DOWNLOADING) {
                            val len = bis.read(buffer)
                            if (len == -1) break
                            fos.write(buffer, 0, len)
                            downloadLength += len
                            info.progress = downloadLength
                            emit(info)
                        }
                        fos.flush()
                    }
                }

                if (cancelled || downloadInfo.status == CurrentDownloadInfo.STATUS_PAUSE) {
                    return@flow
                }

                // 校验最终长度，防止提前断流或超长写入却被标记为完成
                if (info.size > 0L && downloadLength != info.size) {
                    throw IOException(
                        "Incomplete download: expected ${info.size} bytes, got $downloadLength bytes"
                    )
                }
                if (info.size <= 0L) {
                    info.size = downloadLength
                }
                info.progress = downloadLength
                downloadInfo.status = CurrentDownloadInfo.STATUS_COMPLETED
            }
        } finally {
            activeCall = null
        }
    }

    /**
     * 取消下载（立即打断网络请求，避免旧协程继续写入文件）。
     */
    fun cancel(): CurrentDownloadInfo? {
        cancelled = true
        downloadInfo.status = CurrentDownloadInfo.STATUS_PAUSE
        activeCall?.cancel()
        return downloadInfo
    }

    /**
     * 取消下载并等待后台写入协程彻底退出。
     */
    suspend fun cancelAndJoin() {
        cancel()
        activeJob?.join()
        activeJob = null
    }

    /**
     * 获取下载长度
     *
     * @param downloadUrl
     * @return
     */
    private fun getContentLength(downloadUrl: String): Long {
        val request = Request.Builder()
            .url(downloadUrl)
            .build()
        try {
            val call = mClient.newCall(request)
            call.execute().use { response ->
                if (response.isSuccessful) {
                    val contentLength = response.body?.contentLength() ?: -1L
                    return if (contentLength == 0L) -1 else contentLength
                }
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
        return -1
    }

    interface Callback {
        fun onTaskRunning(info: CurrentDownloadInfo)
        fun onTaskComplete(info: CurrentDownloadInfo)
        fun onTaskError(info: CurrentDownloadInfo, error: Throwable)
    }
}
