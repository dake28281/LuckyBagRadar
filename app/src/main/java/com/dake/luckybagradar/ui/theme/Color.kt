package com.dake.luckybagradar.ui.theme

import androidx.compose.ui.graphics.Color

// 基础底色（深色，贴近抖音直播间的暗色氛围）
val Bg = Color(0xFF0B0B10)
val Surface = Color(0xFF15151D)
val SurfaceVariant = Color(0xFF1E1E29)
val SurfaceHigh = Color(0xFF242433)
val Outline = Color(0xFF2A2A38)
val OutlineLight = Color(0xFF3A3A4D)

val TextPrimary = Color(0xFFF4F4F6)
val TextSecondary = Color(0xFF9B9BAE)
val TextTertiary = Color(0xFF6B6B7E)

// 品牌色
val DouyinRed = Color(0xFFFE2C55)
val DouyinRedSoft = Color(0xFFFF5C7A)
val DouyinCyan = Color(0xFF25F4EE)
val Amber = Color(0xFFFFB020)
val AmberSoft = Color(0xFFFFD166)
val Green = Color(0xFF2ED573)

/** 头像渐变底色（按 seed 取模） */
val AvatarPalettes: List<Pair<Color, Color>> = listOf(
    Color(0xFFFF5C7A) to Color(0xFFFF8E53),
    Color(0xFF25C6DA) to Color(0xFF3D7BFF),
    Color(0xFFFFB020) to Color(0xFFFF6A3D),
    Color(0xFF2ED573) to Color(0xFF14B8A6),
    Color(0xFFA57BFF) to Color(0xFF5B5BF0),
    Color(0xFFFF4D8D) to Color(0xFFC33764),
    Color(0xFF4C8DFF) to Color(0xFF7C5CFF),
    Color(0xFF9BE15D) to Color(0xFF00B894),
)
