package com.a10miaomiao.bilimiao.comm.delegate.player

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlaybackEvent
import org.openani.mediamp.PlaybackState
import org.openani.mediamp.PlayerState
import org.openani.mediamp.features.PlayerFeatures
import org.openani.mediamp.features.buildPlayerFeatures
import org.openani.mediamp.metadata.MediaProperties
import org.openani.mediamp.source.MediaData
import org.openani.mediamp.source.UriMediaData
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.setVolume
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSURL

/**
 * iOS 端基于 AVFoundation AVPlayer 的 MediampPlayer 实现。
 */
@OptIn(ExperimentalForeignApi::class, org.openani.mediamp.InternalForInheritanceMediampApi::class)
class IosAVMediampPlayer : MediampPlayer {
    val avPlayer: AVPlayer = AVPlayer()

    override val impl: Any get() = avPlayer

    private val _state = MutableStateFlow(PlayerState.Initial)
    override val state: StateFlow<PlayerState> = _state

    private val _events = MutableSharedFlow<PlaybackEvent>()
    override val events: SharedFlow<PlaybackEvent> = _events

    private val _mediaData = MutableStateFlow<MediaData?>(null)
    override val mediaData: StateFlow<MediaData?> = _mediaData

    private val _playbackState = MutableStateFlow(PlaybackState.CREATED)
    override val playbackState: StateFlow<PlaybackState> = _playbackState

    private val _mediaProperties = MutableStateFlow<MediaProperties?>(null)
    override val mediaProperties: StateFlow<MediaProperties?> = _mediaProperties

    private val _currentPositionMillis = MutableStateFlow(0L)
    override val currentPositionMillis: StateFlow<Long> = _currentPositionMillis

    override val playbackProgress: Flow<Float> = flowOf(0f)

    override val mainDispatcher: CoroutineDispatcher = Dispatchers.Main

    override val features: PlayerFeatures = buildPlayerFeatures {}

    override suspend fun setMediaData(
        data: MediaData,
        playWhenReady: Boolean,
        startPositionMillis: Long,
    ) {
        _mediaData.value = data
        val uriData = data as? UriMediaData ?: return
        val nsUrl = NSURL.URLWithString(uriData.uri) ?: return
        val options: Map<Any?, Any?>? = if (uriData.headers.isNotEmpty()) {
            mapOf("AVURLAssetHTTPHeaderFieldsKey" to uriData.headers)
        } else {
            null
        }
        val asset = AVURLAsset.URLAssetWithURL(nsUrl, options = options)
        val item = AVPlayerItem.playerItemWithAsset(asset)
        avPlayer.replaceCurrentItemWithPlayerItem(item)
        if (startPositionMillis > 0L) {
            seekTo(startPositionMillis)
        }
        if (playWhenReady) {
            play()
        } else {
            _playbackState.value = PlaybackState.READY
        }
    }

    override fun play() {
        avPlayer.play()
        _playbackState.value = PlaybackState.PLAYING
    }

    override fun pause() {
        avPlayer.pause()
        _playbackState.value = PlaybackState.PAUSED
    }

    override fun stopPlayback() {
        avPlayer.pause()
        avPlayer.replaceCurrentItemWithPlayerItem(null)
        _playbackState.value = PlaybackState.FINISHED
    }

    override fun seekTo(positionMillis: Long) {
        val seconds = positionMillis / 1000.0
        avPlayer.seekToTime(CMTimeMakeWithSeconds(seconds, 600))
        _currentPositionMillis.value = positionMillis
    }

    override fun close() {
        stopPlayback()
        _playbackState.value = PlaybackState.DESTROYED
    }
}

actual fun createMediampPlayer(): MediampPlayer {
    return IosAVMediampPlayer()
}

actual fun setExternalAudioTrack(
    player: MediampPlayer,
    videoUrl: String,
    audioUrl: String?,
    headers: Map<String, String>,
) {
    // 后续可通过 AVComposition / 本地代理合并 DASH 独立音轨
}

actual fun updateMediaSessionMetadata(
    player: MediampPlayer,
    title: String?,
    artist: String?,
    artworkUri: String?,
) {
    // 后续可接入 MPNowPlayingInfoCenter
}

actual fun setPlayerVolume(player: MediampPlayer, volume: Int) {
    val avPlayer = (player as? IosAVMediampPlayer)?.avPlayer ?: return
    avPlayer.setVolume((volume.coerceIn(0, 100)) / 100f)
}

actual fun setPlayerAudioFocusEnabled(player: MediampPlayer, enabled: Boolean) {
    // 后续可配置 AVAudioSession
}
