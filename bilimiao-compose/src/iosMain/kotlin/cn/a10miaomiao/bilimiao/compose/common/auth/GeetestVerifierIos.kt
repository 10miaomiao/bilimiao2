package cn.a10miaomiao.bilimiao.compose.common.auth

import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster

class GeetestVerifierIos : GeetestVerifier {
    override fun startVerification(callback: GeetestCallback) {
        GlobalToaster.show("iOS 暂不支持极验人机验证，请使用扫码或网页登录")
    }
}
