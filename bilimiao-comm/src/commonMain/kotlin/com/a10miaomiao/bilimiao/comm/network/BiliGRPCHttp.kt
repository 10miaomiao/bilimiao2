package com.a10miaomiao.bilimiao.comm.network

import bilibili.grpc.GRPCMethod
import com.a10miaomiao.bilimiao.comm.BilimiaoCommCore
import com.a10miaomiao.bilimiao.comm.utils.CompressionTools
import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.content.ByteArrayContent
import pbandk.Message
import pbandk.decodeFromByteArray
import pbandk.encodeToByteArray

class BiliGRPCHttp<ReqT : Message, RespT : Message>(
    val method: GRPCMethod<ReqT, RespT>,
) {

    companion object {
        private var baseUrl = ApiHelper.GRPC_BASE

        private val client: HttpClient by lazy {
            HttpClient()
        }

        private val grpcContentType = ContentType.parse(BiliHeaders.GRPCContentType)

        inline fun <ReqT : Message, RespT : Message> request(
            methodGetter: () -> GRPCMethod<ReqT, RespT>,
        ) = BiliGRPCHttp(methodGetter())
    }

    var needToken = true

    private suspend fun parseResponse(res: HttpResponse): RespT {
        val rawBytes = res.readRawBytes()
        val payload = if (rawBytes.size > 5) {
            rawBytes.copyOfRange(5, rawBytes.size)
        } else {
            ByteArray(0)
        }
        val decodedBytes = if (res.headers[BiliHeaders.GRPCEncoding] == BiliHeaders.GRPCEncodingGZIP) {
            CompressionTools.decompressGzip(payload)
        } else {
            payload
        }
        return method.respMessageCompanion.decodeFromByteArray(decodedBytes)
    }

    suspend fun awaitCall(): RespT {
        miaoLogger().d(
            "name" to method.name,
            "reqMessage" to method.reqMessage,
        )
        val url = baseUrl + method.name
        val messageBytes = method.reqMessage.encodeToByteArray()
        // gRPC 帧头：1 字节压缩标志 + 4 字节大端长度
        val len = messageBytes.size
        val bodyBytes = ByteArray(5 + len)
        bodyBytes[0] = 0
        bodyBytes[1] = ((len ushr 24) and 0xFF).toByte()
        bodyBytes[2] = ((len ushr 16) and 0xFF).toByte()
        bodyBytes[3] = ((len ushr 8) and 0xFF).toByte()
        bodyBytes[4] = (len and 0xFF).toByte()
        messageBytes.copyInto(bodyBytes, destinationOffset = 5)

        val token = BilimiaoCommCore.instance.loginInfo?.token_info?.access_token ?: ""
        val response = client.post(url) {
            if (needToken && token.isNotBlank()) {
                header(BiliHeaders.Authorization, BiliHeaders.Identify + " " + token)
                BilimiaoCommCore.instance.loginInfo?.token_info?.let {
                    header(BiliHeaders.BiliMid, it.mid.toString())
                }
            }
            header(BiliHeaders.UserAgent, ApiHelper.USER_AGENT)
            header(BiliHeaders.AppKey, BiliGRPCConfig.mobileApp)
            header(BiliHeaders.BiliDevice, BiliGRPCConfig.getDeviceBin())
            header(BiliHeaders.BiliFawkes, BiliGRPCConfig.getFawkesreqBin())
            header(BiliHeaders.BiliLocale, BiliGRPCConfig.getLocaleBin())
            header(BiliHeaders.BiliMeta, BiliGRPCConfig.getMetadataBin(token))
            header(BiliHeaders.BiliNetwork, BiliGRPCConfig.getNetworkBin())
            header(BiliHeaders.BiliRestriction, BiliGRPCConfig.getRestrictionBin())
            header(BiliHeaders.GRPCAcceptEncodingKey, BiliHeaders.GRPCAcceptEncodingValue)
            header(BiliHeaders.GRPCTimeOutKey, BiliHeaders.GRPCTimeOutValue)
            header(BiliHeaders.Envoriment, BiliGRPCConfig.envorienment)
            header(BiliHeaders.TransferEncodingKey, BiliHeaders.TransferEncodingValue)
            header(BiliHeaders.TEKey, BiliHeaders.TEValue)
            header(BiliHeaders.Buvid, BilimiaoCommCore.instance.getBilibiliBuvid())
            setBody(ByteArrayContent(bodyBytes, grpcContentType))
        }
        return parseResponse(response)
    }
}
