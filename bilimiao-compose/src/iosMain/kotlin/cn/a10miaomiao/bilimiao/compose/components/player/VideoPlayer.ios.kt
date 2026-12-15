package cn.a10miaomiao.bilimiao.compose.components.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.a10miaomiao.bilimiao.comm.delegate.player.IosAVMediampPlayer
import kotlinx.cinterop.ExperimentalForeignApi
import org.openani.mediamp.MediampPlayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVPlayerLayer
import platform.UIKit.UIColor
import platform.UIKit.UIView

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun VideoPlayer(
    player: MediampPlayer,
    modifier: Modifier,
) {
    val avPlayer = (player as? IosAVMediampPlayer)?.avPlayer
    UIKitView(
        factory = {
            val container = UIView()
            container.backgroundColor = UIColor.blackColor
            if (avPlayer != null) {
                val playerLayer = AVPlayerLayer.playerLayerWithPlayer(avPlayer)
                playerLayer.videoGravity = AVLayerVideoGravityResizeAspect
                playerLayer.frame = container.bounds
                container.layer.addSublayer(playerLayer)
            }
            container
        },
        update = { container ->
            val sublayers = container.layer.sublayers
            if (sublayers != null) {
                for (layer in sublayers) {
                    (layer as? AVPlayerLayer)?.frame = container.bounds
                }
            }
        },
        modifier = modifier,
    )
}
