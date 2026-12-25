package com.liomix.mikomi.feature.player.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.VideoScale
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.MediaTitleStyle
import com.liomix.mikomi.core.theme.Theme
import kotlinx.coroutines.delay

/** 倍速菜单档位：一个连续可选的常用档，当前档在菜单里高亮主题色 */
private val SpeedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)

/** 全屏进度条画布高度：轨道居中后下方只留一点空白，尽量贴近底部图标 */
private val SeekBarFullHeight = 20.dp

/** 全屏按钮的纵向触控高：24dp 图标上下各留 6dp，比行内的 48dp 触控盒矮一档（横屏更好贴边） */
private val FullscreenControlHeight = 36.dp

/**
 * 全屏返回图标的尺寸：按几何占比对齐其他 24dp 图标。
 *
 * 其他图标可见高度约占 24 视框的 18/24 → 24dp 框里约 18dp；
 * 返回折线只占 14/24（y 6..18 加 2 描边），要齐平：24 × 18 / 14 ≈ 30.9 → 取 31dp。
 * （与行内 `BackIconSize` 同一套算法，只是基准图标从 20dp 换成了 24dp。）
 */
private val FullscreenBackIconSize = IconSize(31.dp)

/**
 * 全屏播放控件层：覆盖整屏、压在舞台的画面与状态层之上。
 *
 * 版式照全屏播放的习惯排：
 * - 顶栏：返回 + 番名 / 集名两行标题 + 设置；
 * - 右缘居中：截屏与锁定，两枚图标用 [TagStyle.Glass] 模拟毛玻璃标签包裹；
 * - 底栏：时间在进度条上方，进度条下方一排图标动作
 *   （上一集 / 播放 / 下一集 / 弹幕开关 / 弹幕设置 —— 倍速 / 填充 / 选集 / 退出全屏）。
 *
 * 交互规则：
 * - 播放中 3 秒无操作自动隐藏；点画面空白处切换显隐；暂停时自动露出（与行内一致）；
 * - 锁定后所有控件隐藏且不响应误触，点画面只唤出解锁胶囊，点它解锁并恢复控件；
 * - 画面尺寸（铺满 / 裁切）由外部持有，本层只发切换意图；倍速直接改 [PlaybackController]。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoPlaybackFull(
    controller: PlaybackController,
    title: String,
    episodeSubtitle: String,
    scale: VideoScale,
    danmakuEnabled: Boolean,
    isResolving: Boolean,
    canPreviousEpisode: Boolean,
    canNextEpisode: Boolean,
    onBack: () -> Unit,
    onSettingsClick: () -> Unit,
    onScreenshotClick: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onDanmakuToggle: () -> Unit,
    onDanmakuSettingsClick: () -> Unit,
    onToggleScale: () -> Unit,
    onEpisodesClick: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var locked by rememberSaveable { mutableStateOf(false) }
    var unlockHintVisible by remember { mutableStateOf(false) }
    var unlockHintTick by remember { mutableIntStateOf(0) }
    val controls = rememberPlaybackOverlayState(controller, isResolving, locked)
    val resolvingNow by rememberUpdatedState(isResolving)

    // 锁定后点画面只露一下解锁胶囊，几秒后自动收起
    LaunchedEffect(unlockHintVisible, unlockHintTick) {
        if (unlockHintVisible) {
            delay(ControlsAutoHideMillis)
            unlockHintVisible = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 手势层：未锁定时点空白切控件显隐；锁定后只唤出解锁胶囊；解析期间停用
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (resolvingNow) return@detectTapGestures
                            if (locked) {
                                unlockHintVisible = true
                                unlockHintTick++
                            } else {
                                controls.toggle()
                            }
                        },
                    )
                },
        )
        // 2. 顶栏：返回 + 番名 / 集名 + 设置
        ControlsVisibility(
            visible = controls.visible && !locked,
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            FullscreenTopBar(
                title = title,
                episodeSubtitle = episodeSubtitle,
                onBack = {
                    controls.onInteraction()
                    onBack()
                },
                onSettingsClick = {
                    controls.onInteraction()
                    onSettingsClick()
                },
            )
        }
        // 3. 右缘：截屏 / 锁定两枚模拟毛玻璃标签
        ControlsVisibility(
            visible = controls.visible && !locked,
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Column(
                modifier = Modifier.padding(end = Theme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
            ) {
                GlassTagButton(
                    icon = IconSource.Screenshot,
                    description = "截屏",
                    onClick = {
                        controls.onInteraction()
                        onScreenshotClick()
                    },
                )
                GlassTagButton(
                    icon = IconSource.Lock,
                    description = "锁定",
                    onClick = {
                        locked = true
                        unlockHintVisible = false
                        controls.hide()
                    },
                )
            }
        }
        // 锁定态：只有解锁胶囊，点画面才露出来
        ControlsVisibility(
            visible = locked && unlockHintVisible,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = Theme.spacing.md),
        ) {
            GlassTagButton(
                icon = IconSource.Unlock,
                description = "解锁",
                onClick = {
                    locked = false
                    unlockHintVisible = false
                    controls.onInteraction()
                },
            )
        }
        // 4. 底栏：时间与进度条在上，图标动作在下
        ControlsVisibility(
            visible = controls.visible && !locked && !isResolving,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            FullscreenBottomBar(
                controller = controller,
                scale = scale,
                danmakuEnabled = danmakuEnabled,
                canPreviousEpisode = canPreviousEpisode,
                canNextEpisode = canNextEpisode,
                onPreviousEpisode = onPreviousEpisode,
                onNextEpisode = onNextEpisode,
                onDanmakuToggle = onDanmakuToggle,
                onDanmakuSettingsClick = onDanmakuSettingsClick,
                onToggleScale = onToggleScale,
                onEpisodesClick = onEpisodesClick,
                onExitFullscreen = onExitFullscreen,
                onInteraction = controls::onInteraction,
                onSeekingChanged = controls::onSeekingChanged,
            )
        }
    }
}

/** 全屏顶栏：返回 + 两行标题（番名 / 集名）+ 设置，白字压在顶部暗色渐隐上 */
@Composable
private fun FullscreenTopBar(
    title: String,
    episodeSubtitle: String,
    onBack: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleStart = ControlTouchSize + Theme.spacing.xs
    // 标题行在 36dp 按钮行里垂直居中，行盒上下各有一截空白；
    // 副行往上回退这截空白，视觉上就贴着标题，而不是贴着按钮行的下边界
    val density = LocalDensity.current
    val titleLineBottomSlack = with(density) {
        ((FullscreenControlHeight - MediaTitleStyle.lineHeight.toDp()) / 2).coerceAtLeast(0.dp)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TopScrim)
            .padding(
                start = Theme.spacing.sm,
                end = Theme.spacing.sm,
                // 顶栏离屏幕顶部留一点呼吸（全屏隐藏了状态栏，贴边会很顶）
                top = Theme.spacing.sm,
                // 下边留得比上边大：渐隐有地方淡出去，双行标题也不会贴着渐隐的边
                bottom = Theme.spacing.xxl,
            ),
    ) {
        // 番名与返回 / 设置在同一行：三者几何中心落在同一水平线上
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FullscreenIconButton(
                icon = IconSource.Back,
                contentDescription = "返回",
                iconSize = FullscreenBackIconSize,
                onClick = onBack,
            )
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Theme.spacing.xs),
                // 全屏顶栏定稿字号：19sp / 25sp 行高（见 Type.kt 的 MediaTitleStyle）
                style = MediaTitleStyle,
                color = MediaContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            FullscreenIconButton(
                icon = IconSource.More,
                contentDescription = "设置",
                onClick = onSettingsClick,
            )
        }
        // 集信息单独一行落在标题下方，左缘与标题对齐；不加额外顶距，紧贴标题
        if (episodeSubtitle.isNotBlank()) {
            Text(
                text = episodeSubtitle,
                modifier = Modifier
                    .padding(
                        start = titleStart,
                        end = Theme.spacing.xs,
                    )
                    .offset(y = -titleLineBottomSlack),
                style = MaterialTheme.typography.bodyMedium,
                color = MediaContent.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 全屏控件统一用 24dp 图标：比行内浮层大一档，横屏下更好点按与辨认 */
@Composable
private fun FullscreenIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconSize: IconSize = IconSize.Large,
) {
    OverlayIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        iconSize = iconSize,
        hitHeight = FullscreenControlHeight,
        enabled = enabled,
    )
}

/**
 * 右缘的模拟毛玻璃图标标签：外形与底色归 [TagStyle.Glass]（固定深色玻璃 + 白色图标），
 * 点击行为（无波纹）与语义由这里挂上，与行内浮层按钮同一套做法。
 */
@Composable
private fun GlassTagButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Tag(
        style = TagStyle.Glass,
        icon = icon,
        iconSize = IconSize.Large,
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
    )
}

/**
 * 全屏底栏：时间在进度条上方（左对齐轨道起点）；进度条下方一组图标动作。
 *
 * 两组动作放 [FlowRow]：横屏宽够时左右贴边各一组；竖屏太窄时自动折成两行，不会挤掉或裁掉图标。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullscreenBottomBar(
    controller: PlaybackController,
    scale: VideoScale,
    danmakuEnabled: Boolean,
    canPreviousEpisode: Boolean,
    canNextEpisode: Boolean,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onDanmakuToggle: () -> Unit,
    onDanmakuSettingsClick: () -> Unit,
    onToggleScale: () -> Unit,
    onEpisodesClick: () -> Unit,
    onExitFullscreen: () -> Unit,
    onInteraction: () -> Unit,
    onSeekingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val durationMs = state.durationMs.coerceAtLeast(0L)
    // 跟手分量按「总时长」归属：换一条流（时长变了）时旧的拖动值自动作废
    var scrubbing by remember(durationMs) { mutableStateOf<Float?>(null) }
    val played = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val progress = scrubbing ?: played
    val buffered = if (durationMs > 0L) {
        (state.bufferedPositionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shownPositionMs = scrubbing
        ?.takeIf { durationMs > 0L }
        ?.let { (it * durationMs).toLong() }
        ?: state.positionMs
    val scaleDescription = when (scale) {
        VideoScale.Fit -> "填充画面"
        VideoScale.Crop, VideoScale.Stretch -> "适应画面"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BottomScrim)
            .padding(
                start = Theme.spacing.md,
                end = Theme.spacing.md,
                top = Theme.spacing.xxl,
                bottom = Theme.spacing.xs,
            ),
    ) {
        PlaybackTimeText(
            positionMs = shownPositionMs,
            durationMs = state.durationMs,
            // 与轨道左端对齐：轨道画布内缩了一个滑块半径
            modifier = Modifier.padding(start = SeekBarThumbRadius),
        )
        PlaybackSeekBar(
            progress = progress,
            buffered = buffered,
            enabled = durationMs > 0L,
            onScrub = { fraction ->
                if (scrubbing == null) {
                    onInteraction()
                    onSeekingChanged(true)
                }
                scrubbing = fraction
            },
            onCommit = { fraction ->
                onInteraction()
                onSeekingChanged(false)
                scrubbing = null
                if (durationMs > 0L) controller.seekTo((fraction * durationMs).toLong())
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(SeekBarFullHeight),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
        ) {
            // 左组：切集与弹幕
            Row(verticalAlignment = Alignment.CenterVertically) {
                FullscreenIconButton(
                    icon = IconSource.PreviousEpisode,
                    contentDescription = "上一集",
                    enabled = canPreviousEpisode,
                    onClick = {
                        onInteraction()
                        onPreviousEpisode()
                    },
                )
                FullscreenIconButton(
                    icon = if (state.isPlaying) IconSource.Pause else IconSource.PlayFilled,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    onClick = {
                        onInteraction()
                        controller.togglePlayPause()
                    },
                )
                FullscreenIconButton(
                    icon = IconSource.NextEpisode,
                    contentDescription = "下一集",
                    enabled = canNextEpisode,
                    onClick = {
                        onInteraction()
                        onNextEpisode()
                    },
                )
                FullscreenIconButton(
                    icon = if (danmakuEnabled) IconSource.DanmakuOn else IconSource.DanmakuOff,
                    contentDescription = if (danmakuEnabled) "关闭弹幕" else "开启弹幕",
                    onClick = {
                        onInteraction()
                        onDanmakuToggle()
                    },
                )
                FullscreenIconButton(
                    icon = IconSource.DanmakuSettings,
                    contentDescription = "弹幕设置",
                    onClick = {
                        onInteraction()
                        onDanmakuSettingsClick()
                    },
                )
            }
            // 右组：倍速与画面
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeedButton(
                    controller = controller,
                    speed = state.speed,
                    onInteraction = onInteraction,
                )
                FullscreenIconButton(
                    icon = IconSource.Fill,
                    contentDescription = scaleDescription,
                    onClick = {
                        onInteraction()
                        onToggleScale()
                    },
                )
                FullscreenIconButton(
                    icon = IconSource.Episodes,
                    contentDescription = "选集",
                    onClick = {
                        onInteraction()
                        onEpisodesClick()
                    },
                )
                FullscreenIconButton(
                    icon = IconSource.ExitFullscreen,
                    contentDescription = "退出全屏",
                    onClick = {
                        onInteraction()
                        onExitFullscreen()
                    },
                )
            }
        }
    }
}

/** 倍速按钮：图标 + 下拉菜单选档，当前倍速在菜单里用主题色标出 */
@Composable
private fun SpeedButton(
    controller: PlaybackController,
    speed: Float,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    Box(modifier = modifier) {
        FullscreenIconButton(
            icon = IconSource.Speed,
            contentDescription = "倍速，当前 ${formatSpeed(speed)}",
            onClick = {
                onInteraction()
                expanded = true
            },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            SpeedOptions.forEach { option ->
                val selected = option == speed
                DropdownMenuItem(
                    text = {
                        Text(
                            text = formatSpeed(option),
                            color = if (selected) primary else Color.Unspecified,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        controller.setSpeed(option)
                        expanded = false
                        onInteraction()
                    },
                )
            }
        }
    }
}

/** `1.0` → `1x`、`0.75` → `0.75x`：整倍速不带多余小数，档位文字更短 */
private fun formatSpeed(speed: Float): String {
    val text = if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()
    return "${text}x"
}
