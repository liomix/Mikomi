package com.liomix.mikomi.core.componentpro.danmaku

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.ProgressBar
import com.liomix.mikomi.core.component.ProgressBarInteraction
import com.liomix.mikomi.core.component.SearchBox
import com.liomix.mikomi.core.component.Switch
import com.liomix.mikomi.core.component.SwitchHost
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.model.DanmakuDisplayArea
import com.liomix.mikomi.core.model.DanmakuSettings
import com.liomix.mikomi.core.model.MaxDanmakuFontScale
import com.liomix.mikomi.core.model.MaxDanmakuOpacity
import com.liomix.mikomi.core.model.MaxDanmakuSpeedScale
import com.liomix.mikomi.core.model.MinDanmakuFontScale
import com.liomix.mikomi.core.model.MinDanmakuOpacity
import com.liomix.mikomi.core.model.MinDanmakuSpeedScale
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.roundToInt

/** 屏蔽词胶囊的高度：与搜索框内的紧凑尺寸同档 */
private val BlockedWordChipHeight = 36.dp

/**
 * 弹幕设置面板（受控）：只认 [settings] 与 [onSettingsChange]，不持有业务状态，
 * 播放器侧栏与设置页二级页共用同一份内容。
 *
 * 面板本身不滚动、不含页面外框：放进抽屉时由抽屉给滚动容器，放进设置页时由 `BaseLayout` 滚动。
 *
 * 交互口径与主题页一致：
 * - 开关 / 显示区域 / 屏蔽词改动即提交完整 [DanmakuSettings]；
 * - 滑杆拖动只改本页草稿，松手才提交，避免拖杆时每帧写库和重排版；
 * - 提交始终回传完整设置对象，调用方只有一个写入口。
 *
 * @param settings 当前生效的弹幕设置
 * @param onSettingsChange 设置变更回调，参数为变更后的完整设置
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DanmakuSettingsPanel(
    settings: DanmakuSettings,
    onSettingsChange: (DanmakuSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val opacityDraft = rememberIntRangeDraft(
        stored = settings.opacity,
        min = MinDanmakuOpacity,
        max = MaxDanmakuOpacity,
        onCommit = { onSettingsChange(settings.copy(opacity = it)) },
    )
    val fontScaleDraft = rememberIntRangeDraft(
        stored = settings.fontScale,
        min = MinDanmakuFontScale,
        max = MaxDanmakuFontScale,
        onCommit = { onSettingsChange(settings.copy(fontScale = it)) },
    )
    val speedScaleDraft = rememberIntRangeDraft(
        stored = settings.speedScale,
        min = MinDanmakuSpeedScale,
        max = MaxDanmakuSpeedScale,
        onCommit = { onSettingsChange(settings.copy(speedScale = it)) },
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        DanmakuSection(title = "显示") {
            ToggleRow(
                title = "弹幕开关",
                description = "关闭后播放器内不显示弹幕",
                checked = settings.enabled,
                onCheckedChange = { onSettingsChange(settings.copy(enabled = it)) },
            )
            DisplayAreaRow(
                selected = settings.displayArea,
                onSelect = { onSettingsChange(settings.copy(displayArea = it)) },
            )
            ToggleRow(
                title = "滚动弹幕",
                checked = settings.showScroll,
                onCheckedChange = { onSettingsChange(settings.copy(showScroll = it)) },
            )
            ToggleRow(
                title = "顶部弹幕",
                checked = settings.showTop,
                onCheckedChange = { onSettingsChange(settings.copy(showTop = it)) },
            )
            ToggleRow(
                title = "底部弹幕",
                checked = settings.showBottom,
                onCheckedChange = { onSettingsChange(settings.copy(showBottom = it)) },
            )
        }

        DanmakuSection(title = "样式") {
            SliderRow(
                label = "不透明度",
                valueText = "${opacityDraft.value.roundToInt()}%",
                draft = opacityDraft,
            )
            SliderRow(
                label = "字号",
                valueText = "${fontScaleDraft.value.roundToInt()}%",
                draft = fontScaleDraft,
            )
            SliderRow(
                label = "滚动速度",
                valueText = "${speedScaleDraft.value.roundToInt()}%",
                draft = speedScaleDraft,
            )
        }

        DanmakuSection(title = "屏蔽词") {
            BlockedWordsEditor(
                words = settings.blockedWords,
                onWordsChange = { onSettingsChange(settings.copy(blockedWords = it)) },
            )
        }
    }
}

/** 面板分区卡片：标题 + 一组纵向设置行 */
@Composable
private fun DanmakuSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Container(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Theme.spacing.lg),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(Theme.spacing.sm))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
            content = content,
        )
    }
}

/**
 * 开关行：整行可点（`Role.Switch`），开关本身只做视觉并把按压状态交回整行；
 * 开关类交互不挂水波纹，按压反馈由拨片展开承担。
 */
@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Theme.dimension.minTouchTarget)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, host = SwitchHost.InRow(interactionSource))
    }
}

/** 显示区域三选一：单选标签组，整行等分 */
@Composable
private fun DisplayAreaRow(
    selected: DanmakuDisplayArea,
    onSelect: (DanmakuDisplayArea) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
    ) {
        DanmakuDisplayArea.entries.forEach { area ->
            Tag(
                text = area.label,
                style = TagStyle.Selectable,
                selected = selected == area,
                onClick = { onSelect(area) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 整数区间滑杆的值与方法：拖动只改草稿，松手才提交整数 */
@Stable
private class IntRangeDraft(
    val value: Float,
    val fraction: Float,
    val onFractionChange: (Float) -> Unit,
    val onFractionChangeFinished: () -> Unit,
)

/**
 * 整数区间滑杆草稿：把 0..1 的进度换算到 [min]..[max] 的连续值，提交时取整并夹住；
 * 落盘异步回流期间继续显示草稿，等设置值追上草稿再释放，避免滑块闪回旧值。
 */
@Composable
private fun rememberIntRangeDraft(
    stored: Int,
    min: Int,
    max: Int,
    onCommit: (Int) -> Unit,
): IntRangeDraft {
    val draft = remember { mutableStateOf<Float?>(null) }
    val storedNow = rememberUpdatedState(stored)
    val commit = rememberUpdatedState(onCommit)

    LaunchedEffect(stored) {
        if (draft.value?.roundToInt() == stored) draft.value = null
    }

    val span = (max - min).toFloat()
    val clamped = stored.coerceIn(min, max)
    val value = (draft.value ?: clamped.toFloat()).coerceIn(min.toFloat(), max.toFloat())
    return IntRangeDraft(
        value = value,
        fraction = if (span <= 0f) 0f else ((value - min) / span).coerceIn(0f, 1f),
        onFractionChange = { fraction ->
            draft.value = min + fraction.coerceIn(0f, 1f) * span
        },
        onFractionChangeFinished = {
            draft.value?.let { raw ->
                val target = raw.roundToInt().coerceIn(min, max)
                if (target == storedNow.value) {
                    // 松手位置和已存值相同：不写库，直接释放草稿
                    draft.value = null
                } else {
                    commit.value(target)
                }
            }
        },
    )
}

/** 一行滑杆设置：标签 + 当前值 + 品牌色滑杆 */
@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    draft: IntRangeDraft,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Theme.spacing.xs))
        ProgressBar(
            progress = draft.fraction,
            interaction = ProgressBarInteraction.Slider(
                onProgressChange = draft.onFractionChange,
                onProgressChangeFinished = draft.onFractionChangeFinished,
            ),
            contentDescription = label,
        )
    }
}

/**
 * 屏蔽词编辑：上方输入框「回车添加」，下方已添加的词做成可移除胶囊。
 * 添加时去首尾空白、忽略大小写去重；清空输入框后保留焦点，方便连续录入。
 */
@Composable
private fun BlockedWordsEditor(
    words: List<String>,
    onWordsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val field = rememberTextFieldState()
    val addWord = {
        val word = field.text.toString().trim()
        if (word.isNotEmpty()) {
            field.clearText()
            if (words.none { it.equals(word, ignoreCase = true) }) {
                onWordsChange(words + word)
            }
        }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
    ) {
        SearchBox(
            state = field,
            placeholder = "输入屏蔽词，回车添加",
            onSearch = addWord,
        )
        if (words.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
            ) {
                words.forEach { word ->
                    BlockedWordChip(
                        word = word,
                        onRemove = { onWordsChange(words.filterNot { it == word }) },
                    )
                }
            }
        } else {
            Text(
                text = "未设置屏蔽词",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 屏蔽词胶囊：词 + 尾部移除键，点移除键从列表删掉 */
@Composable
private fun BlockedWordChip(
    word: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(BlockedWordChipHeight)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = word,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = Theme.spacing.md),
        )
        IconButton(
            contentDescription = "移除屏蔽词 $word",
            onClick = onRemove,
            style = IconButtonStyle.Plain,
            size = BlockedWordChipHeight,
        ) {
            MikomiIcon(
                source = IconSource.Close,
                contentDescription = null,
                size = IconSize.Small,
            )
        }
    }
}
