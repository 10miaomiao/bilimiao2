package com.a10miaomiao.bilimiao.comm.delegate.player

import com.a10miaomiao.bilimiao.comm.datastore.SettingConstants
import com.a10miaomiao.bilimiao.comm.datastore.SettingPreferences
import com.a10miaomiao.bilimiao.comm.datastore.appDataStore
import com.a10miaomiao.bilimiao.comm.datastore.editPreferences
import com.a10miaomiao.bilimiao.comm.datastore.mapPreferences
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.LocalDanmakuInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlaybackState
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlaybackStatus
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceState
import com.a10miaomiao.bilimiao.comm.proxy.ProxyServerInfo
import com.a10miaomiao.bilimiao.comm.toast.GlobalToaster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.PlaybackState as MediampPlaybackState
import org.openani.mediamp.source.UriMediaData

/**
 * 播放会话：跨界面存活的播放器实例与播放状态
 *
 * ## 为什么需要它
 *
 * 安卓端 [PlayerDelegateImpl] 由 Activity 创建（`MainActivity.basePlayerDelegate`）。
 * 若把播放器与播放状态也放在其中，Activity 一旦重建（切换深色模式、修改屏幕密度、
 * 系统回收、开发者选项「不保留活动」）就会：
 * 1. 新的 delegate 重新创建 ExoPlayer → 旧实例无人释放 → **双路音频**；
 * 2. 旧 delegate 的协程被取消 → 进度上报、自动连播停摆，但音频仍在播放；
 * 3. 新 delegate 的播放状态为空 → 界面与正在播放的音频**脱节**。
 *
 * 因此把「播放会话」抽到进程级单例（[shared]），由它持有播放器实例、状态流与
 * 长期存活的协程；[PlayerDelegateImpl] 退化为无状态门面，Activity 重建只是重新
 * 接线，播放本身不受影响。这也正是后台播放的前提：播放器必须活得比界面久。
 *
 * ## 边界
 *
 * 本类只持有播放器与纯播放状态，**不得**持有 DI 容器、Store、Activity 或任何界面
 * 作用域对象，否则会把已销毁的 Activity 一并泄漏。需要 Store 的能力（如播放完成后
 * 自动连播）通过 [onPlaybackCompleted] 回调交给当前存活的 [PlayerDelegateImpl]，
 * 并在其销毁时注销。
 */
/**
 * 定时关闭计时模式
 */
enum class AutoStopTimerMode(
    val label: String,
    val description: String,
) {
    /** 实际经过的时间（墙钟时间，无论是否暂停或缓冲都会继续倒计时） */
    ELAPSED_TIME(
        label = "实际经过时间",
        description = "按现实时间持续倒计时，暂停或缓冲时也会继续计时",
    ),

    /** 实际播放的时间（仅在视频播放中倒计时，暂停或缓冲时暂停计时） */
    PLAYING_TIME(
        label = "实际播放时间",
        description = "仅在视频播放中倒计时，暂停或缓冲时会暂停计时",
    ),
}

/**
 * 定时关闭状态（不可变快照）
 */
data class AutoStopTimerState(
    /** 总定时时长（秒，0 表示关闭） */
    val durationSeconds: Int = 0,
    /** 剩余时长（秒，0 表示未开启或已结束） */
    val remainingSeconds: Int = 0,
    /** 计时模式（默认按实际经过时间倒计时） */
    val mode: AutoStopTimerMode = AutoStopTimerMode.ELAPSED_TIME,
) {
    /** 定时关闭是否处于生效倒计时中 */
    val isActive: Boolean
        get() = durationSeconds > 0 && remainingSeconds > 0

    /** 剩余时间比例（0f..1f） */
    val progress: Float
        get() = if (isActive) {
            (remainingSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    /** 格式化剩余时间为 `m:ss`（未开启时返回 null） */
    fun formatRemaining(): String? {
        if (!isActive) return null
        val min = remainingSeconds / 60
        val sec = remainingSeconds % 60
        return "${min}:${sec.toString().padStart(2, '0')}"
    }
}

class PlayerSession {

    /** 当前播放器实例（进程内唯一，由 [PlayerDelegateImpl.createPlayer] 创建一次） */
    var mediampPlayer: MediampPlayer? = null

    /** 播放状态（低频稳定状态，见 [PlaybackState]） */
    val playbackStateFlow = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = playbackStateFlow.asStateFlow()

    /** 播放源状态（当前播放内容，见 [PlayerSourceState]） */
    val sourceStateFlow = MutableStateFlow(PlayerSourceState())
    val sourceState: StateFlow<PlayerSourceState> = sourceStateFlow.asStateFlow()

    /** 当前播放位置（高频，约 200ms 更新一次，独立 StateFlow 避免触发无关重组） */
    val currentPositionFlow = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = currentPositionFlow.asStateFlow()

    /** 本地发送成功的弹幕（供弹幕渲染层本地回显，见 [LocalDanmakuInfo]） */
    val localDanmakuFlowShared = MutableSharedFlow<LocalDanmakuInfo>(extraBufferCapacity = 8)
    val localDanmakuFlow: SharedFlow<LocalDanmakuInfo> = localDanmakuFlowShared.asSharedFlow()

    /**
     * seek 事件（毫秒）
     *
     * [PlayerDelegateImpl.seekTo] 成功后发出。弹幕渲染层订阅后清屏重建，
     * 不再靠比对播放器位置去推断 seek——位置采样有延迟和抖动，推断必然误判，
     * 而误判的代价是屏幕上正在飞的弹幕被整体重置。
     */
    val seekFlowShared = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val seekFlow: SharedFlow<Long> = seekFlowShared.asSharedFlow()

    /** 画中画（应用外小窗）状态：由平台层 Activity 回调驱动 */
    val pictureInPictureFlow = MutableStateFlow(false)
    val pictureInPicture: StateFlow<Boolean> = pictureInPictureFlow.asStateFlow()

    /** 定时关闭状态（合并总时长、剩余时间与计时模式，确保原子更新） */
    private val _autoStopTimerFlow = MutableStateFlow(AutoStopTimerState())
    val autoStopTimerFlow: StateFlow<AutoStopTimerState> = _autoStopTimerFlow.asStateFlow()

    /** 定时关闭倒计时任务 */
    private var autoStopJob: Job? = null

    /**
     * 切换定时关闭计时模式（切换后立即对当前倒计时生效）
     */
    fun setAutoStopMode(mode: AutoStopTimerMode) {
        _autoStopTimerFlow.update { it.copy(mode = mode) }
    }

    /**
     * 设置定时关闭播放时长（秒）
     *
     * 任务归会话所有，因此 Activity 重建不会中断倒计时；传入 `<= 0` 时取消定时关闭。
     */
    fun setAutoStopDuration(durationSeconds: Int, mode: AutoStopTimerMode? = null) {
        autoStopJob?.cancel()
        autoStopJob = null
        val normalized = durationSeconds.coerceAtLeast(0)
        _autoStopTimerFlow.update { current ->
            current.copy(
                durationSeconds = normalized,
                remainingSeconds = normalized,
                mode = mode ?: current.mode,
            )
        }
        if (normalized == 0) {
            return
        }
        autoStopJob = coroutineScope.launch {
            var remaining = normalized
            while (isActive && remaining > 0) {
                delay(1000L)
                val shouldTick = when (_autoStopTimerFlow.value.mode) {
                    AutoStopTimerMode.ELAPSED_TIME -> true
                    AutoStopTimerMode.PLAYING_TIME -> playbackStateFlow.value.status == PlaybackStatus.Playing
                }
                if (shouldTick) {
                    remaining--
                    _autoStopTimerFlow.update { it.copy(remainingSeconds = remaining) }
                }
            }
            if (isActive && remaining <= 0) {
                autoStopJob = null
                _autoStopTimerFlow.update {
                    it.copy(
                        durationSeconds = 0,
                        remainingSeconds = 0,
                    )
                }
                mediampPlayer?.pause()
                GlobalToaster.show("定时关闭时间已到，已暂停播放")
            }
        }
    }

    /**
     * 播放会话协程作用域：与进程同寿命。
     *
     * **不随 Activity 销毁而取消**，否则后台播放期间进度上报、分段切换、播放完成检测
     * 都会停摆。协程体内不得捕获 [PlayerDelegateImpl]（否则会经它持有 Activity）。
     */
    val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /** 进度跟踪任务（长期存活，见 [startProgressTracking]） */
    var progressJob: Job? = null

    /** 播放器状态订阅任务（长期存活，见 [observePlaybackState]） */
    var playbackStateJob: Job? = null

    /** 字幕内容加载任务（短任务） */
    var subtitleLoadJob: Job? = null

    /** 字幕加载请求序号，用于丢弃过期请求 */
    var subtitleRequestId = 0

    // 播放参数（清晰度切换需要跨界面保留）
    var quality = 64 // 默认 720P
        private set
    var fnval = 4048 // DASH 格式
        private set
    var decoder = SettingConstants.PLAYER_DECODER_DEFAULT // 视频解码器（编码流）选择
        private set

    /** 清晰度是否已确定（已从磁盘恢复或被手动切换，见 [ensurePlayerConfigLoaded]） */
    private var qualityResolved = false

    /**
     * 读取播放参数（每次取播放地址前调用）
     *
     * 清晰度只在会话内第一次确定：之后以用户本次的选择为准，否则切换清晰度后
     * 会被磁盘里的旧值覆盖；视频格式、视频解码器都是设置项，每次都按最新设置应用。
     *
     * 播放会话虽然与进程同寿命，但进程重启后字段是默认值，仍要从磁盘取回，
     * 否则用户每次重启应用都要重新选清晰度（对齐旧版 `PlayerDelegate2.openPlayer`）。
     */
    suspend fun ensurePlayerConfigLoaded() {
        val (savedQuality, savedFnval, savedDecoder) = try {
            SettingPreferences.mapPreferences<Triple<Int?, Int?, Int?>> {
                Triple(
                    it[SettingPreferences.PlayerQuality],
                    it[SettingPreferences.PlayerFnval],
                    it[SettingPreferences.PlayerDecoder],
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return // 读盘失败：保留当前值，下次打开播放器再试
        }
        // 读取期间用户可能已经手动切过清晰度（[setQuality] 会置位 qualityResolved），
        // 此时不能被磁盘里的旧值覆盖
        if (!qualityResolved) {
            savedQuality?.let { quality = it }
            qualityResolved = true
        }
        savedFnval?.let {
            // 兼容历史遗留值 2（旧版将 PLAYER_FNVAL_MP4 误设为 2，实际 B站 API 中 1 才是 MP4）
            fnval = if (it == SettingConstants.PLAYER_FNVAL_FLV) SettingConstants.PLAYER_FNVAL_MP4 else it
        }
        decoder = savedDecoder ?: SettingConstants.PLAYER_DECODER_DEFAULT
    }

    /**
     * 切换清晰度并持久化
     *
     * 写入 [SettingPreferences.PlayerQuality]，下次打开播放器（含进程重启）沿用该清晰度。
     */
    fun setQuality(newQuality: Int) {
        quality = newQuality
        qualityResolved = true
        coroutineScope.launch {
            try {
                SettingPreferences.editPreferences { it[SettingPreferences.PlayerQuality] = newQuality }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * 手动指定的区域限制代理服务器
     *
     * 番剧的播放地址走它来请求（见 [BangumiPlayerSource.getProxyPlayerUrl]）。
     */
    var proxyServer: ProxyServerInfo? = null
        private set

    /**
     * 手动指定的 upos 视频服务器 host（「区域限制」设置）
     *
     * 非空时播放源跳过智能换源：用户已经明确选了线路，不该再被自动改掉。
     */
    var uposHost: String = ""
        private set

    /** upos 设置是否已从 DataStore 恢复（幂等，见 [ensureUposConfigLoaded]） */
    private var uposConfigLoaded = false

    /**
     * 保存「区域限制」设置页选中的代理服务器与 upos 视频服务器
     *
     * 代理服务器只存在会话里（它随设置页的选择立即生效）；upos host 额外写一份
     * DataStore，让界面重建、进程重启之后还能恢复 —— 安卓端原有的 SharedPreferences
     * 只存了选项名，桌面端那份实现是空的，都换不回 host。
     */
    fun setProxy(proxyServer: ProxyServerInfo, uposHost: String) {
        this.proxyServer = proxyServer
        this.uposHost = uposHost
        uposConfigLoaded = true
        coroutineScope.launch {
            try {
                SettingPreferences.editPreferences { it[SettingPreferences.PlayerUposHost] = uposHost }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * 恢复上次保存的 upos 视频服务器（会话首次播放时读一次）
     *
     * 播放会话虽然与进程同寿命，但进程重启后字段是空的，仍要从磁盘取回。
     */
    suspend fun ensureUposConfigLoaded() {
        if (uposConfigLoaded) return
        uposConfigLoaded = true
        try {
            val host = SettingPreferences.mapPreferences { it[SettingPreferences.PlayerUposHost] } ?: ""
            if (host.isNotBlank()) {
                uposHost = host
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // 分段播放状态（分段视频播放中需要跨界面保留）
    var segmentUrls: List<String> = emptyList()
    var segmentDurations: List<Long> = emptyList()
    var currentSegmentIndex = 0
    var segmentOffsetMs = 0L
    var segmentHeaders: Map<String, String> = emptyMap()

    /**
     * 播放完成回调（自动连播等需要播放列表 Store 的逻辑）
     *
     * 由当前存活的 [PlayerDelegateImpl] 注册，在其销毁时注销：Session 不持有界面作用域
     * 的对象，因此后台（界面已销毁）播放完成时不会触发自动连播，但也不会泄漏 Activity。
     */
    var onPlaybackCompleted: (() -> Unit)? = null

    /**
     * 「后台播放」开关（设置缓存，见 [SettingPreferences.PlayerBackground]）
     *
     * [PlayerDelegateImpl.onStart]/[PlayerDelegateImpl.onStop] 是同步回调，无法直接读取
     * DataStore，因此把开关缓存到会话中由 [observePlayerSettings] 维护：关闭后应用退到
     * 后台即暂停播放、回到前台再自动续播（对齐旧版 PlayerDelegate2）。
     */
    var backgroundPlayEnabled: Boolean = true
        private set

    /**
     * 「占用音频焦点」开关（设置缓存，见 [SettingPreferences.PlayerAudioFocus]）
     *
     * 开启时播放期间申请音频焦点（被其它应用抢占时暂停、释放后自动续播），
     * 关闭时不申请焦点、可与其它应用同时出声。
     */
    var audioFocusEnabled: Boolean = true
        private set

    /**
     * 播放顺序设置缓存（见 [SettingPreferences.PlayerOrder]）
     *
     * 供通知栏控制器与切歌方法同步读取循环/连播策略。
     */
    var playerOrder: Int = SettingConstants.PLAYER_ORDER_DEFAULT
        private set

    /**
     * 随机播放开关缓存（见 [SettingPreferences.PlayerOrderRandom]）
     */
    var playerOrderRandom: Boolean = false
        private set

    /** 应用是否处于后台（由 [PlayerDelegateImpl.onStart]/[PlayerDelegateImpl.onStop] 维护） */
    var inBackground: Boolean = false

    /** 是否因「关闭后台播放」而在进入后台时被自动暂停（回到前台时据此恢复） */
    var pausedByBackground: Boolean = false

    /** 播放设置监听任务（长期存活） */
    private var settingsJob: Job? = null

    /**
     * 监听播放设置，刷新缓存并同步到播放器
     *
     * 幂等：重复调用只保留一个监听协程。音频焦点开关变化时立即应用到当前播放器
     * （media3 的 `setAudioAttributes(..., handleAudioFocus)` 支持运行时切换，无需重建播放器）。
     */
    fun observePlayerSettings() {
        if (settingsJob?.isActive == true) return
        settingsJob = coroutineScope.launch {
            appDataStore.data.collect { preferences ->
                backgroundPlayEnabled = preferences[SettingPreferences.PlayerBackground] ?: true
                playerOrder = preferences[SettingPreferences.PlayerOrder] ?: SettingConstants.PLAYER_ORDER_DEFAULT
                playerOrderRandom = preferences[SettingPreferences.PlayerOrderRandom] ?: false
                val audioFocus = preferences[SettingPreferences.PlayerAudioFocus] ?: true
                if (audioFocus != audioFocusEnabled) {
                    audioFocusEnabled = audioFocus
                    mediampPlayer?.let { setPlayerAudioFocusEnabled(it, audioFocus) }
                }
            }
        }
    }

    /**
     * 订阅播放器原生状态，驱动业务播放状态（[PlaybackStatus]）
     *
     * mediamp 状态机直接上报缓冲等状态（ExoPlayer 的 STATE_BUFFERING、mpv 的 paused-for-cache），
     * 相比基于播放位置停滞的轮询推断：零延迟、零误判。
     *
     * 以下状态不在此映射，由业务层控制：
     * - READY / CREATED / DESTROYED：属于业务加载流程（Loading），由 loadAndPlay 维护
     * - FINISHED：不在此映射，播放完成由 [startProgressTracking] 读取播放器的
     *   `MediaStatus.Ended` 处理（结束处理要挂起等待新媒体打开，放这里会阻塞状态订阅）
     */
    fun observePlaybackState(player: MediampPlayer) {
        playbackStateJob?.cancel()
        playbackStateJob = coroutineScope.launch {
            launch {
                player.playbackState.collect { state ->
                    when (state) {
                        MediampPlaybackState.PLAYING -> setPlaybackStatus(PlaybackStatus.Playing)
                        MediampPlaybackState.PAUSED -> setPlaybackStatus(PlaybackStatus.Paused)
                        MediampPlaybackState.PAUSED_BUFFERING -> setPlaybackStatus(PlaybackStatus.Buffering)
                        MediampPlaybackState.ERROR -> playbackStateFlow.update {
                            it.copy(
                                status = PlaybackStatus.Error,
                                errorMessage = it.errorMessage ?: "播放出错",
                            )
                        }
                        else -> Unit
                    }
                }
            }
            // 用播放器从媒体流中解析出的真实时长修正接口下发的时长。
            // playurl 返回的 timelength / dash.duration 是整集元数据时长：非大会员
            // 只能拿到番剧前几分钟的试看流，接口却仍下发整集时长，导致进度条显示
            // 24 分钟、视频 3 分钟就播完。播放器实际加载媒体后得到的 durationMillis
            // 才是真正传输的视频时长，以此为准。
            // 分段视频（[concatenating]）一次只加载一段，mediaProperties 只代表当前段，
            // 其总时长由各段 length 累加得到，不能在此覆盖。
            launch {
                player.mediaProperties.collect { properties ->
                    val realDuration = properties?.durationMillis
                    if (realDuration != null
                        && realDuration > 0
                        && segmentUrls.isEmpty()
                        && playbackStateFlow.value.duration != realDuration
                    ) {
                        playbackStateFlow.update { it.copy(duration = realDuration) }
                    }
                }
            }
        }
    }

    private fun setPlaybackStatus(status: PlaybackStatus) {
        if (playbackStateFlow.value.status != status) {
            playbackStateFlow.update { it.copy(status = status) }
        }
    }

    /**
     * 播放进度跟踪（约 200ms 一次）
     *
     * 负责：播放位置上报、分段视频切换、播放完成检测与通知、播放历史上报。
     * 播放完成以播放器的结束状态（`MediaStatus.Ended`）为判断依据，不按播放位置推断。
     * 任务归 Session 所有（长期存活），因此界面销毁重建不会中断，后台播放仍能持续上报。
     */
    fun startProgressTracking(source: BasePlayerSource) {
        progressJob?.cancel()
        progressJob = coroutineScope.launch {
            while (isActive) {
                delay(200) // 200ms 更新一次，减少弹幕 wall clock 推进累积误差
                mediampPlayer?.let { player ->
                    val pos = player.currentPositionMillis.value
                    currentPositionFlow.value = segmentOffsetMs + pos

                    // 检测播放完成：播放器播到自然结束时（mediamp 的 FINISHED，等价于
                    // ExoPlayer 的 STATE_ENDED；seek 到片尾也算）才处理。直接采样播放器状态
                    // 而不是「位置 ≥ 时长」：B 站接口声明的时长与媒体真实时长常有 1 秒以上
                    // 偏差，按位置判断会在真正播完前提前弹出播放完成界面、提前自动连播。
                    // 无需额外的结束标记：Ended 会一直保持到我们主动切段/重播/seek，采样不会漏，
                    // 而分段切换是挂起的，放在这里也不需要担心阻塞播放器状态订阅。
                    if (player.state.value.mediaStatus == MediaStatus.Ended) {
                        if (segmentUrls.isNotEmpty() && currentSegmentIndex < segmentUrls.size - 1) {
                            // 还有分段：切下一段，整个视频尚未播完
                            loadNextSegment(player)
                        } else if (playbackStateFlow.value.status != PlaybackStatus.Completed) {
                            playbackStateFlow.update { it.copy(status = PlaybackStatus.Completed) }
                            onPlaybackCompleted?.invoke()
                        }
                    }
                }

                // 每5秒上报历史记录
                val position = currentPositionFlow.value
                if (position % 5000 < 1000) {
                    source.historyReport(position / 1000)
                }
            }
        }
    }

    private suspend fun loadNextSegment(player: MediampPlayer) {
        currentSegmentIndex++
        if (currentSegmentIndex in segmentUrls.indices) {
            val actualDuration = player.currentPositionMillis.value
            if (segmentDurations[currentSegmentIndex - 1] == 0L) {
                segmentDurations = segmentDurations.toMutableList().also {
                    it[currentSegmentIndex - 1] = actualDuration
                }
            }
            segmentOffsetMs += actualDuration
            player.setMediaData(UriMediaData(segmentUrls[currentSegmentIndex], segmentHeaders))
        }
    }

    companion object {
        /**
         * 进程级共享会话
         *
         * 安卓端由 MainActivity 持有的 [PlayerDelegateImpl] 反复创建，但会话只有这一个，
         * 从而保证播放器实例与播放状态跨 Activity 重建存活。
         */
        val shared: PlayerSession by lazy { PlayerSession() }
    }
}
