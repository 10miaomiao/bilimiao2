package com.a10miaomiao.bilimiao.comm.delegate.player

import cn.a10miaomiao.bilimiao.danmaku.parser.BaseDanmakuParser
import com.a10miaomiao.bilimiao.comm.datastore.SettingConstants
import com.a10miaomiao.bilimiao.comm.datastore.SettingPreferences
import com.a10miaomiao.bilimiao.comm.datastore.mapPreferences
import com.a10miaomiao.bilimiao.comm.entity.player.SubtitleJsonInfo
import com.a10miaomiao.bilimiao.comm.entity.player.toVideoPlayerSource
import com.a10miaomiao.bilimiao.comm.exception.AreaLimitException
import com.a10miaomiao.bilimiao.comm.network.BiliApiService
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp
import com.a10miaomiao.bilimiao.comm.network.MiaoHttp.Companion.json
import com.a10miaomiao.bilimiao.comm.proxy.ProxyServerInfo
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import com.a10miaomiao.bilimiao.comm.store.PlayListStore
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import com.a10miaomiao.bilimiao.comm.toast.ToastPosition
import com.a10miaomiao.bilimiao.comm.utils.CompressionTools
import com.a10miaomiao.bilimiao.comm.utils.UrlUtil
import com.a10miaomiao.bilimiao.comm.utils.miaoLogger
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.LocalDanmakuInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlaybackState
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlaybackStatus
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceIds
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceState
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.SubtitleItem
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.SubtitleSourceInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.features.PlaybackSpeed
import org.openani.mediamp.source.UriMediaData
import org.openani.mediamp.playUri

/**
 * 跨平台播放器代理实现
 *
 * 安卓端和桌面端共用的播放器核心逻辑，基于 [MediampPlayer] 抽象层。
 * 平台差异由 [createMediampPlayer]、[setExternalAudioTrack]、[setPlayerVolume] 等
 * expect/actual 函数处理。
 *
 * 此类替代原 [DesktopPlayerDelegate] (桌面) 和 [PlayerDelegate2] (安卓, 基于 GSY)，
 * 统一两端的播放、暂停、跳转、清晰度切换、弹幕加载、播放完成等行为。
 *
 * 参考实现：animeko (org.openani.mediamp) 的 VideoScaffold + MediampPlayer 模式。
 */
class PlayerDelegateImpl(
    private val playerStore: PlayerStore,
    private val playListStore: PlayListStore,
    isLockScreenOrientationPortraitProvider: () -> Boolean = { false },
    /** 把全屏控制器的方向请求应用到平台窗口（入口注入；桌面默认 no-op） */
    setRequestedOrientation: (ScreenOrientationRequest) -> Unit = {},
) : BasePlayerDelegate {

    /**
     * 播放会话（进程级）
     *
     * 播放器实例、播放状态与长期存活的协程都归会话所有，本类只是它的门面：
     * Activity 重建（切换深色模式、修改屏幕密度、系统回收）只会重建门面，
     * 正在进行的播放不受影响，也不会产生第二个播放器实例。
     */
    private val session = PlayerSession.shared

    // 播放器实例（归会话所有，跨界面存活）
    private val _mediampPlayer get() = session.mediampPlayer
    override val mediampPlayer: MediampPlayer? get() = session.mediampPlayer

    override var onShowPlayerChanged: ((Boolean) -> Unit)? = null

    private val coroutineScope get() = session.coroutineScope
    private var progressJob: Job?
        get() = session.progressJob
        set(value) {
            session.progressJob = value
        }

    /** 字幕内容加载任务（下载字幕 JSON 并解析） */
    private var subtitleLoadJob: Job?
        get() = session.subtitleLoadJob
        set(value) {
            session.subtitleLoadJob = value
        }

    /** 字幕加载请求序号，用于丢弃过期请求（快速切换字幕/切换视频时防止旧结果写回） */
    private var subtitleRequestId: Int
        get() = session.subtitleRequestId
        set(value) {
            session.subtitleRequestId = value
        }

    /** 播放器原生状态订阅协程（mediamp playbackState → PlaybackStatus） */
    private var playbackStateJob: Job?
        get() = session.playbackStateJob
        set(value) {
            session.playbackStateJob = value
        }

    /** 全屏与屏幕方向控制器 */
    override val fullscreenController = FullscreenController(
        scope = session.coroutineScope,
        isLockScreenOrientationPortraitProvider = isLockScreenOrientationPortraitProvider,
        setRequestedOrientation = setRequestedOrientation,
    )

    // 播放参数（清晰度切换需要跨界面保留；quality 的写入统一走 session.setQuality 以便持久化）
    private val quality: Int get() = session.quality
    private val fnval: Int get() = session.fnval
    private val decoder: Int get() = session.decoder

    // 播放状态（低频稳定状态，见 PlaybackState）
    private val _playbackState get() = session.playbackStateFlow
    override val playbackState: StateFlow<PlaybackState> get() = session.playbackState

    // 播放源状态（当前播放内容，见 PlayerSourceState）
    private val _sourceState get() = session.sourceStateFlow
    override val sourceState: StateFlow<PlayerSourceState> get() = session.sourceState

    // 当前播放位置（高频，约 200ms 更新一次，独立 StateFlow 避免触发无关重组）
    private val _currentPosition get() = session.currentPositionFlow
    override val currentPosition: StateFlow<Long> get() = session.currentPosition

    // 本地发送成功的弹幕（供弹幕渲染层本地回显，见 LocalDanmakuInfo）
    private val _localDanmakuFlow get() = session.localDanmakuFlowShared
    override val localDanmakuFlow: SharedFlow<LocalDanmakuInfo> get() = session.localDanmakuFlow

    // seek 事件（供弹幕渲染层清屏重建）
    private val _seekFlow get() = session.seekFlowShared
    override val seekFlow: SharedFlow<Long> get() = session.seekFlow

    // 画中画（应用外小窗）状态：由平台层 Activity 回调 onPictureInPictureModeChanged 驱动
    private val _pictureInPicture get() = session.pictureInPictureFlow
    override val pictureInPicture: StateFlow<Boolean> get() = session.pictureInPicture

    // 分段播放状态（分段视频播放中需要跨界面保留）
    private var segmentUrls: List<String>
        get() = session.segmentUrls
        set(value) {
            session.segmentUrls = value
        }
    private var segmentDurations: List<Long>
        get() = session.segmentDurations
        set(value) {
            session.segmentDurations = value
        }
    private var currentSegmentIndex: Int
        get() = session.currentSegmentIndex
        set(value) {
            session.currentSegmentIndex = value
        }
    private var segmentOffsetMs: Long // 当前段之前的累计时长
        get() = session.segmentOffsetMs
        set(value) {
            session.segmentOffsetMs = value
        }
    private var segmentHeaders: Map<String, String>
        get() = session.segmentHeaders
        set(value) {
            session.segmentHeaders = value
        }

    init {
        // 播放完成后的自动连播需要播放列表 Store，由当前存活的 delegate 提供；
        // onDestroy 时注销，避免会话长期持有界面作用域的对象
        session.onPlaybackCompleted = { onAutoCompletion() }
    }


    override fun createPlayer(): MediampPlayer {
        // 监听「后台播放 / 占用音频焦点」设置（幂等），并立即把音频焦点开关同步到播放器
        session.observePlayerSettings()
        // 会话中已有播放器则直接复用：Activity 重建时不能创建第二个播放器，
        // 否则旧实例仍在播放且无人释放，会同时发出两路声音
        session.mediampPlayer?.let { existing ->
            session.observePlaybackState(existing)
            setPlayerAudioFocusEnabled(existing, session.audioFocusEnabled)
            return existing
        }
        val player = createMediampPlayer()
        session.mediampPlayer = player
        session.observePlaybackState(player)
        setPlayerAudioFocusEnabled(player, session.audioFocusEnabled)
        return player
    }

    override fun openPlayer(source: BasePlayerSource) {
        _sourceState.update { it.copy(currentSource = source) }
        playerStore.setPlayerSource(source)
        onShowPlayerChanged?.invoke(true)
        // 倍速是会话内记忆的，换了视频仍沿用上次设置。若当前不是 1 倍速，
        // 开播时提示并给出一键恢复，避免用户没察觉视频被加速/减速播放。
        val speed = _playbackState.value.playbackSpeed
        if (speed != 1f) {
            val speedText = speed.toString().removeSuffix(".0")
            GlobalToaster.showWithAction(
                message = "注意，当前为${speedText}倍速",
                actionLabel = "恢复1倍速",
                // 播放器相关提示走顶部，避免被底部播放控制栏遮挡
                position = ToastPosition.Top,
                onAction = { setPlaybackSpeed(1f) },
            )
        }
        loadAndPlay(source)
        // 检查是否默认全屏播放
        fullscreenController.checkIsPlayerDefaultFull()
    }

    /**
     * @param reloadSubtitle 是否重新拉取字幕列表（切换清晰度时保留现有字幕）
     * @param restoreHistory 是否恢复上次观看进度；重新播放时须为 false，避免跳回旧进度
     */
    private fun loadAndPlay(
        source: BasePlayerSource,
        reloadSubtitle: Boolean = true,
        restoreHistory: Boolean = true,
    ) {
        val player = _mediampPlayer ?: return
        // 确保播放器状态订阅存在（closePlayer 后重新打开时需重新订阅）
        session.observePlaybackState(player)
        // 先停止之前的播放
        progressJob?.cancel()
        // 取消并失效旧的字幕加载任务：切换视频时旧任务不能把字幕内容写回；
        // 切换清晰度等场景（reloadSubtitle = false）保留当前字幕不重新加载
        if (reloadSubtitle) {
            subtitleLoadJob?.cancel()
            subtitleRequestId++
        }
        player.stopPlayback()
        coroutineScope.launch {
            _playbackState.update {
                it.copy(
                    status = PlaybackStatus.Loading,
                    errorMessage = null,
                    loadingMessage = "正在加载弹幕...",
                )
            }
            segmentUrls = emptyList()
            segmentDurations = emptyList()
            currentSegmentIndex = 0
            segmentOffsetMs = 0L
            try {
            // 获取弹幕数据：本地下载文件优先读取 danmaku.xml，否则走网络接口
            launch(Dispatchers.IO) {
                try {
                    val parser = loadDanmakuParser(source)
                    _sourceState.update { it.copy(danmakuParser = parser) }
                } catch (e: Exception) {
                    _sourceState.update { it.copy(danmakuParser = null) }
                }
            }

            // 获取 CC 字幕列表并设置默认字幕（切换清晰度时保留当前字幕，不重新加载）
            if (reloadSubtitle) {
                launch(Dispatchers.IO) {
                    try {
                        val subtitles = source.getSubtitles()
                        val defaultSubtitle = selectDefaultSubtitle(subtitles)
                        // 状态更新与字幕内容加载统一回主线程，避免与 UI 的 setSubtitle 并发
                        withContext(Dispatchers.Main) {
                            _sourceState.update {
                                it.copy(
                                    subtitleList = subtitles,
                                    currentSubtitle = defaultSubtitle,
                                    subtitleItems = emptyList(),
                                )
                            }
                            // 自动加载默认字幕内容
                            if (defaultSubtitle != null) {
                                loadSubtitleContent(defaultSubtitle)
                            }
                        }
                    } catch (e: Exception) {
                        _sourceState.update {
                            it.copy(
                                subtitleList = emptyList(),
                                currentSubtitle = null,
                                subtitleItems = emptyList(),
                            )
                        }
                    }
                }
            }

                // 获取播放地址
                _playbackState.update { it.copy(loadingMessage = "正在获取播放地址...") }
                // 「区域限制」设置里手动指定的代理与 upos 服务器：交给播放源决定实际使用的线路
                session.ensureUposConfigLoaded()
                // 读取播放参数：清晰度会话内首次从磁盘恢复，视频格式每次按最新设置
                session.ensurePlayerConfigLoaded()
                source.proxyServer = session.proxyServer
                source.uposHost = session.uposHost
                source.decoder = decoder
                val sourceInfo = source.getPlayerUrl(quality, fnval)
                fullscreenController.playbackInfo = sourceInfo
                _sourceState.update {
                    it.copy(
                        playbackInfo = sourceInfo,
                        currentQuality = sourceInfo.quality,
                    )
                }
                _playbackState.update {
                    it.copy(
                        duration = sourceInfo.duration,
                        loadingMessage = "正在启动播放...",
                    )
                }

                // 解析 URL 格式
                val resolved = resolvePlaybackUrl(sourceInfo.url)
                // 验证换源用：这里的 videoUrl / audioUrl 就是交给播放器的最终地址，
                // 其 host 应与 SmartSourceSelector 日志里「选中线路」的 host 一致
                miaoLogger().i(
                    "播放地址已解析",
                    "format" to resolved.format,
                    "videoUrl" to resolved.videoUrl,
                    "audioUrl" to resolved.audioUrl,
                )

                val headers = sourceInfo.header

                // 通知栏播放器控制器（安卓）的标题 / UP主 / 封面：
                // 元数据随本次 open 写入 MediaItem，必须在加载媒体之前设置
                updateMediaSessionMetadata(
                    player = player,
                    title = source.title,
                    artist = source.ownerName,
                    artworkUri = source.coverUrl.takeIf { it.isNotBlank() }?.let { UrlUtil.autoHttps(it) },
                )

                when (resolved.format) {
                    PlaybackFormat.MERGING -> {
                        // 音视频分离（B站 DASH 主流形态）：先声明外部音频，再加载视频流。
                        // 顺序不可颠倒（桌面 mpv 的 audio-files 只在 loadfile 时生效），
                        // 平台差异由 setExternalAudioTrack 封装
                        // (安卓 ExoPlayer 用 MergingMediaSource，桌面 mpv 用 audio-files)
                        setExternalAudioTrack(player, resolved.videoUrl, resolved.audioUrl, headers)
                        player.setMediaData(UriMediaData(resolved.videoUrl, headers))
                    }
                    PlaybackFormat.SEGMENTED -> {
                        // 分段视频：音频内含在分段文件中，清除外部音频声明
                        setExternalAudioTrack(player, resolved.videoUrl, null, headers)
                        // 分段视频：播放第一段
                        segmentUrls = resolved.segmentUrls
                        segmentDurations = resolved.segmentDurations
                        segmentHeaders = headers
                        currentSegmentIndex = 0
                        segmentOffsetMs = 0L
                        if (segmentUrls.isNotEmpty()) {
                            player.setMediaData(UriMediaData(segmentUrls.first(), headers))
                        }
                    }
                    PlaybackFormat.SINGLE -> {
                        // 单流（音视频合一，含本地下载的单文件）：清除外部音频声明
                        setExternalAudioTrack(player, resolved.videoUrl, null, headers)
                        player.setMediaData(UriMediaData(resolved.videoUrl, headers))
                    }
                    PlaybackFormat.TEMP_MPD -> {
                        // [dash-mpd] 格式：音频轨已写入 MPD（见 DashSource），无需外部音频声明
                        setExternalAudioTrack(player, resolved.videoUrl, null, headers)
                        // 将 MPD XML 写入临时文件播放（playWhenReady=false，起播统一交给下方逻辑）
                        val mpdPath = createTempMpdFile(resolved.mpdContent!!)
                        if (mpdPath != null) {
                            player.playUri(mpdPath, playWhenReady = false)
                        } else {
                            player.setMediaData(UriMediaData(resolved.videoUrl, headers))
                        }
                    }
                }

                // playUri 只设置媒体数据（状态变为 READY），需要调用 resume 开始播放
                // 后续 Playing/Paused/Buffering 状态由 observePlaybackState 订阅播放器状态驱动
                // 关闭「后台播放」且当前处于后台时不自动起播，避免在后台响声音；
                // 此时记为「被后台暂停」，回到前台由 onStart 恢复（对齐旧版 PlayerDelegate2）
                if (session.inBackground && !session.backgroundPlayEnabled) {
                    session.pausedByBackground = true
                } else {
                    player.resume()
                }

                // 播放历史恢复（重新播放时跳过，否则会跳回上次观看位置）
                if (restoreHistory
                    && sourceInfo.lastPlayCid == source.id
                    && sourceInfo.lastPlayTime > 0
                    && sourceInfo.lastPlayTime < sourceInfo.duration - 10000
                ) {
                    delay(300) // 等待播放器加载
                    seekTo(sourceInfo.lastPlayTime)
                    // 播放器相关提示走顶部，避免被底部播放控制栏遮挡
                    GlobalToaster.show(
                        "自动恢复: ${formatTime(sourceInfo.lastPlayTime)}",
                        position = ToastPosition.Top,
                    )
                }

                // 开始进度跟踪（任务归 PlayerSession，界面重建不中断）
                session.startProgressTracking(source)
            } catch (e: AreaLimitException) {
                // 区域限制（对齐旧版 PlayerDelegate2.loadPlayerSource 的提示文案）
                _playbackState.update {
                    it.copy(
                        status = PlaybackStatus.Error,
                        errorMessage = "抱歉您所在地区不可观看！",
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _playbackState.update {
                    it.copy(
                        status = PlaybackStatus.Error,
                        errorMessage = e.message ?: "播放失败",
                    )
                }
            } finally {
                _playbackState.update { it.copy(loadingMessage = "") }
            }
        }
    }

    private data class ResolvedPlayback(
        val videoUrl: String,
        val audioUrl: String? = null,
        val format: PlaybackFormat = PlaybackFormat.SINGLE,
        val segmentUrls: List<String> = emptyList(),
        val segmentDurations: List<Long> = emptyList(),
        val mpdContent: String? = null,
    )

    private enum class PlaybackFormat { SINGLE, MERGING, SEGMENTED, TEMP_MPD }

    private fun resolvePlaybackUrl(url: String): ResolvedPlayback {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("[merging]") || trimmed.startsWith("[local-merging]") -> {
                // [merging]: 远程音视频分离; [local-merging]: 本地音视频分离
                val prefix = if (trimmed.startsWith("[local-merging]")) "[local-merging]" else "[merging]"
                val urls = trimmed.removePrefix(prefix)
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                val videoUrl = urls.firstOrNull() ?: throw Exception("未找到视频流地址")
                val audioUrl = urls.getOrNull(1)
                ResolvedPlayback(
                    videoUrl = videoUrl,
                    audioUrl = audioUrl,
                    format = PlaybackFormat.MERGING,
                )
            }
            trimmed.startsWith("[concatenating]") -> {
                val urls = trimmed.removePrefix("[concatenating]")
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                if (urls.isEmpty()) throw Exception("未找到视频分段地址")
                ResolvedPlayback(
                    videoUrl = urls.first(),
                    format = PlaybackFormat.SEGMENTED,
                    segmentUrls = urls,
                    segmentDurations = List(urls.size) { 0L },
                )
            }
            trimmed.startsWith("[dash-mpd]") -> {
                // [dash-mpd] 格式: [dash-mpd]\n<videoUrl>\n<mpdXml>
                // DashSource 生成的 MPD 中视频 <BaseURL> 为空、音频 <BaseURL> 包含真实音频流地址；
                // 直接提取音频地址转为 MERGING / SINGLE，保留防盗链 headers 并跨 Android/Desktop/iOS 三端统一播放。
                val content = trimmed.removePrefix("[dash-mpd]").trim()
                val lines = content.lines().filter { it.isNotBlank() }
                val videoUrl = lines.firstOrNull() ?: throw Exception("未找到视频流地址")
                val mpdXml = lines.drop(1).joinToString("\n").trim()
                val audioUrl = Regex("<BaseURL>([^<]+)</BaseURL>")
                    .findAll(mpdXml)
                    .map { it.groupValues[1].trim().replace("&amp;", "&") }
                    .firstOrNull { it.isNotBlank() }
                if (audioUrl != null) {
                    ResolvedPlayback(
                        videoUrl = videoUrl,
                        audioUrl = audioUrl,
                        format = PlaybackFormat.MERGING,
                    )
                } else {
                    ResolvedPlayback(videoUrl = videoUrl)
                }
            }
            else -> ResolvedPlayback(videoUrl = trimmed.replace("\n", "").replace("\r", "").replace(" ", ""))
        }
    }

    /**
     * 将 MPD XML 内容写入临时文件（平台特定实现）
     */
    private fun createTempMpdFile(mpdXml: String): String? {
        return try {
            val fileName = "bilimiao_dash_temp.mpd"
            com.a10miaomiao.bilimiao.comm.platform.PlatformProviders.context.writeFileText(fileName, mpdXml)
            "${com.a10miaomiao.bilimiao.comm.platform.PlatformProviders.context.filesDirPath}/$fileName"
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // 播放器状态订阅（observePlaybackState）与进度跟踪（startProgressTracking）已迁移至
    // PlayerSession：两者都是长期存活的协程，若随本类（界面作用域）销毁而取消，
    // 后台播放就会出现「有声音，但进度、分段切换、播放完成检测全部停摆」。

    /**
     * 播放完成后的自动播放逻辑（对齐原安卓版 PlayerController.onAutoCompletion）
     */
    private fun onAutoCompletion() {
        val source = _sourceState.value.currentSource ?: return
        coroutineScope.launch {
            // 播放结束先上报一次观看进度（对齐旧版 PlayerController.onAutoCompletion）
            source.historyReport(_currentPosition.value / 1000)
            val (order, orderRandom) = SettingPreferences.mapPreferences {
                val order = it[SettingPreferences.PlayerOrder] ?: SettingConstants.PLAYER_ORDER_DEFAULT
                val orderRandom = it[SettingPreferences.PlayerOrderRandom] ?: false
                order to orderRandom
            }
            val isLoop = order and SettingConstants.PLAYER_ORDER_LOOP != 0
            val nextPlayerSourceInfo = source.next()
            if (nextPlayerSourceInfo is VideoPlayerSource
                && order and SettingConstants.PLAYER_ORDER_NEXT_P != 0
            ) {
                // 自动播放下一P
                openPlayer(nextPlayerSourceInfo)
                return@launch
            } else if (nextPlayerSourceInfo is BangumiPlayerSource
                && order and SettingConstants.PLAYER_ORDER_NEXT_EPISODE != 0
            ) {
                // 自动播放下一集
                openPlayer(nextPlayerSourceInfo)
                return@launch
            }
            if (order and SettingConstants.PLAYER_ORDER_NEXT_VIDEO != 0) {
                // 自动下一个视频
                val nextVideo = playerStore.nextVideo(orderRandom, isLoop)
                if (nextVideo != null) {
                    openPlayer(nextVideo.toVideoPlayerSource())
                    return@launch
                }
            }
            if (isLoop) {
                // 单个视频循环
                source.isLoop = true
                openPlayer(source)
            }
            // 否则保持 status = Completed 状态，显示播放完成覆盖层
        }
    }

    override fun pause() {
        _mediampPlayer?.let { player ->
            player.pause()
            // 状态由 observePlaybackState 订阅播放器实际状态驱动
        }
    }

    override fun resume() {
        _mediampPlayer?.let { player ->
            player.resume()
            // 状态由 observePlaybackState 订阅播放器实际状态驱动
        }
    }

    override fun seekTo(positionMs: Long) {
        _mediampPlayer?.let { player ->
            if (segmentUrls.isNotEmpty()) {
                var accumulated = 0L
                for (i in segmentUrls.indices) {
                    val segDur = segmentDurations.getOrNull(i)?.takeIf { it > 0 }
                        ?: _playbackState.value.duration / segmentUrls.size
                    if (positionMs < accumulated + segDur) {
                        if (i != currentSegmentIndex) {
                            currentSegmentIndex = i
                            segmentOffsetMs = accumulated
                            coroutineScope.launch { player.setMediaData(UriMediaData(segmentUrls[i], segmentHeaders)) }
                        }
                        player.seekTo(positionMs - accumulated)
                        _currentPosition.value = positionMs
                        // 显式通知弹幕层清屏重建，不依赖位置跳变推断
                        _seekFlow.tryEmit(positionMs)
                        return
                    }
                    accumulated += segDur
                }
            }
            player.seekTo(positionMs)
            _currentPosition.value = positionMs
            _seekFlow.tryEmit(positionMs)
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        _playbackState.update { it.copy(playbackSpeed = speed) }
        _mediampPlayer?.let { player ->
            player.features[PlaybackSpeed]?.set(speed)
        }
    }

    override fun changeQuality(newQuality: Int) {
        val source = _sourceState.value.currentSource ?: return
        // 记住本次选择并写入磁盘，下次播放沿用（对齐旧版 PlayerDelegate2.changedQuality）
        session.setQuality(newQuality)
        val savedPosition = _currentPosition.value
        // 切换清晰度时保留当前字幕（列表/选中/内容），避免字幕闪烁与重复下载
        loadAndPlay(source, reloadSubtitle = false)
        coroutineScope.launch {
            delay(500)
            seekTo(savedPosition)
        }
    }

    override fun toggleDanmaku() {
        _playbackState.update { it.copy(danmakuVisible = !it.danmakuVisible) }
    }

    override fun setSubtitle(subtitle: SubtitleSourceInfo?) {
        _sourceState.update {
            it.copy(
                currentSubtitle = subtitle,
                subtitleItems = emptyList(),
            )
        }
        // 下载并解析所选字幕的内容（null 表示关闭字幕，同时清空内容）
        loadSubtitleContent(subtitle)
    }

    /**
     * 加载字幕内容（对齐原安卓版 PlayerDelegate2.loadSubtitleData 的逻辑）
     *
     * 通过 [subtitleUrl][SubtitleSourceInfo.subtitle_url] 下载 B 站字幕 JSON 并解析为
     * 毫秒时间轴的字幕行（[SubtitleItem]），供 UI 层按播放位置绘制。
     * B 站字幕为私有 JSON 格式，mediamp/ExoPlayer 无法直接解析，故采用自绘方案。
     *
     * 使用 [subtitleRequestId] 校验：快速切换字幕或切换视频时，旧请求完成后的
     * 写入会被丢弃，避免旧视频/旧字幕内容污染当前状态。
     */
    private fun loadSubtitleContent(subtitle: SubtitleSourceInfo?) {
        subtitleLoadJob?.cancel()
        val requestId = ++subtitleRequestId
        if (subtitle == null || subtitle.subtitle_url.isBlank()) {
            _sourceState.update { it.copy(subtitleItems = emptyList()) }
            return
        }
        subtitleLoadJob = coroutineScope.launch(Dispatchers.IO) {
            try {
                val res = MiaoHttp.request {
                    url = UrlUtil.autoHttps(subtitle.subtitle_url)
                }.awaitCall().json<SubtitleJsonInfo>()
                val items = res.body.map {
                    SubtitleItem(
                        from = (it.from * 1000).toLong(),
                        to = (it.to * 1000).toLong(),
                        content = it.content,
                    )
                }
                if (requestId == subtitleRequestId) {
                    _sourceState.update { it.copy(subtitleItems = items) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                if (requestId == subtitleRequestId) {
                    _sourceState.update { it.copy(subtitleItems = emptyList()) }
                }
            }
        }
    }

    /**
     * 根据设置选择默认字幕
     *
     * 对齐原安卓版 PlayerController.getDefaultSubtitle 的逻辑：
     * - PlayerSubtitleShow 关闭时不显示字幕
     * - 默认优先选择非 AI 字幕（ai_status == 0），开启 AI 字幕时允许 AI 字幕
     */
    private suspend fun selectDefaultSubtitle(
        list: List<SubtitleSourceInfo>,
    ): SubtitleSourceInfo? {
        if (list.isEmpty()) return null
        val (showSubtitle, showAiSubtitle) = SettingPreferences.mapPreferences {
            (it[SettingPreferences.PlayerSubtitleShow] ?: true) to
                (it[SettingPreferences.PlayerAiSubtitleShow] ?: false)
        }
        if (!showSubtitle) return null
        return list.find { showAiSubtitle || it.ai_status == 0 }
    }

    override fun setVolume(newVolume: Int) {
        val clamped = newVolume.coerceIn(0, 100)
        _playbackState.update { it.copy(volume = clamped) }
        _mediampPlayer?.let { player ->
            setPlayerVolume(player, clamped)
        }
    }

    override fun replay() {
        val source = _sourceState.value.currentSource ?: return
        // 复位完成状态，让播放完成覆盖层立即消失
        _playbackState.update { it.copy(status = PlaybackStatus.Loading) }
        _currentPosition.value = 0L
        // 播放完成后播放器处于结束态，直接 seekTo(0)+resume 无法可靠地从头起播。
        // 重新加载媒体并跳过历史进度恢复：默认会按缓存的 lastPlayTime 跳回上次观看
        // 位置，视频一旦有播放进度，重播就会又从旧进度开始。
        loadAndPlay(source, reloadSubtitle = false, restoreHistory = false)
    }

    override fun playPrevious() {
        val source = _sourceState.value.currentSource ?: return
        source.previous()?.let {
            openPlayer(it)
            return
        }
        val isLoop = session.playerOrder and SettingConstants.PLAYER_ORDER_LOOP != 0
        playerStore.previousVideo(session.playerOrderRandom, isLoop)?.let {
            openPlayer(it.toVideoPlayerSource())
        }
    }

    override fun playNext() {
        val source = _sourceState.value.currentSource ?: return
        source.next()?.let {
            openPlayer(it)
            return
        }
        val isLoop = session.playerOrder and SettingConstants.PLAYER_ORDER_LOOP != 0
        playerStore.nextVideo(session.playerOrderRandom, isLoop)?.let {
            openPlayer(it.toVideoPlayerSource())
        }
    }

    override fun hasPrevious(): Boolean {
        val source = _sourceState.value.currentSource ?: return false
        if (source.previous() != null) return true
        val isLoop = session.playerOrder and SettingConstants.PLAYER_ORDER_LOOP != 0
        return playerStore.hasPreviousVideo(session.playerOrderRandom, isLoop)
    }

    override fun hasNext(): Boolean {
        val source = _sourceState.value.currentSource ?: return false
        if (source.next() != null) return true
        val isLoop = session.playerOrder and SettingConstants.PLAYER_ORDER_LOOP != 0
        return playerStore.hasNextVideo(session.playerOrderRandom, isLoop)
    }

    override fun retry() {
        val source = _sourceState.value.currentSource ?: return
        loadAndPlay(source)
    }

    override fun closePlayer() {
        progressJob?.cancel()
        playbackStateJob?.cancel()
        // 取消字幕加载任务并使其失效，防止完成后把字幕内容写回
        subtitleLoadJob?.cancel()
        subtitleRequestId++
        _mediampPlayer?.let { player ->
            player.stopPlayback()
        }
        _sourceState.value.danmakuParser?.release()
        _playbackState.update {
            it.copy(
                status = PlaybackStatus.Idle,
                duration = 0L,
                errorMessage = null,
                loadingMessage = "",
            )
        }
        _sourceState.update {
            it.copy(
                currentSource = null,
                playbackInfo = null,
                danmakuParser = null,
                subtitleList = emptyList(),
                currentSubtitle = null,
                subtitleItems = emptyList(),
            )
        }
        _currentPosition.value = 0L
        segmentUrls = emptyList()
        segmentDurations = emptyList()
        currentSegmentIndex = 0
        segmentOffsetMs = 0L
        session.setAutoStopDuration(0)
        playerStore.clearPlayerInfo()
        fullscreenController.smallScreen()
        onShowPlayerChanged?.invoke(false)
    }

    override fun currentPosition(): Long = _currentPosition.value

    override fun isPlaying(): Boolean = _playbackState.value.status == PlaybackStatus.Playing

    override fun isPause(): Boolean = _playbackState.value.status == PlaybackStatus.Paused

    /**
     * 播放是否处于活跃状态（播放中或缓冲中）
     *
     * 用于判断进入后台时是否需要暂停：缓冲中的播放回到后台后仍会继续出声，
     * 因此与播放中一并视为活跃。
     */
    private fun isPlaybackActive(): Boolean =
        _playbackState.value.status == PlaybackStatus.Playing ||
            _playbackState.value.status == PlaybackStatus.Buffering

    override fun isOpened(): Boolean = _sourceState.value.currentSource != null

    override fun getSourceIds(): PlayerSourceIds {
        return _sourceState.value.currentSource?.getSourceIds() ?: PlayerSourceIds()
    }

    // BaseDelegate 生命周期方法
    override fun onCreate() {}
    override fun onResume() {}
    override fun onPause() {}

    override fun onStart() {
        // 回到前台：恢复因「关闭后台播放」而自动暂停的播放（对齐旧版 PlayerDelegate2.onStart）
        session.inBackground = false
        if (session.pausedByBackground) {
            session.pausedByBackground = false
            resume()
        }
    }

    override fun onStop() {
        // 关闭「后台播放」时，应用退到后台即暂停播放；开启时保持后台继续播放
        // （对齐旧版 PlayerDelegate2.onStop）
        session.inBackground = true
        if (!session.backgroundPlayEnabled && isPlaybackActive()) {
            session.pausedByBackground = true
            pause()
        }
    }

    override fun onDestroy() {
        // 播放会话（播放器、状态、协程）归 PlayerSession 所有，跨界面重建存活，
        // 因此这里不取消协程；只注销需要 Store 的回调，避免会话持有已销毁界面的对象
        session.onPlaybackCompleted = null
        onShowPlayerChanged = null
        // 界面销毁：取消设置订阅，避免旧实例继续持有已销毁窗口的方向回调
        fullscreenController.release()
    }

    override fun onBackPressed(): Boolean {
        if (isOpened()) {
            closePlayer()
            return true
        }
        return false
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        _pictureInPicture.value = isInPictureInPictureMode
    }
    override fun setWindowInsets(left: Int, top: Int, right: Int, bottom: Int) {}
    override fun onConfigurationChanged(orientation: Int) {}

    override fun sendDanmaku(
        type: Int,
        danmakuText: String,
        danmakuTextSize: Float,
        danmakuTextColor: Int,
        danmakuPosition: Long
    ) {
        // 本地回显：派发给弹幕渲染层，由其创建弹幕（带边框）加入弹幕引擎
        _localDanmakuFlow.tryEmit(
            LocalDanmakuInfo(
                type = type,
                text = danmakuText,
                textSize = danmakuTextSize,
                textColor = danmakuTextColor,
                position = danmakuPosition,
            )
        )
        // 对齐旧版 PlayerDelegate2.sendDanmaku：暂停状态发送后恢复播放，
        // 否则弹幕引擎计时器不推进，本地回显的弹幕不会显示/移动
        if (!isPlaying()) {
            resume()
        }
    }

    override fun setProxy(proxyServer: ProxyServerInfo, uposHost: String) {
        // 交给会话保存：会话与进程同寿命，且下次播放时会把两者注入播放源
        session.setProxy(proxyServer, uposHost)
    }

    /**
     * 加载弹幕解析器
     *
     * 优先检查 [LocalDanmakuSource]（本地下载文件的 danmaku.xml），
     * 若无则回退到 [BasePlayerSource.getDanmakuParser]（网络接口）。
     */
    private suspend fun loadDanmakuParser(source: BasePlayerSource): cn.a10miaomiao.bilimiao.danmaku.parser.BaseDanmakuParser? {
        // 本地下载文件优先
        val localBytes = (source as? LocalDanmakuSource)?.getLocalDanmakuXmlBytes()
        if (localBytes != null) {
            val dataSource = object : cn.a10miaomiao.bilimiao.danmaku.parser.IDataSource<ByteArray> {
                override fun data() = localBytes
                override fun release() {}
            }
            return cn.a10miaomiao.bilimiao.danmaku.parser.BiliDanmakuParser().apply { load(dataSource) }
        }
        // 回退到网络接口
        return source.getDanmakuParser()
    }

    companion object {
        fun formatTime(ms: Long): String {
            val seconds = ms / 1000
            val minutes = seconds / 60
            val hours = minutes / 60
            val m = (minutes % 60).toString().padStart(2, '0')
            val s = (seconds % 60).toString().padStart(2, '0')
            return if (hours > 0) {
                "$hours:$m:$s"
            } else {
                "$m:$s"
            }
        }
    }
}
