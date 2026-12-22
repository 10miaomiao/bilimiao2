package com.a10miaomiao.bilimiao.comm.delegate.player

import bilibili.app.playurl.v1.CodeType
import bilibili.app.playurl.v1.PlayURLGRPC
import bilibili.app.playurl.v1.PlayViewReq
import bilibili.app.playurl.v1.Stream
import bilibili.community.service.dm.v1.DMGRPC
import bilibili.community.service.dm.v1.DmViewReq
import com.a10miaomiao.bilimiao.comm.datastore.SettingConstants
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.DashSource
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceIds
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.SubtitleSourceInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.selectDashVideo
import com.a10miaomiao.bilimiao.comm.delegate.player.source.SourceUrlSet
import com.a10miaomiao.bilimiao.comm.network.ApiHelper
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.BiliGRPCHttp
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp
import com.a10miaomiao.bilimiao.comm.utils.miaoLogger

open class VideoPlayerSource(
    override val mainTitle: String,
    override val title: String,
    override val coverUrl: String,
    var aid: String,
    override var id: String,
    override val ownerId: String,
    override val ownerName: String,
): BasePlayerSource() {

    var pages = emptyList<PageInfo>()

    override suspend fun getPlayerUrl(quality: Int, fnval: Int): PlayerSourceInfo {
        val codecId = SettingConstants.playerDecoderToCodecId(decoder)
        getGrpcPlayerUrl(quality, fnval, codecId)?.let {
            return it
        }
        val res = BiliApiService.playerAPI
            .getVideoPalyUrl(aid, id, quality, fnval)

        return defaultPlayerSource.also {
            it.lastPlayCid = res.last_play_cid ?: ""
            it.lastPlayTime = res.last_play_time ?: 0
            it.quality = res.quality
            it.acceptList = res.accept_quality.mapIndexed { index, i ->
                PlayerSourceInfo.AcceptInfo(i, res.accept_description[index])
            }
            val dash = res.dash
            it.header = mapOf(
                "Referer" to BiliApiService.playerAPI.DEFAULT_REFERER,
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
                    it.url = durl[0].url
                } else {
                    var duration = 0L
                    it.url = "[concatenating]\n" + durl.joinToString("\n") { d ->
                        duration += d.length
                        d.url
                    }
                    it.duration = duration
                }

            }
        }
    }

    private suspend fun getGrpcPlayerUrl(quality: Int, fnval: Int, codecId: Int?): PlayerSourceInfo? {
        val result = BiliGRPCHttp.request {
            val req = PlayViewReq(
                aid = aid.toLong(),
                cid = id.toLong(),
                qn = quality.toLong(),
                download = 0,
                fnval = fnval,
                fnver = 0,
                forceHost = 2,
                fourk = true,
                preferCodecType = when (codecId) {
                    7 -> CodeType.CODE264
                    12 -> CodeType.CODE265
                    13 -> CodeType.CODEAV1
                    else -> CodeType.NOCODE
                },
            )
            PlayURLGRPC.playView(req)
        }.awaitCall()
        val videoInfo = result.videoInfo ?: return null
        val playerSource = defaultPlayerSource
        val availableStreamList = videoInfo.streamList.filter {
            it.content != null
        }
        playerSource.header = mapOf(
            "User-Agent" to "Mozilla/5.0 BiliDroid/1.41.0 (bbcallen@gmail.com)",
        )
        if (availableStreamList.isEmpty()) {
            return null
        }
        playerSource.acceptList = availableStreamList.map {
            val acceptInfo = it.streamInfo!!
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
            it.streamInfo?.quality == quality
        } ?: codecStreamList.firstOrNull()
        val streamContent = stream?.content ?: return null
        playerSource.quality = stream.streamInfo?.quality ?: videoInfo.quality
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
                playerSource.url = if (resolved.audioUrl == null) {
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
        miaoLogger().d(
            "获取播放器地址成功",
            "url" to playerSource.url,
            "header" to playerSource.header,)
        return playerSource
    }

    override fun getSourceIds(): PlayerSourceIds {
        return PlayerSourceIds(
            cid = id,
            aid = aid,
        )
    }

    override suspend fun getSubtitles(): List<SubtitleSourceInfo> {
        try {
            val req = DmViewReq(
                pid = aid.toLong(),
                oid = id.toLong(),
                type = 1,
                spmid = "main.ugc-video-detail.0.0"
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
            val realtimeProgress = progress.toString()
            MiaoHttp.request {
                url = "https://api.bilibili.com/x/v2/history/report"
                formBody = ApiHelper.createParams(
                    "aid" to aid,
                    "cid" to id,
                    "progress" to realtimeProgress,
                    "realtime" to realtimeProgress,
                    "type" to "3"
                )
                method = MiaoHttp.POST
            }.awaitCall()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun next(): BasePlayerSource? = getPageSource(offset = 1)

    override fun previous(): BasePlayerSource? = getPageSource(offset = -1)

    private fun getPageSource(offset: Int): BasePlayerSource? {
        val index = pages.indexOfFirst { it.cid == id }
        if (index == -1) return null
        val targetIndex = index + offset
        if (targetIndex in pages.indices) {
            val targetPage = pages[targetIndex]
            val targetPlayerSource = VideoPlayerSource(
                mainTitle = mainTitle,
                title = targetPage.title,
                coverUrl = coverUrl,
                aid = aid,
                id = targetPage.cid,
                ownerId = ownerId,
                ownerName = ownerName,
            )
            targetPlayerSource.pages = pages
            return targetPlayerSource
        }
        return null
    }

    data class PageInfo(
        val cid: String,
        val title: String,
    )

}

expect fun createVideoPlayerSource(
    mainTitle: String,
    title: String,
    coverUrl: String,
    aid: String,
    id: String,
    ownerId: String,
    ownerName: String,
): VideoPlayerSource
