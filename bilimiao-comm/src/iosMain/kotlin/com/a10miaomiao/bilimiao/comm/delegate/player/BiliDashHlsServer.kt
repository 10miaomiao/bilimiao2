@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    kotlinx.cinterop.BetaInteropApi::class,
)

package com.a10miaomiao.bilimiao.comm.delegate.player

import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSLock
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseCancel
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.closeFile
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.readDataOfLength
import platform.Foundation.seekToFileOffset
import platform.Foundation.setValue
import platform.darwin.NSObject
import platform.posix.AF_INET
import platform.posix.INADDR_LOOPBACK
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_NOSIGPIPE
import platform.posix.SO_REUSEADDR
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.getsockname
import platform.posix.listen
import platform.posix.memcpy
import platform.posix.recv
import platform.posix.send
import platform.posix.setsockopt
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * iOS 端 B站 DASH (.m4s) → 本地回环 HLS (fMP4 M3U8) 转换服务
 *
 * Apple 原生 `AVPlayer` 不直接支持 MPEG-DASH (`.mpd`) 及裸 `.m4s` 音视频分离流，
 * 且 `AVAssetResourceLoaderDelegate` 不支持拦截 HLS 子媒体分片。
 * 本服务通过解析 B站 fMP4 `.m4s` 头部的 `moov` 与 `sidx` (Segment Index) Box，
 * 在 `127.0.0.1` 回环端口上动态提供符合 RFC 8216 (HLS v7 `#EXT-X-MAP` + `#EXT-X-BYTERANGE`)
 * 的虚拟播放列表，并为分片 Range 请求自动注入 B站防盗链 Header（`Referer`、`User-Agent`）
 * 与标准 `video/mp4` Content-Type，使 `AVPlayer` 原生硬解并同步音视频轨。
 */
internal object BiliDashHlsServer {

    private data class Fmp4Segment(
        val offset: Long,
        val length: Long,
        val durationSec: Double,
    )

    private data class Fmp4TrackIndex(
        val sourceUri: String,
        val isLocalFile: Boolean,
        val localFilePath: String?,
        val totalLength: Long?,
        val initLength: Long,
        val segments: List<Fmp4Segment>,
    )

    private class DashHlsSession(
        val id: Long,
        val headers: Map<String, String>,
        val masterM3u8: ByteArray,
        val videoM3u8: ByteArray,
        val audioM3u8: ByteArray?,
        val videoTrack: Fmp4TrackIndex,
        val audioTrack: Fmp4TrackIndex?,
    )

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val probeUrlSession: NSURLSession by lazy {
        val config = NSURLSessionConfiguration.ephemeralSessionConfiguration()
        config.timeoutIntervalForRequest = 15.0
        NSURLSession.sessionWithConfiguration(config)
    }

    private val lock = NSLock()
    private var serverPort: Int = 0
    private var nextSessionId: Long = 1L
    private val sessions = LinkedHashMap<Long, DashHlsSession>()

    private inline fun <T> withLock(block: () -> T): T {
        lock.lock()
        return try {
            block()
        } finally {
            lock.unlock()
        }
    }

    /**
     * 探测 DASH 视频流（及可选独立音频流）的 fMP4 索引并注册虚拟 HLS 会话，
     * 返回可供 `AVPlayer` 直接打开的 `http://127.0.0.1:<port>/s<id>/master.m3u8` 地址。
     */
    suspend fun prepareDashHlsUrl(
        videoUrl: String,
        audioUrl: String?,
        headers: Map<String, String>,
    ): String = coroutineScope {
        val port = ensureServerStarted()

        val videoDeferred = async { probeTrackIndex(videoUrl, headers) }
        val audioDeferred = audioUrl?.takeIf { it.isNotBlank() }?.let { aUrl ->
            async {
                try {
                    probeTrackIndex(aUrl, headers)
                } catch (e: Exception) {
                    miaoLogger().e("iOS DASH 音频流索引探测失败，降级仅播放视频轨: ${e.message}")
                    null
                }
            }
        }

        val videoTrack = videoDeferred.await()
        val audioTrack = audioDeferred?.await()

        val sessionId = withLock { nextSessionId++ }
        val baseUrl = "http://127.0.0.1:$port/s$sessionId"
        val videoMediaUri = "$baseUrl/video.mp4"
        val videoM3u8Text = buildMediaPlaylist(videoTrack, videoMediaUri)
        val audioM3u8Text = audioTrack?.let { buildMediaPlaylist(it, "$baseUrl/audio.m4a") }

        val masterM3u8Text = if (audioM3u8Text != null) {
            buildString {
                appendLine("#EXTM3U")
                appendLine("#EXT-X-VERSION:7")
                appendLine("#EXT-X-INDEPENDENT-SEGMENTS")
                appendLine(
                    "#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"audio\",NAME=\"Default\"," +
                        "DEFAULT=YES,AUTOSELECT=YES,URI=\"$baseUrl/audio.m3u8\""
                )
                appendLine("#EXT-X-STREAM-INF:BANDWIDTH=4000000,AUDIO=\"audio\"")
                appendLine("$baseUrl/video.m3u8")
            }
        } else {
            videoM3u8Text
        }

        val session = DashHlsSession(
            id = sessionId,
            headers = headers,
            masterM3u8 = masterM3u8Text.encodeToByteArray(),
            videoM3u8 = videoM3u8Text.encodeToByteArray(),
            audioM3u8 = audioM3u8Text?.encodeToByteArray(),
            videoTrack = videoTrack,
            audioTrack = audioTrack,
        )
        putSession(session)

        "$baseUrl/master.m3u8"
    }

    private fun putSession(session: DashHlsSession) = withLock {
        // 保留最近 3 个会话，防止旧会话残余请求出错，同时避免内存无限增长
        sessions[session.id] = session
        while (sessions.size > 3) {
            val eldestKey = sessions.keys.firstOrNull() ?: break
            sessions.remove(eldestKey)
        }
    }

    private fun getSession(id: Long): DashHlsSession? = withLock { sessions[id] }

    // region 本地 127.0.0.1 HTTP 回环服务

    private fun ensureServerStarted(): Int = withLock {
        if (serverPort > 0) return@withLock serverPort
        memScoped {
            val listenFd = socket(AF_INET, SOCK_STREAM, 0)
            if (listenFd < 0) {
                throw IllegalStateException("无法创建 iOS 本地 HLS 回环 socket")
            }

            val one = alloc<IntVar>().apply { value = 1 }
            setsockopt(listenFd, SOL_SOCKET, SO_REUSEADDR, one.ptr, sizeOf<IntVar>().convert())
            setsockopt(listenFd, SOL_SOCKET, SO_NOSIGPIPE, one.ptr, sizeOf<IntVar>().convert())

            val addr = alloc<sockaddr_in>()
            addr.sin_len = sizeOf<sockaddr_in>().toUByte()
            addr.sin_family = AF_INET.convert()
            addr.sin_port = 0u
            // INADDR_LOOPBACK (0x7f000001) 转为网络字节序 (little-endian ARM64 上为 0x0100007f)
            addr.sin_addr.s_addr = hostToNetwork32(INADDR_LOOPBACK)

            if (bind(listenFd, addr.ptr.reinterpret<sockaddr>(), sizeOf<sockaddr_in>().convert()) < 0) {
                close(listenFd)
                throw IllegalStateException("无法绑定 iOS 本地 HLS 回环端口")
            }
            if (listen(listenFd, 32) < 0) {
                close(listenFd)
                throw IllegalStateException("无法监听 iOS 本地 HLS 回环端口")
            }

            val boundAddr = alloc<sockaddr_in>()
            val addrLen = alloc<socklen_tVar>().apply { value = sizeOf<sockaddr_in>().convert() }
            if (getsockname(listenFd, boundAddr.ptr.reinterpret<sockaddr>(), addrLen.ptr) < 0) {
                close(listenFd)
                throw IllegalStateException("无法读取 iOS 本地 HLS 回环端口号")
            }
            val port = networkToHost16(boundAddr.sin_port).toInt()
            serverPort = port

            scope.launch {
                acceptLoop(listenFd)
            }
            miaoLogger().i("iOS DASH 本地 HLS 回环服务已启动", "port" to port)
            port
        }
    }

    private fun hostToNetwork32(v: UInt): UInt =
        ((v and 0x000000FFu) shl 24) or
            ((v and 0x0000FF00u) shl 8) or
            ((v and 0x00FF0000u) shr 8) or
            ((v and 0xFF000000u) shr 24)

    private fun networkToHost16(v: UShort): UShort {
        val i = v.toInt() and 0xFFFF
        return (((i and 0xFF) shl 8) or ((i ushr 8) and 0xFF)).toUShort()
    }

    private fun acceptLoop(listenFd: Int) {
        while (true) {
            val clientFd = accept(listenFd, null, null)
            if (clientFd < 0) continue
            memScoped {
                val one = alloc<IntVar>().apply { value = 1 }
                setsockopt(clientFd, SOL_SOCKET, SO_NOSIGPIPE, one.ptr, sizeOf<IntVar>().convert())
            }
            scope.launch {
                try {
                    handleClient(clientFd)
                } catch (_: Exception) {
                } finally {
                    close(clientFd)
                }
            }
        }
    }

    private suspend fun handleClient(clientFd: Int) {
        val headerText = readHttpRequestHeader(clientFd) ?: return
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.split(' ') ?: return
        if (requestLine.size < 2) return
        val method = requestLine[0].uppercase()
        val rawPath = requestLine[1].substringBefore('?')

        // 路由格式: /s{sessionId}/{resource}
        val parts = rawPath.trim('/').split('/')
        if (parts.size != 2 || !parts[0].startsWith("s")) {
            sendSimpleResponse(clientFd, "404 Not Found", "text/plain", ByteArray(0), isHead = method == "HEAD")
            return
        }
        val sessionId = parts[0].removePrefix("s").toLongOrNull()
        val session = sessionId?.let { getSession(it) }
        if (session == null) {
            sendSimpleResponse(clientFd, "404 Not Found", "text/plain", ByteArray(0), isHead = method == "HEAD")
            return
        }

        val rangeHeader = lines.drop(1)
            .firstOrNull { it.startsWith("Range:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()

        val isHead = method == "HEAD"
        when (parts[1]) {
            "master.m3u8" -> sendSimpleResponse(
                clientFd,
                "200 OK",
                "application/vnd.apple.mpegurl",
                session.masterM3u8,
                isHead = isHead,
            )
            "video.m3u8" -> sendSimpleResponse(
                clientFd,
                "200 OK",
                "application/vnd.apple.mpegurl",
                session.videoM3u8,
                isHead = isHead,
            )
            "audio.m3u8" -> {
                val data = session.audioM3u8
                if (data != null) {
                    sendSimpleResponse(clientFd, "200 OK", "application/vnd.apple.mpegurl", data, isHead = isHead)
                } else {
                    sendSimpleResponse(clientFd, "404 Not Found", "text/plain", ByteArray(0), isHead = isHead)
                }
            }
            "video.mp4" -> serveMediaTrack(clientFd, session.videoTrack, session.headers, rangeHeader, isHead)
            "audio.m4a" -> {
                val track = session.audioTrack
                if (track != null) {
                    serveMediaTrack(clientFd, track, session.headers, rangeHeader, isHead)
                } else {
                    sendSimpleResponse(clientFd, "404 Not Found", "text/plain", ByteArray(0), isHead = isHead)
                }
            }
            else -> sendSimpleResponse(clientFd, "404 Not Found", "text/plain", ByteArray(0), isHead = isHead)
        }
    }

    private fun readHttpRequestHeader(clientFd: Int): String? {
        val buf = ByteArray(4096)
        var total = 0
        while (total < buf.size) {
            val n = buf.usePinned { pinned ->
                recv(clientFd, pinned.addressOf(total), (buf.size - total).convert(), 0)
            }
            if (n <= 0) break
            total += n.toInt()
            if (containsDoubleCrlf(buf, total)) break
        }
        if (total <= 0) return null
        return buf.decodeToString(0, total)
    }

    private fun containsDoubleCrlf(buf: ByteArray, length: Int): Boolean {
        if (length < 4) return false
        for (i in 0..(length - 4)) {
            if (buf[i] == '\r'.code.toByte() &&
                buf[i + 1] == '\n'.code.toByte() &&
                buf[i + 2] == '\r'.code.toByte() &&
                buf[i + 3] == '\n'.code.toByte()
            ) {
                return true
            }
        }
        return false
    }

    private fun sendAll(clientFd: Int, data: ByteArray, length: Int = data.size): Boolean {
        if (length <= 0) return true
        var offset = 0
        data.usePinned { pinned ->
            while (offset < length) {
                val written = send(
                    clientFd,
                    pinned.addressOf(offset),
                    (length - offset).convert(),
                    0,
                )
                if (written <= 0) return false
                offset += written.toInt()
            }
        }
        return true
    }

    private fun sendSimpleResponse(
        clientFd: Int,
        status: String,
        contentType: String,
        body: ByteArray,
        isHead: Boolean,
    ) {
        val header = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Cache-Control: no-cache\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.encodeToByteArray()
        if (!sendAll(clientFd, header)) return
        if (!isHead && body.isNotEmpty()) {
            sendAll(clientFd, body)
        }
    }

    private suspend fun serveMediaTrack(
        clientFd: Int,
        track: Fmp4TrackIndex,
        headers: Map<String, String>,
        rangeHeader: String?,
        isHead: Boolean,
    ) {
        val parsedRange = parseByteRange(rangeHeader)
        if (isHead) {
            val total = track.totalLength
            val start = parsedRange?.first ?: 0L
            val end = parsedRange?.second ?: (total?.minus(1L) ?: -1L)
            val header = buildString {
                if (parsedRange != null && total != null && end >= start) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Type: video/mp4\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Range: bytes $start-$end/$total\r\n")
                    append("Content-Length: ${end - start + 1L}\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: video/mp4\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    if (total != null) {
                        append("Content-Length: $total\r\n")
                    }
                }
                append("Connection: close\r\n\r\n")
            }.encodeToByteArray()
            sendAll(clientFd, header)
            return
        }

        if (track.isLocalFile && track.localFilePath != null) {
            serveLocalFileRange(clientFd, track.localFilePath, track.totalLength ?: 0L, parsedRange)
        } else {
            streamRemoteRange(clientFd, track, headers, rangeHeader)
        }
    }

    private fun serveLocalFileRange(
        clientFd: Int,
        filePath: String,
        totalLength: Long,
        range: Pair<Long, Long?>?,
    ) {
        val handle = NSFileHandle.fileHandleForReadingAtPath(filePath) ?: run {
            sendSimpleResponse(clientFd, "404 Not Found", "text/plain", ByteArray(0), isHead = false)
            return
        }
        try {
            val start = (range?.first ?: 0L).coerceIn(0L, (totalLength - 1L).coerceAtLeast(0L))
            val end = (range?.second ?: (totalLength - 1L)).coerceIn(start, (totalLength - 1L).coerceAtLeast(start))
            val contentLen = if (totalLength > 0L) (end - start + 1L) else 0L

            val respHeader = buildString {
                if (range != null && totalLength > 0L) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Range: bytes $start-$end/$totalLength\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                }
                append("Content-Type: video/mp4\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: $contentLen\r\n")
                append("Connection: close\r\n\r\n")
            }.encodeToByteArray()

            if (!sendAll(clientFd, respHeader)) return

            handle.seekToFileOffset(start.toULong())
            var remaining = contentLen
            val chunkSize = 64 * 1024
            while (remaining > 0L) {
                val toRead = minOf(remaining, chunkSize.toLong()).toULong()
                val nsData = handle.readDataOfLength(toRead)
                val bytes = nsData.toByteArray()
                if (bytes.isEmpty()) break
                if (!sendAll(clientFd, bytes)) break
                remaining -= bytes.size
            }
        } finally {
            handle.closeFile()
        }
    }

    private suspend fun streamRemoteRange(
        clientFd: Int,
        track: Fmp4TrackIndex,
        headers: Map<String, String>,
        rangeHeader: String?,
    ) {
        val nsUrl = NSURL.URLWithString(track.sourceUri) ?: return
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        headers.forEach { (k, v) ->
            request.setValue(v, forHTTPHeaderField = k)
        }
        if (!rangeHeader.isNullOrBlank()) {
            request.setValue(rangeHeader, forHTTPHeaderField = "Range")
        }

        suspendCancellableCoroutine<Unit> { cont ->
            var responseHeaderSent = false
            var clientDisconnected = false
            var sessionRef: NSURLSession? = null

            val delegate = object : NSObject(), NSURLSessionDataDelegateProtocol {
                override fun URLSession(
                    session: NSURLSession,
                    dataTask: NSURLSessionDataTask,
                    didReceiveResponse: NSURLResponse,
                    completionHandler: (NSURLSessionResponseDisposition) -> Unit,
                ) {
                    val httpResp = didReceiveResponse as? NSHTTPURLResponse
                    val statusCode = httpResp?.statusCode?.toInt() ?: 200
                    if (statusCode >= 400) {
                        sendSimpleResponse(
                            clientFd,
                            "$statusCode Upstream Error",
                            "text/plain",
                            ByteArray(0),
                            isHead = false,
                        )
                        responseHeaderSent = true
                        completionHandler(NSURLSessionResponseCancel)
                        return
                    }

                    val contentRange = httpResp?.findHeader("Content-Range")
                    val contentLength = httpResp?.findHeader("Content-Length")?.toLongOrNull()
                        ?: didReceiveResponse.expectedContentLength.takeIf { it >= 0L }

                    val statusLine = if (statusCode == 206 || contentRange != null) {
                        "HTTP/1.1 206 Partial Content\r\n"
                    } else {
                        "HTTP/1.1 200 OK\r\n"
                    }
                    val respHeader = buildString {
                        append(statusLine)
                        append("Content-Type: video/mp4\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        if (contentRange != null) {
                            append("Content-Range: $contentRange\r\n")
                        }
                        if (contentLength != null) {
                            append("Content-Length: $contentLength\r\n")
                        }
                        append("Connection: close\r\n\r\n")
                    }.encodeToByteArray()

                    responseHeaderSent = true
                    if (!sendAll(clientFd, respHeader)) {
                        clientDisconnected = true
                        completionHandler(NSURLSessionResponseCancel)
                    } else {
                        completionHandler(NSURLSessionResponseAllow)
                    }
                }

                override fun URLSession(
                    session: NSURLSession,
                    dataTask: NSURLSessionDataTask,
                    didReceiveData: NSData,
                ) {
                    if (clientDisconnected) return
                    val chunk = didReceiveData.toByteArray()
                    if (chunk.isNotEmpty() && !sendAll(clientFd, chunk)) {
                        clientDisconnected = true
                        dataTask.cancel()
                    }
                }

                override fun URLSession(
                    session: NSURLSession,
                    task: NSURLSessionTask,
                    didCompleteWithError: NSError?,
                ) {
                    session.finishTasksAndInvalidate()
                    if (!responseHeaderSent && !clientDisconnected) {
                        sendSimpleResponse(
                            clientFd,
                            "502 Bad Gateway",
                            "text/plain",
                            ByteArray(0),
                            isHead = false,
                        )
                    }
                    if (cont.isActive) {
                        cont.resume(Unit)
                    }
                }
            }

            val config = NSURLSessionConfiguration.ephemeralSessionConfiguration()
            config.timeoutIntervalForRequest = 20.0
            val queue = NSOperationQueue()
            queue.maxConcurrentOperationCount = 1
            val urlSession = NSURLSession.sessionWithConfiguration(
                configuration = config,
                delegate = delegate,
                delegateQueue = queue,
            )
            sessionRef = urlSession
            val task = urlSession.dataTaskWithRequest(request)
            cont.invokeOnCancellation {
                task.cancel()
                sessionRef?.invalidateAndCancel()
            }
            task.resume()
        }
    }

    private fun parseByteRange(rangeHeader: String?): Pair<Long, Long?>? {
        if (rangeHeader.isNullOrBlank()) return null
        val spec = rangeHeader.trim()
        if (!spec.startsWith("bytes=", ignoreCase = true)) return null
        val rangePart = spec.substring(6).substringBefore(',').trim()
        val dashIdx = rangePart.indexOf('-')
        if (dashIdx <= 0) return null
        val start = rangePart.substring(0, dashIdx).toLongOrNull() ?: return null
        val endStr = rangePart.substring(dashIdx + 1).trim()
        val end = if (endStr.isEmpty()) null else endStr.toLongOrNull()
        return start to end
    }

    // endregion

    // region fMP4 (moov + sidx) 探测与 HLS M3U8 构建

    private fun buildMediaPlaylist(track: Fmp4TrackIndex, mediaUri: String): String {
        val maxDur = track.segments.maxOfOrNull { it.durationSec } ?: 10.0
        val targetDuration = ceil(maxDur).toInt().coerceAtLeast(1)
        return buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:7")
            appendLine("#EXT-X-TARGETDURATION:$targetDuration")
            appendLine("#EXT-X-MEDIA-SEQUENCE:0")
            appendLine("#EXT-X-PLAYLIST-TYPE:VOD")
            appendLine("#EXT-X-MAP:URI=\"$mediaUri\",BYTERANGE=\"${track.initLength}@0\"")
            for (seg in track.segments) {
                appendLine("#EXTINF:${formatSeconds(seg.durationSec)},")
                appendLine("#EXT-X-BYTERANGE:${seg.length}@${seg.offset}")
                appendLine(mediaUri)
            }
            appendLine("#EXT-X-ENDLIST")
        }
    }

    private fun formatSeconds(sec: Double): String {
        val safeSec = if (sec.isNaN() || sec.isInfinite() || sec <= 0.0) 1.0 else sec
        val micros = (safeSec * 1_000_000.0).roundToLong()
        val whole = micros / 1_000_000L
        val frac = (micros % 1_000_000L).toString().padStart(6, '0')
        return "$whole.$frac"
    }

    private suspend fun probeTrackIndex(
        uri: String,
        headers: Map<String, String>,
    ): Fmp4TrackIndex {
        val isLocal = uri.startsWith("file://") || uri.startsWith("/")
        if (isLocal) {
            val path = if (uri.startsWith("file://")) {
                NSURL.URLWithString(uri)?.path ?: uri.removePrefix("file://")
            } else {
                uri
            }
            return probeLocalFmp4(uri, path)
        }
        return probeRemoteFmp4(uri, headers)
    }

    private fun probeLocalFmp4(uri: String, filePath: String): Fmp4TrackIndex {
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(filePath, error = null)
        val totalLen = (attrs?.get(NSFileSize) as? NSNumber)?.longLongValue
            ?: throw IllegalStateException("无法读取本地媒体文件大小: $filePath")
        val handle = NSFileHandle.fileHandleForReadingAtPath(filePath)
            ?: throw IllegalStateException("无法打开本地媒体文件: $filePath")
        try {
            val initialRead = minOf(totalLen, 65536L).toULong()
            var buffer = handle.readDataOfLength(initialRead).toByteArray()
            return parseFmp4Boxes(
                uri = uri,
                isLocalFile = true,
                localFilePath = filePath,
                initialBuffer = buffer,
                initialTotalLength = totalLen,
                expandBuffer = { requiredEnd ->
                    handle.seekToFileOffset(0u)
                    val len = minOf(totalLen, requiredEnd).toULong()
                    buffer = handle.readDataOfLength(len).toByteArray()
                    buffer to totalLen
                },
            )
        } finally {
            handle.closeFile()
        }
    }

    private suspend fun probeRemoteFmp4(
        url: String,
        headers: Map<String, String>,
    ): Fmp4TrackIndex {
        val (initialBytes, totalLength) = fetchRangeBytes(url, headers, 0L, 65536L)
        return parseFmp4Boxes(
            uri = url,
            isLocalFile = false,
            localFilePath = null,
            initialBuffer = initialBytes,
            initialTotalLength = totalLength,
            expandBuffer = { requiredEnd ->
                val targetEnd = totalLength?.let { minOf(it, requiredEnd) } ?: requiredEnd
                fetchRangeBytes(url, headers, 0L, targetEnd)
            },
        )
    }

    private inline fun parseFmp4Boxes(
        uri: String,
        isLocalFile: Boolean,
        localFilePath: String?,
        initialBuffer: ByteArray,
        initialTotalLength: Long?,
        expandBuffer: (requiredEnd: Long) -> Pair<ByteArray, Long?>,
    ): Fmp4TrackIndex {
        var buf = initialBuffer
        var totalLen = initialTotalLength
        var offset = 0L
        var moovEnd = -1L
        var sidxSegments: List<Fmp4Segment>? = null

        while (true) {
            if (offset + 8L > buf.size) {
                val limit = totalLen ?: (offset + 65536L)
                if (offset + 8L > limit) break
                // 若还未找到 sidx 且后面可能还有头部 box，补读一次
                if (moovEnd > 0L && sidxSegments == null && buf.size < 512 * 1024) {
                    val expanded = expandBuffer(minOf(limit, buf.size + 65536L))
                    if (expanded.first.size <= buf.size) break
                    buf = expanded.first
                    if (expanded.second != null) totalLen = expanded.second
                    continue
                }
                break
            }

            val size32 = buf.readUInt32BE(offset.toInt())
            val type = buf.readFourCC(offset.toInt() + 4)
            val headerLen: Int
            val boxSize: Long
            when (size32) {
                1L -> {
                    if (offset + 16L > buf.size) break
                    headerLen = 16
                    boxSize = buf.readInt64BE(offset.toInt() + 8)
                }
                0L -> {
                    headerLen = 8
                    boxSize = (totalLen ?: buf.size.toLong()) - offset
                }
                else -> {
                    headerLen = 8
                    boxSize = size32
                }
            }
            if (boxSize < headerLen) break
            val boxEnd = offset + boxSize

            when (type) {
                "moov" -> {
                    moovEnd = boxEnd
                    if (boxEnd > buf.size && boxEnd <= 2 * 1024 * 1024L) {
                        val expanded = expandBuffer(boxEnd + 32768L)
                        buf = expanded.first
                        if (expanded.second != null) totalLen = expanded.second
                    }
                }
                "sidx" -> {
                    if (boxEnd > buf.size && boxEnd <= 4 * 1024 * 1024L) {
                        val expanded = expandBuffer(boxEnd)
                        buf = expanded.first
                        if (expanded.second != null) totalLen = expanded.second
                    }
                    if (boxEnd <= buf.size) {
                        sidxSegments = parseSidxBox(buf, offset.toInt() + headerLen, boxEnd.toInt(), boxEnd)
                    }
                    break
                }
                "moof", "mdat" -> {
                    // 已到达媒体帧区域，后续不再有头部 sidx
                    break
                }
            }
            offset = boxEnd
        }

        if (moovEnd <= 0L) {
            throw IllegalStateException("媒体流未包含有效的 fMP4 moov 初始化段")
        }

        val segments = when {
            !sidxSegments.isNullOrEmpty() -> sidxSegments
            totalLen != null && totalLen > moovEnd -> listOf(
                Fmp4Segment(
                    offset = moovEnd,
                    length = totalLen - moovEnd,
                    durationSec = 10.0,
                )
            )
            else -> throw IllegalStateException("媒体流缺少 sidx 分片索引且无法确定总长度")
        }

        return Fmp4TrackIndex(
            sourceUri = uri,
            isLocalFile = isLocalFile,
            localFilePath = localFilePath,
            totalLength = totalLen,
            initLength = moovEnd,
            segments = segments,
        )
    }

    /**
     * 解析 ISO/IEC 14496-12 `sidx` (Segment Index Box)
     */
    private fun parseSidxBox(
        buf: ByteArray,
        payloadStart: Int,
        boxEnd: Int,
        sidxBoxEndOffset: Long,
    ): List<Fmp4Segment> {
        if (payloadStart + 12 > boxEnd) return emptyList()
        val version = buf[payloadStart].toInt() and 0xFF
        val timescale = buf.readUInt32BE(payloadStart + 8)
        if (timescale <= 0L) return emptyList()

        val firstOffset: Long
        var ptr: Int
        if (version == 0) {
            if (payloadStart + 20 > boxEnd) return emptyList()
            firstOffset = buf.readUInt32BE(payloadStart + 16)
            ptr = payloadStart + 20
        } else {
            if (payloadStart + 28 > boxEnd) return emptyList()
            firstOffset = buf.readInt64BE(payloadStart + 20)
            ptr = payloadStart + 28
        }

        if (ptr + 4 > boxEnd) return emptyList()
        val referenceCount = buf.readUInt16BE(ptr + 2)
        ptr += 4

        val segments = ArrayList<Fmp4Segment>(referenceCount)
        var currentOffset = sidxBoxEndOffset + firstOffset
        for (i in 0 until referenceCount) {
            if (ptr + 12 > boxEnd) break
            val word0 = buf.readUInt32BE(ptr)
            val referenceType = ((word0 ushr 31) and 1L).toInt()
            val referencedSize = word0 and 0x7FFFFFFFL
            val subsegmentDuration = buf.readUInt32BE(ptr + 4)
            ptr += 12

            if (referenceType == 0 && referencedSize > 0L) {
                segments.add(
                    Fmp4Segment(
                        offset = currentOffset,
                        length = referencedSize,
                        durationSec = subsegmentDuration.toDouble() / timescale.toDouble(),
                    )
                )
            }
            currentOffset += referencedSize
        }
        return segments
    }

    private suspend fun fetchRangeBytes(
        url: String,
        headers: Map<String, String>,
        start: Long,
        endExclusive: Long,
    ): Pair<ByteArray, Long?> = suspendCancellableCoroutine { cont ->
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            cont.resumeWithException(IllegalArgumentException("无效的媒体 URL: $url"))
            return@suspendCancellableCoroutine
        }
        val request = NSMutableURLRequest.requestWithURL(nsUrl)
        headers.forEach { (k, v) ->
            request.setValue(v, forHTTPHeaderField = k)
        }
        val endInclusive = (endExclusive - 1L).coerceAtLeast(start)
        request.setValue("bytes=$start-$endInclusive", forHTTPHeaderField = "Range")

        val task = probeUrlSession.dataTaskWithRequest(request) { data, response, error ->
            if (!cont.isActive) return@dataTaskWithRequest
            if (error != null) {
                cont.resumeWithException(IllegalStateException("探测 DASH 媒体流失败: ${error.localizedDescription}"))
                return@dataTaskWithRequest
            }
            val httpResp = response as? NSHTTPURLResponse
            val statusCode = httpResp?.statusCode?.toInt() ?: 200
            if (statusCode !in 200..299) {
                cont.resumeWithException(IllegalStateException("探测 DASH 媒体流返回 HTTP $statusCode"))
                return@dataTaskWithRequest
            }
            val bytes = data?.toByteArray() ?: ByteArray(0)
            // 从 Content-Range: bytes 0-65535/12345678 提取文件总大小
            val contentRange = httpResp?.findHeader("Content-Range")
            val totalFromRange = contentRange
                ?.substringAfterLast('/', "")
                ?.trim()
                ?.takeIf { it != "*" }
                ?.toLongOrNull()
            val totalLength = totalFromRange ?: if (statusCode == 200) {
                response?.expectedContentLength?.takeIf { it > 0L }
            } else {
                null
            }
            cont.resume(bytes to totalLength)
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

    // endregion

    // region 二进制与辅助扩展

    private fun NSHTTPURLResponse.findHeader(name: String): String? {
        for ((k, v) in allHeaderFields) {
            val keyStr = k as? String ?: continue
            if (keyStr.equals(name, ignoreCase = true)) {
                return v?.toString()
            }
        }
        return null
    }

    private fun NSData.toByteArray(): ByteArray {
        val len = length.toInt()
        if (len <= 0) return ByteArray(0)
        val src = bytes ?: return ByteArray(0)
        val out = ByteArray(len)
        out.usePinned { pinned ->
            memcpy(pinned.addressOf(0), src, len.toULong())
        }
        return out
    }

    private fun ByteArray.readUInt16BE(offset: Int): Int =
        ((this[offset].toInt() and 0xFF) shl 8) or
            (this[offset + 1].toInt() and 0xFF)

    private fun ByteArray.readUInt32BE(offset: Int): Long =
        ((this[offset].toLong() and 0xFFL) shl 24) or
            ((this[offset + 1].toLong() and 0xFFL) shl 16) or
            ((this[offset + 2].toLong() and 0xFFL) shl 8) or
            (this[offset + 3].toLong() and 0xFFL)

    private fun ByteArray.readInt64BE(offset: Int): Long =
        (readUInt32BE(offset) shl 32) or readUInt32BE(offset + 4)

    private fun ByteArray.readFourCC(offset: Int): String {
        val chars = CharArray(4)
        for (i in 0 until 4) {
            chars[i] = (this[offset + i].toInt() and 0xFF).toChar()
        }
        return chars.concatToString()
    }

    // endregion
}
