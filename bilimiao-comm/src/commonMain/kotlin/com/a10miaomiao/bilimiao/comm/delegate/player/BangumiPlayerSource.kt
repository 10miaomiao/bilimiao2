package com.a10miaomiao.bilimiao.comm.delegate.player


import bilibili.community.service.dm.v1.DMGRPC
import bilibili.community.service.dm.v1.DmViewReq
import bilibili.pgc.gateway.player.v2.PlayURLGRPC
import bilibili.pgc.gateway.player.v2.PlayViewReq
import bilibili.pgc.gateway.player.v2.CodeType
import bilibili.pgc.gateway.player.v2.Stream
import com.a10miaomiao.bilimiao.comm.datastore.SettingConstants
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.DashSource
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceIds
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.SubtitleSourceInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.selectDashVideo
import com.a10miaomiao.bilimiao.comm.delegate.player.source.SourceUrlSet
import com.a10miaomiao.bilimiao.comm.exception.DabianException
import com.a10miaomiao.bilimiao.comm.network.ApiHelper
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.BiliGRPCHttp
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp
import com.a10miaomiao.bilimiao.comm.proxy.ProxyServerInfo
import com.a10miaomiao.bilimiao.comm.utils.CompressionTools
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class BangumiPlayerSource(
    val sid: String,
    val epid: String,
    val aid: String,
    override val id: String,
    override val title: String,
    override val coverUrl: String,
    override val ownerId: String,
    override val ownerName: String,
): BasePlayerSource() {

    var episodes = emptyList<EpisodeInfo>()

    override suspend fun getPlayerUrl(quality: Int, fnval: Int): PlayerSourceInfo {
        val codecId = SettingConstants.playerDecoderToCodecId(decoder)
        val proxy = proxyServer
        if (proxy != null) {
            return getProxyPlayerUrl(proxy, quality, fnval, codecId)
        }
        // grpc
        getGrpcPlayerUrl(quality, fnval, codecId)?.let {
            return it
        }
        // 如果grpc api获取失败则使用旧版api
        val res = BiliApiService.playerAPI.getBangumiUrl(
            epid, id, quality, fnval
        )
        return defaultPlayerSource.also {
            it.lastPlayCid = res.last_play_cid ?: ""
            it.lastPlayTime = res.last_play_time ?: 0
            it.quality = res.quality
            it.acceptList = res.accept_quality.mapIndexed { index, i ->
                PlayerSourceInfo.AcceptInfo(i, res.accept_description[index])
            }
            it.header = mapOf(
                "User-Agent" to BiliApiService.playerAPI.DEFAULT_USER_AGENT,
            )
            val dash = res.dash
            if (dash != null) {
                it.duration = dash.duration * 1000L
                // 选取规则与 DashSource.getMDPUrl 内部保持一致：换源要给「实际会播的那条流」
                // 测速，否则会把另一条 rep 的地址塞进按本条 rep 生成的 MPD
                val dashVideo = selectDashVideo(dash.video, res.quality, codecId)
                    ?: throw Exception("未找到可播放的dash视频")
                it.height = dashVideo.height
                it.width = dashVideo.width
                val audioDash = dash.audio?.firstOrNull()
                val resolved = resolveSourceUrls(
                    video = SourceUrlSet(dashVideo.base_url, dashVideo.backup_url ?: emptyList()),
                    audio = audioDash?.let { SourceUrlSet(it.base_url, it.backup_url ?: emptyList()) },
                    headers = it.header,
                )
                val dashSource = DashSource(
                    selectedVideoUrl = resolved.videoUrl,
                    selectedAudioUrl = resolved.audioUrl,
                )
                it.url = dashSource.getMDPUrl(
                    dashData = dash,
                    quality = res.quality,
                    codecId = codecId,
                )
            } else {
                val durl = res.durl!!
                if (durl.size == 1) {
                    it.duration = durl[0].length
                    it.url = if (uposHost.isNotBlank()) {
                        UrlUtil.replaceHost(durl[0].url, uposHost)
                    } else { durl[0].url }
                } else {
                    var duration = 0L
                    it.url = "[concatenating]\n" + durl.joinToString("\n") { d ->
                        duration += d.length
                        if (uposHost.isNotBlank()) {
                            UrlUtil.replaceHost(d.url, uposHost)
                        } else { d.url }
                    }
                    it.duration = duration
                }

            }
        }
    }

    private suspend fun getGrpcPlayerUrl(quality: Int, fnval: Int, codecId: Int?): PlayerSourceInfo? {
        val result = BiliGRPCHttp.request {
            val req = PlayViewReq(
                seasonId = sid.toLong(),
                epid = epid.toLong(),
                cid = id.toLong(),
                qn = quality.toLong(),
                fnver = 0,
                fnval = fnval,
                fourk = true,
                forceHost = 2,
                download = 0,
                // pgc 的 CodeType 没有 AV1 选项，AV1 交给下面的 codecid 过滤尽力匹配
                preferCodecType = when (codecId) {
                    7 -> CodeType.CODE264
                    12 -> CodeType.CODE265
                    else -> CodeType.NOCODE
                },
            )
            PlayURLGRPC.playView(req)
        }.awaitCall()
        val videoInfo = result.videoInfo ?: return null
        val playerSource = defaultPlayerSource
        result.business?.dimension?.let {
            playerSource.height = it.height
            playerSource.width = it.width
        }
        val availableStreamList = videoInfo.streamList.filter {
            it.content != null
        }
        if (availableStreamList.isEmpty()) {
            return null
        }
        playerSource.header = mapOf(
            "User-Agent" to "Mozilla/5.0 BiliDroid/1.41.0 (bbcallen@gmail.com)",
        )
        playerSource.acceptList = availableStreamList.map {
            val acceptInfo = it.info!!
            PlayerSourceInfo.AcceptInfo(
                acceptInfo.quality,
                acceptInfo.newDescription
            )
        }
        // 强制编码时优先只保留对应 codecid 的 DASH 流；服务端没给该编码就退回全部，
        // 避免「选了 AVC 却实际播了 HEVC」在老旧设备上绿屏
        val codecStreamList = codecId?.let { cid ->
            availableStreamList.filter { stream ->
                val dashVideo = stream.content as? Stream.Content.DashVideo
                dashVideo == null || dashVideo.value.codecid == cid
            }.ifEmpty { availableStreamList }
        } ?: availableStreamList
        val stream = codecStreamList.firstOrNull {
            it.info?.quality == quality
        } ?: codecStreamList.firstOrNull()
        val streamContent = stream?.content ?: return null
        playerSource.quality = stream.info?.quality ?: videoInfo.quality
        playerSource.duration = videoInfo.timelength
        when (streamContent) {
            is Stream.Content.DashVideo -> {
                val dash = streamContent.value
                val dashAudio = videoInfo.dashAudio
                val audio = dashAudio.firstOrNull {
                    it.id == dash.audioId && it.baseUrl.isNotEmpty()
                } ?: dashAudio.firstOrNull { it.baseUrl.isNotEmpty() }
                playerSource.height = dash.height
                playerSource.width = dash.width
                val resolved = resolveSourceUrls(
                    video = SourceUrlSet(dash.baseUrl, dash.backupUrl),
                    audio = audio?.let { SourceUrlSet(it.baseUrl, it.backupUrl) },
                    headers = playerSource.header,
                )
                //  无法获取Segment Base放弃手动生成MDP XML方案
//                playerSource.url = DashSource().getMDPUrl(
//                    videoId = videoInfo.quality,
//                    videoFormat = videoInfo.format,
//                    video = dash,
//                    audio = audio,
//                    durationMs = videoInfo.timelength,
//                )
                playerSource.url = if (audio == null) {
                    resolved.videoUrl
                } else {
                    "[merging]\n${resolved.videoUrl}\n${resolved.audioUrl}"
                }
            }
            is Stream.Content.SegmentVideo -> {
                val durl = streamContent.value
                playerSource.url = "[concatenating]\n" + durl.segment.joinToString("\n") { it.url }
            }
        }
        return playerSource
    }

    suspend fun getProxyPlayerUrl(
        proxy: ProxyServerInfo,
        quality: Int,
        fnval: Int,
        codecId: Int?,
    ): PlayerSourceInfo {
        val res = BiliApiService
            .playerAPI
            .getProxyBangumiUrl(
                epid, id, quality, fnval, proxy
            )
        return PlayerSourceInfo().also {
            it.lastPlayCid = res.last_play_cid ?: ""
            it.lastPlayTime = res.last_play_time ?: 0
            it.quality = res.quality
            it.acceptList = res.accept_quality.mapIndexed { index, i ->
                PlayerSourceInfo.AcceptInfo(i, res.accept_description[index])
            }
            val dash = res.dash
            it.header = mapOf(
                "User-Agent" to BiliApiService.playerAPI.DEFAULT_USER_AGENT,
            )
            if (dash != null) {
                it.duration = dash.duration * 1000L
                // 选取规则与 DashSource.getMDPUrl 内部保持一致：换源要给「实际会播的那条流」
                // 测速，否则会把另一条 rep 的地址塞进按本条 rep 生成的 MPD
                val dashVideo = selectDashVideo(dash.video, res.quality, codecId)
                    ?: throw Exception("未找到可播放的dash视频")
                it.height = dashVideo.height
                it.width = dashVideo.width
                val audioDash = dash.audio?.firstOrNull()
                val resolved = resolveSourceUrls(
                    video = SourceUrlSet(dashVideo.base_url, dashVideo.backup_url ?: emptyList()),
                    audio = audioDash?.let { SourceUrlSet(it.base_url, it.backup_url ?: emptyList()) },
                    headers = it.header,
                )
                val dashSource = DashSource(
                    selectedVideoUrl = resolved.videoUrl,
                    selectedAudioUrl = resolved.audioUrl,
                )
                it.url = dashSource.getMDPUrl(
                    dashData = dash,
                    quality = res.quality,
                    codecId = codecId,
                )
            } else {
                val durl = res.durl!!
                if (durl.size == 1) {
                    it.duration = durl[0].length
                    it.url = if (uposHost.isNotBlank()) {
                        UrlUtil.replaceHost(durl[0].url, uposHost)
                    } else { durl[0].url }
                } else {
                    var duration = 0L
                    it.url = "[concatenating]\n" + durl.joinToString("\n") { d ->
                        duration += d.length
                        if (uposHost.isNotBlank()) {
                            UrlUtil.replaceHost(d.url, uposHost)
                        } else { d.url }
                    }
                    it.duration = duration
                }

            }
        }
    }
    override fun getSourceIds(): PlayerSourceIds {
        return PlayerSourceIds(
            cid = id,
            sid = sid,
            epid = epid,
            aid = aid,
        )
    }

    override suspend fun getSubtitles(): List<SubtitleSourceInfo> {
        try {
            val req = DmViewReq(
                pid = aid.toLong(),
                oid = id.toLong(),
                type = 1,
                spmid = "pgc.pgc-video-detail.0.0"
            )
            val res = BiliGRPCHttp.request {
                DMGRPC.dmView(req)
            }.awaitCall()
            val subtitle = res.subtitle
            return if (subtitle == null) {
                listOf()
            } else {
                subtitle.subtitles.map {
                    SubtitleSourceInfo(
                        id = it.id.toString(),
                        lan = it.lan,
                        lan_doc = it.lanDoc,
                        subtitle_url = it.subtitleUrl,
                        ai_status = it.aiStatus.value,
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return emptyList()
    }

    override suspend fun historyReport(progress: Long) {
        try {
            val realtimeProgress = progress.toString()  // 秒数
            MiaoHttp.request {
                url = "https://api.bilibili.com/x/v2/history/report"
                formBody = ApiHelper.createParams(
                    "aid" to aid,
                    "cid" to id,
                    "epid" to epid,
                    "sid" to sid,
                    "progress" to realtimeProgress,
                    "realtime" to realtimeProgress,
                    "type" to "4",
                    "sub_type" to "1",
                )
                method = MiaoHttp.POST
            }.awaitCall()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun next(): BasePlayerSource? = getEpisodeSource(offset = 1)

    override fun previous(): BasePlayerSource? = getEpisodeSource(offset = -1)

    private fun getEpisodeSource(offset: Int): BasePlayerSource? {
        val index = episodes.indexOfFirst { it.cid == id }
        if (index == -1) return null
        val targetIndex = index + offset
        if (targetIndex in episodes.indices) {
            val targetEpisode = episodes[targetIndex]
            val targetPlayerSource = BangumiPlayerSource(
                sid = sid,
                epid = targetEpisode.epid,
                aid = targetEpisode.aid,
                id = targetEpisode.cid,
                title = targetEpisode.index_title.ifBlank { targetEpisode.index },
                coverUrl = targetEpisode.cover,
                ownerId = ownerId,
                ownerName = ownerName,
            )
            targetPlayerSource.episodes = episodes
            return targetPlayerSource
        }
        return null
    }

    /**
     * 番剧弹幕获取：保留"答辩"内容拦截逻辑 (sid="26257")
     */
    override suspend fun getDanmakuParser(): cn.a10miaomiao.bilimiao.danmaku.parser.BaseDanmakuParser? {
        if (sid == "26257") {
            // 答辩就不要看了
            throw DabianException()
        }
        return super.getDanmakuParser()
    }

    data class EpisodeInfo(
        val epid: String,
        val aid: String,
        val cid: String,
        val cover: String,
        val index: String,
        val index_title: String,
        val badge: String,
        val badge_info: EpisodeBadgeInfo,
    )

    data class EpisodeBadgeInfo(
        val bg_color: String,
        val bg_color_night: String,
        val text: String,
    )

}
