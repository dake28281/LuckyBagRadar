package com.dake.luckybagradar.ui.theme

import androidx.compose.ui.graphics.Color

// 浅色底色（参考目标风格：淡紫灰背景 + 纯净白卡片）
val Bg = Color(0xFFF1EFF5)
val Surface = Color(0xFFFFFFFF)
val SurfaceVariant = Color(0xFFF5F3F9)
val SurfaceHigh = Color(0xFFEAE6F1)
val Outline = Color(0xFFE8E4EF)
val OutlineLight = Color(0xFFF2EFF7)

val TextPrimary = Color(0xFF23212A)
val TextSecondary = Color(0xFF8A8694)
val TextTertiary = Color(0xFFB0ABB9)

// 主色：参考图片中的金黄色（保持变量名 DouyinRed 兼容现有引用）
val DouyinRed = Color(0xFFE7B32B)
val DouyinRedSoft = Color(0xFFF5CB58)
// 辅助色：淡紫
val DouyinCyan = Color(0xFF8F7FD4)
// 深金色：用于浅底上的文字/图标，保证可读性
val Amber = Color(0xFFC49116)
val AmberSoft = Color(0xFFE2B44A)
val Green = Color(0xFF2FB37A)

// 参考图同款：金色主卡片渐变、主色上的深色文字、直播红点
val GoldenStart = Color(0xFFF7CF5A)
val GoldenEnd = Color(0xFFE9B427)
val GoldenTint = Color(0xFFFBF0D2)
val OnGold = Color(0xFF2B2312)
val LiveRed = Color(0xFFE84A3F)

/** 头像渐变底色（按 seed 取模） */
val AvatarPalettes: List<Pair<Color, Color>> = listOf(
    Color(0xFFF0BE44) to Color(0xFFE79A3C),
    Color(0xFF9C8AE0) to Color(0xFF7B6BD6),
    Color(0xFFF3A45C) to Color(0xFFE6885A),
    Color(0xFF63C7A5) to Color(0xFF3FB58B),
    Color(0xFFA98BE8) to Color(0xFF8A6BDD),
    Color(0xFFEA9C6B) to Color(0xFFD77A62),
    Color(0xFF7F9BE8) to Color(0xFF6C7ED8),
    Color(0xFF8FC96A) to Color(0xFF5FB47F),
)
