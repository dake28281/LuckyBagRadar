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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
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
import com.dake.luckybagradar.ui.theme.GoldenEnd
import com.dake.luckybagradar.ui.theme.GoldenStart
import com.dake.luckybagradar.ui.theme.GoldenTint
import com.dake.luckybagradar.ui.theme.Green
import com.dake.luckybagradar.ui.theme.LiveRed
import com.dake.luckybagradar.ui.theme.OnGold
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
    val focusManager = LocalFocusManager.current
    // 分类与倒计时筛选默认折叠收起，节省列表空间
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    // 搜索框输入内容（提交后才进入搜索模式；使用 TextFieldValue 正确处理中文输入法组合态）
    var searchInput by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    // 驱动卡片上的福袋倒计时刷新
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }

    fun submitSearch() {
        val query = searchInput.text.trim()
        focusManager.clearFocus()
        if (query.isEmpty()) {
            searchInput = TextFieldValue("")
            viewModel.clearSearch()
        } else {
            searchInput = TextFieldValue(query)
            viewModel.submitSearch(query)
        }
    }

    Scaffold(containerColor = Bg) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            HomeTopBar(
                isDemoData = state.isDemoData,
                isLoggedIn = state.isLoggedIn,
                isRefreshing = state.isRefreshing,
                onRefresh = viewModel::refresh,
                onLoginClick = onLoginClick,
            )
            Spacer(Modifier.height(8.dp))
            SearchBar(
                value = searchInput,
                onValueChange = { searchInput = it },
                onSearch = { submitSearch() },
                onClear = {
                    searchInput = TextFieldValue("")
                    focusManager.clearFocus()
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Surface)
                        .padding(vertical = 12.dp),
                ) {
                    CategoryFilterRow(
                        categories = PrizeCategory.entries.toList(),
                        selected = state.selectedCategory,
                        onSelect = viewModel::selectCategory,
                        superSelected = state.superOnly,
                        onSelectSuper = viewModel::selectSuperFilter,
                    )
                    Spacer(Modifier.height(12.dp))
                    CountdownFilterRow(
                        selectedMinutes = state.countdownMinutes,
                        onSelect = viewModel::selectCountdown,
                    )
                }
            }
            val hint = state.searchHint
            if (hint != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 8.dp),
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
                        Text("去登录", color = Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            val notice = state.retryNotice
            if (notice != null) {
                Text(
                    text = notice,
                    fontSize = 11.sp,
                    color = if (notice.startsWith("已读取")) Green else Amber,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            when {
                state.rooms.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (state.searchQuery.isNotBlank()) {
                            item(key = "search-status") {
                                SearchStatusRow(
                                    query = state.searchQuery,
                                    searching = state.isSearching,
                                    onExit = {
                                        searchInput = TextFieldValue("")
                                        viewModel.clearSearch()
                                    },
                                )
                            }
                        }
                        item(key = "hero") {
                            HeroSummaryCard(
                                roomCount = state.rooms.size,
                                ongoingBagCount = state.ongoingBagCount,
                                superCount = state.rooms.sumOf { room ->
                                    room.luckyBags.count { it.status == BagStatus.ONGOING && it.isSuper }
                                },
                                searchQuery = state.searchQuery,
                            )
                        }
                        item(key = "stats") {
                            MiniStatsRow(
                                roomCount = state.rooms.size,
                                ongoingBagCount = state.ongoingBagCount,
                                soonCount = state.rooms.sumOf { room ->
                                    room.luckyBags.count { bag ->
                                        bag.status == BagStatus.ONGOING &&
                                            bag.endTimeMillis > now &&
                                            bag.endTimeMillis - now <= 10 * 60_000L
                                    }
                                },
                                superCount = state.rooms.sumOf { room ->
                                    room.luckyBags.count { it.status == BagStatus.ONGOING && it.isSuper }
                                },
                            )
                        }
                        item(key = "summary") {
                            SummaryRow(
                                roomCount = state.rooms.size,
                                ongoingBagCount = state.ongoingBagCount,
                                sort = state.sort,
                                onSortChange = viewModel::selectSort,
                            )
                        }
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

                state.isSearching -> {
                    SearchingState(query = state.searchQuery, modifier = Modifier.fillMaxSize())
                }

                state.loading -> {
                    LoadingState(modifier = Modifier.fillMaxSize())
                }

                else -> {
                    EmptyRooms(
                        category = state.selectedCategory,
                        superOnly = state.superOnly,
                        countdownMinutes = state.countdownMinutes,
                        searchQuery = state.searchQuery,
                        onClearFilters = viewModel::clearFilters,
                        onClearSearch = {
                            searchInput = TextFieldValue("")
                            viewModel.clearSearch()
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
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

/** 顶部栏：左刷新、居中标题（参考图样式）、右登录入口 */
@Composable
private fun HomeTopBar(
    isDemoData: Boolean,
    isLoggedIn: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLoginClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(horizontal = 14.dp),
    ) {
        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(36.dp)
                .clip(CircleShape)
                .background(Surface),
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Amber,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "刷新",
                    tint = TextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "福袋雷达",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                letterSpacing = 0.3.sp,
            )
            Spacer(Modifier.width(5.dp))
            if (isDemoData) DemoBadge() else RealBadge()
        }
        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            LoginChip(loggedIn = isLoggedIn, onClick = onLoginClick)
        }
    }
}

/** 可折叠筛选栏：白色圆角卡片，点击展开/收起分类与开奖倒计时筛选 */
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
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .testTag("filter_toggle"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.FilterList,
            contentDescription = null,
            tint = Amber,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("筛选", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.width(8.dp))
        Text(
            text = summary,
            fontSize = 12.sp,
            color = if (activeCount > 0) Amber else TextSecondary,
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
                    color = OnGold,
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
            .background(GoldenTint)
            .border(1.dp, DouyinRed.copy(alpha = 0.55f), shape)
            .clickable(enabled = !retrying, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (retrying) {
            CircularProgressIndicator(
                modifier = Modifier.size(11.dp),
                color = Amber,
                strokeWidth = 1.5.dp,
            )
            Spacer(Modifier.width(4.dp))
            Text("重新读取中…", fontSize = 11.sp, color = Amber, fontWeight = FontWeight.Medium)
        } else {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                tint = Amber,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text("重新读取", fontSize = 11.sp, color = Amber, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 圆角搜索框：输入关键词（如“三角洲”“鼠标”）搜索正在福袋抽奖的相关直播间 */
@Composable
private fun SearchBar(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = TextTertiary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(7.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.text.isEmpty()) {
                Text(
                    text = "搜索直播间、游戏或奖品，如：三角洲",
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
                cursorBrush = SolidColor(Amber),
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
        if (value.text.isNotEmpty()) {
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
        val enabled = value.text.isNotBlank()
        Box(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (enabled) Brush.horizontalGradient(listOf(GoldenStart, GoldenEnd))
                    else Brush.horizontalGradient(listOf(DouyinRed.copy(alpha = 0.35f), DouyinRed.copy(alpha = 0.35f)))
                )
                .clickable(enabled = enabled) {
                    keyboard?.hide()
                    onSearch()
                }
                .padding(horizontal = 14.dp)
                .testTag("search_submit"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "搜索",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = OnGold,
            )
        }
    }
}

/** 登录入口：未登录显示“登录”，已登录显示“已登录”（点击可管理登录态） */
@Composable
private fun LoginChip(loggedIn: Boolean, onClick: () -> Unit) {
    val tint = if (loggedIn) Green else Amber
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Surface)
            .border(1.dp, OutlineLight, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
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

/** 搜索状态行：显示当前关键词与“退出搜索” */
@Composable
private fun SearchStatusRow(query: String, searching: Boolean, onExit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GoldenTint)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = Amber,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = if (searching) "正在搜索「$query」的相关福袋直播间" else "搜索「$query」的相关福袋直播间",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Amber,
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
                .clickable(onClick = onExit)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("search_exit"),
        )
    }
}

/** 参考图同款：金色渐变主统计卡片 */
@Composable
private fun HeroSummaryCard(
    roomCount: Int,
    ongoingBagCount: Int,
    superCount: Int,
    searchQuery: String,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(GoldenStart, GoldenEnd))),
    ) {
        // 右侧装饰圆弧，增加层次感
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 26.dp, y = (-34).dp)
                .size(124.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 36.dp, y = 42.dp)
                .size(108.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        )
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = if (searchQuery.isNotBlank()) "「$searchQuery」相关的福袋直播间" else "正在进行福袋的直播间",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = OnGold.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "$roomCount",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = OnGold,
                    lineHeight = 42.sp,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "个",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = OnGold.copy(alpha = 0.72f),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.45f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "$ongoingBagCount 个福袋进行中",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnGold,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$superCount 个超级福袋",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = OnGold.copy(alpha = 0.78f),
                )
            }
        }
    }
}

/** 四宫格小统计卡片 */
@Composable
private fun MiniStatsRow(
    roomCount: Int,
    ongoingBagCount: Int,
    soonCount: Int,
    superCount: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MiniStatCard("直播间", roomCount, "个", Modifier.weight(1f))
        MiniStatCard("福袋进行中", ongoingBagCount, "个", Modifier.weight(1f))
        MiniStatCard("10分钟内开奖", soonCount, "个", Modifier.weight(1f))
        MiniStatCard("超级福袋", superCount, "个", Modifier.weight(1f))
    }
}

@Composable
private fun MiniStatCard(label: String, value: Int, unit: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = TextSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "$value",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                lineHeight = 21.sp,
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = unit,
                fontSize = 9.sp,
                color = TextTertiary,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text("$roomCount", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Amber)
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
                .padding(2.dp),
        ) {
            RoomSort.entries.forEach { mode ->
                val selected = mode == sort
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) GoldenTint else Color.Transparent)
                        .clickable { onSortChange(mode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) Amber else TextSecondary,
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
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .clickable(onClick = onClick)
            .padding(15.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            AnchorAvatar(
                name = room.anchorName,
                seed = room.avatarSeed,
                size = 54.dp,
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
                            .background(LiveRed)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${formatCount(room.onlineCount)}人在看",
                        fontSize = 11.sp,
                        color = Amber,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = room.zone,
                        fontSize = 10.sp,
                        color = TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceVariant)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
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
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = DouyinRed, strokeWidth = 3.dp)
        Spacer(Modifier.height(12.dp))
        Text("正在发现福袋直播间…", fontSize = 12.sp, color = TextSecondary)
    }
}

@Composable
private fun SearchingState(query: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = DouyinRed, strokeWidth = 3.dp)
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (query.isNotBlank()) "正在搜索「$query」的相关福袋直播间…" else "正在搜索…",
            fontSize = 12.sp,
            color = TextSecondary,
        )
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
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(GoldenTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = Amber,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = when {
                searchQuery.isNotBlank() -> "没有找到与「$searchQuery」相关的进行中福袋直播间"
                countdownMinutes != null -> "暂时没有在 $countdownMinutes 分钟内开奖的福袋直播间"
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
                Text("清除搜索关键词", color = Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (category != null || superOnly || countdownMinutes != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onClearFilters) {
                Text("清除筛选条件", color = Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
