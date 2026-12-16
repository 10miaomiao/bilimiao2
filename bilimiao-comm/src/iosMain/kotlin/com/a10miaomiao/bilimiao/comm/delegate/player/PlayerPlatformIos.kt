package com.a10miaomiao.bilimiao.comm.delegate.player

import kotlinx.coroutines.Dispatchers
import org.openani.mediamp.MediampPlayer

actual fun createMediampPlayer(): MediampPlayer {
    return BiliAVKitMediampPlayer(Dispatchers.Main)
}

actual fun setExternalAudioTrack(
    player: MediampPlayer,
    videoUrl: String,
    audioUrl: String?,
    headers: Map<String, String>,
) {
    val biliPlayer = player as? BiliAVKitMediampPlayer ?: return
    biliPlayer.setExternalAudioTrack(videoUrl, audioUrl, headers)
}

actual fun updateMediaSessionMetadata(
    player: MediampPlayer,
    title: String?,
    artist: String?,
    artworkUri: String?,
) {
    val biliPlayer = player as? BiliAVKitMediampPlayer ?: return
    biliPlayer.updateNowPlayingMetadata(title, artist)
}

actual fun setPlayerVolume(player: MediampPlayer, volume: Int) {
    val biliPlayer = player as? BiliAVKitMediampPlayer ?: return
    biliPlayer.setVolumePercent(volume)
}

actual fun setPlayerAudioFocusEnabled(player: MediampPlayer, enabled: Boolean) {
    val biliPlayer = player as? BiliAVKitMediampPlayer ?: return
    biliPlayer.setAudioFocusEnabled(enabled)
}
