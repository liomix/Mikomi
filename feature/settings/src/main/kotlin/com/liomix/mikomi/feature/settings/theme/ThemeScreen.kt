package com.liomix.mikomi.feature.settings.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.LottieIconFrame
import com.liomix.mikomi.core.component.ProgressBar
import com.liomix.mikomi.core.component.ProgressBarDefaults
import com.liomix.mikomi.core.component.R
import com.liomix.mikomi.core.component.rememberLottieFrame
import com.liomix.mikomi.core.componentpro.LocalDayNightSwitch
import com.liomix.mikomi.core.componentpro.RevealAnchor
import com.liomix.mikomi.core.designsystem.GlassSpec
import com.liomix.mikomi.core.designsystem.Hue
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.BaseScreen
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.feature.settings.SettingsViewModel
import kotlin.math.roundToInt

/**
 * 主题页：主题色（色相滑杆 + 明暗切换）与透明度两张并列的卡。
 *
 * 滑杆底下铺的就是 `Hue.spectrum()` —— 和主题引擎同一个色板，
 * 所以「条上看到的颜色」和「选完之后的界面」不存在第二套色值。
 *
 * 明暗那行是**动作**语义：月亮 +「切换到夜间模式」表示点了会变夜间 ——
 * 它显示的是「去哪」，不是「现在在哪」。跟随系统是默认，这状态本身不写出来。
 *
 * 三条滑杆共用一套「草稿」机制：拖动只改本页预览，**松手才写设置**。
 * 每帧写设置会同时触发落盘和整个 App 重新配色，滑杆会卡到拖不动。
 *
 * 版面直接写在这个函数里（不再有 `ThemeContent` 中间层）：主题页复用 `SettingsViewModel`，
 * 同一个仓库、同一个 Setter，多建一个只会有两个写设置的入口。
 */
@Composable
fun ThemeScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // 把用到的字段与 Setter 摊平成局部名字：下面的版面只关心「值 + 回调」，
    // 不必每处都写一遍 state.settings.xxx
    val hue = state.settings.accentHue
    val themeMode = state.settings.themeMode
    val cardTransparency = state.settings.cardTransparency
    val barTransparency = state.settings.barTransparency
    val blurStrength = state.settings.blurStrength
    val onHueChange: (Int) -> Unit = viewModel::setAccentHue
    val onThemeModeChange: (ThemeMode) -> Unit = viewModel::setThemeMode
    val onCardTransparencyChange: (Int) -> Unit = viewModel::setCardTransparency
    val onBarTransparencyChange: (Int) -> Unit = viewModel::setBarTransparency
    val onBlurStrengthChange: (Int) -> Unit = viewModel::setBlurStrength

    // 草稿为 null = 没有正在拖的滑杆，回落到设置里的值
    var draftHue by remember { mutableStateOf<Float?>(null) }
    var draftCard by remember { mutableStateOf<Float?>(null) }
    var draftBar by remember { mutableStateOf<Float?>(null) }
    var draftBlur by remember { mutableStateOf<Float?>(null) }

    // 落盘是异步的：等传回来的值追上草稿再清，否则会闪回旧值再跳一次
    LaunchedEffect(hue) {
        if (draftHue?.roundToInt() == hue) draftHue = null
    }
    LaunchedEffect(cardTransparency) {
        if (draftCard?.roundToInt() == cardTransparency) draftCard = null
    }
    LaunchedEffect(barTransparency) {
        if (draftBar?.roundToInt() == barTransparency) draftBar = null
    }
    LaunchedEffect(blurStrength) {
        if (draftBlur?.roundToInt() == blurStrength) draftBlur = null
    }

    val hueNow = draftHue ?: hue.toFloat()
    // 值域就是 0..Hue.Max(359)，**不做 360 折回**：折回会让拖到右端的瞬间整屏跳成红色，
    // 松手后滑块又从右端弹回左端 —— 两端是色相环上同一个颜色，但在滑杆上是两个位置，得分开站住
    val previewHue = hueNow.roundToInt().coerceIn(Hue.Min, Hue.Max)
    val cardPercent = draftCard ?: cardTransparency.toFloat()
    val barPercent = draftBar ?: barTransparency.toFloat()
    val blurPercent = draftBlur ?: blurStrength.toFloat()
    val previewGlass = remember(cardPercent, barPercent) {
        GlassSpec.from(cardPercent.roundToInt(), barPercent.roundToInt())
    }

    // 预览只重配这一页：拖动时本页按草稿上色，松手才轮到全 App。
    // 这也让下面读到的 colorScheme 就是「拖到哪儿」的那一套，不再需要把预览值另存一份
    Theme(
        themeMode = themeMode,
        hue = previewHue,
        glass = previewGlass,
    ) {
        BaseScreen(
            modifier = modifier,
            topBar = { TopBar(title = "主题", onBack = onBack) },
            contentPadding = PaddingValues(
                horizontal = Theme.spacing.lg,
                vertical = Theme.spacing.md,
            ),
        ) {
            // 拖滑杆时每帧都会重组，色相环只算一次
            val spectrum = remember { Brush.horizontalGradient(Hue.spectrum()) }
            val goesDark = !themeMode.isDark()
            val switcher = LocalDayNightSwitch.current
            // 0 帧月亮、末帧太阳：帧状态由这一处驱动，内容里与遮罩上面两处共用同一个值
            val frame = rememberLottieFrame(R.raw.sun_moon, if (goesDark) 0f else 1f)
            // 擦除锚点：图标在窗口里的位置 + 它垫着的卡片底色
            var iconBounds by remember { mutableStateOf(Rect.Zero) }
            // 图标用装饰性品牌色：明暗共用一档。用 primary 的话它两套色板里本就是两个颜色，
            // 无论怎么补间，点一下总归会变一次色
            val accent = Theme.accent
            val cardAlpha = previewGlass.cardAlpha
            // 锚点要抹掉旧图标，用的必须是卡片此刻的混合色：高透明下卡片已经淡向页面底色，
            // 还按 surfaceContainer 去盖就会露出一个灰方块
            val backdrop = lerp(
                start = MaterialTheme.colorScheme.background,
                stop = MaterialTheme.colorScheme.surfaceContainer,
                fraction = cardAlpha,
            )

            // 卡片自己不加内边距：内边距交给每一段。否则「卡片 16 + 行 16」会叠成 32，
            // 标题与滑杆就比另一张卡窄一截
            Container(
                modifier = Modifier.fillMaxWidth(),
                alpha = cardAlpha,
                contentPadding = PaddingValues(),
            ) {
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
                        onProgressChange = { draftHue = it * Hue.Max },
                        onProgressChangeFinished = {
                            draftHue?.let { onHueChange(it.roundToInt().coerceIn(Hue.Min, Hue.Max)) }
                        },
                        brush = spectrum,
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
                                    anchor = RevealAnchor(bounds = iconBounds, backdrop = backdrop),
                                    // 遮罩上面那个图标：读同一份帧状态，动画从第一帧就可见，
                                    // 颜色与内容里那个同源，所以第 0 帧与点击前逐像素一致
                                    icon = {
                                        LottieIconFrame(
                                            resId = R.raw.sun_moon,
                                            frame = frame.value,
                                            contentDescription = null,
                                            // 素材图形约占画布 82%：28dp 盒子 ≈ 23dp 可见（TG 用 dp(28)）
                                            size = 28.dp,
                                            tint = accent,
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
                        modifier = Modifier.onGloballyPositioned {
                            iconBounds = it.boundsInRoot()
                        },
                    ) {
                        LottieIconFrame(
                            resId = R.raw.sun_moon,
                            frame = frame.value,
                            // 文字已经把「点了会怎样」说完了，图标是装饰，不念第二遍
                            contentDescription = null,
                            size = 28.dp,
                            tint = accent,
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

            // 玻璃是并列的第二张卡：它调的是「材质本身」，
            // 和主题色不是同一件事，塞进同一张卡里会被读成主题色的子项
            Container(
                modifier = Modifier.fillMaxWidth(),
                alpha = cardAlpha,
                // 这里不再套一层 16：否则和内部的内边距叠成 32，标题与滑杆都会窄一截
                contentPadding = PaddingValues(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Theme.spacing.lg),
                ) {
                    Text(text = "玻璃", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Theme.spacing.xxs))
                    Text(
                        text = "通透度决定「透多少」，磨砂决定「糊不糊」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Theme.spacing.md))
                    PercentRow(
                        label = "卡片透明度",
                        percent = cardPercent,
                        onPercentChange = { draftCard = it },
                        onPercentChangeFinished = {
                            draftCard?.let { onCardTransparencyChange(it.roundToInt()) }
                        },
                    )
                    Spacer(Modifier.height(Theme.spacing.md))
                    PercentRow(
                        label = "导航栏透明度",
                        percent = barPercent,
                        onPercentChange = { draftBar = it },
                        onPercentChangeFinished = {
                            draftBar?.let { onBarTransparencyChange(it.roundToInt()) }
                        },
                    )
                    Spacer(Modifier.height(Theme.spacing.md))
                    PercentRow(
                        label = "磨砂强度",
                        percent = blurPercent,
                        onPercentChange = { draftBlur = it },
                        onPercentChangeFinished = {
                            draftBlur?.let { onBlurStrengthChange(it.roundToInt()) }
                        },
                    )
                }
            }
        }
    }
}

/** 一行百分数：标签 + 当前值 + 品牌色滑杆。三档各自独立，互不牵连 */
@Composable
private fun PercentRow(
    label: String,
    percent: Float,
    onPercentChange: (Float) -> Unit,
    onPercentChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${percent.roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Theme.spacing.xs))
        ProgressBar(
            progress = percent / 100f,
            onProgressChange = { onPercentChange(it * 100f) },
            onProgressChangeFinished = onPercentChangeFinished,
            contentDescription = "$label 透明度",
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
