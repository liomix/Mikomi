package com.liomix.mikomi.feature.profile.collect

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.componentpro.AnimeCard
import com.liomix.mikomi.core.componentpro.DeleteDialog
import com.liomix.mikomi.core.componentpro.DeleteTarget
import com.liomix.mikomi.core.componentpro.shatter.ShatterHost
import com.liomix.mikomi.core.componentpro.animateItemMotion
import com.liomix.mikomi.core.componentpro.rememberDeleteState
import com.liomix.mikomi.core.layout.BaseLayout
import com.liomix.mikomi.core.layout.GridLayout
import com.liomix.mikomi.core.layout.shell.TopBar
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimePreview
import com.liomix.mikomi.core.model.toPreview
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.feature.profile.ProfileViewModel

/** 收藏完整页的网格列宽与空态卡片规格 */
private val CollectCoverMinWidth = 100.dp
private val EmptyCardHeight = 320.dp
private val CollectGroupShape = RoundedCornerShape(20.dp)

/**
 * 收藏完整页（个人页二级页）：完整海报网格 + 多选取消收藏。
 *
 * 与历史二级页同一套多选交互：顶栏垃圾桶普通态进入多选、多选态可「全选 / 全不选」，
 * 再次点击垃圾桶在指尖弹错误态确认框；左返回与系统返回都先退出多选，不直接离开页面。
 * 排序沿用 `ProfileCollectRepository` 的最近收藏在前；取消收藏只清标记，不删番剧缓存行。
 * 点卡片（非多选态）回传 [AnimePreview]，由导航层带共享元素转场进详情。
 */
@Composable
fun ProfileCollectScreen(
    onBack: () -> Unit,
    onCollectClick: (AnimePreview) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 本地收藏尚未首次发射（读数中）时保持空白，只有确定为空列表才显示空态 —— 避免进页 / 共享转场时闪空态
    val loadedItems = state.collections
    val items = loadedItems.orEmpty()
    val loaded = loadedItems != null
    val toast = LocalToastState.current
    val delete = rememberDeleteState()
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }

    // 列表变化（如别处取消了收藏）后修剪选中集合；全部空掉时退出多选
    LaunchedEffect(loaded, items) {
        if (!loaded) return@LaunchedEffect
        val ids = items.map { it.id }.toSet()
        if (selected.any { it !in ids }) selected = selected intersect ids
        if (items.isEmpty()) {
            selecting = false
            selected = emptySet()
        }
    }

    BackHandler(enabled = selecting) {
        selecting = false
        selected = emptySet()
    }

    val allSelected = items.isNotEmpty() && selected.size == items.size
    BaseLayout(
        modifier = modifier,
        topBar = {
            TopBar(
                title = if (selecting) "已选 ${selected.size} 项" else "我的收藏",
                onBack = {
                    if (selecting) {
                        selecting = false
                        selected = emptySet()
                    } else {
                        onBack()
                    }
                },
                firstAction = if (selecting) {
                    {
                        SelectAllAction(
                            allSelected = allSelected,
                            onClick = {
                                selected = if (allSelected) {
                                    emptySet()
                                } else {
                                    items.map { it.id }.toSet()
                                }
                            },
                        )
                    }
                } else {
                    null
                },
                secondAction = {
                    IconButton(
                        contentDescription = if (selecting) "取消收藏所选" else "选择要取消收藏的番剧",
                        onClick = {
                            if (!selecting) {
                                selecting = true
                                selected = emptySet()
                            } else if (selected.isNotEmpty()) {
                                val ids = selected.toList()
                                delete.requestBatch(
                                    ids = ids,
                                    title = "确定取消收藏选中的 ${ids.size} 部番剧吗？",
                                    confirmText = "取消收藏",
                                    onDeleted = {
                                        selected = emptySet()
                                        selecting = false
                                        viewModel.removeCollected(ids)
                                        toast.show("已取消收藏 ${ids.size} 部番剧")
                                    },
                                )
                            }
                        },
                        enabled = !selecting || selected.isNotEmpty(),
                        style = IconButtonStyle.Plain,
                    ) {
                        MikomiIcon(
                            source = IconSource.Delete,
                            contentDescription = null,
                            size = IconSize.Large,
                        )
                    }
                },
            )
        },
        contentPadding = PaddingValues(
            horizontal = 14.dp,
            vertical = Theme.spacing.md,
        ),
        scrollable = false,
    ) {
        if (!loaded) {
            // 读数中：等真实收藏到位，不闪空态
        } else if (items.isEmpty()) {
            Container(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(EmptyCardHeight),
                shape = CollectGroupShape,
                contentPadding = PaddingValues(),
            ) {
                EmptyState(
                    text = "暂无收藏",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            // 尘粒交给宿主层统一画：盖在网格内容之上、顶栏与弹窗之下，删第几张观感一致
            ShatterHost(modifier = Modifier.fillMaxSize()) {
                GridLayout(
                    columns = GridCells.Adaptive(minSize = CollectCoverMinWidth),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                ) {
                    items(items, key = { it.id }) { anime ->
                        DeleteTarget(
                            state = delete,
                            id = anime.id,
                            modifier = animateItemMotion().fillMaxWidth(),
                        ) {
                            CollectCell(
                                anime = anime,
                                selecting = selecting,
                                selected = anime.id in selected,
                                onClick = {
                                    if (selecting) {
                                        selected = if (anime.id in selected) {
                                            selected - anime.id
                                        } else {
                                            selected + anime.id
                                        }
                                    } else {
                                        onCollectClick(anime.toPreview())
                                    }
                                },
                                onLongClick = { windowOffset ->
                                    delete.requestSingle(
                                        id = anime.id,
                                        title = "确定取消收藏「${anime.title}」吗？",
                                        anchor = windowOffset,
                                        confirmText = "取消收藏",
                                        onDeleted = {
                                            viewModel.removeCollected(listOf(anime.id))
                                            toast.show("已取消收藏「${anime.title}」")
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    DeleteDialog(state = delete)
}

/** 海报卡片 + 多选态右上角勾选框；勾选框垫一层表面底色，压在深色封面上仍清晰可辨 */
@Composable
private fun CollectCell(
    anime: Anime,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (windowOffset: Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        AnimeCard(
            anime = anime,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.fillMaxWidth(),
        )
        if (selecting) {
            CollectSelectionMark(
                selected = selected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Theme.spacing.xs)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
            )
        }
    }
}

/** 多选态的「全选 / 全不选」纯文字按钮：塞在顶栏 48dp 动作槽里，主色字 */
@Composable
private fun SelectAllAction(
    allSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = Theme.dimension.minTouchTarget)
            .padding(horizontal = Theme.spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (allSelected) "全不选" else "全选",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/** 收藏网格多选态的圆形勾选框：选中填充主题色 + 对勾，未选中只画描边 */
@Composable
private fun CollectSelectionMark(selected: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) scheme.primary else Color.Transparent)
            .border(
                width = 1.5.dp,
                color = if (selected) scheme.primary else scheme.outline,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            MikomiIcon(
                source = IconSource.Check,
                contentDescription = null,
                size = IconSize.Small,
                tint = scheme.onPrimary,
            )
        }
    }
}
