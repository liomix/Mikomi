package com.liomix.mikomi.core.layout.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 一个 tab 只描述「长什么样」，不描述「去哪里」。
 * 放 route 进来，等于把导航策略塞进基础组件，别的 App 就没法复用了。
 */
@Immutable
data class BottomNavigationItem(
    val icon: ImageVector,
    val label: String,
)

/**
 * 悬浮底栏的几何。**栏高与两圈边距都在这里**，因为「内容要让开多少」必须能脱离 composition 算出来
 * （见 [LocalBottomBarInset]）；散在 padding 里就会和那份留白各写一遍，迟早对不上。
 *
 * Telegram 的底栏是 **64dp**（`BottomPagerTabs.onMeasure`：`dp(64) + shadowHeight`），
 * 但它是贴边通栏、上面还有一条阴影线。悬浮的栏不该比贴边的栏还壮：栏本压到 56，
 * 省下的 4dp 给底边 —— 4 + 56 + 8 = **68**，总占位与之前的 60 + 4 + 4 一样，只是更矮、浮得更高。
 */
object BottomNavigationBarDefaults {
    /** 栏本高度。胶囊高 = 它减掉 TabBar 那圈等距内缩 */
    val Height = 56.dp

    /** 离屏幕左右的距离 */
    val SideMargin = 16.dp

    /** 离底部（手势条之上）的距离 —— 悬浮感主要靠这一圈，所以比顶边宽 */
    val BottomMargin = 8.dp

    /** 顶边只留一点跟底边呼应；再大就成了「飘在半空」 */
    val TopMargin = 4.dp

    /** 内容要避让的高度：栏本 + 上下两圈。由上面几项推出来，别处不要再写一遍 */
    val ContentInset = Height + TopMargin + BottomMargin
}

/**
 * 底栏压住的高度。
 *
 * 底栏是**浮在内容上方的兄弟节点**，不走 `Scaffold` 的 bottomBar 槽 —— 走槽位时
 * `innerPadding` 会把视口收在栏上方，内容就永远「穿不到栏下面」。
 * 于是这圈留白得让内容自己认：可滚动容器把它当 `contentPadding` 的底，
 * 而不是把布局 padding 加在外层（那样视口也会被收窄，效果一样是穿不过去）。
 *
 * 手势条不在这笔账里：内容区本来就被 Scaffold 让到了手势条上沿，
 * 而底栏浮在那之上，两者之间不重叠。
 *
 * ```kotlin
 * LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomBarInset.current + Theme.spacing.lg))
 * ```
 */
val LocalBottomBarInset = staticCompositionLocalOf { 0.dp }

/** 没有底栏的页面（详情 / 播放 / 设置）拿到的就是 0，不用分支 */
fun bottomBarInset(visible: Boolean): Dp =
    if (visible) BottomNavigationBarDefaults.ContentInset else 0.dp

/**
 * 悬浮式底部导航：一条胶囊容器浮在内容上方，里面由 [TabBar] 承担选中与滑动。
 *
 * ## 为什么是悬浮的
 * 通栏底栏在圆角屏上会被切掉两个角，也永远压着内容；留出边距之后，容器自己成一个胶囊，
 * 里面那条指示胶囊才谈得上「四面等距」—— 距上、下、左、右都是 [TabBar] 的同一档内缩。
 * 容器圆角取 [CircleShape]（= 高度/2）而不是某个固定半径：内外两条边弧度一致，
 * 四角才不会出现宽窄不一的缝。
 *
 * ## 谁负责让位
 * 手势条的内缩得自己让：`enableEdgeToEdge` 之后整个窗口铺满，M3 的 `NavigationBar`
 * 是自带让位的，我们不是它。所以这里先 `windowInsetsPadding(navigationBars)` 再留一圈边距。
 *
 * 投影而不是描边：悬浮靠高度差跟内容分开，而描边会跟着「导航栏透明度」一起淡，
 * 调到最透时描边先没、栏就散了；投影不参与那套透明度。
 *
 * ## 条目
 * 图标 + 文字竖排，**不写 tint / color**：两个都默认吃 `LocalContentColor`，
 * 而 TabBar 已经按「离胶囊中心的距离」把那个值插值好了，这里接线反而会把它盖掉。
 */
@Composable
fun BottomNavigationBar(
    items: List<BottomNavigationItem>,
    selectedIndex: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            // 三个边距全从 defaults 取：那份留白（[BottomNavigationBarDefaults.ContentInset]）
            // 也由同样几个数推出来，这里再手写一遍就等于又开了第二个来源
            .padding(
                start = BottomNavigationBarDefaults.SideMargin,
                top = BottomNavigationBarDefaults.TopMargin,
                end = BottomNavigationBarDefaults.SideMargin,
                bottom = BottomNavigationBarDefaults.BottomMargin,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BottomNavigationBarDefaults.Height)
                .shadow(elevation = Theme.elevation.floating, shape = CircleShape),
        ) {
            Glass(
                role = GlassRole.Bar,
                shape = CircleShape,
                modifier = Modifier.fillMaxSize(),
            ) {
                TabBar(
                    tabs = items.map { it.label },
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    height = BottomNavigationBarDefaults.Height,
                    content = { index ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            // 图标与文字只差这一口气，再大就散了
                            verticalArrangement = Arrangement.spacedBy(Theme.spacing.xxs),
                        ) {
                            MikomiIcon(
                                source = items[index].icon,
                                // 下面那行文字就是它的名字，图标再念一遍等于读两遍
                                contentDescription = null,
                            )
                            Text(
                                text = items[index].label,
                                // 行高收到 14：labelMedium 的 16 是给多行正文留的行距，
                                // 单行标签只会把字往下压 1dp、把内容撑宽 2dp
                                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp),
                                maxLines = 1,
                            )
                        }
                    },
                )
            }
        }
    }
}
