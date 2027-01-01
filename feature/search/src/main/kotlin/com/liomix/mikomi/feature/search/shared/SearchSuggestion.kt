package com.liomix.mikomi.feature.search.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.componentpro.OverscrollContainer
import com.liomix.mikomi.core.component.SkeletonDirection
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 搜索建议的一行：放大镜 + 建议标题。
 *
 * 建议标题里与当前输入 [query] 匹配的**关键词片段用主题色 `primary`** 标出
 * （不区分大小写、命中多处全部标），其余文字保持正文色；没有命中或输入为空时整行是正文色。
 * 这个高亮只服务「正在输入什么」的对位，不改动字号字重，字面宽度在输入前后都不会跳。
 *
 * 只负责呈现与点击；建议的数据获取、防抖与清空归页面 ViewModel。
 *
 * @param keyword 建议标题（来自 Bangumi 命中的中文标题）
 * @param query 当前输入框里的检索词
 * @param onClick 点击建议：带着这条关键词去搜索
 */
@Composable
internal fun SearchSuggestion(
    keyword: String,
    query: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val normal = MaterialTheme.colorScheme.onSurface
    val styled = remember(keyword, query, primary, normal) {
        highlightKeyword(keyword = keyword, query = query, highlightColor = primary, normalColor = normal)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Theme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MikomiIcon(
            source = IconSource.Search,
            contentDescription = null,
            size = IconSize.Medium,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(Theme.spacing.sm))
        Text(
            text = styled,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 把 [keyword] 中匹配 [query] 的片段染成主题色；不区分大小写，命中多处都标，未命中保持正文色 */
private fun highlightKeyword(
    keyword: String,
    query: String,
    highlightColor: Color,
    normalColor: Color,
): AnnotatedString {
    val needle = query.trim()
    if (needle.isEmpty()) {
        return buildAnnotatedString { append(keyword) }
    }
    return buildAnnotatedString {
        var cursor = 0
        while (cursor < keyword.length) {
            val found = keyword.indexOf(needle, cursor, ignoreCase = true)
            if (found < 0) {
                withStyle(SpanStyle(color = normalColor)) { append(keyword.substring(cursor)) }
                break
            }
            if (found > cursor) {
                withStyle(SpanStyle(color = normalColor)) { append(keyword.substring(cursor, found)) }
            }
            withStyle(SpanStyle(color = highlightColor)) {
                append(keyword.substring(found, found + needle.length))
            }
            cursor = found + needle.length
        }
    }
}

/** 建议骨架占位的行数：与首屏可见建议数相当，骨架换列表时高度不跳 */
private const val SuggestionSkeletonRows = 6

/**
 * 搜索建议区（搜索页与结果页共用）：正在拉建议时铺与建议行同高的骨架行，
 * 拿到候选（或失败清空）后换成 [SearchSuggestion] 列表；整块可滚动。
 *
 * 骨架行与真实建议行同一份内边距与图标位，骨架 → 列表切换时行高一致、不跳动。
 *
 * @param suggestions 建议关键词
 * @param isLoading 正在等待这一趟建议（防抖 + 请求）
 * @param query 当前输入词，用来高亮建议里的匹配片段
 * @param onSuggestionClick 点某条建议：提交该关键词
 * @param topInset 顶栏高度：内容从屏幕顶开始排，用它把首行让到顶栏之下，滚动时建议从顶栏玻璃下面穿过
 */
@Composable
internal fun SearchSuggestionList(
    suggestions: List<String>,
    isLoading: Boolean,
    query: String,
    onSuggestionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
) {
    OverscrollContainer(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = Theme.spacing.lg,
            top = topInset + Theme.spacing.md,
            end = Theme.spacing.lg,
            bottom = Theme.spacing.md,
        ),
    ) {
        if (isLoading) {
            SkeletonGroup {
                repeat(SuggestionSkeletonRows) { SuggestionSkeletonRow() }
            }
        } else {
            suggestions.forEach { suggestion ->
                SearchSuggestion(
                    keyword = suggestion,
                    query = query,
                    onClick = { onSuggestionClick(suggestion) },
                )
            }
        }
    }
}

/** 建议骨架行：与 SearchSuggestion 同高（同样图标位 + 同样纵向内边距），左侧圆点占位图标，右侧一条标题条 */
@Composable
private fun SuggestionSkeletonRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Theme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Skeleton(
            modifier = Modifier.size(IconSize.Medium.dp),
            direction = SkeletonDirection.Vertical,
            shape = CircleShape,
        )
        Spacer(Modifier.width(Theme.spacing.sm))
        Skeleton(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(Theme.spacing.md),
            direction = SkeletonDirection.Vertical,
            shape = MaterialTheme.shapes.extraSmall,
        )
    }
}
