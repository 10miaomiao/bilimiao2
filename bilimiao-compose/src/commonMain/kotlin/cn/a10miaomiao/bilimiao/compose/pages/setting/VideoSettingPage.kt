package cn.a10miaomiao.bilimiao.compose.pages.setting

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import cn.a10miaomiao.bilimiao.compose.base.ComposePage
import cn.a10miaomiao.bilimiao.compose.common.diViewModel
import cn.a10miaomiao.bilimiao.compose.common.localContentInsets
import cn.a10miaomiao.bilimiao.compose.common.mypage.PageConfig
import cn.a10miaomiao.bilimiao.compose.common.navigation.PageNavigator
import cn.a10miaomiao.bilimiao.compose.common.platform.Platform
import cn.a10miaomiao.bilimiao.compose.common.platform.platformInfo
import cn.a10miaomiao.bilimiao.compose.common.preference.rememberPreferenceFlow
import cn.a10miaomiao.bilimiao.compose.components.player.SubtitleStyleSpec
import cn.a10miaomiao.bilimiao.compose.components.player.bottomMarginDescription
import cn.a10miaomiao.bilimiao.compose.components.player.fontSizeDescription
import cn.a10miaomiao.bilimiao.compose.components.player.videoplayer.progress.desktopFullscreenModeLabel
import cn.a10miaomiao.bilimiao.compose.components.player.videoplayer.progress.desktopFullscreenModeOrder
import cn.a10miaomiao.bilimiao.compose.components.player.videoplayer.progress.fullscreenModeLabel
import cn.a10miaomiao.bilimiao.compose.components.player.videoplayer.progress.fullscreenModeMenuOrder
import cn.a10miaomiao.bilimiao.compose.components.preference.customSetsPreference
import cn.a10miaomiao.bilimiao.compose.components.preference.multiSelectIntPreference
import com.a10miaomiao.bilimiao.comm.datastore.SettingConstants
import com.a10miaomiao.bilimiao.comm.datastore.SettingPreferences
import com.a10miaomiao.bilimiao.comm.datastore.appDataStore
import com.a10miaomiao.bilimiao.comm.delegate.player.DesktopFullscreenMode
import com.a10miaomiao.bilimiao.comm.delegate.player.FullscreenMode
import com.a10miaomiao.bilimiao.comm.store.PlayerStore
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import cn.a10miaomiao.bilimiao.compose.common.preference.ProvidePreferenceLocals
import cn.a10miaomiao.bilimiao.compose.common.preference.listPreference
import cn.a10miaomiao.bilimiao.compose.common.preference.preference
import cn.a10miaomiao.bilimiao.compose.common.preference.preferenceCategory
import cn.a10miaomiao.bilimiao.compose.common.preference.switchPreference
import org.kodein.di.compose.rememberInstance
import org.kodein.di.DI
import org.kodein.di.DIAware
import org.kodein.di.instance

@Serializable
class VideoSettingPage : ComposePage {

    @Composable
    override fun Content() {
        val viewModel: VideoSettingPageViewModel = diViewModel { VideoSettingPageViewModel(it) }
        VideoSettingPageContent(viewModel)
    }
}

private class VideoSettingPageViewModel(
    override val di: DI,
) : ViewModel(), DIAware {

    private val pageNavigation by instance<PageNavigator>()

    private val fnvalSelection = mapOf(
        SettingConstants.PLAYER_FNVAL_DASH to AnnotatedString("dash(支持4K)"),
        SettingConstants.PLAYER_FNVAL_MP4 to AnnotatedString("mp4(不支持2K及以上)"),
    )

    fun fnvalSelectionName(value: Int): AnnotatedString {
        val normalized = if (value == SettingConstants.PLAYER_FNVAL_FLV) {
            SettingConstants.PLAYER_FNVAL_MP4
        } else {
            value
        }
        return fnvalSelection[normalized] ?: AnnotatedString(value.toString())
    }
    val fnvalSelectionList = fnvalSelection.keys.toList()

    // 视频解码器（编码流）选择：默认强制 AVC 以避免老旧设备播放 HEVC/AV1 绿屏
    private val decoderSelection = mapOf(
        SettingConstants.PLAYER_DECODER_AUTO to AnnotatedString("自动"),
        SettingConstants.PLAYER_DECODER_AVC to AnnotatedString("AVC (H.264)"),
        SettingConstants.PLAYER_DECODER_HEVC to AnnotatedString("HEVC (H.265)"),
        SettingConstants.PLAYER_DECODER_AV1 to AnnotatedString("AV1"),
    )

    fun decoderSelectionName(value: Int) =
        decoderSelection[value] ?: AnnotatedString(value.toString())

    val decoderSelectionList = decoderSelection.keys.toList()

    private val smartSourceSelection = mapOf(
        SettingConstants.PLAYER_SMART_SOURCE_OFF to AnnotatedString("关闭"),
        SettingConstants.PLAYER_SMART_SOURCE_BACKGROUND to AnnotatedString("开启"),
        // 「起播前测速」暂不放出入口：它会让每次起播最多多等 2.5 秒，先用后台测速把线路分数攒起来。
        // 仅隐藏了这里的选项，常量与 SmartSourceSelector 里的逻辑都还在，需要时放开这一行即可。
        // SettingConstants.PLAYER_SMART_SOURCE_BEFORE_PLAY to AnnotatedString("起播前测速（本次播放要多等一会儿）"),
    )

    fun smartSourceSelectionName(value: Int) =
        smartSourceSelection[value] ?: AnnotatedString(value.toString())

    val smartSourceSelectionList = smartSourceSelection.keys.toList()


    // 文案与顺序与播放器长按/右键全屏按钮弹出的方向菜单共用一份定义
    private val fullModeSelection = fullscreenModeMenuOrder.associate {
        it.value to AnnotatedString(fullscreenModeLabel(it))
    }

    // 未知值按运行时的解释回落（FullscreenMode.fromValue 兜底 AUTO），避免把裸数字显示给用户
    fun fullModeSelectionName(value: Int) =
        AnnotatedString(fullscreenModeLabel(FullscreenMode.fromValue(value)))

    val fullModeSelectionList = fullModeSelection.keys.toList()

    // 桌面端全屏方式：铺满屏幕 / 铺满窗口（与方向共用 PlayerFullMode 键，取值域不重叠）
    private val desktopFullModeSelection = desktopFullscreenModeOrder.associate {
        it.value to AnnotatedString(desktopFullscreenModeLabel(it))
    }

    fun desktopFullModeSelectionName(value: Int) =
        AnnotatedString(desktopFullscreenModeLabel(DesktopFullscreenMode.fromValue(value)))

    val desktopFullModeSelectionList = desktopFullModeSelection.keys.toList()


    private val openModeSelection = mapOf(
        SettingConstants.PLAYER_OPEN_MODE_AUTO_PLAY to AnnotatedString("无视频播放时，自动播放"),
        SettingConstants.PLAYER_OPEN_MODE_AUTO_REPLACE to AnnotatedString("正在播放时，自动替换播放"),
        SettingConstants.PLAYER_OPEN_MODE_AUTO_REPLACE_PAUSE to AnnotatedString("暂停播放时，自动替换播放"),
        SettingConstants.PLAYER_OPEN_MODE_AUTO_REPLACE_COMPLETE to AnnotatedString("完成播放时，自动替换播放"),
        SettingConstants.PLAYER_OPEN_MODE_AUTO_CLOSE to AnnotatedString("退出详情页时，自动关闭"),
        SettingConstants.PLAYER_OPEN_MODE_AUTO_FULL_SCREEN to AnnotatedString("设备竖屏状态时，自动全屏播放"),
        SettingConstants.PLAYER_OPEN_MODE_AUTO_FULL_SCREEN_LANDSCAPE to AnnotatedString("设备横屏状态时，自动全屏播放"),
    )

    fun openModeSelectionName(value: Int) =
        openModeSelection[value] ?: AnnotatedString(value.toString())

    val openModeSelectionList = openModeSelection.keys.toList()

    private val orderSelection = mapOf(
        SettingConstants.PLAYER_ORDER_LOOP to AnnotatedString("循环播放（有勾选下列选项时为列表循环，无勾选时为单个循环）"),
        SettingConstants.PLAYER_ORDER_NEXT_P to AnnotatedString("自动下一P"),
        SettingConstants.PLAYER_ORDER_NEXT_VIDEO to AnnotatedString("自动下一个视频"),
        SettingConstants.PLAYER_ORDER_NEXT_EPISODE to AnnotatedString("自动下一集（番剧）"),
    )

    fun orderSelectionName(value: Int) = orderSelection[value] ?: AnnotatedString(value.toString())
    val orderSelectionList = orderSelection.keys.toList()

    private val bottomProgressBarShowSelection = mapOf(
        SettingConstants.PLAYER_BOTTOM_PROGRESS_BAR_SHOW_IN_SMALL
                to AnnotatedString("小屏播放时，显示底部进度条"),
        SettingConstants.PLAYER_BOTTOM_PROGRESS_BAR_SHOW_IN_FULL
                to AnnotatedString("全屏播放时，显示底部进度条"),
        SettingConstants.PLAYER_BOTTOM_PROGRESS_BAR_SHOW_IN_PIP
                to AnnotatedString("画中画(应用外小窗)模式，显示底部进度条"),
    )

    fun bottomProgressBarShowName(value: Int) = bottomProgressBarShowSelection[value]
        ?: AnnotatedString(value.toString())

    val bottomProgressBarShowSelectionList = bottomProgressBarShowSelection.keys.toList()

    fun proxyClick() {
        pageNavigation.navigate(ProxySettingPage())
    }

    fun autoStopTimerClick() {
        pageNavigation.navigate(AutoStopTimerPage())
    }

    fun subtitleStyleClick() {
        pageNavigation.navigate(SubtitleStyleSettingPage())
    }

}


@Composable
private fun VideoSettingPageContent(
    viewModel: VideoSettingPageViewModel
) {
    PageConfig(
        title = "播放设置"
    )
    val windowInsets = localContentInsets()
    val playerStore: PlayerStore by rememberInstance()

    val dataStore = remember {
        appDataStore
    }

    ProvidePreferenceLocals(
        flow = rememberPreferenceFlow(dataStore)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = windowInsets.leftDp.dp,
                    end = windowInsets.rightDp.dp,
                )
        ) {
            item("top") {
                Spacer(
                    modifier = Modifier.height(windowInsets.topDp.dp)
                )
            }
            preferenceCategory(
                key = "player",
                title = {
                    Text("播放器设置")
                }
            )
            switchPreference(
                key = SettingPreferences.PlayerBackground.name,
                title = {
                    Text("后台播放")
                },
                summary = {
                    Text("遇到困难时，不要停下来.")
                },
                defaultValue = true,
            )
            switchPreference(
                key = SettingPreferences.PlayerAudioFocus.name,
                title = {
                    Text("占用音频焦点")
                },
                summary = {
                    Text("关闭后可以与其它APP同时播放")
                },
                defaultValue = true,
            )
            listPreference(
                key = SettingPreferences.PlayerDecoder.name,
                title = {
                    Text("视频解码器")
                },
                summary = {
                    Text("指定播放的视频编码流；老旧设备播 HEVC/AV1 容易绿屏，默认强制 AVC")
                },
                defaultValue = SettingConstants.PLAYER_DECODER_DEFAULT,
                values = viewModel.decoderSelectionList,
                valueToText = viewModel::decoderSelectionName
            )

            preferenceCategory(
                key = "source",
                title = {
                    Text("视频源设置")
                }
            )
            listPreference(
                key = SettingPreferences.PlayerFnval.name,
                title = {
                    Text("视频格式选择")
                },
                summary = {
                    Text("不能播放时，换个格式试试吧")
                },
                defaultValue = SettingConstants.PLAYER_FNVAL_DASH,
                values = viewModel.fnvalSelectionList,
                valueToText = viewModel::fnvalSelectionName
            )
            listPreference(
                key = SettingPreferences.PlayerSmartSourceMode.name,
                title = {
                    Text("智能换源")
                },
                summary = {
                    Text("实测各条视频线路的速度，优先使用较快的一条")
                },
                defaultValue = SettingConstants.PLAYER_SMART_SOURCE_DEFAULT,
                values = viewModel.smartSourceSelectionList,
                valueToText = viewModel::smartSourceSelectionName
            )
            preference(
                key = SettingPreferences.PlayerProxy.name,
                title = {
                    Text("区域限制设置")
                },
                summary = {
                    Text("滴，出差卡")
                },
                onClick = viewModel::proxyClick
            )

            preferenceCategory(
                key = "control",
                title = {
                    Text("播放控制设置")
                }
            )
            switchPreference(
                key = SettingPreferences.PlayerNotification.name,
                title = {
                    Text("显示通知栏播放器控制器")
                },
                summary = {
                    if (it) {
                        Text(text = "播放时才会显示")
                    } else {
                        Text(text = "这个家里已经没有你的位置啦！")
                    }
                },
                defaultValue = true,
            )
            multiSelectIntPreference(
                key = SettingPreferences.PlayerOpenMode.name,
                title = {
                    Text("播放器自动控制")
                },
                summary = {
                    Text("打开或关闭视频详情时自动进行的操作")
                },
                values = viewModel.openModeSelectionList,
                defaultValue = SettingConstants.PLAYER_OPEN_MODE_DEFAULT,
                valueToText = viewModel::openModeSelectionName,
            )
            multiSelectIntPreference(
                key = SettingPreferences.PlayerOrder.name,
                title = {
                    Text("播放器播放顺序")
                },
                summary = {
                    Text("可以多个选项组合选择")
                },
                defaultValue = SettingConstants.PLAYER_ORDER_DEFAULT,
                values = viewModel.orderSelectionList,
                valueToText = viewModel::orderSelectionName
            )
            switchPreference(
                key = SettingPreferences.PlayerOrderRandom.name,
                title = {
                    Text("随机播放")
                },
                summary = {
                    Text("播放完一个视频后，随机播放下一个视频，单个视频循环时无效")
                },
                defaultValue = false,
            )
            // 全屏形态：桌面端没有屏幕方向，只需在「窗口是否进入全屏」之间选择；
            // 两端共用 PlayerFullMode 键，只是取值域不同
            if (platformInfo.platform == Platform.DESKTOP) {
                listPreference(
                    key = SettingPreferences.PlayerFullMode.name,
                    title = {
                        Text("全屏播放方式")
                    },
                    summary = {
                        Text("铺满屏幕：窗口进入全屏；铺满窗口：窗口保持不变。也可以在播放器长按或右键全屏按钮召唤此选项")
                    },
                    defaultValue = SettingConstants.PLAYER_DESKTOP_FULL_MODE_SCREEN,
                    values = viewModel.desktopFullModeSelectionList,
                    valueToText = viewModel::desktopFullModeSelectionName
                )
            } else {
                listPreference(
                    key = SettingPreferences.PlayerFullMode.name,
                    title = {
                        Text("全屏播放屏幕方向")
                    },
                    summary = {
                        Text("可以在播放器长按全屏按钮召唤此选项")
                    },
                    defaultValue = SettingConstants.PLAYER_FULL_MODE_AUTO,
                    values = viewModel.fullModeSelectionList,
                    valueToText = viewModel::fullModeSelectionName
                )
            }
            multiSelectIntPreference(
                key = SettingPreferences.PlayerBottomProgressBarShow.name,
                title = {
                    Text("底部进度条显示控制")
                },
                summary = { value ->
                    if (value != 0) {
                        Text("帘幕落下，时间在底边悄悄流淌")
                    } else {
                        Text("封印之中，底边一片寂静")
                    }
                },
                defaultValue = 0,
                values = viewModel.bottomProgressBarShowSelectionList,
                valueToText = viewModel::bottomProgressBarShowName
            )
            customSetsPreference(
                key = SettingPreferences.PlayerSpeedValues.name,
                title = {
                    Text("自定义倍速菜单")
                },
                defaultValue = SettingConstants.PLAYER_SPEED_SETS,
                valueText = {
                    Text(
                        text = it + "倍速",
                        modifier = Modifier.widthIn(min = 48.dp),
                        textAlign = TextAlign.Center,
                    )
                },
                valueCanEdit = {
                    it !in SettingConstants.PLAYER_SPEED_SETS
                },
                canAdd = {
                    it.size < 10
                }
            )
            preference(
                key = "auto_stop_duration",
                title = {
                    Text("播放器定时关闭")
                },
                summary = {
                    Text("视频播放的时长，而不是实际经过的时间")
                },
                onClick = viewModel::autoStopTimerClick
            )

//            preferenceCategory(
//                key = "small",
//                title = {
//                    Text(text = "横屏状态小屏设置")
//                }
//            )
//            switchPreference(
//                key = SettingPreferences.PlayerSmallDraggable.name,
//                title = {
//                    Text(text = "小屏时整个播放器可拖拽")
//                },
//                summary = {
//                    if (it) {
//                        Text(text = "已启用，播放时可拖拽小屏播放器")
//                    } else {
//                        Text(text = "启用后，小屏状态时播放器手势无效")
//                    }
//                },
//                defaultValue = false,
//            )
//            sliderIntPreference(
//                key = SettingPreferences.PlayerSmallShowArea.name,
//                title = {
//                    Text(text = "小屏时播放面积")
//                },
//                valueRange = 150..600,
//                defaultValue = 480,
//                valueText = {
//                    Text(text = it.toString())
//                }
//            )
//            sliderIntPreference(
//                key = SettingPreferences.PlayerHoldShowArea.name,
//                title = {
//                    Text(text = "小屏挂起后播放面积")
//                },
//                valueRange = 100..300,
//                defaultValue = 130,
//                valueText = {
//                    Text(text = it.toString())
//                }
//            )

            preferenceCategory(
                key = "subtitle",
                title = {
                    Text("字幕设置")
                }
            )
            switchPreference(
                key = SettingPreferences.PlayerSubtitleShow.name,
                title = {
                    Text("字幕显示")
                },
                summary = {
                    if (it) {
                        Text("字幕功能已打开")
                    } else {
                        Text("字幕功能已关闭")
                    }
                },
                defaultValue = true,
            )
            switchPreference(
                key = SettingPreferences.PlayerAiSubtitleShow.name,
                title = {
                    Text("AI字幕显示")
                },
                summary = {
                    Text("此AI字幕是指UP主手动生成的AI字幕，并非每个视频都有")
                },
                defaultValue = false,
            )
            // 字幕样式（字号 / 距底部距离 / 单位模式）集中到独立设置页，带预览与尺寸标注
            preference(
                key = "subtitle_style",
                title = {
                    Text("字幕样式")
                },
                summary = {
                    // 摘要取真实当前值：与字幕样式页预览读的是同一份数据
                    val subtitleSpec = remember(dataStore) {
                        dataStore.data.map { readSubtitleStyleSpec(it) }
                    }.collectAsState(initial = SubtitleStyleSpec.Default).value
                    Text(
                        "${subtitleSpec.fontSizeDescription()} · " +
                                "距底部 ${subtitleSpec.bottomMarginDescription()}"
                    )
                },
                onClick = viewModel::subtitleStyleClick
            )

            item("bottom") {
                Spacer(
                    modifier = Modifier.height(
                        windowInsets.bottom
                    )
                )
            }
        }
    }
}