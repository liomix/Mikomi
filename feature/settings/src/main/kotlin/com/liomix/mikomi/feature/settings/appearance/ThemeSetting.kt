package com.liomix.mikomi.feature.settings.appearance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.ProgressBar
import com.liomix.mikomi.core.component.ProgressBarDefaults
import com.liomix.mikomi.core.component.ProgressBarInteraction
import com.liomix.mikomi.core.component.ProgressBarStyle
import com.liomix.mikomi.core.component.R
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.rememberLottieFrame
import com.liomix.mikomi.core.componentpro.motion.LocalDayNightSwitch
import com.liomix.mikomi.core.componentpro.motion.RevealAnchor
import com.liomix.mikomi.core.theme.GlassSpec
import com.liomix.mikomi.core.theme.Hue
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.core.model.MaxBlurRadius
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.feature.settings.SettingsViewModel
import com.liomix.mikomi.feature.settings.shared.SettingCard
import kotlin.math.roundToInt

/** 预览浮在顶栏下方：顶栏 56dp + 8dp 呼吸 */
private val PreviewTopOffset = 64.dp

/**
 * 主题页：主题色（色相滑杆 + 明暗切换）、页面动效、实时毛玻璃、模拟毛玻璃卡片。
 *
 * 滑杆底下铺的就是 `Hue.spectrum()` —— 和主题引擎同一个色板，
 * 所以「条上看到的颜色」和「选完之后的界面」不存在第二套色值。
 *
 * 明暗那行是**动作**语义：月亮 +「切换到夜间模式」表示点了会变夜间 ——
 * 它显示的是「去哪」，不是「现在在哪」。跟随系统是默认，这状态本身不写出来。
 *
 * 玻璃按「真 / 假」分成两张卡，只调参考顶栏那几个核心参数：
 * - 实时毛玻璃（底栏、顶栏）：透明度（barAlpha）+ 模糊半径（blurRadius）；
 * - 模拟毛玻璃（卡片）：不是真实模糊，靠透明度 + 底色不透明度模拟毛玻璃观感。
 *
 * 所有滑杆共用一套「草稿」机制：拖动只改本页预览，**松手才写设置**。
 * 每帧写设置会同时触发落盘和整个 App 重新配色，滑杆会卡到拖不动。
 * 拖玻璃参数期间，页面上方会浮出一块玻璃预览（见 [GlassPreview]），松手即收起。
 *
 * 版面直接写在这个函数里（不再有 `ThemeContent` 中间层）：主题页复用 `SettingsViewModel`，
 * 同一个仓库、同一个 Setter，多建一个只会有两个写设置的入口。
 */
@Composable
fun ThemeSetting(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // 把用到的字段与 Setter 摊平成局部名字：下面的版面只关心「值 + 回调」，
    // 不必每处都写一遍 state.settings.xxx
    val hue = state.settings.accentHue
    val themeMode = state.settings.themeMode
    val pageMotion = state.settings.pageMotion
    val cardTransparency = state.settings.cardTransparency
    val simulatedScrim = state.settings.simulatedScrim
    val barTransparency = state.settings.barTransparency
    val blurRadius = state.settings.blurRadius
    val onHueChange: (Int) -> Unit = viewModel::setAccentHue
    val onThemeModeChange: (ThemeMode) -> Unit = viewModel::setThemeMode
    val onPageMotionChange: (PageMotion) -> Unit = viewModel::setPageMotion

    // 草稿为 null = 没有正在拖的滑杆，回落到设置里的值
    var draftHue by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(hue) {
        if (draftHue?.roundToInt() == hue) draftHue = null
    }
    val hueNow = draftHue ?: hue.toFloat()
    // 值域就是 0..Hue.Max(359)，**不做 360 折回**：折回会让拖到右端的瞬间整屏跳成红色，
    // 松手后滑块又从右端弹回左端 —— 两端是色相环上同一个颜色，但在滑杆上是两个位置，得分开站住
    val previewHue = hueNow.roundToInt().coerceIn(Hue.Min, Hue.Max)

    val cardDraft = rememberIntDraft(cardTransparency, max = 100, onCommit = viewModel::setCardTransparency)
    val scrimDraft = rememberIntDraft(simulatedScrim, max = 100, onCommit = viewModel::setSimulatedScrim)
    val barDraft = rememberIntDraft(barTransparency, max = 100, onCommit = viewModel::setBarTransparency)
    val blurDraft = rememberIntDraft(blurRadius, max = MaxBlurRadius, onCommit = viewModel::setBlurRadius)
    val previewGlass = GlassSpec.from(
        cardTransparency = cardDraft.value.roundToInt(),
        barTransparency = barDraft.value.roundToInt(),
        blurRadius = blurDraft.value.roundToInt(),
        simulatedScrim = scrimDraft.value.roundToInt(),
    )

    // 拖动哪一组参数就预览哪一块玻璃；松手后保留上一组用于淡出
    val draggingGroup = when {
        barDraft.isDragging || blurDraft.isDragging -> GlassPreviewGroup.Real
        cardDraft.isDragging || scrimDraft.isDragging -> GlassPreviewGroup.Simulated
        else -> null
    }
    var lastPreviewGroup by remember { mutableStateOf(GlassPreviewGroup.Real) }
    LaunchedEffect(draggingGroup) {
        if (draggingGroup != null) lastPreviewGroup = draggingGroup
    }

    // 预览只重配这一页：拖动时本页按草稿上色，松手才轮到全 App。
    // 这也让下面读到的 colorScheme 就是「拖到哪儿」的那一套，不再需要把预览值另存一份
    Theme(
        themeMode = themeMode,
        hue = previewHue,
        glass = previewGlass,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            BaseLayout(
                modifier = Modifier.fillMaxSize(),
                topBar = { TopBar(title = "主题", onBack = onBack) },
                contentPadding = PaddingValues(
                    horizontal = Theme.spacing.lg,
                    vertical = Theme.spacing.md,
                ),
            ) {
                // 拖滑杆时每帧都会重组，色相环由组件内部只算一次
                val goesDark = !themeMode.isDark()
                val switcher = LocalDayNightSwitch.current
                // 0 帧月亮、末帧太阳：帧状态由这一处驱动，内容里与遮罩上面两处共用同一个值
                val frame = rememberLottieFrame(R.raw.sun_moon, if (goesDark) 0f else 1f)
                // 擦除锚点：图标在窗口里的位置 + 它垫着的卡片底色
                var iconBounds by remember { mutableStateOf(Rect.Zero) }
                // 图标用装饰性品牌色：明暗共用一档。用 primary 的话它两套色板里本就是两个颜色，
                // 无论怎么补间，点一下总归会变一次色
                val accent = Theme.color.accent

                // 卡片自己不加内边距：内边距交给每一段。否则「卡片 16 + 行 16」会叠成 32，
                // 标题与滑杆就比另一张卡窄一截
                SettingCard(contentPadding = PaddingValues()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = Theme.spacing.lg,
                                end = Theme.spacing.lg,
                                top = Theme.spacing.lg,
                            ),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = "主题色", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "$previewHue°",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(Theme.spacing.sm))
                        ProgressBar(
                            // 滑杆的值域与色相的值域对齐（0..359 ↔ 0..1），两端都刚好落在头上：
                            // 用 360 当分母的话，存下来的 359 只能走到 99.7%，松手会往里缩一点点
                            progress = hueNow / Hue.Max.toFloat(),
                            interaction = ProgressBarInteraction.Slider(
                                onProgressChange = { draftHue = it * Hue.Max },
                                onProgressChangeFinished = {
                                    draftHue?.let { onHueChange(it.roundToInt().coerceIn(Hue.Min, Hue.Max)) }
                                },
                            ),
                            style = ProgressBarStyle.Spectrum,
                            height = ProgressBarDefaults.TallHeight,
                            contentDescription = "主题色相",
                        )
                        Spacer(Modifier.height(Theme.spacing.lg))
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Theme.spacing.lg),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    // 通栏可点：水波纹一直铺到卡片边缘，图标与文字仍从 16dp 起
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                val target = if (goesDark) ThemeMode.Dark else ThemeMode.Light
                                // 有宿主就交给它做圆形擦除；没有就直切 —— 页面不关心过渡怎么演
                                if (switcher != null) {
                                    switcher.toggle(
                                        target = target,
                                        anchor = RevealAnchor(bounds = iconBounds),
                                        // 遮罩上面那个图标：读同一份帧状态，动画从第一帧就可见，
                                        // 颜色与内容里那个同源，所以第 0 帧与点击前逐像素一致
                                        icon = {
                                            LottieIcon(
                                                resId = R.raw.sun_moon,
                                                contentDescription = null,
                                                // 素材图形约占画布 82%：28dp 盒子 ≈ 23dp 可见（TG 用 dp(28)）
                                                size = 28.dp,
                                                tint = accent,
                                                playback = LottiePlayback.Driven { frame.value },
                                            )
                                        },
                                    )
                                } else {
                                    onThemeModeChange(target)
                                }
                            }
                            .padding(horizontal = Theme.spacing.lg, vertical = Theme.spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                    ) {
                        Box(
                            modifier = Modifier
                                .onGloballyPositioned {
                                    iconBounds = it.boundsInRoot()
                                }
                                // 抓旧帧时宿主让图标隐身：只跳过绘制，不重组、不改变占位与锚点
                                .drawWithContent {
                                    if (switcher?.iconHidden != true) drawContent()
                                },
                        ) {
                            LottieIcon(
                                resId = R.raw.sun_moon,
                                // 文字已经把「点了会怎样」说完了，图标是装饰，不念第二遍
                                contentDescription = null,
                                size = 28.dp,
                                tint = accent,
                                playback = LottiePlayback.Driven { frame.value },
                            )
                        }
                        Text(
                            // 文字用 primary：浅色下要压深、深色下要提亮才够 4.5:1。
                            // 它随卡片一起被擦除揭开，颜色与底色同时变，不存在「先变色」
                            text = if (goesDark) "切换到夜间模式" else "切换到日间模式",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                // 页面动效：轻推过渡（层级轻推 + 平级交叉淡化）或全局淡入淡出
                SettingCard(
                    title = "页面动效",
                    description = "页面切换时的过渡方式",
                ) {
                    Spacer(Modifier.height(Theme.spacing.md))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                    ) {
                        PageMotion.entries.forEach { motion ->
                            Tag(
                                text = motion.label,
                                style = TagStyle.Selectable,
                                icon = motion.icon(),
                                selected = pageMotion == motion,
                                onClick = { onPageMotionChange(motion) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 实时毛玻璃：参考顶栏的两个核心参数 —— barAlpha（多实）与 blurRadius（多糊）
                SettingCard(
                    title = "实时毛玻璃",
                    description = "底栏、顶栏等背后内容实时模糊的玻璃",
                ) {
                    Spacer(Modifier.height(Theme.spacing.md))
                    SliderRow(
                        label = "透明度",
                        draft = barDraft,
                        valueText = "${barDraft.value.roundToInt()}%",
                    )
                    Spacer(Modifier.height(Theme.spacing.md))
                    SliderRow(
                        label = "模糊半径",
                        draft = blurDraft,
                        valueText = "${blurDraft.value.roundToInt()}dp",
                    )
                }

                // 模拟毛玻璃：不是真实模糊，靠透明度和底色不透明度模拟毛玻璃观感
                SettingCard(
                    title = "模拟毛玻璃",
                    description = "不是真实模糊，通过透明度与底色模拟毛玻璃观感",
                ) {
                    Spacer(Modifier.height(Theme.spacing.md))
                    SliderRow(
                        label = "透明度",
                        draft = cardDraft,
                        valueText = "${cardDraft.value.roundToInt()}%",
                    )
                    Spacer(Modifier.height(Theme.spacing.md))
                    SliderRow(
                        label = "底色不透明度",
                        draft = scrimDraft,
                        valueText = "${scrimDraft.value.roundToInt()}%",
                    )
                }
            }

            AnimatedVisibility(
                visible = draggingGroup != null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                    )
                    .padding(top = PreviewTopOffset),
                enter = fadeIn(tween(Theme.motion.quickMs)) +
                    scaleIn(tween(Theme.motion.quickMs), initialScale = 0.92f),
                exit = fadeOut(tween(Theme.motion.quickMs)) +
                    scaleOut(tween(Theme.motion.quickMs), targetScale = 0.96f),
            ) {
                GlassPreview(group = draggingGroup ?: lastPreviewGroup)
            }
        }
    }
}

/**
 * 整数滑杆的一行状态：拖动只更新本页草稿，松手才提交 0..[max] 的整数。
 * 松手到落盘回来之间继续显示草稿，避免滑块闪回旧值再跳一次。
 */
@Stable
private class IntDraft(
    val value: Float,
    val fraction: Float,
    /** 是否正在拖动：拖动期间显示预览，松手即收起 */
    val isDragging: Boolean,
    val onFractionChange: (Float) -> Unit,
    val onFractionChangeFinished: () -> Unit,
)

/**
 * 整数滑杆的草稿机制：进度条给 0..1 的分数，这里换算成 0..[max] 的连续值并夹住；
 * 提交时取整到 0..[max] 的整数（和持久化的值域一致，不会出现 100.4% 这种脏数据）。
 */
@Composable
private fun rememberIntDraft(
    stored: Int,
    max: Int,
    onCommit: (Int) -> Unit,
): IntDraft {
    val draft = remember { mutableStateOf<Float?>(null) }
    val dragging = remember { mutableStateOf(false) }
    val storedNow = rememberUpdatedState(stored)
    val commit = rememberUpdatedState(onCommit)

    // 落盘是异步的：等传回来的值追上草稿再清，否则会闪回旧值再跳一次
    LaunchedEffect(stored) {
        if (draft.value?.roundToInt() == stored) draft.value = null
    }

    val value = (draft.value ?: stored.toFloat()).coerceIn(0f, max.toFloat())
    return IntDraft(
        value = value,
        fraction = if (max <= 0) 0f else (value / max).coerceIn(0f, 1f),
        isDragging = dragging.value,
        onFractionChange = { fraction ->
            dragging.value = true
            draft.value = fraction.coerceIn(0f, 1f) * max
        },
        onFractionChangeFinished = {
            dragging.value = false
            draft.value?.let { raw ->
                val target = raw.roundToInt().coerceIn(0, max)
                if (target == storedNow.value) {
                    // 松手的位置和已经存下来的值一样：不用写库，直接释放草稿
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
    draft: IntDraft,
    valueText: String,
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

/** 当前实际观感：跟随系统时看系统，手动模式看自己设的 */
@Composable
private fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

/** 页面动效选项的图标：语义对应「轻推」与「淡入淡出」 */
private fun PageMotion.icon(): ImageVector = when (this) {
    PageMotion.Default -> IconSource.Slide
    PageMotion.Fade -> IconSource.Fade
}
