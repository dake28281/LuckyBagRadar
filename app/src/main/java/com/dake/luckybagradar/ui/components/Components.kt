package com.dake.luckybagradar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.dake.luckybagradar.data.ChatEvidence
import com.dake.luckybagradar.data.PrizeCategory
import com.dake.luckybagradar.ui.theme.Amber
import com.dake.luckybagradar.ui.theme.AvatarPalettes
import com.dake.luckybagradar.ui.theme.DouyinCyan
import com.dake.luckybagradar.ui.theme.DouyinRed
import com.dake.luckybagradar.ui.theme.DouyinRedSoft
import com.dake.luckybagradar.ui.theme.Outline
import com.dake.luckybagradar.ui.theme.SurfaceVariant
import com.dake.luckybagradar.ui.theme.TextPrimary
import com.dake.luckybagradar.ui.theme.TextSecondary
import com.dake.luckybagradar.ui.theme.TextTertiary
import com.dake.luckybagradar.util.formatCountdown

/** 主播头像：优先加载真实头像，失败/缺省时回退为渐变圆底 + 昵称首字，可选“直播中”角标 */
@Composable
fun AnchorAvatar(
    name: String,
    seed: Int,
    size: Dp,
    modifier: Modifier = Modifier,
    showLiveBadge: Boolean = false,
    avatarUrl: String? = null,
) {
    val palette = AvatarPalettes[Math.floorMod(seed, AvatarPalettes.size)]
    Box(modifier = modifier.size(size)) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "$name 的头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(palette.first, palette.second))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.take(1).ifEmpty { "?" },
                    color = Color.White,
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (showLiveBadge) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(50))
                    .background(DouyinRed)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "直播中",
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 10.sp,
                )
            }
        }
    }
}

/** 小尺寸头像（中奖用户等） */
@Composable
fun MiniAvatar(name: String, seed: Int, size: Dp = 28.dp) {
    val palette = AvatarPalettes[Math.floorMod(seed, AvatarPalettes.size)]
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(palette.first, palette.second))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1).ifEmpty { "?" },
            color = Color.White,
            fontSize = (size.value * 0.44f).sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 奖品分类图标徽章 */
@Composable
fun PrizeBadge(category: PrizeCategory, size: Dp = 46.dp) {
    val accent = Color(category.accent)
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.34f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(category.emoji, fontSize = (size.value * 0.46f).sp)
    }
}

/** 可单选分类标签 */
@Composable
fun CategoryChip(
    label: String,
    emoji: String?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val bg = if (selected) accent else SurfaceVariant
    val border = if (selected) accent else Color.Transparent
    val textColor = if (selected) {
        if (accent.luminanceCompat() > 0.55f) Color(0xFF1A1408) else Color.White
    } else {
        TextSecondary
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (emoji != null) {
            Text(emoji, fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

private fun Color.luminanceCompat(): Float {
    fun channel(c: Float): Float =
        if (c <= 0.03928f) c / 12.92f else Math.pow(((c + 0.055) / 1.055).toDouble(), 2.4).toFloat()
    return 0.2126f * channel(red) + 0.7152f * channel(green) + 0.0722f * channel(blue)
}

/** 首页 / 详情页共用的分类筛选条：[selected] 为 null 表示“全部” */
@Composable
fun CategoryFilterRow(
    categories: List<PrizeCategory>,
    selected: PrizeCategory?,
    onSelect: (PrizeCategory?) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    superSelected: Boolean = false,
    onSelectSuper: (() -> Unit)? = null,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            CategoryChip(
                label = "全部",
                emoji = null,
                selected = selected == null && !superSelected,
                accent = DouyinRed,
                onClick = { onSelect(null) },
            )
        }
        if (onSelectSuper != null) {
            item(key = "super") {
                CategoryChip(
                    label = "超级福袋",
                    emoji = "⚡",
                    selected = superSelected,
                    accent = Amber,
                    onClick = onSelectSuper,
                    modifier = Modifier.testTag("filter_super"),
                )
            }
        }
        items(categories, key = { it.name }) { category ->
            CategoryChip(
                label = category.label,
                emoji = category.emoji,
                selected = selected == category && !superSelected,
                accent = Color(category.accent),
                onClick = { onSelect(category) },
            )
        }
    }
}

/** 开奖倒计时可筛选的分钟档位 */
val CountdownOptionsMinutes = listOf(2, 4, 6, 8, 10)

/**
 * 开奖倒计时筛选条：筛选在 2/4/6/8/10 分钟内即将开奖的福袋直播间。
 * [selectedMinutes] 为 null 表示不限。
 */
@Composable
fun CountdownFilterRow(
    selectedMinutes: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Timer,
                contentDescription = null,
                tint = DouyinRed,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "开奖倒计时",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "只看即将开奖",
                fontSize = 10.sp,
                color = TextTertiary,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CountdownChip(
                label = "不限",
                selected = selectedMinutes == null,
                onClick = { onSelect(null) },
                modifier = Modifier.weight(1f).testTag("countdown_all"),
            )
            CountdownOptionsMinutes.forEach { minutes ->
                CountdownChip(
                    label = "${minutes}分钟内",
                    selected = selectedMinutes == minutes,
                    onClick = { onSelect(minutes) },
                    modifier = Modifier.weight(1f).testTag("countdown_$minutes"),
                )
            }
        }
    }
}

@Composable
private fun CountdownChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) DouyinRed else SurfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 超级福袋角标（电商直播间专属抽奖） */
@Composable
fun SuperBagBadge(modifier: Modifier = Modifier, compact: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFFF8A00), Color(0xFFFFC233))))
            .padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 2.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⚡", fontSize = if (compact) 9.sp else 11.sp)
        Spacer(Modifier.width(2.dp))
        Text(
            text = "超级福袋",
            color = Color(0xFF2B1A00),
            fontSize = if (compact) 10.sp else 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

/** 渐变主按钮 */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 44.dp,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(DouyinRed, DouyinRedSoft)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 18.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
            )
        }
    }
}

/** 带图标的小胶囊标签 */
@Composable
fun InfoPill(icon: ImageVector, text: String, tint: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 11.sp, color = tint, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** 列表卡片上的福袋倒计时胶囊 */
@Composable
fun CountdownPill(remainingMillis: Long, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(DouyinRed.copy(alpha = 0.14f))
            .border(1.dp, DouyinRed.copy(alpha = 0.36f), shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Timer, contentDescription = null, tint = DouyinRed, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        if (remainingMillis <= 0) {
            Text("即将开奖", fontSize = 11.sp, color = DouyinRed, fontWeight = FontWeight.Bold)
        } else {
            Text(
                text = formatCountdown(remainingMillis),
                fontSize = 12.sp,
                color = DouyinRed,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.width(3.dp))
            Text("后开奖", fontSize = 11.sp, color = DouyinRed.copy(alpha = 0.78f), fontWeight = FontWeight.Medium)
        }
    }
}

/** 卡片底部的奖品预览小标签 */
@Composable
fun PrizePreviewChip(
    emoji: String,
    prizeName: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(SurfaceVariant)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Text(
            text = prizeName,
            fontSize = 11.sp,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 福袋内容依据：来自直播间公屏的弹幕（参与条件弹幕优先展示） */
@Composable
fun ChatEvidencePanel(
    evidence: List<ChatEvidence>,
    modifier: Modifier = Modifier,
    maxRows: Int = 3,
    title: String = "福袋内容依据 · 直播间弹幕",
) {
    if (evidence.isEmpty()) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariant)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.ChatBubbleOutline,
                contentDescription = null,
                tint = DouyinCyan,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Spacer(Modifier.width(6.dp))
            Text("来自直播间公屏", fontSize = 10.sp, color = TextTertiary)
        }
        evidence.take(maxRows).forEach { item ->
            Row(verticalAlignment = Alignment.Top) {
                if (item.isCondition) {
                    Text(
                        text = "参与条件",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = DouyinRed,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(DouyinRed.copy(alpha = 0.12f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = if (item.isCondition) {
                        item.content
                    } else {
                        "${item.nickname.ifEmpty { "观众" }}：${item.content}"
                    },
                    fontSize = 12.sp,
                    color = if (item.isCondition) TextPrimary else TextSecondary,
                    fontWeight = if (item.isCondition) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 琥珀色“演示数据”徽标 */
@Composable
fun DemoBadge(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Text(
        text = "演示数据",
        color = Amber,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(shape)
            .background(Amber.copy(alpha = 0.14f))
            .border(1.dp, Amber.copy(alpha = 0.4f), shape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** 青色“实时数据”徽标 */
@Composable
fun RealBadge(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(DouyinCyan.copy(alpha = 0.14f))
            .border(1.dp, DouyinCyan.copy(alpha = 0.4f), shape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(DouyinCyan)
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = "实时数据",
            color = DouyinCyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 1dp 分割线 */
@Composable
fun ThinDivider(color: Color = Outline, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color)
    )
}
