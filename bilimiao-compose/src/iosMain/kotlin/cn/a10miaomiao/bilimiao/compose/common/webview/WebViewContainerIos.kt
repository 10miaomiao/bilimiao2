package cn.a10miaomiao.bilimiao.compose.common.webview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun WebViewContainer(
    url: String,
    modifier: Modifier,
    config: WebViewConfig,
    callbacks: WebViewCallbacks,
    onHandleReady: (WebViewHandle) -> Unit,
) {
    val webView = remember {
        val wkConfig = WKWebViewConfiguration()
        WKWebView(frame = CGRectZero.readValue(), configuration = wkConfig)
    }

    val handle = remember(webView) {
        object : WebViewHandle {
            override fun loadUrl(url: String) {
                NSURL.URLWithString(url)?.let { nsUrl ->
                    webView.loadRequest(NSURLRequest.requestWithURL(nsUrl))
                }
            }

            override fun reload() {
                webView.reload()
            }

            override fun goBack() {
                if (webView.canGoBack) {
                    webView.goBack()
                }
            }

            override fun canGoBack(): Boolean = webView.canGoBack

            override fun stopLoading() {
                webView.stopLoading()
            }

            override fun addJavascriptInterface(name: String, handler: (String) -> Unit) {}

            override fun removeJavascriptInterface(name: String) {}

            override fun evaluateJavascript(script: String, callback: ((String?) -> Unit)?) {
                webView.evaluateJavaScript(script) { result, _ ->
                    callback?.invoke(result?.toString())
                }
            }
        }
    }

    LaunchedEffect(handle) {
        onHandleReady(handle)
    }

    LaunchedEffect(url) {
        if (url.isNotBlank()) {
            handle.loadUrl(url)
        }
    }

    UIKitView(
        factory = { webView },
        modifier = modifier,
    )
}
