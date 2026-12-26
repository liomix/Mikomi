package com.liomix.mikomi.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 只用系统字体族：中文、日文标题在任意 ROM 上都能拿到字形回退，
 * 也不为一个字体多背几百 KB。
 *
 * 改动只在 Material3 默认字阶上收紧字重与行高 —— 流媒体界面信息密度高，
 * 默认字重偏轻、行高偏松，看起来像文档而不像首页。
 */
internal val defaultTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium),
        bodyLarge = bodyLarge.copy(lineHeight = 24.sp),
        bodyMedium = bodyMedium.copy(lineHeight = 21.sp),
        // 行高显式定 20sp：文字入底后高度可算（20 + 内边距），标签 / 按钮等容器不必再猜字体度量
        labelLarge = TextStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp,
        ),
    )
}

/**
 * 画面上的主标题（全屏播放顶栏番名）：19sp / 25sp 行高 / SemiBold。
 *
 * Material 字阶在 titleMedium（16）与 titleLarge（22）之间没有 19 这一档，
 * 横屏顶栏定稿字号就是 19sp —— 作为正式令牌固定，不在使用处临时 copy。
 */
val MediaTitleStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.SemiBold,
    fontSize = 19.sp,
    lineHeight = 25.sp,
    letterSpacing = 0.sp,
)
