package com.dake.luckybagradar.ui.home

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.LiveRoom
import com.dake.luckybagradar.data.LuckyBag
import com.dake.luckybagradar.data.PrizeCategory
import com.dake.luckybagradar.ui.components.AnchorAvatar
import com.dake.luckybagradar.ui.components.CategoryFilterRow
import com.dake.luckybagradar.ui.components.CountdownFilterRow
import com.dake.luckybagradar.ui.components.CountdownPill
import com.dake.luckybagradar.ui.components.DemoBadge
import com.dake.luckybagradar.ui.components.InfoPill
import com.dake.luckybagradar.ui.components.PrizePreviewChip
import com.dake.luckybagradar.ui.components.RealBadge
import com.dake.luckybagradar.ui.components.SuperBagBadge
import com.dake.luckybagradar.ui.components.ThinDivider
import com.dake.luckybagradar.ui.theme.Amber
import com.dake.luckybagradar.ui.theme.Bg
import com.dake.luckybagradar.ui.theme.DouyinRed
import com.dake.luckybagradar.ui.theme.Green
import com.dake.luckybagradar.ui.theme.Outline
import com.dake.luckybagradar.ui.theme.OutlineLight
import com.dake.luckybagradar.ui.theme.Surface
import com.dake.luckybagradar.ui.theme.SurfaceVariant
import com.dake.luckybagradar.ui.theme.TextPrimary
import com.dake.luckybagradar.ui.theme.TextSecondary
import com.dake.luckybagradar.ui.theme.TextTertiary
import com.dake.luckybagradar.util.formatCount
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onRoomClick: (String) -> Unit,
    onLoginClick: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 分类与倒计时筛选默认折叠收起，节省列表空间
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    // 搜索框输入内容（提交后才进入搜索模式）
    var searchInput by rememberSaveable { mutableStateOf("") }
    // 驱动卡片上的福袋倒计时刷新
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }

    Scaffold(containerColor = Bg) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // 顶部白色区域（bilibili 风格：白色头部 + 圆角底边，下方浅灰列表区）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(Surface),
            ) {
                HomeHeader(
                    isDemoData = state.isDemoData,
                    isLoggedIn = state.isLoggedIn,
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    onLoginClick = onLoginClick,
                )
                Spacer(Modifier.height(10.dp))
                SearchBar(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    onSearch = { viewModel.submitSearch(searchInput) },
                    onClear = {
                        searchInput = ""
                        viewModel.clearSearch()
                    },
                )
                Spacer(Modifier.height(10.dp))
                FilterToggleBar(
                    summary = filterSummary(state),
                    activeCount = activeFilterCount(state),
                    expanded = filtersExpanded,
                    onToggle = { filtersExpanded = !filtersExpanded },
                )
                AnimatedVisibility(visible = filtersExpanded) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        CategoryFilterRow(
                            categories = PrizeCategory.entries.toList(),
                            selected = state.selectedCategory,
                            onSelect = viewModel::selectCategory,
                            superSelected = state.superOnly,
                            onSelectSuper = viewModel::selectSuperFilter,
                        )
                        Spacer(Modifier.height(10.dp))
                        CountdownFilterRow(
                            selectedMinutes = state.countdownMinutes,
                            onSelect = viewModel::selectCountdown,
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(12.dp))
            if (state.searchQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = DouyinRed,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "搜索「${state.searchQuery}」的相关福袋直播间",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DouyinRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "退出搜索",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                searchInput = ""
                                viewModel.clearSearch()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("search_exit"),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            SummaryRow(
                roomCount = state.rooms.size,
                ongoingBagCount = state.ongoingBagCount,
                sort = state.sort,
                onSortChange = viewModel::selectSort,
            )
            val hint = state.searchHint
            if (hint != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = hint,
                        fontSize = 11.sp,
                        color = Amber,
                        modifier = Modifier.weight(1f),
                        lineHeight = 15.sp,
                    )
                    TextButton(onClick = onLoginClick) {
                        Text("去登录", color = DouyinRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            val notice = state.retryNotice
            if (notice != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = notice,
                    fontSize = 11.sp,
                    color = if (notice.startsWith("已读取")) Green else DouyinRed,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            when {
                state.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = DouyinRed)
                    }
                }

                state.rooms.isEmpty() -> {
                    EmptyRooms(
                        category = state.selectedCategory,
                        superOnly = state.superOnly,
                        countdownMinutes = state.countdownMinutes,
                        searchQuery = state.searchQuery,
                        onClearFilters = viewModel::clearFilters,
                        onClearSearch = {
                            searchInput = ""
                            viewModel.clearSearch()
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.rooms, key = { it.id }) { room ->
                            RoomCard(
                                room = room,
                                now = now,
                                retrying = room.id in state.retryingRoomIds,
                                onRetryDetail = { viewModel.retryRoomDetail(room.id) },
                                onClick = { onRoomClick(room.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun filterSummary(state: HomeUiState): String = buildList {
    when {
        state.superOnly -> add("超级福袋")
        state.selectedCategory != null -> add(state.selectedCategory.label)
    }
    state.countdownMinutes?.let { add("${it}分钟内开奖") }
}.joinToString(" · ").ifEmpty { "全部分类 · 不限倒计时" }

private fun activeFilterCount(state: HomeUiState): Int {
    var count = 0
    if (state.superOnly || state.selectedCategory != null) count++
    if (state.countdownMinutes != null) count++
    return count
}

/** 可折叠筛选栏：点击展开/收起分类与开奖倒计时筛选 */
@Composable
private fun FilterToggleBar(
    summary: String,
    activeCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceVariant)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("filter_toggle"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.FilterList,
            contentDescription = null,
            tint = DouyinRed,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text("筛选", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Spacer(Modifier.width(8.dp))
        Text(
            text = summary,
            fontSize = 12.sp,
            color = if (activeCount > 0) DouyinRed else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (activeCount > 0) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(DouyinRed),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$activeCount",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = if (expanded) "收起" else "展开",
            fontSize = 12.sp,
            color = TextSecondary,
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "收起筛选" else "展开筛选",
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 列表卡片上的“重新读取福袋明细”按钮 */
@Composable
private fun RetryDetailChip(retrying: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(DouyinRed.copy(alpha = 0.12f))
            .border(1.dp, DouyinRed.copy(alpha = 0.3f), shape)
            .clickable(enabled = !retrying, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (retrying) {
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                color = DouyinRed,
                strokeWidth = 1.5.dp,
            )
            Spacer(Modifier.width(4.dp))
            Text("重新读取中…", fontSize = 11.sp, color = DouyinRed, fontWeight = FontWeight.Medium)
        } else {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                tint = DouyinRed,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text("重新读取", fontSize = 11.sp, color = DouyinRed, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HomeHeader(
    isDemoData: Boolean,
    isLoggedIn: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLoginClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "福袋雷达",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(
                        brush = Brush.linearGradient(listOf(DouyinRed, Color(0xFFFF9BB8))),
                        letterSpacing = 0.5.sp,
                    ),
                )
                if (isDemoData) {
                    Spacer(Modifier.width(8.dp))
                    DemoBadge()
                } else {
                    Spacer(Modifier.width(8.dp))
                    RealBadge()
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = "发现抖音直播间正在进行中的福袋抽奖",
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }
        LoginChip(loggedIn = isLoggedIn, onClick = onLoginClick)
        Spacer(Modifier.width(2.dp))
        IconButton(onClick = onRefresh, enabled = !isRefreshing) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = DouyinRed,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = TextPrimary)
            }
        }
    }
}

/** 圆角搜索框：输入关键词（如“鼠标”）搜索正在福袋抽奖的相关直播间 */
@Composable
private fun SearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceVariant)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = TextTertiary,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "搜索奖品或直播间，如：鼠标",
                    fontSize = 13.sp,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                cursorBrush = SolidColor(DouyinRed),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    onSearch()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input"),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear)
                    .testTag("search_clear"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "清除搜索",
                    tint = TextTertiary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        val enabled = value.isNotBlank()
        Box(
            modifier = Modifier
                .height(30.dp)
                .clip(RoundedCornerShape(50))
                .background(if (enabled) DouyinRed else DouyinRed.copy(alpha = 0.35f))
                .clickable(enabled = enabled) {
                    keyboard?.hide()
                    onSearch()
                }
                .padding(horizontal = 13.dp)
                .testTag("search_submit"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "搜索",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

/** 登录入口：未登录显示“登录”，已登录显示“已登录”（点击可管理登录态） */
@Composable
private fun LoginChip(loggedIn: Boolean, onClick: () -> Unit) {
    val tint = if (loggedIn) Green else DouyinRed
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.3f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (loggedIn) Icons.Rounded.Verified else Icons.Rounded.Person,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = if (loggedIn) "已登录" else "登录",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryRow(
    roomCount: Int,
    ongoingBagCount: Int,
    sort: RoomSort,
    onSortChange: (RoomSort) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text("$roomCount", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = DouyinRed)
            Spacer(Modifier.width(3.dp))
            Text("个直播间 · ", fontSize = 12.sp, color = TextSecondary)
            Text("$ongoingBagCount", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Amber)
            Spacer(Modifier.width(3.dp))
            Text("个福袋进行中", fontSize = 12.sp, color = TextSecondary)
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Surface)
                .border(1.dp, OutlineLight, RoundedCornerShape(50))
                .padding(2.dp),
        ) {
            RoomSort.entries.forEach { mode ->
                val selected = mode == sort
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) DouyinRed.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable { onSortChange(mode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) DouyinRed else TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomCard(
    room: LiveRoom,
    now: Long,
    retrying: Boolean,
    onRetryDetail: () -> Unit,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .border(1.dp, OutlineLight, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            AnchorAvatar(
                name = room.anchorName,
                seed = room.avatarSeed,
                size = 52.dp,
                showLiveBadge = true,
                avatarUrl = room.avatarUrl,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = room.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 21.sp,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = room.anchorName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${formatCount(room.fansCount)}粉丝",
                        fontSize = 11.sp,
                        color = TextTertiary,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(DouyinRed)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${formatCount(room.onlineCount)}人在看",
                        fontSize = 11.sp,
                        color = DouyinRed,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = room.zone,
                        fontSize = 10.sp,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(SurfaceVariant)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = TextTertiary,
                modifier = Modifier
                    .padding(start = 4.dp, top = 16.dp)
                    .size(20.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        ThinDivider(color = OutlineLight)
        Spacer(Modifier.height(10.dp))

        val ongoing = room.luckyBags
            .filter { it.status == BagStatus.ONGOING }
            .sortedBy { if (it.detailAvailable) it.endTimeMillis else Long.MAX_VALUE }
        val ongoingWithDetail = ongoing.filter { it.detailAvailable && it.endTimeMillis > 0 }
        // 明细未读取到时，只要 Feed / 分区 / 进房接口返回了真实开奖时间，也展示开奖倒计时
        val firstTimed = ongoing
            .filter { it.endTimeMillis > now }
            .minByOrNull { it.endTimeMillis }
        if (ongoing.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (ongoing.any { it.isSuper }) {
                    SuperBagBadge()
                }
                if (firstTimed != null) {
                    CountdownPill(remainingMillis = firstTimed.endTimeMillis - now)
                }
                InfoPill(
                    icon = Icons.Rounded.CardGiftcard,
                    text = if (ongoingWithDetail.isEmpty()) "奖品待读取" else "${ongoing.size} 个福袋进行中",
                    tint = Amber,
                )
                if (ongoingWithDetail.isEmpty()) {
                    RetryDetailChip(retrying = retrying, onClick = onRetryDetail)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (ongoingWithDetail.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ongoingWithDetail.take(2).forEach { bag: LuckyBag ->
                        PrizePreviewChip(
                            emoji = if (bag.isSuper) "⚡" else bag.category.emoji,
                            prizeName = bag.prizeName,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (ongoingWithDetail.size > 2) {
                        Text("+${ongoingWithDetail.size - 2}", fontSize = 11.sp, color = TextSecondary)
                    }
                }
            } else {
                Text(
                    text = if (firstTimed != null) {
                        "已读取到开奖倒计时，奖品与参与人数暂未返回"
                    } else {
                        "福袋内容未读取到，重新读取成功后将展示奖品与开奖倒计时"
                    },
                    fontSize = 11.sp,
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            val latest = room.luckyBags.maxByOrNull { it.endTimeMillis }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InfoPill(
                    icon = Icons.Rounded.EmojiEvents,
                    text = "本轮福袋已开奖",
                    tint = TextSecondary,
                )
                if (latest != null) {
                    Text(
                        text = "上期：${latest.prizeName}",
                        fontSize = 11.sp,
                        color = TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRooms(
    category: PrizeCategory?,
    superOnly: Boolean,
    countdownMinutes: Int?,
    searchQuery: String,
    onClearFilters: () -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("🔍", fontSize = 36.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = when {
                countdownMinutes != null -> "暂时没有在 ${countdownMinutes} 分钟内开奖的福袋直播间"
                superOnly -> "暂时没有正在进行的「超级福袋」直播间"
                category != null -> "「${category.label}」分类下暂时没有福袋"
                else -> "暂时没有正在进行的福袋直播间"
            },
            fontSize = 13.sp,
            color = TextSecondary,
        )
        if (searchQuery.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onClearSearch) {
                Text("清除搜索关键词", color = DouyinRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (category != null || superOnly || countdownMinutes != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onClearFilters) {
                Text("清除筛选条件", color = DouyinRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
