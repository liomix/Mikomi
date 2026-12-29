package com.liomix.mikomi.core.component.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import io.github.lyxnx.compose.ui.tablericons.TablerIcons
import io.github.lyxnx.compose.ui.tablericons.outline.AdjustmentsHorizontal
import io.github.lyxnx.compose.ui.tablericons.outline.ArrowsSort
import io.github.lyxnx.compose.ui.tablericons.outline.AspectRatio
import io.github.lyxnx.compose.ui.tablericons.outline.BlendMode
import io.github.lyxnx.compose.ui.tablericons.outline.BrandBilibili
import io.github.lyxnx.compose.ui.tablericons.outline.CameraStar
import io.github.lyxnx.compose.ui.tablericons.outline.Carambola
import io.github.lyxnx.compose.ui.tablericons.outline.Calendar
import io.github.lyxnx.compose.ui.tablericons.outline.CarouselHorizontal
import io.github.lyxnx.compose.ui.tablericons.outline.Check
import io.github.lyxnx.compose.ui.tablericons.outline.Category
import io.github.lyxnx.compose.ui.tablericons.outline.Cloud
import io.github.lyxnx.compose.ui.tablericons.outline.ChevronRight
import io.github.lyxnx.compose.ui.tablericons.outline.ChevronUp
import io.github.lyxnx.compose.ui.tablericons.outline.DotsVertical
import io.github.lyxnx.compose.ui.tablericons.outline.Gauge
import io.github.lyxnx.compose.ui.tablericons.outline.History
import io.github.lyxnx.compose.ui.tablericons.outline.LayoutGrid
import io.github.lyxnx.compose.ui.tablericons.outline.Lock
import io.github.lyxnx.compose.ui.tablericons.outline.LockOpen
import io.github.lyxnx.compose.ui.tablericons.outline.Maximize
import io.github.lyxnx.compose.ui.tablericons.outline.Minimize
import io.github.lyxnx.compose.ui.tablericons.outline.PlayerTrackNext
import io.github.lyxnx.compose.ui.tablericons.outline.PlayerTrackPrev
import io.github.lyxnx.compose.ui.tablericons.outline.Puzzle
import io.github.lyxnx.compose.ui.tablericons.filled.PlayerPause as FilledPlayerPause
import io.github.lyxnx.compose.ui.tablericons.filled.PlayerPlay as FilledPlayerPlay
import io.github.lyxnx.compose.ui.tablericons.outline.CirclePlay
import io.github.lyxnx.compose.ui.tablericons.outline.Heart
import io.github.lyxnx.compose.ui.tablericons.outline.Home
import io.github.lyxnx.compose.ui.tablericons.outline.InfoCircle
import io.github.lyxnx.compose.ui.tablericons.outline.Map2
import io.github.lyxnx.compose.ui.tablericons.outline.MapPin
import io.github.lyxnx.compose.ui.tablericons.outline.Palette
import io.github.lyxnx.compose.ui.tablericons.outline.PlayerPlay
import io.github.lyxnx.compose.ui.tablericons.outline.Refresh
import io.github.lyxnx.compose.ui.tablericons.outline.Route
import io.github.lyxnx.compose.ui.tablericons.outline.Search
import io.github.lyxnx.compose.ui.tablericons.outline.Settings
import io.github.lyxnx.compose.ui.tablericons.outline.Sparkles
import io.github.lyxnx.compose.ui.tablericons.outline.Star
import io.github.lyxnx.compose.ui.tablericons.outline.TransitionRight
import io.github.lyxnx.compose.ui.tablericons.outline.Trash
import io.github.lyxnx.compose.ui.tablericons.outline.Trophy
import io.github.lyxnx.compose.ui.tablericons.outline.User
import io.github.lyxnx.compose.ui.tablericons.outline.Wifi
import io.github.lyxnx.compose.ui.tablericons.outline.X

/**
 * 图标只有一个出口。换图标库只改这个文件，不动任何页面。
 *
 * 命名按「语义」而不是「形状」：`Back` 而不是 `ChevronLeft` ——
 * 换库时形状会变，语义不会。
 *
 * `by lazy` 保证 ImageVector 只构造一次；这个库的属性本身有缓存，
 * 但把这件事写死在我们的代码里，换库时不用重新确认。
 */
object IconSource {
    val Home: ImageVector by lazy { TablerIcons.Outline.Home }
    val Map: ImageVector by lazy { TablerIcons.Outline.Map2 }
    val MapPin: ImageVector by lazy { TablerIcons.Outline.MapPin }
    val Route: ImageVector by lazy { TablerIcons.Outline.Route }
    val Profile: ImageVector by lazy { TablerIcons.Outline.User }
    val Settings: ImageVector by lazy { TablerIcons.Outline.Settings }
    val Favorite: ImageVector by lazy { TablerIcons.Outline.Heart }
    val History: ImageVector by lazy { TablerIcons.Outline.History }
    val Carambola: ImageVector by lazy { TablerIcons.Outline.Carambola }
    val Play: ImageVector by lazy { TablerIcons.Outline.PlayerPlay }
    val Episode: ImageVector by lazy { TablerIcons.Outline.CirclePlay }
    val Trending: ImageVector by lazy { TablerIcons.Outline.Sparkles }
    val Schedule: ImageVector by lazy { TablerIcons.Outline.Calendar }
    val Rank: ImageVector by lazy { TablerIcons.Outline.Trophy }
    val Category: ImageVector by lazy { TablerIcons.Outline.Category }
    val Rating: ImageVector by lazy { TablerIcons.Outline.Star }
    val Palette: ImageVector by lazy { TablerIcons.Outline.Palette }
    val Carousel: ImageVector by lazy { TablerIcons.Outline.CarouselHorizontal }
    val Network: ImageVector by lazy { TablerIcons.Outline.Wifi }
    /** Bilibili 品牌图标：历史行的剧集信息 */
    val Bilibili: ImageVector by lazy { TablerIcons.Outline.BrandBilibili }

    /** 云（视频源 / 云端资源） */
    val Cloud: ImageVector by lazy { TablerIcons.Outline.Cloud }
    /** 拼图：插件源 */
    val Puzzle: ImageVector by lazy { TablerIcons.Outline.Puzzle }
    /** 刷新：重新探测 / 重新获取 */
    val Refresh: ImageVector by lazy { TablerIcons.Outline.Refresh }
    val Delete: ImageVector by lazy { TablerIcons.Outline.Trash }
    val Check: ImageVector by lazy { TablerIcons.Outline.Check }
    val About: ImageVector by lazy { TablerIcons.Outline.InfoCircle }
    /**
     * 返回：无箭尾的单折角（`chevron-left` 的 svg 直搬：2 描边、圆头圆角）。
     *
     * 原始折线只占 24 视框的 14（y 6..18 加 2 描边），而库里其它图标可见高度约占 18，
     * 同框里会显小一圈；所以这里把折线与描边绕中心等比放大 18 / 14（可视高度 3..21），
     * 调用方照常传 [com.liomix.mikomi.core.theme.IconSize] 档位就能与同档其它图标齐平，
     * 不必再由各页自行放大图标框。
     */
    val Back: ImageVector by lazy {
        ImageVector.Builder(
            name = "Back",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                // M15 6l-6 6l6 6 绕中心 (12,12) 放大 18/14
                pathData = addPathNodes("M15.857 4.286l-7.714 7.714l7.714 7.714"),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.5714f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }
    val Forward: ImageVector by lazy { TablerIcons.Outline.ChevronRight }

    /** 收起 / 折叠（chevron-up） */
    val Collapse: ImageVector by lazy { TablerIcons.Outline.ChevronUp }
    /** 排序（上下相对的双箭头）：倒序时旋转 180° */
    val Sort: ImageVector by lazy { TablerIcons.Outline.ArrowsSort }
    val Search: ImageVector by lazy { TablerIcons.Outline.Search }
    val Close: ImageVector by lazy { TablerIcons.Outline.X }
    val Fade: ImageVector by lazy { TablerIcons.Outline.BlendMode }
    val Slide: ImageVector by lazy { TablerIcons.Outline.TransitionRight }
    val More: ImageVector by lazy { TablerIcons.Outline.DotsVertical }

    // 播放器控件：播放键是实心三角（画面上的主操作要一眼看见），暂停同为实心
    val PlayFilled: ImageVector by lazy { TablerIcons.Filled.FilledPlayerPlay }
    val Pause: ImageVector by lazy { TablerIcons.Filled.FilledPlayerPause }
    val Fullscreen: ImageVector by lazy { TablerIcons.Outline.Maximize }
    val ExitFullscreen: ImageVector by lazy { TablerIcons.Outline.Minimize }

    // 全屏播放控件：上一集 / 下一集 / 截屏 / 锁定 / 倍速 / 填充 / 选集 / 弹幕设置
    val PreviousEpisode: ImageVector by lazy { TablerIcons.Outline.PlayerTrackPrev }
    val NextEpisode: ImageVector by lazy { TablerIcons.Outline.PlayerTrackNext }
    /** 截屏：相机 + 星（camera-star） */
    val Screenshot: ImageVector by lazy { TablerIcons.Outline.CameraStar }
    val Lock: ImageVector by lazy { TablerIcons.Outline.Lock }
    val Unlock: ImageVector by lazy { TablerIcons.Outline.LockOpen }
    val Speed: ImageVector by lazy { TablerIcons.Outline.Gauge }
    val Fill: ImageVector by lazy { TablerIcons.Outline.AspectRatio }
    val Episodes: ImageVector by lazy { TablerIcons.Outline.LayoutGrid }
    val DanmakuSettings: ImageVector by lazy { TablerIcons.Outline.AdjustmentsHorizontal }

    // ---- 弹幕图标（来源：参考项目 Dart-Mikomi 的 danmaku_{on,off}.svg，非 Material/Tabler）----
    // 几何按原 svg 的 pathData 直搬；双路径必须用 EvenOdd 才能挖出气泡里的小字，别改成 NonZero。

    /** 弹幕开启：气泡 + 对勾。 */
    val DanmakuOn: ImageVector by lazy {
        ImageVector.Builder(
            name = "DanmakuOn",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = addPathNodes(
                    "M11.989 4.828c-.47 0-.975.004-1.515.012l-1.71-2.566a1.008 1.008 0 0 0-1.678 1.118l.999 1.5c-.681.018-1.403.04-2.164.068a4.013 4.013 0 0 0-3.83 3.44c-.165 1.15-.245 2.545-.245 4.185 0 1.965.115 3.67.35 5.116a4.012 4.012 0 0 0 3.763 3.363l.906.046c1.205.063 1.808.095 3.607.095a.988.988 0 0 0 0-1.975c-1.758 0-2.339-.03-3.501-.092l-.915-.047a2.037 2.037 0 0 1-1.91-1.708c-.216-1.324-.325-2.924-.325-4.798 0-1.563.076-2.864.225-3.904.14-.977.96-1.713 1.945-1.747 2.444-.087 4.465-.13 6.063-.131 1.598 0 3.62.044 6.064.13.96.034 1.71.81 1.855 1.814.075.524.113 1.962.141 3.065v.002c.01.342.017.65.025.88a.987.987 0 1 0 1.974-.068c-.008-.226-.016-.523-.025-.856v-.027c-.03-1.118-.073-2.663-.16-3.276-.273-1.906-1.783-3.438-3.74-3.507-.9-.032-1.743-.058-2.531-.078l1.05-1.46a1.008 1.008 0 0 0-1.638-1.177l-1.862 2.59c-.38-.004-.744-.007-1.088-.007h-.13Zm.521 4.775h-1.32v4.631h2.222v.847h-2.618v1.078h2.618l.003.678c.36.026.714.163 1.01.407h.11v-1.085h2.694v-1.078h-2.695v-.847H16.8v-4.63h-1.276a8.59 8.59 0 0 0 .748-1.42L15.183 7.8a14.232 14.232 0 0 1-.814 1.804h-1.518l.693-.308a8.862 8.862 0 0 0-.814-1.408l-1.045.352c.297.396.572.847.825 1.364Zm-4.18 3.564.154-1.485h1.98V8.294h-3.2v.98H9.33v1.43H7.472l-.308 3.453h2.277c0 1.166-.044 1.925-.12 2.277-.078.352-.386.528-.936.528-.308 0-.616-.022-.902-.055l.297 1.067.062.005c.285.02.551.04.818.04 1.001-.067 1.562-.419 1.694-1.057.11-.638.176-1.903.176-3.795h-2.2Zm7.458.11v-.858h-1.254v.858h1.254Zm-2.376-.858v.858h-1.199v-.858h1.2Zm-1.199-.946h1.2v-.902h-1.2v.902Zm2.321 0v-.902h1.254v.902h-1.254Z",
                ),
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            )
            addPath(
                pathData = addPathNodes(
                    "M22.846 14.627a1 1 0 0 0-1.412.075l-5.091 5.703-2.216-2.275-.097-.086-.008-.005a1 1 0 0 0-1.322 1.493l2.963 3.041.093.083.007.005c.407.315 1 .27 1.354-.124l5.81-6.505.08-.102.005-.008a1 1 0 0 0-.166-1.295Z",
                ),
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            )
        }.build()
    }

    /** 弹幕关闭：气泡 + 斜线。 */
    val DanmakuOff: ImageVector by lazy {
        ImageVector.Builder(
            name = "DanmakuOff",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = addPathNodes(
                    "m8.085 4.891-.999-1.499a1.008 1.008 0 0 1 1.679-1.118l1.709 2.566c.54-.008 1.045-.012 1.515-.012h.13c.345 0 .707.003 1.088.007l1.862-2.59a1.008 1.008 0 0 1 1.637 1.177l-1.049 1.46c.788.02 1.631.046 2.53.078 1.958.069 3.468 1.6 3.74 3.507.088.613.13 2.158.16 3.276l.001.027c.01.333.017.63.025.856a.987.987 0 0 1-1.974.069c-.008-.23-.016-.539-.025-.881v-.002c-.028-1.103-.066-2.541-.142-3.065-.143-1.004-.895-1.78-1.854-1.813-2.444-.087-4.466-.13-6.064-.131-1.598 0-3.619.044-6.063.13a2.037 2.037 0 0 0-1.945 1.748c-.15 1.04-.225 2.341-.225 3.904 0 1.874.11 3.474.325 4.798.154.949.95 1.66 1.91 1.708a97.58 97.58 0 0 0 5.416.139.988.988 0 0 1 0 1.975c-2.196 0-3.61-.047-5.513-.141A4.012 4.012 0 0 1 2.197 17.7c-.236-1.446-.351-3.151-.351-5.116 0-1.64.08-3.035.245-4.184A4.013 4.013 0 0 1 5.92 4.96c.761-.027 1.483-.05 2.164-.069Zm4.436 4.707h-1.32v4.63h2.222v.848h-2.618v1.078h2.431a5.01 5.01 0 0 1 3.575-3.115V9.598h-1.276a8.59 8.59 0 0 0 .748-1.42l-1.089-.384a14.232 14.232 0 0 1-.814 1.804h-1.518l.693-.308a8.862 8.862 0 0 0-.814-1.408l-1.045.352c.297.396.572.847.825 1.364Zm-4.18 3.564.154-1.485h1.98V8.289h-3.2v.979h2.067v1.43H7.483l-.308 3.454h2.277c0 1.166-.044 1.925-.12 2.277-.078.352-.386.528-.936.528-.308 0-.616-.022-.902-.055l.297 1.067.062.004c.285.02.551.04.818.04 1.001-.066 1.562-.418 1.694-1.056.11-.638.176-1.903.176-3.795h-2.2Zm7.458.11v-.858h-1.254v.858H15.8Zm-2.376-.858v.858h-1.199v-.858h1.2Zm-1.199-.946h1.2v-.902h-1.2v.902Zm2.321 0v-.902H15.8v.902h-1.254Zm3.517 10.594a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm-.002-1.502a2.5 2.5 0 0 1-2.217-3.657l3.326 3.398a2.49 2.49 0 0 1-1.109.259Zm2.5-2.5c0 .42-.103.815-.286 1.162l-3.328-3.401a2.5 2.5 0 0 1 3.614 2.239Z",
                ),
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd,
            )
        }.build()
    }
}
