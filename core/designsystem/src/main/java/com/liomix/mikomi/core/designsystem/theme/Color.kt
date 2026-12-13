package com.liomix.mikomi.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// 品牌色：深夜紫 + 樱粉，深色背景更贴近番剧放映的观感。
internal val MikomiViolet = Color(0xFF6E4BFF)
internal val MikomiVioletDim = Color(0xFFB9A6FF)
internal val MikomiSakura = Color(0xFFFF6E9C)
internal val MikomiSakuraDim = Color(0xFFFFB1C8)
internal val MikomiMint = Color(0xFF37D6B0)

internal val MikomiLightColors = lightColorScheme(
    primary = MikomiViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E0FF),
    onPrimaryContainer = Color(0xFF1B0F53),
    secondary = MikomiSakura,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDDE6),
    onSecondaryContainer = Color(0xFF3C0021),
    tertiary = MikomiMint,
    background = Color(0xFFFBFAFF),
    onBackground = Color(0xFF1B1B22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B22),
    surfaceVariant = Color(0xFFEDEAF5),
    onSurfaceVariant = Color(0xFF4A4757),
    outline = Color(0xFF797585),
)

internal val MikomiDarkColors = darkColorScheme(
    primary = MikomiVioletDim,
    onPrimary = Color(0xFF241470),
    primaryContainer = Color(0xFF3A2A9E),
    onPrimaryContainer = Color(0xFFE8E0FF),
    secondary = MikomiSakuraDim,
    onSecondary = Color(0xFF5C1130),
    secondaryContainer = Color(0xFF7E2247),
    onSecondaryContainer = Color(0xFFFFDDE6),
    tertiary = MikomiMint,
    background = Color(0xFF0F0F14),
    onBackground = Color(0xFFE7E5EE),
    surface = Color(0xFF15151C),
    onSurface = Color(0xFFE7E5EE),
    surfaceVariant = Color(0xFF26252F),
    onSurfaceVariant = Color(0xFFC8C4D4),
    outline = Color(0xFF928E9E),
)
