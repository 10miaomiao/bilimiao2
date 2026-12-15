package cn.a10miaomiao.bilimiao.compose.platform

import com.a10miaomiao.bilimiao.comm.delegate.player.ScreenOrientationRequest
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIScreen

class IosComposePlatformContext : PlatformContext {
    override fun openUrl(url: String) {
        val nsUrl = NSURL.URLWithString(url) ?: return
        UIApplication.sharedApplication.openURL(
            url = nsUrl,
            options = emptyMap<Any?, Any>(),
            completionHandler = null,
        )
    }

    override fun copyToClipboard(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun shareText(text: String) {
        copyToClipboard(text)
    }

    override fun setKeepScreenOn(enabled: Boolean) {
        UIApplication.sharedApplication.idleTimerDisabled = enabled
    }

    override fun setRequestedOrientation(request: ScreenOrientationRequest) {
        // 后续可接入 UIWindowScene.requestGeometryUpdate
    }

    override fun isPictureInPictureSupported(): Boolean = false

    override fun enterPictureInPictureMode(aspectWidth: Int, aspectHeight: Int, isPlaying: Boolean): Boolean = false

    override fun setPictureInPictureActions(isPlaying: Boolean) {}

    override fun registerPictureInPictureActionReceiver(onTogglePlayPause: () -> Unit): () -> Unit = {}

    override fun getWindowBrightness(): Float = UIScreen.mainScreen.brightness.toFloat()

    override fun setWindowBrightness(brightness: Float) {
        if (brightness >= 0f) {
            UIScreen.mainScreen.brightness = brightness.coerceIn(0f, 1f).toDouble()
        }
    }

    override fun getSystemBrightness(): Float = UIScreen.mainScreen.brightness.toFloat()
}
