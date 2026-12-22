package com.a10miaomiao.bilimiao.comm.delegate.player

import com.a10miaomiao.bilimiao.comm.delegate.player.entity.LocalDanmakuInfo
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlaybackState
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceIds
import com.a10miaomiao.bilimiao.comm.delegate.player.entity.PlayerSourceState
import com.a10miaomiao.bilimiao.comm.proxy.ProxyServerInfo
import kotlinx.coroutines.flow.SharedFlow
import org.openani.mediamp.MediampPlayer

/**
 * 统一播放器代理接口（KMP）
 *
 * 安卓端和桌面端共用此接口，统一基于 [MediampPlayer] 抽象层。
 * 平台差异（player 创建、音视频分离处理、音量控制等）由 [createMediampPlayer] 等
 * expect/actual 函数处理。
 *
 * 替代原安卓端的 PlayerDelegate2 (基于 GSYVideoPlayer) 和桌面端的 DesktopPlayerDelegate，
 * 合并为单一接口，由 [PlayerDelegateImpl] (commonMain) 提供默认实现。
 */
interface BasePlayerDelegate : com.a10miaomiao.bilimiao.comm.delegate.BaseDelegate {
    /**
     * 当前播放器实例（可能为 null，未创建时）
     */
    val mediampPlayer: MediampPlayer?

    /**
     * 播放器显示/隐藏回调（由入口点设置，用于触发 UI 显示/隐藏播放器容器）
     */
    var onShowPlayerChanged: ((Boolean) -> Unit)?

    /**
     * 播放状态（低频稳定状态，见 [PlaybackState]）
     */
    val playbackState: kotlinx.coroutines.flow.StateFlow<PlaybackState>

    /**
     * 播放源状态（当前播放内容，见 [PlayerSourceState]）
     */
    val sourceState: kotlinx.coroutines.flow.StateFlow<PlayerSourceState>

    /**
     * 当前播放位置（毫秒），高频更新（约 200ms 一次），独立 StateFlow 避免触发无关重组
     */
    val currentPosition: kotlinx.coroutines.flow.StateFlow<Long>

    /**
     * 本地发送成功的弹幕（见 [LocalDanmakuInfo]）
     *
     * [sendDanmaku] 发送成功后发出，弹幕渲染层订阅后加入弹幕引擎本地回显，
     * 并以边框区分于其它弹幕。
     */
    val localDanmakuFlow: SharedFlow<LocalDanmakuInfo>

    /**
     * seek 事件（毫秒）
     *
     * [seekTo] 成功后发出。弹幕渲染层订阅后清屏重建。
     * seek 只由播放器显式通知，弹幕层不做位置跳变推断——播放器位置是 200ms 采样上报的，
     * 采样延迟、卡顿、切分段都会造成跳变假象，推断必然误判，而误判的代价是
     * 屏幕上正在飞的弹幕被整体重置。
     */
    val seekFlow: SharedFlow<Long>

    /**
     * 画中画（应用外小窗）状态
     *
     * 数据源为平台层 Activity 的 `onPictureInPictureModeChanged` 回调，
     * UI 层据此把播放器铺满画中画窗口，并隐藏页面内其它控件（appbar、控制器等）。
     */
    val pictureInPicture: kotlinx.coroutines.flow.StateFlow<Boolean>

    /**
     * 全屏控制器：全屏/小屏切换与屏幕方向
     *
     * 返回操作需要据此判断「是否处于全屏」，以及退出全屏（保持小窗播放）。
     */
    val fullscreenController: FullscreenController

    /**
     * 创建平台特定的 MediampPlayer 实例
     */
    fun createPlayer(): MediampPlayer

    /**
     * 打开播放源，开始加载和播放
     */
    fun openPlayer(source: BasePlayerSource)

    /**
     * 关闭播放器，释放资源
     */
    fun closePlayer()

    /**
     * 暂停
     */
    fun pause()

    /**
     * 恢复播放
     */
    fun resume()

    /**
     * 跳转到指定位置（毫秒）
     */
    fun seekTo(positionMs: Long)

    /**
     * 设置播放倍速
     */
    fun setPlaybackSpeed(speed: Float)

    /**
     * 切换清晰度
     */
    fun changeQuality(newQuality: Int)

    /**
     * 切换字幕（null 表示关闭字幕）
     */
    fun setSubtitle(subtitle: com.a10miaomiao.bilimiao.comm.delegate.player.entity.SubtitleSourceInfo?)

    /**
     * 切换弹幕显示
     */
    fun toggleDanmaku()

    /**
     * 设置音量 (0-100)
     */
    fun setVolume(newVolume: Int)

    /**
     * 重播当前视频
     */
    fun replay()

    /**
     * 播放上一个
     */
    fun playPrevious()

    /**
     * 播放下一个
     */
    fun playNext()

    /**
     * 是否存在上一个可播放项（上一 P / 上一集 / 播放列表上一项）
     */
    fun hasPrevious(): Boolean

    /**
     * 是否存在下一个可播放项（下一 P / 下一集 / 播放列表下一项）
     */
    fun hasNext(): Boolean

    /**
     * 重试当前播放
     */
    fun retry()

    // === 兼容旧接口方法 ===
    fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean)
    fun isOpened(): Boolean
    fun isPlaying(): Boolean
    fun isPause(): Boolean
    fun setWindowInsets(left: Int, top: Int, right: Int, bottom: Int)
    fun onConfigurationChanged(orientation: Int)
    fun getSourceIds(): PlayerSourceIds
    fun currentPosition(): Long
    fun sendDanmaku(type: Int, danmakuText: String, danmakuTextSize: Float, danmakuTextColor: Int, danmakuPosition: Long)
    fun setProxy(proxyServer: ProxyServerInfo, uposHost: String)
}
