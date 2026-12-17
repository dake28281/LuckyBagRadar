package com.dake.luckybagradar.ui.detail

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dake.luckybagradar.LuckyBagApp
import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.ChatEvidence
import com.dake.luckybagradar.data.DouyinSessionStore
import com.dake.luckybagradar.data.LiveRoom
import com.dake.luckybagradar.data.LuckyBag
import com.dake.luckybagradar.data.PrizeCategory
import com.dake.luckybagradar.data.Winner
import com.dake.luckybagradar.ui.components.AnchorAvatar
import com.dake.luckybagradar.ui.components.CategoryFilterRow
import com.dake.luckybagradar.ui.components.ChatEvidencePanel
import com.dake.luckybagradar.ui.components.DemoBadge
import com.dake.luckybagradar.ui.components.GradientButton
import com.dake.luckybagradar.ui.components.MiniAvatar
import com.dake.luckybagradar.ui.components.PrizeBadge
import com.dake.luckybagradar.ui.components.RealBadge
import com.dake.luckybagradar.ui.components.SuperBagBadge
import com.dake.luckybagradar.ui.components.ThinDivider
import com.dake.luckybagradar.ui.theme.Amber
import com.dake.luckybagradar.ui.theme.AmberSoft
import com.dake.luckybagradar.ui.theme.Bg
import com.dake.luckybagradar.ui.theme.DouyinCyan
import com.dake.luckybagradar.ui.theme.DouyinRed
import com.dake.luckybagradar.ui.theme.Outline
import com.dake.luckybagradar.ui.theme.OutlineLight
import com.dake.luckybagradar.ui.theme.Surface
import com.dake.luckybagradar.ui.theme.SurfaceHigh
import com.dake.luckybagradar.ui.theme.SurfaceVariant
import com.dake.luckybagradar.ui.theme.TextPrimary
import com.dake.luckybagradar.ui.theme.TextSecondary
import com.dake.luckybagradar.ui.theme.TextTertiary
import com.dake.luckybagradar.util.DouyinNavigator
import com.dake.luckybagradar.util.formatCount
import com.dake.luckybagradar.util.formatCountdown
import com.dake.luckybagradar.util.formatInt
import com.dake.luckybagradar.util.formatOdds
import com.dake.luckybagradar.util.formatTimeOfDay
import com.dake.luckybagradar.util.maskNickname
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(
    roomId: String,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as LuckyBagApp
    val viewModel: DetailViewModel = viewModel(
        key = "detail-$roomId",
        factory = remember(roomId) { DetailViewModel.factory(app.container.repository, roomId) },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cookie by app.container.sessionStore.cookie.collectAsStateWithLifecycle()
    val isLoggedIn = DouyinSessionStore.isLoggedInCookie(cookie)
    // 250ms 刷新一次，保证倒计时平滑跳动
    val now by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(250)
            value = System.currentTimeMillis()
        }
    }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var retryingDetail by remember { mutableStateOf(false) }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun retryBagDetail() {
        if (retryingDetail) return
        retryingDetail = true
        scope.launch {
            val ok = runCatching { viewModel.retryRoomDetail() }.getOrDefault(false)
            retryingDetail = false
            showMessage(
                when {
                    ok -> "已重新读取福袋内容"
                    isLoggedIn -> "仍未读取到福袋内容，请稍后重试"
                    else -> "仍未读取到福袋内容，可登录抖音或进入直播间查看"
                }
            )
        }
    }

    // 已登录且福袋内容未读取到时：进入详情页 / 登录后自动重新读取一次
    val unknownDetail = state.room?.let { room ->
        room.ongoingBags.isNotEmpty() && room.ongoingBags.all { !it.detailAvailable }
    } == true
    LaunchedEffect(roomId, isLoggedIn, unknownDetail, state.isDemoData) {
        if (isLoggedIn && unknownDetail && !state.isDemoData) {
            retryingDetail = true
            runCatching { viewModel.retryRoomDetail() }
            retryingDetail = false
        }
    }

    val onEnterRoom: () -> Unit = enter@{
        val room = state.room ?: return@enter
        when (DouyinNavigator.openLiveRoom(context, room)) {
            DouyinNavigator.Result.OPENED_APP ->
                showMessage(if (state.isDemoData) "演示模式：已跳转抖音 APP（示例房间号）" else "已跳转抖音 APP 观看直播间")

            DouyinNavigator.Result.OPENED_WEB ->
                showMessage(if (state.isDemoData) "演示模式：未安装抖音，已用浏览器打开网页版" else "未安装抖音，已用浏览器打开直播间网页版")

            DouyinNavigator.Result.FAILED -> {
                DouyinNavigator.copyLink(context, room)
                showMessage("未找到可打开链接的应用，已复制直播间链接")
            }
        }
    }

    Scaffold(
        containerColor = Bg,
        topBar = { DetailTopBar(isDemoData = state.isDemoData, onBack = onBack) },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Color(0xFF2B2D33),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
    ) { padding ->
        val room = state.room
        if (room == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                if (state.loaded) {
                    Text("直播间不存在或已下架", color = TextSecondary, fontSize = 14.sp)
                } else {
                    CircularProgressIndicator(color = DouyinRed)
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                RoomHeader(
                    room = room,
                    isDemoData = state.isDemoData,
                    onEnter = onEnterRoom,
                    onCopy = {
                        DouyinNavigator.copyLink(context, room)
                        showMessage("直播间链接已复制到剪贴板")
                    },
                )
            }

            // 4. 福袋奖品分类筛选
            item(key = "filter") {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.FilterList,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "按福袋奖品分类筛选",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    CategoryFilterRow(
                        categories = state.categories,
                        selected = state.selectedCategory,
                        onSelect = viewModel::selectCategory,
                    )
                }
            }

            item(key = "list-title") {
                BagListHeader(
                    selectedCategory = state.selectedCategory,
                    ongoingCount = state.ongoingCount,
                    drawnCount = state.drawnCount,
                )
            }

            if (state.bags.isEmpty()) {
                item(key = "empty") {
                    EmptyBags(
                        category = state.selectedCategory,
                        onShowAll = { viewModel.selectCategory(null) },
                    )
                }
            } else {
                items(state.bags, key = { it.id }) { bag ->
                    BagCard(
                        bag = bag,
                        now = now,
                        onEnter = onEnterRoom,
                        isLoggedIn = isLoggedIn,
                        retryingDetail = retryingDetail,
                        onLogin = onOpenLogin,
                        onRetryDetail = ::retryBagDetail,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTopBar(isDemoData: Boolean, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .statusBarsPadding()
            .height(52.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = TextPrimary,
            )
        }
        Text(
            text = "直播间详情",
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        Spacer(Modifier.weight(1f))
        if (isDemoData) {
            DemoBadge(modifier = Modifier.padding(end = 12.dp))
        } else {
            RealBadge(modifier = Modifier.padding(end = 12.dp))
        }
    }
}

@Composable
private fun RoomHeader(
    room: LiveRoom,
    isDemoData: Boolean,
    onEnter: () -> Unit,
    onCopy: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFEEF3), Surface)))
            .border(1.dp, Color(0xFFF6DCE4), shape)
            .padding(16.dp),
    ) {
        // 头像 + 昵称 + 分区
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnchorAvatar(
                name = room.anchorName,
                seed = room.avatarSeed,
                size = 64.dp,
                showLiveBadge = true,
                avatarUrl = room.avatarUrl,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = room.anchorName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Rounded.Verified,
                        contentDescription = "已认证",
                        tint = DouyinCyan,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "抖音号：${room.anchorId}",
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
            }
            Text(
                text = room.zone,
                fontSize = 11.sp,
                color = DouyinRed,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(DouyinRed.copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = room.title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            lineHeight = 24.sp,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            room.tags.take(3).forEach { tag -> TagPill("#$tag") }
        }

        Spacer(Modifier.height(14.dp))
        // 粉丝数 / 在线人数 / 进行中福袋
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF6F7F8))
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCell(
                value = formatCount(room.fansCount),
                label = "粉丝数",
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            StatCell(
                value = formatCount(room.onlineCount),
                label = "在线人数",
                valueColor = DouyinRed,
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            StatCell(
                value = "${room.ongoingBags.size}",
                label = "福袋进行中",
                valueColor = Amber,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientButton(
                text = "进入直播间观看",
                icon = Icons.Rounded.PlayArrow,
                onClick = onEnter,
                modifier = Modifier.weight(1f),
                height = 48.dp,
            )
            Spacer(Modifier.width(10.dp))
            CopyLinkButton(onClick = onCopy)
        }
        if (isDemoData) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "演示模式：房间号为示例数据；点击「进入直播间观看」将直接跳转抖音 APP",
                fontSize = 10.sp,
                color = TextTertiary,
                lineHeight = 14.sp,
            )
        } else {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "点击「进入直播间观看」将直接跳转抖音 APP；数据来源：抖音直播网页端实时抓取，福袋详情以直播间内公布为准",
                fontSize = 10.sp,
                color = TextTertiary,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun TagPill(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(SurfaceVariant)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun StatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = TextSecondary)
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(26.dp)
            .background(Outline)
    )
}

@Composable
private fun CopyLinkButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(SurfaceVariant)
            .border(1.dp, Outline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.ContentCopy,
            contentDescription = "复制直播间链接",
            tint = TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun BagListHeader(
    selectedCategory: PrizeCategory?,
    ongoingCount: Int,
    drawnCount: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(DouyinRed)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = if (selectedCategory == null) "全部福袋" else "${selectedCategory.label}福袋",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "进行中 $ongoingCount · 已开奖 $drawnCount",
            fontSize = 11.sp,
            color = TextSecondary,
        )
    }
}

@Composable
private fun BagCard(
    bag: LuckyBag,
    now: Long,
    onEnter: () -> Unit,
    isLoggedIn: Boolean,
    retryingDetail: Boolean,
    onLogin: () -> Unit,
    onRetryDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(bag.category.accent)
    val ongoing = bag.status == BagStatus.ONGOING
    val remaining = bag.endTimeMillis - now
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface)
            .border(1.dp, if (ongoing) accent.copy(alpha = 0.34f) else Outline, shape)
            .padding(14.dp),
    ) {
        // 头部：奖品 + 状态
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrizeBadge(bag.category)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = bag.prizeName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                if (bag.detailAvailable) {
                    Text(
                        text = "${bag.category.label} · 共${bag.totalCount}份",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${bag.condition.label} · ${bag.prizeDesc}",
                        fontSize = 11.sp,
                        color = TextTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "福袋内容未读取到，可点击下方按钮重新读取",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (bag.isSuper) {
                SuperBagBadge(compact = true)
                Spacer(Modifier.width(6.dp))
            }
            StatusBadge(ongoing = ongoing)
        }

        Spacer(Modifier.height(12.dp))
        if (!bag.detailAvailable) {
            UnknownDetailPanel(
                chatEvidence = bag.chatEvidence,
                isLoggedIn = isLoggedIn,
                retrying = retryingDetail,
                onLogin = onLogin,
                onRetry = onRetryDetail,
            )
        } else {
            if (ongoing) {
                OngoingPanel(bag = bag, remaining = remaining)
            } else {
                DrawnPanel(bag = bag)
            }
            if (bag.chatEvidence.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                ChatEvidencePanel(
                    evidence = bag.chatEvidence,
                    title = if (bag.chatEvidence.any { it.isCondition }) {
                        "福袋内容依据 · 直播间弹幕"
                    } else {
                        "直播间近期弹幕"
                    },
                )
            }

            Spacer(Modifier.height(12.dp))
            ThinDivider()
            Spacer(Modifier.height(10.dp))
            WinnersSection(bag = bag)
        }

        if (ongoing) {
            Spacer(Modifier.height(12.dp))
            GradientButton(
                text = "去直播间参与抽奖",
                icon = Icons.Rounded.CardGiftcard,
                onClick = onEnter,
                modifier = Modifier.fillMaxWidth(),
                height = 42.dp,
            )
        }
    }
}

/** 真实福袋信号在网页端未返回明细时的说明面板（不展示伪造数字，提供弹幕依据与重新读取） */
@Composable
private fun UnknownDetailPanel(
    chatEvidence: List<ChatEvidence>,
    isLoggedIn: Boolean,
    retrying: Boolean,
    onLogin: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariant)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = TextTertiary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (chatEvidence.isNotEmpty()) {
                    "福袋明细未读取到，已从直播间弹幕读取到福袋参与条件/内容作为依据；可点击下方「重新读取福袋内容」再次尝试读取奖品、倒计时与参与人数。"
                } else if (isLoggedIn) {
                    "福袋内容未读取到：抖音网页端暂未返回奖品、倒计时与参与人数（可能受平台风控或数据延迟），可点击下方「重新读取福袋内容」再次尝试，或进入直播间查看。"
                } else {
                    "福袋内容未读取到：该直播间正在发放福袋，登录抖音后可重新读取奖品、倒计时与参与人数。"
                },
                fontSize = 12.sp,
                color = TextSecondary,
                lineHeight = 18.sp,
            )
        }
        if (chatEvidence.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ChatEvidencePanel(
                evidence = chatEvidence,
                title = if (chatEvidence.any { it.isCondition }) {
                    "福袋内容依据 · 直播间弹幕"
                } else {
                    "直播间近期弹幕"
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        if (!isLoggedIn) {
            GradientButton(
                text = "登录抖音查看福袋明细",
                icon = Icons.Rounded.CardGiftcard,
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth(),
                height = 38.dp,
            )
            Spacer(Modifier.height(8.dp))
        }
        RetryDetailButton(retrying = retrying, onClick = onRetry)
    }
}

@Composable
private fun RetryDetailButton(retrying: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(shape)
            .background(Surface)
            .border(1.dp, DouyinRed.copy(alpha = 0.4f), shape)
            .clickable(enabled = !retrying, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (retrying) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = DouyinRed,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(6.dp))
            Text("正在重新读取…", fontSize = 13.sp, color = DouyinRed, fontWeight = FontWeight.Bold)
        } else {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                tint = DouyinRed,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("重新读取福袋内容", fontSize = 13.sp, color = DouyinRed, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusBadge(ongoing: Boolean) {
    val bg = if (ongoing) DouyinRed.copy(alpha = 0.16f) else SurfaceVariant
    val fg = if (ongoing) DouyinRed else TextSecondary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ongoing) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = if (ongoing) "进行中" else "已开奖",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
        )
    }
}

/** 5. 福袋倒计时 + 7/9. 当前参与人数 + 中奖率 */
@Composable
private fun OngoingPanel(bag: LuckyBag, remaining: Long) {
    val countdownColor = when {
        remaining <= 0 -> TextSecondary
        remaining <= 60_000 -> DouyinRed
        else -> AmberSoft
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariant)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("距开奖剩余", fontSize = 11.sp, color = TextSecondary)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = formatCountdown(remaining),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = countdownColor,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("当前参与人数", fontSize = 11.sp, color = TextSecondary)
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatInt(bag.participants),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = " 人",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ThinDivider(color = Outline)
        Spacer(Modifier.height(8.dp))
        val odds = (bag.totalCount * 100.0 / bag.participants.coerceAtLeast(1)).coerceIn(0.0, 100.0)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("中奖率约 ${formatOdds(odds)}%", fontSize = 11.sp, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            Text("共抽取 ${bag.totalCount} 人", fontSize = 11.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun DrawnPanel(bag: LuckyBag) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceVariant)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("开奖时间", fontSize = 11.sp, color = TextSecondary)
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatTimeOfDay(bag.endTimeMillis),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
            )
        }
        Column(Modifier.weight(1f)) {
            Text("参与人数", fontSize = 11.sp, color = TextSecondary)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${formatInt(bag.participants)} 人",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("奖品份数", fontSize = 11.sp, color = TextSecondary)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${bag.totalCount} 份",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Amber,
            )
        }
    }
}

/** 8. 福袋中奖名单 */
@Composable
private fun WinnersSection(bag: LuckyBag) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.EmojiEvents,
            contentDescription = null,
            tint = Amber,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "中奖名单",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (bag.status == BagStatus.DRAWN) "${bag.winners.size} 位幸运用户" else "开奖后公布",
            fontSize = 11.sp,
            color = TextSecondary,
        )
    }
    Spacer(Modifier.height(8.dp))
    when {
        bag.status == BagStatus.DRAWN && bag.winners.isNotEmpty() -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bag.winners.forEach { winner -> WinnerRow(winner = winner) }
            }
        }

        bag.status == BagStatus.ONGOING -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = TextTertiary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "开奖后在此公布中奖名单，将从 ${formatInt(bag.participants)} 名参与者中抽取 ${bag.totalCount} 人",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    lineHeight = 16.sp,
                )
            }
        }

        else -> {
            Text(
                text = if (bag.status == BagStatus.DRAWN) "中奖名单以抖音直播间内公布为准" else "暂无中奖名单",
                fontSize = 12.sp,
                color = TextTertiary,
            )
        }
    }
}

@Composable
private fun WinnerRow(winner: Winner) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceVariant)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniAvatar(name = winner.nickname, seed = winner.nickname.hashCode())
        Spacer(Modifier.width(9.dp))
        Text(
            text = maskNickname(winner.nickname),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "🎁 ${winner.prizeName}",
            fontSize = 11.sp,
            color = Amber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp),
        )
    }
}

@Composable
private fun EmptyBags(category: PrizeCategory?, onShowAll: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🎁", fontSize = 34.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (category == null) "这个直播间暂时没有福袋" else "「${category.label}」分类下暂时没有福袋",
            fontSize = 13.sp,
            color = TextSecondary,
        )
        if (category != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onShowAll) {
                Text(
                    text = "查看全部福袋",
                    color = DouyinRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
