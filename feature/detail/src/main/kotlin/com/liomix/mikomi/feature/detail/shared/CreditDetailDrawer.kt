package com.liomix.mikomi.feature.detail.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.BottomDrawer
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.componentpro.CommentList
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.detail.CreditCommentsUiState
import com.liomix.mikomi.feature.detail.CreditDetailUiState
import com.liomix.mikomi.feature.detail.CreditDrawerUiState

/** 抽屉里的两个标签：人物资料 / 吐槽箱 */
private enum class CreditDrawerTab(val label: String) {
    Info("人物资料"),
    Comments("吐槽箱"),
}

/** 人物资料左侧竖版肖像尺寸（与列表圆头像区分：点开看人用竖图） */
private val PortraitWidth = 96.dp
private val PortraitHeight = 144.dp

private const val InfoTitle = "人物资料"
private const val CommentsTitle = "吐槽箱"
private const val BasicInfoLabel = "基本信息"
private const val SummaryLabel = "简介"
private const val EmptyBasicInfo = "暂无基本信息"
private const val EmptyComments = "暂无吐槽"
private const val LoadFailedTitle = "加载失败"
private const val LoadFailedDefault = "请稍后重试"

/**
 * 主创详情抽屉：点角色 / 主创卡片后从底边弹出的 [BottomDrawer]，两个标签——
 * 人物资料（肖像 + 名字 + 基本信息 + 简介）与吐槽箱（楼中楼评论）。
 *
 * 抽屉外壳、遮罩、拖拽与吸附由 [BottomDrawer] 负责，这里只排内容；
 * 点击卡片时已带上该条目的名字与头像，所以打开的第一帧就能显示头部，
 * 只有「基本信息 / 简介」和「吐槽」两块各自等网络，各自的骨架、失败与重试互不阻塞。
 *
 * @param state 抽屉状态：可见性、被点击条目的已知信息、资料与吐槽各自的加载态
 * @param onDismissRequest 关闭抽屉（点遮罩、按返回键或下拉）
 * @param onRetryDetail 人物资料加载失败后的重试
 * @param onRetryComments 吐槽加载失败后的重试
 */
@Composable
internal fun CreditDetailDrawer(
    state: CreditDrawerUiState,
    onDismissRequest: () -> Unit,
    onRetryDetail: () -> Unit,
    onRetryComments: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val credit = state.credit
    BottomDrawer(
        visible = state.visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        // 标签栏与内容区各自控制边距：标签栏要通栏，内容按区块缩进
        contentPadding = PaddingValues(0.dp),
    ) {
        if (credit == null) return@BottomDrawer
        // 换一条主创时回到「人物资料」；同一条反复关闭再打开保留上次标签
        var selectedTab by rememberSaveable(credit.id) { mutableStateOf(CreditDrawerTab.Info) }

        Column(modifier = Modifier.fillMaxSize()) {
            TabBar(
                tabs = CreditDrawerTab.entries.map { it.label },
                selectedIndex = selectedTab.ordinal,
                onSelect = { selectedTab = CreditDrawerTab.entries[it] },
                style = TabBarStyle.Underline,
                modifier = Modifier.padding(horizontal = Theme.spacing.lg),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (selectedTab) {
                    CreditDrawerTab.Info -> CreditInfoTab(
                        credit = credit,
                        state = state.detail,
                        onRetry = onRetryDetail,
                    )
                    CreditDrawerTab.Comments -> {
                        val commentsState = state.comments
                        CommentList(
                            comments = (commentsState as? CreditCommentsUiState.Loaded)
                                ?.comments
                                .orEmpty(),
                            isLoading = commentsState is CreditCommentsUiState.Hidden ||
                                commentsState is CreditCommentsUiState.Loading,
                            errorMessage = (commentsState as? CreditCommentsUiState.Error)
                                ?.let { it.message ?: LoadFailedDefault },
                            onRetry = onRetryComments,
                            emptyText = EmptyComments,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 人物资料页：头部直接用点击卡片带进来的头像与名字撑住，资料回来后补上副标题与正文；
 * 正文区按资料状态显示骨架 / 失败重试 / 基本信息与简介。
 */
@Composable
private fun CreditInfoTab(
    credit: AnimeCredit,
    state: CreditDetailUiState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val detail = (state as? CreditDetailUiState.Loaded)?.detail
    // 中文名优先作主标题（与列表卡片一致），原名不同时放到第二行；资料没回来前用卡片上的名字
    val primaryName = detail?.localizedName ?: detail?.name ?: credit.name
    val secondaryName = detail?.name?.takeIf { it.isNotBlank() && it != primaryName }
    val imageUrl = detail?.imageUrl ?: credit.imageUrl

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = Theme.spacing.lg,
                end = Theme.spacing.lg,
                top = Theme.spacing.md,
                bottom = Theme.spacing.lg,
            ),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
        ) {
            CreditPortrait(
                url = imageUrl,
                contentDescription = primaryName,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
            ) {
                Text(
                    text = primaryName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!secondaryName.isNullOrBlank()) {
                    Text(
                        text = secondaryName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (credit.role.isNotBlank()) {
                    Spacer(Modifier.height(Theme.spacing.xs))
                    CreditRoleBadge(role = credit.role)
                }
            }
        }

        when (state) {
            CreditDetailUiState.Hidden, CreditDetailUiState.Loading -> CreditInfoSkeleton()

            is CreditDetailUiState.Error -> DrawerError(
                message = state.message,
                onRetry = onRetry,
            )

            is CreditDetailUiState.Loaded -> {
                DetailSection(
                    label = BasicInfoLabel,
                    content = state.detail.info ?: EmptyBasicInfo,
                    emphasized = state.detail.info != null,
                )
                state.detail.summary?.let { summary ->
                    DetailSection(
                        label = SummaryLabel,
                        content = summary,
                        emphasized = true,
                    )
                }
            }
        }
    }
}

/**
 * 竖版肖像：同尺寸矩形骨架一直盖在上面，只有图片真正加载成功才淡出；
 * 加载中、失败或没有图片地址都继续扫光占位，不垫默认头像。
 */
@Composable
private fun CreditPortrait(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    var loaded by rememberSaveable(url) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .width(PortraitWidth)
            .height(PortraitHeight)
            .clip(shape)
            .background(Theme.layer.card),
    ) {
        if (url != null) {
            Image(
                model = url,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                onLoadStateChange = { state ->
                    if (state == ImageLoadState.Success) loaded = true
                },
            )
        }
        AnimatedVisibility(
            visible = !loaded,
            exit = fadeOut(tween(durationMillis = Theme.motion.quickMs)),
        ) {
            Skeleton(modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun DetailSection(
    label: String,
    content: String,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = content,
            style = MaterialTheme.typography.bodyMedium,
            color = if (emphasized) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** 人物资料骨架：与「基本信息 / 简介」两段正文同构，自套 [SkeletonGroup] 共用一拍扫光 */
@Composable
private fun CreditInfoSkeleton(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val headingHeight = with(density) { MaterialTheme.typography.titleSmall.lineHeight.toDp() }
    val bodyHeight = with(density) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() }
    val shapes = MaterialTheme.shapes

    SkeletonGroup {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
        ) {
            repeat(2) {
                Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm)) {
                    Skeleton(
                        modifier = Modifier
                            .width(Theme.spacing.xxxl)
                            .height(headingHeight),
                        shape = shapes.extraSmall,
                    )
                    Skeleton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(bodyHeight),
                        shape = shapes.small,
                    )
                    Skeleton(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(bodyHeight),
                        shape = shapes.small,
                    )
                }
            }
        }
    }
}

/** 资料 / 吐槽加载失败：一句结论 + 原因 + 重试，放在各自区块内，不拖垮另一块 */
@Composable
private fun DrawerError(
    message: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Theme.spacing.lg, vertical = Theme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
    ) {
        Text(
            text = LoadFailedTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message ?: LoadFailedDefault,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(
            text = "重试",
            onClick = onRetry,
            modifier = Modifier.padding(top = Theme.spacing.sm),
        )
    }
}
