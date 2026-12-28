package com.liomix.mikomi.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.liomix.mikomi.core.model.DefaultAccentHue
import com.liomix.mikomi.core.model.ThemeMode
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * 主题色只有一个旋钮：色相 0..359。
 *
 * 所有品牌色都由它派生，不维护第二套配色表 —— 与参考项目 Pavo 的 `--hue` 同一个思路：
 * 换色相整站跟着换，浅色/深色各自一套明度，色相不参与明暗判断。
 */
object Hue {
    /** 默认色相与应用里 `UserSettings.accentHue` 的默认值同源，改一处即可 */
    const val Default = DefaultAccentHue
    const val Min = 0
    const val Max = 359

    fun normalize(hue: Int): Int = ((hue % 360) + 360) % 360

    /**
     * 色相环在 sRGB 里走一圈，给色相滑杆当底。
     *
     * 首尾同色（0° 和 360° 都是红）所以闭合，滑块拖到头不会出现一道接缝。
     * 明度压得比品牌色亮、彩度收窄（L 0.78 / C 0.10），
     * 这样白色滑块压在上面还看得清 —— 与参考项目 Pavo 的彩虹条同一档。
     */
    fun spectrum(steps: Int = 12): List<Color> {
        require(steps >= 2) { "色相环至少要两段" }
        return List(steps + 1) { index -> oklch(0.78, 0.10, index * 360 / steps) }
    }
}

/**
 * `Color.kt` 的令牌组：`Theme.color.hue` / `Theme.color.accent` / `Theme.color.tag(hue)`。
 *
 * 色相旋钮是品牌色族唯一对外暴露的输入，品牌色的深浅由它派生；
 * 标签色板是另一套固定色值（不跟旋钮走），只随日/夜切换，
 * 算好一次存在对象里，同一次组合内多次读取不重算。
 */
@Immutable
class ColorTokens(
    hue: Int,
    isDark: Boolean = false,
) {
    val hue: Int = Hue.normalize(hue)
    val accent: Color = accentColor(this.hue)

    /** 标签色板：日/夜各自一套固定色值，不跟色相旋钮走 */
    private val tags: TagColors = if (isDark) TagNight else TagDay

    /** 按色相取一枚标签的配色；「主角是红色」这类含义由调用方决定 */
    fun tag(hue: TagHue): TagColor = tags[hue]

    // ---- 状态色：红 / 黄 / 绿 / 蓝。固定语义，不跟色相旋钮；日 / 夜各一档明度 ----

    val red: Color = if (isDark) SignalRedDark else SignalRedLight
    val yellow: Color = if (isDark) SignalYellowDark else SignalYellowLight
    val green: Color = if (isDark) SignalGreenDark else SignalGreenLight
    val blue: Color = if (isDark) SignalBlueDark else SignalBlueLight

    /** 弹窗三态色：info 绿 / warn 黄 / error 红，各带主色与浅底 */
    val alert: AlertColors = if (isDark) AlertNight else AlertDay
}

/**
 * 一枚弹窗状态色：主色用于图标 / 标题 / 强调，[container] 是压在下面的浅底。
 * 明度关系参考设计稿：高彩度主色压在很浅的同色相底上，主色够跳、底不发闷。
 */
@Immutable
data class AlertColor(
    val main: Color,
    val container: Color,
)

/** 弹窗三种状态各自的配色；固定语义色，不跟主题色相旋钮走 */
@Immutable
class AlertColors(
    val info: AlertColor,
    val warn: AlertColor,
    val error: AlertColor,
)

private val AlertDay: AlertColors = AlertColors(
    info = AlertColor(main = oklch(0.63, 0.19, 142), container = oklch(0.955, 0.045, 142)),
    warn = AlertColor(main = oklch(0.66, 0.16, 80), container = oklch(0.955, 0.055, 88)),
    error = AlertColor(main = oklch(0.58, 0.20, 27), container = oklch(0.945, 0.045, 25)),
)

private val AlertNight: AlertColors = AlertColors(
    info = AlertColor(main = oklch(0.78, 0.16, 142), container = oklch(0.30, 0.065, 145)),
    warn = AlertColor(main = oklch(0.83, 0.14, 80), container = oklch(0.32, 0.06, 85)),
    error = AlertColor(main = oklch(0.74, 0.16, 27), container = oklch(0.32, 0.07, 27)),
)

/**
 * 装饰性品牌色：明暗共用一档，不跟明暗翻转。
 *
 * 文字必须分两套（浅色下要压深、深色下要提亮，否则 4.5:1 过不了），
 * 但图标、分隔线这类非文字元素只需要 3:1，可以固定一档 —— 固定之后，
 * 切换明暗时图标就不会跟着换色（那看起来像点了一下「变色」）。
 *
 * 取 0.62 明度是两头都过 3:1 的交集：白底约 3.2:1，深底约 4.6:1。
 */
internal fun accentColor(hue: Int): Color = oklch(0.62, 0.14, hue)

// ============================================================
// OKLCH → sRGB
// ============================================================

/**
 * 用 OKLCH 而不是 HSL：OKLCH 的 L 是感知明度，同一个 L 在任何色相下看起来一样重。
 * 这正是色相旋钮能随便转的前提 —— 换成 HSL，转到黄色就刺眼、转到蓝色就发灰。
 *
 * 超出 sRGB 色域时直接裁边界，不做 gamut mapping：结果是「同一档色相略微降饱和」，
 * 没有意外跳变，也不需要一张查找表。
 */
private fun oklch(lightness: Double, chroma: Double, hue: Int): Color {
    val radians = Math.toRadians(hue.toDouble())
    val a = chroma * cos(radians)
    val b = chroma * sin(radians)

    val l = cube(lightness + 0.3963377774 * a + 0.2158037573 * b)
    val m = cube(lightness - 0.1055613458 * a - 0.0638541728 * b)
    val s = cube(lightness - 0.0894841775 * a - 1.2914855480 * b)

    return Color(
        red = encode(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
        green = encode(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
        blue = encode(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s),
    )
}

/** 手写三次方而不是 pow(3)：色域外的负基数组 pow 会得到 NaN。 */
private fun cube(value: Double): Double = value * value * value

/** 线性光 → sRGB 传递函数。 */
private fun encode(linear: Double): Float {
    val clamped = linear.coerceIn(0.0, 1.0)
    val encoded = if (clamped <= 0.0031308) clamped * 12.92 else 1.055 * clamped.pow(1.0 / 2.4) - 0.055
    return encoded.coerceIn(0.0, 1.0).toFloat()
}

private fun shift(hue: Int, delta: Int): Int = Hue.normalize(hue + delta)

// ============================================================
// 语义色：不跟旋钮走
// ============================================================

/**
 * 错误/成功这类颜色必须是固定的。旋钮只管品牌色，
 * 一旦让「删除」跟着色相变绿，语义就废了。
 */
private val ErrorLight = oklch(0.55, 0.19, 25)
private val ErrorDark = oklch(0.72, 0.16, 25)
private val OnErrorLight = oklch(0.99, 0.0, 0)
private val OnErrorDark = oklch(0.26, 0.08, 25)
private val ErrorContainerLight = oklch(0.93, 0.05, 25)
private val ErrorContainerDark = oklch(0.36, 0.12, 25)
private val OnErrorContainerLight = oklch(0.35, 0.13, 25)
private val OnErrorContainerDark = oklch(0.93, 0.05, 25)

// ============================================================
// 状态色：红 / 黄 / 绿 / 蓝，不跟色相旋钮走
// ============================================================

/** 日间压深、夜间提亮：图标与文字压在自己那档底上都要过 3:1 */
private val SignalRedLight = oklch(0.58, 0.20, 27)
private val SignalRedDark = oklch(0.70, 0.17, 27)
private val SignalYellowLight = oklch(0.68, 0.15, 82)
private val SignalYellowDark = oklch(0.82, 0.14, 82)
private val SignalGreenLight = oklch(0.58, 0.16, 150)
private val SignalGreenDark = oklch(0.72, 0.15, 150)
private val SignalBlueLight = oklch(0.55, 0.16, 250)
private val SignalBlueDark = oklch(0.72, 0.14, 250)

// ============================================================
// 标签色板：固定语义，不跟旋钮走
// ============================================================

/**
 * 标签色相：只描述**颜色**，不描述**含义** —— 「主角」用哪个色相是业务知识，留在页面；
 * 这里只负责「红色标签在日间 / 夜间长什么样」，同一组颜色可被关系、职位、状态等标签共用。
 */
enum class TagHue {
    /** 红：第一主角 */
    Red,

    /** 蓝：第二主角 */
    Blue,

    /** 紫：客串等特殊关系 */
    Violet,

    /** 琥珀：原作 */
    Amber,

    /** 珊瑚：导演 */
    Coral,

    /** 青：系列构成 */
    Teal,

    /** 绿：角色设计 */
    Green,

    /** 品红：音乐 */
    Magenta,

    /** 中性：未命中任何关键词时的兜底 */
    Neutral,
}

/** 一枚标签的配色（浅底 + 深字；夜间反转为深底 + 亮字），[content] 在 [container] 上不低于 4.5:1 */
@Immutable
data class TagColor(
    val container: Color,
    val content: Color,
)

/**
 * 标签色板：一张「色相 → 配色」的表，而不是九个平铺字段 ——
 * 加色相只改 [TagHue] 与日/夜两张表，[ColorTokens] 的签名不动。
 */
@Immutable
class TagColors(
    private val byHue: Map<TagHue, TagColor>,
) {
    init {
        // 漏一个色相在解析主题时立刻暴露，而不是等用户翻到某个标签才越界
        val missing = TagHue.entries.filterNot { byHue.containsKey(it) }
        require(missing.isEmpty()) { "标签色板缺少色相：$missing" }
    }

    /** 表里一定有全部色相（构造时校验），所以不会抛 `NoSuchElementException` */
    operator fun get(hue: TagHue): TagColor = byHue.getValue(hue)
}

/** 标签日间：浅底 + 深字，色值取自参考项目，全部 ≥ 4.5:1 */
private val TagDay: TagColors = TagColors(
    mapOf(
        TagHue.Red to TagColor(Color(0xFFFFE0E0), Color(0xFFB3261E)),
        TagHue.Blue to TagColor(Color(0xFFD6E4FF), Color(0xFF1A56C7)),
        TagHue.Violet to TagColor(Color(0xFFE8DFFF), Color(0xFF5A2FA6)),
        TagHue.Amber to TagColor(Color(0xFFFFE8C7), Color(0xFF8A4B00)),
        TagHue.Coral to TagColor(Color(0xFFFFD9D2), Color(0xFFA52714)),
        TagHue.Teal to TagColor(Color(0xFFD0F0E8), Color(0xFF0B6B5A)),
        TagHue.Green to TagColor(Color(0xFFDDF2D2), Color(0xFF2E6B1E)),
        TagHue.Magenta to TagColor(Color(0xFFF5DDF5), Color(0xFF7A2B7A)),
        TagHue.Neutral to TagColor(Color(0xFFE8EAED), Color(0xFF4A5568)),
    ),
)

/**
 * 标签夜间：深底 + 亮字。
 *
 * 不是把日间色压暗 —— 浅底压在深色页面上是一块发光板，会盖过内容本身；
 * 每个色相各自取同色相的深色容器 + 亮色文字，只靠色相区分，不靠亮度抢眼。
 */
private val TagNight: TagColors = TagColors(
    mapOf(
        TagHue.Red to TagColor(Color(0xFF4A2320), Color(0xFFFFB4AB)),
        TagHue.Blue to TagColor(Color(0xFF1B3A5C), Color(0xFFA8C8FF)),
        TagHue.Violet to TagColor(Color(0xFF33255C), Color(0xFFD0BCFF)),
        TagHue.Amber to TagColor(Color(0xFF4A3210), Color(0xFFFFD79A)),
        TagHue.Coral to TagColor(Color(0xFF4A2820), Color(0xFFFFB59E)),
        TagHue.Teal to TagColor(Color(0xFF123C36), Color(0xFF8EE0D0)),
        TagHue.Green to TagColor(Color(0xFF243C18), Color(0xFFB6E39A)),
        TagHue.Magenta to TagColor(Color(0xFF42204A), Color(0xFFF0B6F5)),
        TagHue.Neutral to TagColor(Color(0xFF2C2C31), Color(0xFFC7C7CC)),
    ),
)

// ============================================================
// 两套色板
// ============================================================

/**
 * 浅色：底色保持中性（chroma 0），只有品牌色族带色相 ——
 * 大面积色块一旦跟着色相走，转到某些色相就会整屏发闷。
 */
internal fun lightScheme(hue: Int): ColorScheme = lightColorScheme(
    primary = oklch(0.56, 0.15, hue),
    onPrimary = oklch(0.99, 0.0, hue),
    primaryContainer = oklch(0.94, 0.05, hue),
    // 容器上的图标与文字：同色相压到 L 0.42 / C 0.13 —— 对容器约 6.4:1。
    // 原来取 0.32（#004225）看着就是黑，染色染到看不出色相了；再浅一档又会掉到 5.8:1 以下，
    // 12sp 的标签压不住。这一档是「看得出是绿的、又明显比容器深」的交点
    onPrimaryContainer = oklch(0.42, 0.13, hue),
    inversePrimary = oklch(0.78, 0.13, hue),

    secondary = oklch(0.58, 0.08, hue),
    onSecondary = oklch(0.99, 0.0, hue),
    secondaryContainer = oklch(0.95, 0.025, hue),
    onSecondaryContainer = oklch(0.30, 0.04, hue),

    tertiary = oklch(0.60, 0.11, shift(hue, 60)),
    onTertiary = oklch(0.99, 0.0, hue),
    tertiaryContainer = oklch(0.94, 0.04, shift(hue, 60)),
    onTertiaryContainer = oklch(0.32, 0.08, shift(hue, 60)),

    background = oklch(0.97, 0.0, hue),
    onBackground = oklch(0.24, 0.02, hue),
    surface = oklch(0.99, 0.0, hue),
    onSurface = oklch(0.24, 0.02, hue),
    surfaceVariant = oklch(0.95, 0.015, hue),
    onSurfaceVariant = oklch(0.45, 0.03, hue),
    surfaceDim = oklch(0.92, 0.01, hue),
    surfaceBright = oklch(0.99, 0.0, hue),
    surfaceContainerLowest = oklch(1.0, 0.0, hue),
    surfaceContainerLow = oklch(0.96, 0.004, hue),
    // 与 background(0.97) 拉出 0.04 的台阶：卡片本来就该分得出来，
    // 玻璃也才有「底色 vs 卡片」的差可透
    surfaceContainer = oklch(0.93, 0.008, hue),
    surfaceContainerHigh = oklch(0.90, 0.012, hue),
    surfaceContainerHighest = oklch(0.87, 0.016, hue),

    outline = oklch(0.70, 0.015, hue),
    outlineVariant = oklch(0.86, 0.012, hue),
    inverseSurface = oklch(0.30, 0.02, hue),
    inverseOnSurface = oklch(0.97, 0.0, hue),
    scrim = Color.Black,

    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

/**
 * 深色：底色压到 0.16 左右，卡片靠 surfaceContainer 分档抬亮 ——
 * 深色下用描边区分卡片会显脏，用明度差更干净。
 */
internal fun darkScheme(hue: Int): ColorScheme = darkColorScheme(
    primary = oklch(0.78, 0.13, hue),
    onPrimary = oklch(0.24, 0.07, hue),
    primaryContainer = oklch(0.34, 0.08, hue),
    // 深色下容器自己是深绿（#00442D），内容只能反过来往亮里走 —— 这是「比容器深」在深色主题下
    // 不成立的地方，也是这里用语义配对而不是写死一个深色的原因。0.88 / C 0.09 对容器约 8:1
    onPrimaryContainer = oklch(0.88, 0.09, hue),
    inversePrimary = oklch(0.56, 0.15, hue),

    secondary = oklch(0.76, 0.07, hue),
    onSecondary = oklch(0.24, 0.03, hue),
    secondaryContainer = oklch(0.33, 0.035, hue),
    onSecondaryContainer = oklch(0.89, 0.04, hue),

    tertiary = oklch(0.78, 0.10, shift(hue, 60)),
    onTertiary = oklch(0.24, 0.05, shift(hue, 60)),
    tertiaryContainer = oklch(0.34, 0.06, shift(hue, 60)),
    onTertiaryContainer = oklch(0.90, 0.05, shift(hue, 60)),

    background = oklch(0.16, 0.0, hue),
    onBackground = oklch(0.92, 0.0, hue),
    surface = oklch(0.20, 0.0, hue),
    onSurface = oklch(0.92, 0.0, hue),
    surfaceVariant = oklch(0.27, 0.015, hue),
    onSurfaceVariant = oklch(0.75, 0.02, hue),
    surfaceDim = oklch(0.14, 0.0, hue),
    surfaceBright = oklch(0.32, 0.01, hue),
    surfaceContainerLowest = oklch(0.12, 0.0, hue),
    surfaceContainerLow = oklch(0.19, 0.004, hue),
    // 深色下与 background(0.16) 拉开 0.07：深色里台阶要比浅色更大才看得出
    surfaceContainer = oklch(0.23, 0.008, hue),
    surfaceContainerHigh = oklch(0.27, 0.012, hue),
    surfaceContainerHighest = oklch(0.31, 0.016, hue),

    outline = oklch(0.52, 0.015, hue),
    outlineVariant = oklch(0.33, 0.012, hue),
    inverseSurface = oklch(0.92, 0.0, hue),
    inverseOnSurface = oklch(0.24, 0.0, hue),
    scrim = Color.Black,

    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

// ============================================================
// 层：跟着日/夜配色走的四块面底色
// ============================================================

/**
 * 层的语义令牌：界面里每一块面先回答「垫在谁上面」，底色由所属层统一给出，
 * 而不是每个组件各自去翻色板。
 *
 * | Token | 用途 | 典型组件 |
 * |---|---|---|
 * | `layer.base` | 页面底色 / 内容层 | BaseLayout、Surface、列表 |
 * | `layer.card` | 卡片 / 容器层 | Container、Glass(Card) |
 * | `layer.bar` | 导航栏层 | TopBar 毛玻璃、BottomNavigationBar |
 * | `layer.overlay` | 浮层层 | Toast、SearchBox、搜索建议 |
 *
 * 与 `GlassRole` 分工：**层管底色取哪个槽位，玻璃管这块面有多透、糊不糊**。
 * 两者不是一回事 —— 同一层上的玻璃可以调透明度，但不能自己换一层底色。
 */
@Immutable
data class Layer(
    /** `layer.base`：页面底色 / 内容层（BaseLayout、Surface、列表） */
    val base: Color,
    /** `layer.card`：卡片 / 容器层（Container、Glass(Card)） */
    val card: Color,
    /** `layer.bar`：导航栏层（顶栏毛玻璃、BottomNavigationBar） */
    val bar: Color,
    /** `layer.overlay`：浮层层（Toast、SearchBox、搜索建议） */
    val overlay: Color,
) {
    companion object {
        /** 层底色全部由当前配色方案派生：换主题/色相见 `Theme`，调用方不该各写一个色值 */
        fun from(scheme: ColorScheme): Layer = Layer(
            base = scheme.background,
            card = scheme.surfaceContainer,
            bar = scheme.surface,
            overlay = scheme.surfaceContainerHigh,
        )
    }
}

// ============================================================
// 日 / 夜的最终结果：配色方案 + 层底色 + 明暗标记 + 色相令牌
// ============================================================

/**
 * 一次日/夜解析的全部产物：明暗标记、配色方案、层底色与色相令牌。
 * `Theme` 只消费这一个对象，不自己判断系统明暗 —— 日/夜的决策点全在这个文件里。
 */
@Immutable
internal class DayNightColors(
    val isDark: Boolean,
    val scheme: ColorScheme,
    val layer: Layer,
    val color: ColorTokens,
)

/** 把「跟随系统 / 浅色 / 深色」落成实际的一套日/夜配色，明暗或色相变化才重算 */
@Composable
internal fun rememberDayNightColors(themeMode: ThemeMode, hue: Int): DayNightColors {
    val isDark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val accentHue = Hue.normalize(hue)
    return remember(isDark, accentHue) {
        val scheme = if (isDark) darkScheme(accentHue) else lightScheme(accentHue)
        DayNightColors(
            isDark = isDark,
            scheme = scheme,
            layer = Layer.from(scheme),
            color = ColorTokens(accentHue, isDark),
        )
    }
}

internal val LocalDayNightColors = staticCompositionLocalOf {
    val scheme = lightScheme(Hue.Default)
    DayNightColors(
        isDark = false,
        scheme = scheme,
        layer = Layer.from(scheme),
        color = ColorTokens(Hue.Default),
    )
}
