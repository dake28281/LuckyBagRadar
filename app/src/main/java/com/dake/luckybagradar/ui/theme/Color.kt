package com.dake.luckybagradar.ui.theme

import androidx.compose.ui.graphics.Color

// 浅色底色（参考 bilibili APP：浅灰背景 + 纯白卡片）
val Bg = Color(0xFFF4F5F7)
val Surface = Color(0xFFFFFFFF)
val SurfaceVariant = Color(0xFFF1F2F3)
val SurfaceHigh = Color(0xFFE7E9EC)
val Outline = Color(0xFFE3E5E7)
val OutlineLight = Color(0xFFEEF0F2)

val TextPrimary = Color(0xFF18191C)
val TextSecondary = Color(0xFF61666D)
val TextTertiary = Color(0xFF9499A0)

// 品牌色（bilibili 粉 + 蓝）
val DouyinRed = Color(0xFFFB7299)
val DouyinRedSoft = Color(0xFFFF85AD)
val DouyinCyan = Color(0xFF00AEEC)
val Amber = Color(0xFFFF8F1F)
val AmberSoft = Color(0xFFFFA940)
val Green = Color(0xFF22B573)

/** 头像渐变底色（按 seed 取模） */
val AvatarPalettes: List<Pair<Color, Color>> = listOf(
    Color(0xFFFF85AD) to Color(0xFFFFA07A),
    Color(0xFF22B7DA) to Color(0xFF4C8DFF),
    Color(0xFFFFA940) to Color(0xFFFF7A59),
    Color(0xFF35C98A) to Color(0xFF14B8A6),
    Color(0xFFA57BFF) to Color(0xFF6E6EF5),
    Color(0xFFFF6FA5) to Color(0xFFD0487A),
    Color(0xFF4C8DFF) to Color(0xFF8C6BFF),
    Color(0xFF7ED957) to Color(0xFF00B894),
)
