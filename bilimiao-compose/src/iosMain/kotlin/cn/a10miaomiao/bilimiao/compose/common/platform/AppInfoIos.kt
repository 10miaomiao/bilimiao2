package cn.a10miaomiao.bilimiao.compose.common.platform

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Image as SkiaImage
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

class AppInfoIos(
    override val versionName: String,
    override val versionCode: Long,
    override val appId: Int = 3,
) : AppInfo {
    @OptIn(ExperimentalForeignApi::class)
    @Composable
    override fun AppIcon(modifier: Modifier) {
        val painter = remember {
            val bundle = NSBundle.mainBundle
            val path = bundle.pathForResource("AppIcon60x60@3x", ofType = "png")
                ?: bundle.pathForResource("AppIcon60x60@2x", ofType = "png")
                ?: bundle.pathForResource("AppIcon76x76@2x~ipad", ofType = "png")
                ?: bundle.pathForResource("AppIcon", ofType = "png")
            val data = path?.let { NSData.dataWithContentsOfFile(it) }
            val bytes = data?.let { nsData ->
                ByteArray(nsData.length.toInt()).also { arr ->
                    if (arr.isNotEmpty()) {
                        arr.usePinned { pinned ->
                            memcpy(pinned.addressOf(0), nsData.bytes, nsData.length)
                        }
                    }
                }
            }
            bytes?.let { BitmapPainter(SkiaImage.makeFromEncoded(it).toComposeImageBitmap()) }
        }
        if (painter != null) {
            Image(
                painter = painter,
                contentDescription = "app icon",
                modifier = modifier.clip(RoundedCornerShape(18.dp)),
            )
        } else {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "喵",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}
