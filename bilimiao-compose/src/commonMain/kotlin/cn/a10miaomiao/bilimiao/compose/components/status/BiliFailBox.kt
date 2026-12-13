package cn.a10miaomiao.bilimiao.compose.components.status

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import bilimiao.bilimiao_compose.generated.resources.Res
import bilimiao.bilimiao_compose.generated.resources.bili_fail_img
import org.jetbrains.compose.resources.painterResource

@Composable
fun BiliFailBox(
    e: Any,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    val message = remember(e) {
        when (e) {
            is String -> e
            is Exception -> {
                if (e::class.simpleName == "UnknownHostException" ||
                    e.message?.contains("Unable to resolve host", ignoreCase = true) == true
                ) {
                    "无法连接到御坂网络"
                } else {
                    e.message ?: e.toString()
                }
            }
            else -> e.toString()
        }
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            modifier = Modifier
                .widthIn(max = 150.dp)
                .aspectRatio(1f),
            painter = painterResource(Res.drawable.bili_fail_img),
            contentDescription = "fail",
        )
        Text(
            modifier = Modifier.padding(16.dp),
            text = message,
            color = textColor,
        )
    }
}