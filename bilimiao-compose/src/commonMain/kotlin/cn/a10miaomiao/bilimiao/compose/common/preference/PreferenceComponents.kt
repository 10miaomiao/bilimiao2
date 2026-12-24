package cn.a10miaomiao.bilimiao.compose.common.preference

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.flow.MutableStateFlow
import me.zhanghai.compose.preference.preferenceCategory as zhPreferenceCategory
import me.zhanghai.compose.preference.switchPreference as zhSwitchPreference
import me.zhanghai.compose.preference.preference as zhPreference
import me.zhanghai.compose.preference.sliderPreference as zhSliderPreference
import me.zhanghai.compose.preference.listPreference as zhListPreference

// 桥接适配器：将本项目的 Preferences 适配为 me.zhanghai.compose.preference.Preferences
private class ZHPrefsAdapter(
    private val common: Preferences,
) : me.zhanghai.compose.preference.Preferences {
    override fun <T> get(key: String): T? = common.get(key)
    override fun asMap(): Map<String, Any> = common.asMap()
    override fun toMutablePreferences(): me.zhanghai.compose.preference.MutablePreferences {
        val commonMutable = common.toMutablePreferences()
        return ZHMutablePrefsAdapter(commonMutable)
    }
}

private class ZHMutablePrefsAdapter(
    internal val common: MutablePreferences,
) : me.zhanghai.compose.preference.MutablePreferences {
    override fun <T> get(key: String): T? = common.get(key)
    override fun asMap(): Map<String, Any> = common.asMap()
    override fun toMutablePreferences(): me.zhanghai.compose.preference.MutablePreferences =
        ZHMutablePrefsAdapter(common.toMutablePreferences())
    override fun <T> set(key: String, value: T?) = common.set(key, value)
    override fun clear() = common.clear()
}

/**
 * 将本项目的 [MutableStateFlow]<[Preferences]> 转换为库的
 * [MutableStateFlow]<[me.zhanghai.compose.preference.Preferences]>。
 *
 * 桥接层需要双向同步：
 * - commonFlow -> zhFlow：DataStore 持久化后的值回显给设置组件
 * - zhFlow -> commonFlow：设置组件写入的新值（[ZHMutablePrefsAdapter]）回传，
 *   使 [DataStorePreferenceFlow] 的写入收集器能捕获并持久化到 DataStore
 */
@Composable
private fun rememberZHPrefsFlow(
    commonFlow: MutableStateFlow<Preferences>,
): MutableStateFlow<me.zhanghai.compose.preference.Preferences> {
    val zhFlow = remember {
        MutableStateFlow<me.zhanghai.compose.preference.Preferences>(
            ZHPrefsAdapter(commonFlow.value)
        )
    }
    LaunchedEffect(commonFlow) {
        commonFlow.collect {
            zhFlow.value = ZHPrefsAdapter(it)
        }
    }
    LaunchedEffect(zhFlow) {
        zhFlow.collect { zhPrefs ->
            // 仅处理库组件写入产生的可变更对象，避免把 DataStore 回显的不可变快照再写回
            val mutable = zhPrefs as? ZHMutablePrefsAdapter ?: return@collect
            commonFlow.value = mutable.common
        }
    }
    return zhFlow
}

@Composable
fun ProvidePreferenceLocals(
    flow: MutableStateFlow<Preferences>? = null,
    content: @Composable () -> Unit,
) {
    val zhFlow = if (flow != null) {
        rememberZHPrefsFlow(flow)
    } else {
        // 避免 iOS 端调用库默认的 createDefaultPreferenceFlow() 时，
        // 因 NSUserDefaults.persistentDomainForName 返回 null 被强转而触发 NullPointerException
        remember {
            MutableStateFlow<me.zhanghai.compose.preference.Preferences>(
                me.zhanghai.compose.preference.MapPreferences()
            )
        }
    }
    me.zhanghai.compose.preference.ProvidePreferenceLocals(
        flow = zhFlow,
        content = content,
    )
}

@Composable
fun <T> rememberPreferenceState(
    key: String,
    defaultValue: T,
): MutableState<T> {
    return me.zhanghai.compose.preference.rememberPreferenceState(key, defaultValue)
}

enum class ListPreferenceType {
    ALERT_DIALOG,
    DROPDOWN_MENU,
}

fun LazyListScope.preferenceCategory(
    key: String,
    title: @Composable () -> Unit,
) {
    zhPreferenceCategory(key, title)
}

fun LazyListScope.switchPreference(
    key: String,
    defaultValue: Boolean,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    summary: @Composable ((Boolean) -> Unit)? = null,
    enabled: () -> Boolean = { true },
) {
    zhSwitchPreference(
        key = key,
        defaultValue = defaultValue,
        modifier = modifier,
        title = { title() },
        summary = summary,
        enabled = { enabled() },
    )
}

fun LazyListScope.preference(
    key: String,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    summary: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    zhPreference(
        key = key,
        modifier = modifier,
        title = title,
        summary = summary,
        enabled = enabled,
        icon = icon,
        onClick = onClick,
    )
}

fun LazyListScope.sliderPreference(
    key: String,
    defaultValue: Float,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    valueRange: ClosedRange<Float> = 0f..1f,
    valueSteps: Int = 0,
    enabled: () -> Boolean = { true },
    summary: @Composable ((Float) -> Unit)? = null,
    valueText: @Composable ((Float) -> Unit)? = null,
) {
    zhSliderPreference(
        key = key,
        defaultValue = defaultValue,
        modifier = modifier,
        title = { title() },
        valueRange = valueRange.start..valueRange.endInclusive,
        valueSteps = valueSteps,
        enabled = { enabled() },
        summary = summary,
        valueText = valueText,
    )
}

fun <T> LazyListScope.listPreference(
    key: String,
    defaultValue: T,
    modifier: Modifier = Modifier,
    type: ListPreferenceType = ListPreferenceType.DROPDOWN_MENU,
    title: @Composable () -> Unit,
    summary: @Composable ((T) -> Unit)? = null,
    values: List<T>,
    valueToText: (T) -> AnnotatedString = { AnnotatedString(it.toString()) },
) {
    zhListPreference(
        key = key,
        defaultValue = defaultValue,
        modifier = modifier,
        type = when (type) {
            ListPreferenceType.ALERT_DIALOG -> me.zhanghai.compose.preference.ListPreferenceType.ALERT_DIALOG
            ListPreferenceType.DROPDOWN_MENU -> me.zhanghai.compose.preference.ListPreferenceType.DROPDOWN_MENU
        },
        title = { title() },
        summary = summary,
        values = values,
        valueToText = { valueToText(it) },
    )
}

// Composable preference components used by custom preference files
@Composable
fun Preference(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    summary: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    me.zhanghai.compose.preference.Preference(
        modifier = modifier,
        title = title,
        summary = summary,
        icon = icon,
        onClick = onClick,
    )
}

@Composable
fun SliderPreference(
    value: Float,
    onValueChange: (Float) -> Unit,
    sliderValue: Float,
    onSliderValueChange: (Float) -> Unit,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedRange<Float> = 0f..1f,
    valueSteps: Int = 0,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    summary: @Composable (() -> Unit)? = null,
    valueText: @Composable ((Float) -> Unit)? = null,
) {
    me.zhanghai.compose.preference.SliderPreference(
        value = value,
        onValueChange = onValueChange,
        sliderValue = sliderValue,
        onSliderValueChange = onSliderValueChange,
        title = title,
        modifier = modifier,
        valueRange = valueRange.start..valueRange.endInclusive,
        valueSteps = valueSteps,
        enabled = enabled,
        icon = icon,
        summary = summary,
        valueText = valueText?.let { textFn -> { textFn(sliderValue) } },
    )
}

@Composable
fun MultiSelectListPreference(
    value: Set<Any>,
    onValueChange: (Set<Any>) -> Unit,
    values: List<Any>,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null,
    summary: @Composable (() -> Unit)? = null,
    valueToText: (Any) -> AnnotatedString = { AnnotatedString(it.toString()) },
) {
    me.zhanghai.compose.preference.MultiSelectListPreference(
        value = value,
        onValueChange = onValueChange,
        values = values,
        title = title,
        modifier = modifier,
        enabled = enabled,
        icon = icon,
        summary = summary,
        valueToText = { valueToText(it) },
    )
}
