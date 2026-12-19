package cn.a10miaomiao.bilimiao.compose.platform

import com.a10miaomiao.bilimiao.comm.delegate.player.ScreenOrientationRequest
import com.a10miaomiao.bilimiao.comm.utils.MiaoLogger
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceOrientation
import platform.UIKit.UIInterfaceOrientationMask
import platform.UIKit.UIInterfaceOrientationMaskAllButUpsideDown
import platform.UIKit.UIInterfaceOrientationMaskLandscape
import platform.UIKit.UIInterfaceOrientationMaskLandscapeLeft
import platform.UIKit.UIInterfaceOrientationMaskLandscapeRight
import platform.UIKit.UIInterfaceOrientationMaskPortrait
import platform.UIKit.UIPasteboard
import platform.UIKit.UIScreen
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.UIWindowSceneGeometryPreferencesIOS
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * iOS 屏幕方向状态中心，供 [IosComposePlatformContext] 与 Swift 侧 AppDelegate 共享。
 *
 * AppDelegate 在 `application(_:supportedInterfaceOrientationsFor:)` 中读取
 * [supportedInterfaceOrientations] 返回当前允许的屏幕方向掩码。
 */
object IosOrientationManager {
    var supportedInterfaceOrientations: UIInterfaceOrientationMask =
        UIInterfaceOrientationMaskAllButUpsideDown
        private set

    fun apply(request: ScreenOrientationRequest) {
        val runOnMain = {
            val allowedMask = when (request) {
                ScreenOrientationRequest.UNSPECIFIED -> UIInterfaceOrientationMaskAllButUpsideDown
                ScreenOrientationRequest.PORTRAIT -> UIInterfaceOrientationMaskPortrait
                ScreenOrientationRequest.SENSOR_LANDSCAPE -> UIInterfaceOrientationMaskLandscape
                ScreenOrientationRequest.LANDSCAPE -> UIInterfaceOrientationMaskLandscapeRight
                ScreenOrientationRequest.REVERSE_LANDSCAPE -> UIInterfaceOrientationMaskLandscapeLeft
            }
            supportedInterfaceOrientations = allowedMask

            val targetMask = if (request == ScreenOrientationRequest.UNSPECIFIED) {
                val deviceOrientation = UIDevice.currentDevice.orientation
                val isDeviceLandscape =
                    deviceOrientation == UIDeviceOrientation.UIDeviceOrientationLandscapeLeft ||
                        deviceOrientation == UIDeviceOrientation.UIDeviceOrientationLandscapeRight
                if (isDeviceLandscape) allowedMask else UIInterfaceOrientationMaskPortrait
            } else {
                allowedMask
            }

            updateWindowScenesOrientation(targetMask)
        }

        if (NSThread.isMainThread) {
            runOnMain()
        } else {
            dispatch_async(dispatch_get_main_queue(), runOnMain)
        }
    }

    private fun updateWindowScenesOrientation(targetMask: UIInterfaceOrientationMask) {
        val scenes = UIApplication.sharedApplication.connectedScenes
        var activeScene: UIWindowScene? = null
        for (scene in scenes) {
            val windowScene = scene as? UIWindowScene ?: continue
            if (windowScene.activationState == UISceneActivationStateForegroundActive || activeScene == null) {
                activeScene = windowScene
            }
            for (window in windowScene.windows) {
                val uiWindow = window as? UIWindow ?: continue
                notifyOrientationUpdate(uiWindow.rootViewController)
            }
        }
        val sceneToUpdate = activeScene ?: return
        val preferences = UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = targetMask)
        sceneToUpdate.requestGeometryUpdateWithPreferences(preferences) { error ->
            if (error != null) {
                MiaoLogger("IosOrientationManager").e("iOS 屏幕方向切换请求失败: ${error.localizedDescription}")
            }
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun notifyOrientationUpdate(viewController: UIViewController?) {
        val selector = NSSelectorFromString("setNeedsUpdateOfSupportedInterfaceOrientations")
        var current = viewController
        while (current != null) {
            if (current.respondsToSelector(selector)) {
                current.performSelector(selector)
            }
            current = current.presentedViewController
        }
    }
}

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
        IosOrientationManager.apply(request)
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
