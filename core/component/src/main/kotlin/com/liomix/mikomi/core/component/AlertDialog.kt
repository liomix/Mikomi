package com.liomix.mikomi.core.component

import androidx.annotation.RawRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.liomix.mikomi.core.theme.AlertColor
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.roundToInt

/**
 * 弹窗语气：决定 lottie 图标与配色。
 *
 * @param iconRes 对应的 lottie 动画素材（`res/raw`）
 */
enum class AlertType(@RawRes val iconRes: Int) {
    Info(R.raw.alert_info),
    Warn(R.raw.alert_warn),
    Error(R.raw.alert_error),
}

/** 弹窗默认规格，不另立主题令牌 */
object AlertDialogDefaults {
    /** 图标盒子：素材 512 画布、可见图形居中，紧凑一档约 36dp 观感 */
    val IconSize = 48.dp

    /** 卡片宽度范围：内容短不缩成一条，长句有上限换行 */
    val MinWidth = 180.dp
    val MaxWidth = 280.dp

    /** 弹窗与触控点的间距：浮在指尖上方，不压住手指 */
    val AnchorGap = 12.dp

    /** 翻边 / 贴边时与窗口边缘的安全距离 */
    val WindowMargin = 16.dp
}

/**
 * 弹窗：图标 + 标题 + 说明 + 可选操作行，**弹出位置跟着锚点（手指落点）走**。
 *
 * 用 [Popup] 承载，位置由 [AnchoredPopupPositionProvider] 按 [anchor]（窗口坐标，px）算：
 * 默认浮在触控点**正上方**（横向以触控点居中、留一档 [AlertDialogDefaults.AnchorGap]）；
 * 上方空间不够时翻到触控点下方，横向再贴窗口边距夹住，永远不会跑出屏幕；
 * [anchor] 未指定时退回窗口居中。点击弹窗外或按返回键经 [onDismissRequest] 请求关闭，可见性仍由调用方控制。
 *
 * 配色取 `Theme.color.alert`：卡片底是对应状态的浅色容器（info 绿 / warn 黄 / error 红），
 * 标题与确认操作用同态主色，取消操作用主题主色，lottie 图标保留素材原色（不单色化）。
 *
 * 进出场以触控点为缩放原点做等比缩放（摆在触控点上方时朝向底边、下方时朝向顶边、
 * 贴边夹住时朝向实际触控点），进场从 [AlertDialogScaleFrom] 放大到 1，退场沿同一原点缩回并淡出。
 *
 * @param visible 是否显示；false 时播放退场动画后再卸载
 * @param type 语气：info / warn / error，同时决定图标与配色
 * @param title 标题（主色，单行 / 两行省略）
 * @param onDismissRequest 关闭意图回调（点外部 / 返回键）
 * @param anchor 触发点窗口坐标（px）；传 `Offset.Unspecified`（默认）则居中
 * @param message 说明正文，可空
 * @param confirmText 主操作按钮文案（如「删除」）；与 [onConfirm] 成对出现
 * @param onConfirm 主操作点击回调
 * @param dismissText 取消按钮文案（如「取消」）；与 [onDismissAction] 成对出现
 * @param onDismissAction 取消按钮点击回调
 */
@Composable
fun AlertDialog(
    visible: Boolean,
    type: AlertType,
    title: String,
    onDismissRequest: () -> Unit,
    anchor: Offset = Offset.Unspecified,
    modifier: Modifier = Modifier,
    message: String? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String? = null,
    onDismissAction: (() -> Unit)? = null,
) {
    require((confirmText == null) == (onConfirm == null)) { "confirmText 与 onConfirm 必须成对出现" }
    require((dismissText == null) == (onDismissAction == null)) { "dismissText 与 onDismissAction 必须成对出现" }
    val motion = Theme.motion
    // 进场从触控方位等比长出来；退场沿同一原点缩回、淡出，播完再卸载
    var mounted by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            progress.animateTo(1f, tween(motion.standardMs, easing = motion.enterEasing))
        } else if (mounted) {
            progress.animateTo(0f, tween(motion.quickMs, easing = motion.enterEasing))
            mounted = false
        }
    }
    if (!mounted) return

    val density = LocalDensity.current
    val positionProvider = remember(anchor, density) {
        AnchoredPopupPositionProvider(
            anchor = anchor,
            gapPx = with(density) { AlertDialogDefaults.AnchorGap.roundToPx() },
            marginPx = with(density) { AlertDialogDefaults.WindowMargin.roundToPx() },
        )
    }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        AlertCard(
            type = type,
            title = title,
            message = message,
            confirmText = confirmText,
            onConfirm = onConfirm,
            dismissText = dismissText,
            onDismissAction = onDismissAction,
            modifier = modifier.graphicsLayer {
                val p = progress.value
                val origin = positionProvider.scaleOrigin
                transformOrigin = TransformOrigin(origin.x, origin.y)
                val scale = AlertDialogScaleFrom + (1f - AlertDialogScaleFrom) * p
                scaleX = scale
                scaleY = scale
                alpha = p.coerceIn(0f, 1f)
            },
        )
    }
}

/** 进场等比放大的起始比例：略缩一圈从触控方位长出，退场沿同一路径缩回 */
private const val AlertDialogScaleFrom = 0.86f

@Composable
private fun AlertCard(
    type: AlertType,
    title: String,
    message: String?,
    confirmText: String?,
    onConfirm: (() -> Unit)?,
    dismissText: String?,
    onDismissAction: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tone = Theme.color.alert.toneOf(type)
    val shape = MaterialTheme.shapes.extraLarge
    Glass(
        role = GlassRole.Overlay,
        kind = GlassKind.Simulated,
        shape = shape,
        color = { tone.container },
        alpha = { 1f },
        modifier = modifier.widthIn(
            min = AlertDialogDefaults.MinWidth,
            max = AlertDialogDefaults.MaxWidth,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Theme.spacing.lg, vertical = Theme.spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LottieIcon(
                resId = type.iconRes,
                contentDescription = null,
                size = AlertDialogDefaults.IconSize,
                // 素材自带配色（info 绿 / warn 黄 / error 红），不单色化
                tint = null,
                playback = LottiePlayback.Play(iterations = 1),
            )
            Spacer(Modifier.height(Theme.spacing.xs))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = tone.main,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.height(Theme.spacing.xs))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
            if (dismissText != null || confirmText != null) {
                Spacer(Modifier.height(Theme.spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        space = Theme.spacing.xs,
                        alignment = Alignment.End,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 左取消用主题主色、右确认用当前 alert 主色（错误弹窗的「删除」用错误红）
                    if (dismissText != null && onDismissAction != null) {
                        AlertActionButton(
                            text = dismissText,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = onDismissAction,
                        )
                    }
                    if (confirmText != null && onConfirm != null) {
                        AlertActionButton(text = confirmText, color = tone.main, onClick = onConfirm)
                    }
                }
            }
        }
    }
}

/** 弹窗纯文字操作按钮：无底、主色字，触控高度走最小触控令牌 */
@Composable
private fun AlertActionButton(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Theme.dimension.minTouchTarget)
            .padding(horizontal = Theme.spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            maxLines = 1,
        )
    }
}

private fun com.liomix.mikomi.core.theme.AlertColors.toneOf(type: AlertType): AlertColor = when (type) {
    AlertType.Info -> info
    AlertType.Warn -> warn
    AlertType.Error -> error
}

/**
 * 跟手定位：弹窗浮在触控点**正上方**（横向以触控点居中）；
 * 上方空间不够时翻到触控点下方；两个方向都放不下才夹回窗口内。
 */
private class AnchoredPopupPositionProvider(
    private val anchor: Offset,
    private val gapPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {

    /**
     * 缩放原点（0..1，相对弹窗自身）：取实际定位后触控点在弹窗里的相对位置，
     * 贴在弹窗边缘外侧或翻边、夹边后也跟着走，弹窗始终朝指尖方向缩放。
     * 普通字段只在绘制阶段读取，定位时刷新，不触发重组。
     */
    var scaleOrigin: Offset = Offset(0.5f, 0.5f)
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val width = popupContentSize.width
        val height = popupContentSize.height
        val maxX = (windowSize.width - width - marginPx).coerceAtLeast(marginPx)
        val maxY = (windowSize.height - height - marginPx).coerceAtLeast(marginPx)
        val hasAnchor = !anchor.x.isNaN() && !anchor.y.isNaN()
        val position = if (!hasAnchor) {
            // 没有锚点（如从无触摸场景触发）：退到窗口正中
            IntOffset(
                x = ((windowSize.width - width) / 2).coerceIn(marginPx, maxX),
                y = ((windowSize.height - height) / 2).coerceIn(marginPx, maxY),
            )
        } else {
            val ax = anchor.x.roundToInt()
            val ay = anchor.y.roundToInt()
            // 横向：以触控点为中线居中，再夹进左右安全边距
            val x = (ax - width / 2).coerceIn(marginPx, maxX)
            // 纵向：默认在触控点上方留 gap；上方放不下就翻到下方；都不够再夹回窗口内
            val aboveY = ay - gapPx - height
            val belowY = ay + gapPx
            val y = when {
                aboveY >= marginPx -> aboveY
                belowY <= windowSize.height - marginPx - height -> belowY
                else -> aboveY.coerceIn(marginPx, maxY)
            }
            IntOffset(x = x, y = y)
        }
        scaleOrigin = if (!hasAnchor || width == 0 || height == 0) {
            Offset(0.5f, 0.5f)
        } else {
            Offset(
                x = (anchor.x - position.x) / width,
                y = (anchor.y - position.y) / height,
            )
        }
        return position
    }
}
