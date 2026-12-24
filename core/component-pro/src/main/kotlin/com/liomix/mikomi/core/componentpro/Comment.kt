package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.model.Comment
import com.liomix.mikomi.core.theme.Theme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 评论区头像尺寸：主楼层大一些，回复缩一档 */
private val CommentAvatarSize = 36.dp
private val ReplyAvatarSize = 28.dp

/** 骨架占位条数：一屏大概能看到三四条，够撑住滚动前的版面 */
private const val SkeletonRows = 4

/** 翻页等待时底部补的骨架条数：两条就够撑住一行可见区域 */
private const val FooterSkeletonRows = 2

private const val LoadFailedTitle = "加载失败"
private const val LoadFailedDefault = "请稍后重试"

/**
 * 评论区：加载中骨架、失败重试、空状态、楼中楼列表四态一体。
 *
 * 业务通用组件：只认 [Comment] 这份展示模型，不认识数据来自主创吐槽还是番剧短评——
 * 页面把列表与三态布尔/文案交给它，自己只需要管请求与重试；
 * 想换「吐槽箱」「短评」这类叫法时传 [emptyText]，组件本身不写死业务词。
 *
 * 内容区自己带横向边距与纵向间距（[Theme.spacing]），调用方只决定它占多大地方。
 *
 * @param comments 评论列表（主楼顺序即展示顺序）
 * @param isLoading 是否加载中：为 true 时整块显示骨架，不把空列表当真实空态
 * @param errorMessage 加载失败原因；非 null 时显示失败与重试
 * @param onRetry 失败后的重试回调
 * @param emptyText 加载成功但列表为空时的提示
 * @param hasMore 是否还有下一页：为 true 时列表底部拼两条骨架并在滚到底时触发 [onLoadMore]
 * @param appendFailed 加载下一页是否失败：失败时底部显示重试，不自动继续拉取
 * @param onLoadMore 滚到列表底部时触发加载下一页
 * @param bottomContentPadding 列表内容底部留白：默认页面边距；页面底部有悬浮按钮等浮层时传更大的值，
 *   让最后一条能滚到浮层上方，同时列表视口本身不必被压缩
 */
@Composable
fun CommentList(
    comments: List<Comment>,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    emptyText: String = "暂无评论",
    hasMore: Boolean = false,
    appendFailed: Boolean = false,
    onLoadMore: () -> Unit = {},
    bottomContentPadding: Dp = Theme.spacing.lg,
) {
    when {
        isLoading -> CommentListSkeleton(modifier = modifier)

        errorMessage != null -> CommentListError(
            message = errorMessage,
            onRetry = onRetry,
            modifier = modifier,
        )

        comments.isEmpty() -> Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        else -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Theme.spacing.lg,
                end = Theme.spacing.lg,
                top = Theme.spacing.md,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
        ) {
            items(
                items = comments,
                key = { comment -> comment.id },
            ) { comment ->
                Comment(comment = comment)
            }
            if (hasMore || appendFailed) {
                item(key = "comment-footer") {
                    CommentFooter(
                        commentCount = comments.size,
                        appendFailed = appendFailed,
                        onLoadMore = onLoadMore,
                    )
                }
            }
        }
    }
}

/**
 * 一条评论：头像 + 作者 + 正文 + 时间；有回复时带「展开 / 收起」与缩进的回复列表。
 *
 * 头像用圆形骨架占位到图片加载成功；回复只铺一层（接口与卡片高度都按一层楼中楼设计）。
 */
@Composable
fun Comment(
    comment: Comment,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(comment.id) { mutableStateOf(false) }
    val replyIndent = CommentAvatarSize + Theme.spacing.md

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        ) {
            Avatar(
                model = comment.authorAvatarUrl,
                size = CommentAvatarSize,
                contentDescription = null,
                skeleton = true,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.xxs),
            ) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (comment.content.isNotBlank()) {
                    Text(
                        text = comment.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                CommentTime(comment.createdAtSeconds)
            }
        }

        if (comment.replies.isNotEmpty()) {
            Spacer(Modifier.height(Theme.spacing.xs))
            ReplyToggle(
                expanded = expanded,
                count = comment.replies.size,
                onClick = { expanded = !expanded },
                modifier = Modifier.padding(start = replyIndent),
            )
            if (expanded) {
                Spacer(Modifier.height(Theme.spacing.sm))
                Column(
                    modifier = Modifier.padding(start = replyIndent),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
                ) {
                    comment.replies.forEach { reply ->
                        CommentReply(reply = reply)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyToggle(
    expanded: Boolean,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = if (expanded) "收起回复" else "展开 $count 条回复",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Theme.spacing.xs),
    )
}

/** 回复行：比主楼缩一档的头像与正文，整组左缩进对齐正文起点 */
@Composable
private fun CommentReply(
    reply: Comment,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
    ) {
        Avatar(
            model = reply.authorAvatarUrl,
            size = ReplyAvatarSize,
            contentDescription = null,
            skeleton = true,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xxs),
        ) {
            Text(
                text = reply.authorName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (reply.content.isNotBlank()) {
                Text(
                    text = reply.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            CommentTime(reply.createdAtSeconds)
        }
    }
}

/** 评论时间：7 天内说相对时间，更早直接给日期；接口给的是 Unix 秒 */
@Composable
private fun CommentTime(createdAtSeconds: Long) {
    val text = formatRelativeTime(createdAtSeconds)
    if (text.isNotEmpty()) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 评论列表骨架：头像圆 + 昵称条 + 两行正文条 + 时间条，自套 [SkeletonGroup] 共用一拍扫光 */
@Composable
private fun CommentListSkeleton(modifier: Modifier = Modifier) {
    SkeletonGroup {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(
                    start = Theme.spacing.lg,
                    end = Theme.spacing.lg,
                    top = Theme.spacing.md,
                ),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
        ) {
            repeat(SkeletonRows) {
                CommentSkeletonRow()
            }
        }
    }
}

/** 单条评论的骨架行：列表整块骨架与翻页底部共用同一种形状 */
@Composable
private fun CommentSkeletonRow(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val bodyHeight = with(density) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() }
    val timeHeight = with(density) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val shapes = MaterialTheme.shapes

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        Skeleton(
            modifier = Modifier.size(CommentAvatarSize),
            shape = CircleShape,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xs),
        ) {
            Skeleton(
                modifier = Modifier
                    .fillMaxWidth(0.36f)
                    .height(bodyHeight),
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
                    .fillMaxWidth(0.68f)
                    .height(bodyHeight),
                shape = shapes.small,
            )
            Skeleton(
                modifier = Modifier
                    .fillMaxWidth(0.24f)
                    .height(timeHeight),
                shape = shapes.extraSmall,
            )
        }
    }
}

/**
 * 列表底部：还有下一页时补两条同构骨架并自动触发翻页（滚到底即预取），
 * 下一页失败时显示重试，不自动继续打接口。
 */
@Composable
private fun CommentFooter(
    commentCount: Int,
    appendFailed: Boolean,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (appendFailed) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = Theme.spacing.lg),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "加载更多失败",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(Theme.spacing.xs))
            Text(
                text = "重试",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .clickable(role = Role.Button, onClick = onLoadMore)
                    .padding(horizontal = Theme.spacing.xs, vertical = Theme.spacing.xxs),
            )
        }
        return
    }
    // 底部进入组合即预取下一屏；新一页追加后条数变化会再次触发，直到没有下一页
    LaunchedEffect(commentCount) {
        onLoadMore()
    }
    SkeletonGroup {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = Theme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
        ) {
            repeat(FooterSkeletonRows) {
                CommentSkeletonRow()
            }
        }
    }
}

/** 评论加载失败：一句结论 + 原因 + 重试，留在评论区自己这一块里，不拖垮同页其他内容 */
@Composable
private fun CommentListError(
    message: String,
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
            text = message.ifBlank { LoadFailedDefault },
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

/** Bangumi 评论时间是 Unix 秒：7 天内说相对时间，更早直接给日期 */
private fun formatRelativeTime(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val date = Date(epochSeconds * 1000L)
    val diffMs = System.currentTimeMillis() - date.time
    val minutes = diffMs / 60_000
    val hours = diffMs / 3_600_000
    val days = diffMs / 86_400_000
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes}分钟前"
        hours < 24 -> "${hours}小时前"
        days < 7 -> "${days}天前"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date)
    }
}
