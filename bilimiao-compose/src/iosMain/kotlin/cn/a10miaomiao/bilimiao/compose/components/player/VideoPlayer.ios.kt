package cn.a10miaomiao.bilimiao.compose.components.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.a10miaomiao.bilimiao.comm.delegate.player.BiliAVKitMediampPlayer
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.avkit.AVKitMediampPlayer
import org.openani.mediamp.avkit.AVKitMediampPlayerSurface

/**
 * iOS 端 actual：基于 mediamp-avkit 的视频画面
 *
 * 使用 [AVKitMediampPlayerSurface]（与 animeko 同款实现），底层 `PlayerUIView`
 * 重写了 `layerClass() = AVPlayerLayer`，使 `AVPlayerLayer` 直接作为 `UIView` 的根图层，
 * 自动随窗口/全屏尺寸变化同步布局，并响应 [org.openani.mediamp.features.VideoAspectRatio] 画面比例模式。
 */
@Composable
actual fun VideoPlayer(
    player: MediampPlayer,
    modifier: Modifier,
) {
    val avKitPlayer = when (player) {
        is BiliAVKitMediampPlayer -> player.mediampDelegate
        else -> player as AVKitMediampPlayer
    }
    AVKitMediampPlayerSurface(avKitPlayer, modifier)
}
