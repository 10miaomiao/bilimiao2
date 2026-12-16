@file:OptIn(
    kotlinx.cinterop.ExperimentalForeignApi::class,
    org.openani.mediamp.InternalForInheritanceMediampApi::class,
)

package com.a10miaomiao.bilimiao.comm.delegate.player

import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlaybackState
import org.openani.mediamp.avkit.AVKitMediampPlayer
import org.openani.mediamp.features.AudioLevelController
import org.openani.mediamp.source.MediaData
import org.openani.mediamp.source.UriMediaData
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.setVolume
import platform.Foundation.NSURL
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import kotlin.coroutines.CoroutineContext

/**
 * iOS 端 B站 AVKit/AVPlayer 包装器（对标安卓端 BiliExoPlayerMediampPlayer）
 *
 * 1. 基于官方 `org.openani.mediamp:mediamp-avkit` ([AVKitMediampPlayer])，
 *    提供完整的播放状态机、200ms 进度同步、片长解析、倍速控制、画面比例、缓冲百分比与网速采样。
 * 2. 支持 B站 DASH 音视频分离流（`[merging]`、`[local-merging]` 及 `.m4s`）：
 *    在 `setMediaData` 时自动通过 [BiliDashHlsServer] 将 fMP4 视频轨与独立音频轨映射为本地回环 HLS M3U8。
 * 3. 管理 iOS `AVAudioSession`（支持静音开关下正常出声、后台播放及「占用音频焦点」混音切换）
 *    与 `MPNowPlayingInfoCenter` 系统控制中心媒体信息展示。
 */
class BiliAVKitMediampPlayer(
    parentCoroutineContext: CoroutineContext,
) : MediampPlayer {

    private data class ExternalAudioSpec(
        val videoUrl: String,
        val audioUrl: String,
        val headers: Map<String, String>,
    )

    val mediampDelegate: AVKitMediampPlayer = AVKitMediampPlayer(
        parentCoroutineContext = parentCoroutineContext,
    )

    val avPlayer: AVPlayer get() = mediampDelegate.impl

    private var pendingExternalAudio: ExternalAudioSpec? = null
    private var audioFocusEnabled: Boolean = true

    init {
        applyAudioSession(audioFocusEnabled)
    }

    override val impl: Any get() = mediampDelegate.impl
    override val state get() = mediampDelegate.state
    override val events get() = mediampDelegate.events
    override val mediaData get() = mediampDelegate.mediaData
    @Suppress("DEPRECATION")
    override val playbackState get() = mediampDelegate.playbackState
    override val mediaProperties get() = mediampDelegate.mediaProperties
    override val currentPositionMillis get() = mediampDelegate.currentPositionMillis
    override val playbackProgress get() = mediampDelegate.playbackProgress
    override val features get() = mediampDelegate.features
    override val mainDispatcher get() = mediampDelegate.mainDispatcher

    /**
     * 声明接下来要加载的媒体的外部音频轨（B站 DASH 音视频分离）
     */
    fun setExternalAudioTrack(
        videoUrl: String,
        audioUrl: String?,
        headers: Map<String, String>,
    ) {
        pendingExternalAudio = if (audioUrl.isNullOrBlank()) {
            null
        } else {
            ExternalAudioSpec(
                videoUrl = videoUrl,
                audioUrl = audioUrl,
                headers = headers,
            )
        }
    }

    override suspend fun setMediaData(
        data: MediaData,
        playWhenReady: Boolean,
        startPositionMillis: Long,
    ) {
        applyAudioSession(audioFocusEnabled)
        val resolvedData = if (data is UriMediaData) {
            resolveIosMediaData(data)
        } else {
            data
        }
        mediampDelegate.setMediaData(resolvedData, playWhenReady, startPositionMillis)
    }

    private suspend fun resolveIosMediaData(data: UriMediaData): UriMediaData {
        val rawUri = data.uri
        val audioSpec = pendingExternalAudio
        val matchedAudioUrl = if (audioSpec != null && audioSpec.videoUrl == rawUri) {
            pendingExternalAudio = null
            audioSpec.audioUrl
        } else {
            null
        }
        val mergedHeaders = if (data.headers.isNotEmpty()) {
            data.headers
        } else {
            audioSpec?.headers ?: emptyMap()
        }

        val pathBeforeQuery = rawUri.substringBefore('?').lowercase()
        val isDashM4s = pathBeforeQuery.endsWith(".m4s")
        val needsDashHls = !matchedAudioUrl.isNullOrBlank() || isDashM4s

        if (needsDashHls) {
            val hlsUrl = BiliDashHlsServer.prepareDashHlsUrl(
                videoUrl = rawUri,
                audioUrl = matchedAudioUrl,
                headers = mergedHeaders,
            )
            miaoLogger().i(
                "iOS DASH 流已转换为本地 HLS 会话",
                "hlsUrl" to hlsUrl,
                "hasAudio" to (!matchedAudioUrl.isNullOrBlank()),
            )
            // 本地回环 HLS 服务已携带上游防盗链头，AVURLAsset 只需直接请求 127.0.0.1
            return UriMediaData(uri = hlsUrl, headers = emptyMap(), extraFiles = data.extraFiles)
        }

        // 普通单流：修正裸本地文件路径为 file:// URL，确保 AVKitMediampPlayer 走 fileURLWithPath
        if (rawUri.startsWith("/")) {
            val fileUrl = NSURL.fileURLWithPath(rawUri).absoluteString ?: "file://$rawUri"
            return UriMediaData(uri = fileUrl, headers = emptyMap(), extraFiles = data.extraFiles)
        }

        return data
    }

    override fun play() {
        applyAudioSession(audioFocusEnabled)
        mediampDelegate.play()
    }

    override fun pause() {
        mediampDelegate.pause()
    }

    override fun stopPlayback() {
        pendingExternalAudio = null
        mediampDelegate.stopPlayback()
    }

    override fun seekTo(positionMillis: Long) {
        @Suppress("DEPRECATION")
        if (mediampDelegate.getCurrentPlaybackState() < PlaybackState.READY) return
        mediampDelegate.seekTo(positionMillis)
    }

    fun setVolumePercent(volume: Int) {
        val normalized = (volume.coerceIn(0, 100)) / 100f
        val controller = features[AudioLevelController]
        if (controller != null) {
            controller.setVolume(normalized)
        } else {
            avPlayer.setVolume(normalized)
        }
    }

    fun setAudioFocusEnabled(enabled: Boolean) {
        audioFocusEnabled = enabled
        applyAudioSession(enabled)
    }

    private fun applyAudioSession(exclusiveFocus: Boolean) {
        try {
            val session = AVAudioSession.sharedInstance()
            val options = if (exclusiveFocus) {
                0uL
            } else {
                AVAudioSessionCategoryOptionMixWithOthers
            }
            session.setCategory(
                category = AVAudioSessionCategoryPlayback,
                withOptions = options,
                error = null,
            )
            session.setActive(true, error = null)
        } catch (_: Throwable) {
        }
    }

    fun updateNowPlayingMetadata(
        title: String?,
        artist: String?,
    ) {
        try {
            val center = MPNowPlayingInfoCenter.defaultCenter()
            if (title.isNullOrBlank() && artist.isNullOrBlank()) {
                center.nowPlayingInfo = null
                return
            }
            val info = HashMap<Any?, Any?>()
            if (!title.isNullOrBlank()) {
                info[MPMediaItemPropertyTitle] = title
            }
            if (!artist.isNullOrBlank()) {
                info[MPMediaItemPropertyArtist] = artist
            }
            center.nowPlayingInfo = info
        } catch (_: Throwable) {
        }
    }

    override fun close() {
        pendingExternalAudio = null
        updateNowPlayingMetadata(null, null)
        mediampDelegate.close()
    }
}
