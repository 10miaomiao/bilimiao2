package cn.a10miaomiao.bilimiao.compose.common.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders

@Composable
actual fun rememberTextFilePicker(): TextFilePicker {
    return remember {
        object : TextFilePicker {
            override fun saveText(suggestedName: String, content: String, onResult: (Boolean) -> Unit) {
                val ok = runCatching {
                    PlatformProviders.context.writeFileText(suggestedName, content)
                }.isSuccess
                onResult(ok)
            }

            override fun openText(onResult: (String?) -> Unit) {
                onResult(null)
            }
        }
    }
}
