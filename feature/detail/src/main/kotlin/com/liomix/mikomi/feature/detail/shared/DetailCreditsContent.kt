package com.liomix.mikomi.feature.detail.shared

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.EmptyState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.TextScrolling
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.CreditKind
import com.liomix.mikomi.core.theme.TagHue
import com.liomix.mikomi.core.theme.Theme

/** 一列放两张卡片：横向滑动一屏能看到两倍条目，又不至于把页面撑得太高 */
private const val CardsPerColumn = 2

/** 骨架占位列数：铺满一屏再露出下一列一角，和真实卡片的节奏一致 */
private const val SkeletonColumns = 3

/** 主创卡片宽高：够放头像 + 名字 + 角标，两行叠放时不会压扁副行 */
private val CreditCardWidth = 180.dp
private val CreditCardHeight = 80.dp

/** 头像直径：卡片高 80，上下各留 8 后取 56 仍有余量 */
private val CreditAvatarSize = 56.dp

/** 角标最大宽度：再长的职位文案截断，保证同一行的名字至少还能露出来 */
private val RoleBadgeMaxWidth = 64.dp

private const val CharactersTitle = "角色"
private const val StaffTitle = "主创"
private const val EmptyCharacters = "暂无角色信息"
private const val EmptyStaff = "暂无主创信息"
private const val LoadFailedTitle = "加载失败"

/**
 * 角色 & 主创内容区：从上到下是「角色」「主创」两段，每段是横向滑动的双行卡片列。
 *
 * 自己承接三态：加载中显示与真实卡片同构的骨架（不显示「暂无」冒充空数据）、
 * 加载失败给重试入口、加载完成各段为空时各自提示，一段空不挡另一段展示。
 *
 * 卡片可点击：点某张卡片时回调 [onCreditClick] 带上条目与它的类别（角色 / 主创），
 * 由页面打开主创详情抽屉，内容区自己不持有弹层状态。
 *
 * @param credits 角色与主创数据；本地无缓存时两段都是空列表
 * @param isLoading 是否还在等首批主创数据（有旧缓存时为 false，直接展示旧值）
 * @param errorMessage 首批加载失败的原因；有缓存时调用方应传 null，不让旧缓存被错误态盖掉
 * @param onRetry 加载失败后的重试入口
 * @param onCreditClick 点击某张角色 / 主创卡片
 */
@Composable
internal fun DetailCreditsContent(
    credits: AnimeCredits,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    onCreditClick: (credit: AnimeCredit, kind: CreditKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        isLoading -> CreditsSkeleton(modifier = modifier)

        errorMessage != null -> Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = Theme.spacing.xxl),
            contentAlignment = Alignment.Center,
        ) {
            EmptyState(
                title = LoadFailedTitle,
                description = errorMessage,
                action = {
                    Button(
                        text = "重试",
                        onClick = onRetry,
                    )
                },
            )
        }

        else -> Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xl),
        ) {
            CreditSection(
                title = CharactersTitle,
                credits = credits.characters,
                kind = CreditKind.Character,
                emptyText = EmptyCharacters,
                onCreditClick = onCreditClick,
            )
            CreditSection(
                title = StaffTitle,
                credits = credits.staff,
                kind = CreditKind.Staff,
                emptyText = EmptyStaff,
                onCreditClick = onCreditClick,
            )
        }
    }
}

/** 一段主创：小标题 + 内容（双行卡片列或空提示）；空段不消失，仍然给出结论 */
@Composable
private fun CreditSection(
    title: String,
    credits: List<AnimeCredit>,
    kind: CreditKind,
    emptyText: String,
    onCreditClick: (credit: AnimeCredit, kind: CreditKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        SectionTitle(title)
        if (credits.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            CreditGrid(
                credits = credits,
                onCreditClick = { credit -> onCreditClick(credit, kind) },
            )
        }
    }
}

@Composable
private fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}

/**
 * 横向滑动的双行卡片列：把顺序列表每两张分成一列，列内纵向排两行、列间横向滚动。
 *
 * 外层是页面纵向滚动，这里只横滑，不会出现同向嵌套滚动；
 * 条目顺序完全沿用数据层给的顺序，不在这里重排。
 */
@Composable
private fun CreditGrid(
    credits: List<AnimeCredit>,
    onCreditClick: (AnimeCredit) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
    ) {
        items(count = (credits.size + CardsPerColumn - 1) / CardsPerColumn) { columnIndex ->
            val start = columnIndex * CardsPerColumn
            Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm)) {
                for (offset in 0 until CardsPerColumn) {
                    val credit = credits.getOrNull(start + offset) ?: break
                    CreditCard(
                        credit = credit,
                        onClick = { onCreditClick(credit) },
                    )
                }
            }
        }
    }
}

/**
 * 单张主创卡片：左头像 + 右两行文字。
 *
 * 第一行是主名 + 角色/职位角标（名字过长时横向滚动，不换行也不截断）；
 * 第二行是副行（角色的配音演员 / 制作人员的原名），没有副行时只留主名一行，垂直居中。
 */
@Composable
private fun CreditCard(
    credit: AnimeCredit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Container(
        modifier = modifier
            .width(CreditCardWidth)
            .height(CreditCardHeight),
        contentPadding = PaddingValues(Theme.spacing.sm),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
        ) {
            Avatar(
                model = credit.imageUrl,
                size = CreditAvatarSize,
                // 旁边的文字就是它的说明，读屏不重复念
                contentDescription = null,
                skeleton = true,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.xxs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextScrolling(
                        text = credit.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        // 名字短时紧挨角标，不把角标推到卡片最右；超宽时在剩余宽度内滚动
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (credit.role.isNotBlank()) {
                        Spacer(Modifier.width(Theme.spacing.xs))
                        CreditRoleBadge(role = credit.role)
                    }
                }
                credit.subtitle?.let { subtitle ->
                    TextScrolling(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** 角色关系 / 制作职位的角标：小圆角底片放在名字右侧，配色按关键词取色相，未命中回退中性灰 */
@Composable
internal fun CreditRoleBadge(
    role: String,
    modifier: Modifier = Modifier,
) {
    val badge = Theme.color.tag(roleBadgeHue(role))
    Text(
        text = role,
        style = MaterialTheme.typography.labelSmall,
        color = badge.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .widthIn(max = RoleBadgeMaxWidth)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(badge.container)
            .padding(
                horizontal = Theme.spacing.xs,
                vertical = Theme.spacing.xxs,
            ),
    )
}

/** 关键词 → 色相：只说「这个关系 / 职位属于哪个色相」，色值由主题的 [TagHue] 色板决定 */
private fun roleBadgeHue(role: String): TagHue =
    RoleBadgeHues.entries.firstOrNull { (keyword, _) -> role.contains(keyword) }?.value
        ?: TagHue.Neutral

/**
 * 角色关系与制作人员职位各一套色相，未命中回退中性灰。
 * 顺序有意义：先匹配到的关键词生效，更具体的写前面。
 */
private val RoleBadgeHues: Map<String, TagHue> = linkedMapOf(
    // 角色关系
    "主角" to TagHue.Red,
    "配角" to TagHue.Blue,
    "客串" to TagHue.Violet,
    // 制作人员职位
    "原作" to TagHue.Amber,
    "导演" to TagHue.Coral,
    "系列构成" to TagHue.Teal,
    "角色设计" to TagHue.Green,
    "音乐" to TagHue.Magenta,
)

/**
 * 主创加载骨架：两段「标题条 + 双行卡片占位」，与真实内容同构；自套 [SkeletonGroup] 共用一拍扫光。
 */
@Composable
private fun CreditsSkeleton(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val headingHeight = with(density) { MaterialTheme.typography.titleMedium.lineHeight.toDp() }
    val shapes = MaterialTheme.shapes

    SkeletonGroup {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xl),
        ) {
            repeat(2) {
                Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.md)) {
                    Skeleton(
                        modifier = Modifier
                            .width(Theme.spacing.xxxl)
                            .height(headingHeight),
                        shape = shapes.extraSmall,
                    )
                    CreditSkeletonGrid()
                }
            }
        }
    }
}

/** 骨架卡片列：与 [CreditGrid] 同宽同列，只占位不可滑 */
@Composable
private fun CreditSkeletonGrid(modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
        userScrollEnabled = false,
    ) {
        items(count = SkeletonColumns) {
            Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm)) {
                repeat(CardsPerColumn) {
                    Skeleton(
                        modifier = Modifier
                            .width(CreditCardWidth)
                            .height(CreditCardHeight),
                        shape = MaterialTheme.shapes.medium,
                    )
                }
            }
        }
    }
}
