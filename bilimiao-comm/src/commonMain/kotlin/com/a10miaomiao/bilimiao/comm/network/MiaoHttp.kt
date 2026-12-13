package com.a10miaomiao.bilimiao.comm.network

import com.a10miaomiao.bilimiao.comm.BilimiaoCommCore
import com.a10miaomiao.bilimiao.comm.miao.MiaoJson
import com.a10miaomiao.bilimiao.comm.platform.PlatformProviders
import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.TextContent

class MiaoHttp(var url: String? = null) {
    val headers = mutableMapOf<String, String>()
    var method = GET

    var body: ByteArray? = null
    var bodyContentType: ContentType = ContentType.Application.OctetStream
    var formBody: Map<String, String?>? = null

    private fun getCookie(url: String?): String {
        return url?.let { PlatformProviders.cookieProvider.getCookie(it) } ?: ""
    }

    suspend fun awaitCall(): HttpResponse {
        val targetUrl = requireNotNull(url) { "MiaoHttp url must not be null" }
        miaoLogger().d(
            "method" to method,
            "url" to targetUrl,
            "formBody" to formBody,
        )
        return client.request(targetUrl) {
            this.method = when (this@MiaoHttp.method.uppercase()) {
                POST -> HttpMethod.Post
                "PUT" -> HttpMethod.Put
                "DELETE" -> HttpMethod.Delete
                "PATCH" -> HttpMethod.Patch
                "HEAD" -> HttpMethod.Head
                else -> HttpMethod.Get
            }
            header(HttpHeaders.UserAgent, ApiHelper.USER_AGENT)
            header(HttpHeaders.Referrer, ApiHelper.REFERER)
            header("buvid", BilimiaoCommCore.instance.getBilibiliBuvid())
            if ("bilibili.com" in targetUrl) {
                header("env", "prod")
                header("app-key", "android_hd")
                BilimiaoCommCore.instance.loginInfo?.token_info?.let {
                    header("x-bili-mid", it.mid.toString())
                }
            }
            val cookie = getCookie(targetUrl)
            if (cookie.isNotBlank()) {
                header(HttpHeaders.Cookie, cookie)
            }
            for ((key, value) in this@MiaoHttp.headers) {
                header(key, value)
            }

            val rawBody = this@MiaoHttp.body
            val form = this@MiaoHttp.formBody
            if (rawBody != null) {
                setBody(ByteArrayContent(rawBody, bodyContentType))
            } else if (form != null) {
                val bodyStr = ApiHelper.urlencode(form)
                setBody(TextContent(bodyStr, ContentType.Application.FormUrlEncoded))
            }
        }
    }

    companion object {
        internal val client: HttpClient by lazy {
            HttpClient()
        }

        fun request(url: String? = null, init: (MiaoHttp.() -> Unit)? = null) = MiaoHttp(url).apply {
            init?.invoke(this)
        }

        suspend fun HttpResponse.string(): String {
            return this.bodyAsText()
        }

        suspend fun HttpResponse.bytes(): ByteArray {
            return this.readRawBytes()
        }

        suspend inline fun <reified T> HttpResponse.json(isLog: Boolean = false): T {
            val jsonStr = this.string()
            if (isLog) {
                miaoLogger() debug jsonStr
            }
            return MiaoJson.fromJson(jsonStr)
        }

        const val GET = "GET"
        const val POST = "POST"
    }
}
