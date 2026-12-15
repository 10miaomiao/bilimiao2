package cn.a10miaomiao.bilimiao.compose.common.proxy

import com.a10miaomiao.bilimiao.comm.miao.MiaoJson
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import com.a10miaomiao.bilimiao.comm.proxy.ProxyServerInfo
import kotlinx.coroutines.flow.MutableStateFlow
import platform.Foundation.NSUserDefaults

class ProxyRepositoryIos : ProxyRepository {
    private val fileName = "proxy_server_list.json"
    private val keyUpos = "proxy_upos"

    override val serverListVersion = MutableStateFlow(0)

    override fun saveServer(server: ProxyServerInfo?, index: Int) {
        val list = serverList().toMutableList()
        if (index in list.indices) {
            if (server == null) {
                list.removeAt(index)
            } else {
                list[index] = server
            }
        } else if (server != null) {
            list.add(server)
        }
        PlatformProviders.context.writeFileText(fileName, MiaoJson.toJson(list))
        serverListVersion.value += 1
    }

    override fun serverList(): List<ProxyServerInfo> {
        val jsonStr = PlatformProviders.context.readFileText(fileName) ?: return emptyList()
        return runCatching {
            MiaoJson.fromJson<List<ProxyServerInfo>>(jsonStr)
        }.getOrDefault(emptyList())
    }

    override fun saveUposName(uposName: String) {
        NSUserDefaults.standardUserDefaults.setObject(uposName, forKey = keyUpos)
    }

    override fun uposName(): String {
        return NSUserDefaults.standardUserDefaults.stringForKey(keyUpos) ?: "none"
    }
}
