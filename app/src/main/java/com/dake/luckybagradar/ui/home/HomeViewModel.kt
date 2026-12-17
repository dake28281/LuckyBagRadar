package com.dake.luckybagradar.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dake.luckybagradar.LuckyBagApp
import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.DouyinSessionStore
import com.dake.luckybagradar.data.LiveRoom
import com.dake.luckybagradar.data.LuckyBag
import com.dake.luckybagradar.data.LuckyBagRepository
import com.dake.luckybagradar.data.PrizeCategory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RoomSort(val label: String) {
    /** 即将开奖优先 */
    SOONEST("即将开奖"),

    /** 在线人气优先 */
    HOTTEST("人气优先"),
}

data class HomeUiState(
    val loading: Boolean = true,
    val rooms: List<LiveRoom> = emptyList(),
    val selectedCategory: PrizeCategory? = null,
    /** 是否只查看超级福袋 */
    val superOnly: Boolean = false,
    /** 开奖倒计时筛选（分钟内），null 表示不限 */
    val countdownMinutes: Int? = null,
    val ongoingBagCount: Int = 0,
    val sort: RoomSort = RoomSort.SOONEST,
    val isRefreshing: Boolean = false,
    val isDemoData: Boolean = true,
    val isLoggedIn: Boolean = false,
    /** 未登录时按分类筛选的提示（登录后可实时搜索抖音对应分类直播间） */
    val searchHint: String? = null,
    /** 正在重新读取福袋明细的直播间 id 集合 */
    val retryingRoomIds: Set<String> = emptySet(),
    /** 重新读取福袋明细后的提示文案（短暂展示） */
    val retryNotice: String? = null,
) {
    /** 是否存在任意筛选条件（用于空状态提供“清除筛选”） */
    val hasActiveFilter: Boolean
        get() = selectedCategory != null || superOnly || countdownMinutes != null
}

private data class HomeFilter(
    val category: PrizeCategory?,
    val superOnly: Boolean,
    val countdownMinutes: Int?,
    val sort: RoomSort,
    val cookie: String,
)

private data class RetryFilterState(
    val filter: HomeFilter,
    val now: Long,
    val retrying: Set<String>,
    val notice: String?,
)

class HomeViewModel(
    private val repository: LuckyBagRepository,
    private val sessionStore: DouyinSessionStore,
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<PrizeCategory?>(null)
    private val superOnly = MutableStateFlow(false)
    private val countdownMinutes = MutableStateFlow<Int?>(null)
    private val sort = MutableStateFlow(RoomSort.SOONEST)
    private val retryingRoomIds = MutableStateFlow<Set<String>>(emptySet())
    private val retryNotice = MutableStateFlow<String?>(null)
    private val nowTick = MutableStateFlow(System.currentTimeMillis())
    private var searchJob: Job? = null

    private val filters = combine(
        selectedCategory,
        superOnly,
        countdownMinutes,
        sort,
        sessionStore.cookie,
    ) { category, superMode, limitMinutes, sortMode, cookie ->
        HomeFilter(category, superMode, limitMinutes, sortMode, cookie)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.rooms,
        repository.isRefreshing,
        repository.isDemoData,
        combine(filters, nowTick, retryingRoomIds, retryNotice) { filter, now, retrying, notice ->
            RetryFilterState(filter, now, retrying, notice)
        },
    ) { rooms, refreshing, demo, combined ->
        val filter = combined.filter
        val now = combined.now
        val retrying = combined.retrying
        val category = filter.category
        val superMode = filter.superOnly
        val limitMillis = filter.countdownMinutes?.let { it * 60_000L }

        fun scopeMatches(bag: LuckyBag): Boolean = when {
            superMode -> bag.isSuper
            category != null -> bag.category == category
            else -> true
        }

        fun countdownMatches(bag: LuckyBag): Boolean =
            limitMillis == null ||
                (bag.endTimeMillis > 0 && bag.endTimeMillis - now <= limitMillis)

        val visible = rooms
            .filter { room ->
                val scopeOk = when {
                    superMode -> room.luckyBags.any { scopeMatches(it) }
                    category != null -> room.hasCategory(category)
                    else -> true
                }
                val countdownOk = limitMillis == null || room.luckyBags.any { bag ->
                    bag.status == BagStatus.ONGOING && countdownMatches(bag)
                }
                scopeOk && countdownOk
            }
            .sortedWith(roomComparator(filter.sort))
        val ongoingBags = visible.sumOf { room ->
            room.luckyBags.count { bag ->
                bag.status == BagStatus.ONGOING && scopeMatches(bag) && countdownMatches(bag)
            }
        }
        val loggedIn = DouyinSessionStore.isLoggedInCookie(filter.cookie)
        HomeUiState(
            loading = rooms.isEmpty(),
            rooms = visible,
            selectedCategory = category,
            superOnly = superMode,
            countdownMinutes = filter.countdownMinutes,
            ongoingBagCount = ongoingBags,
            sort = filter.sort,
            isRefreshing = refreshing,
            isDemoData = demo,
            isLoggedIn = loggedIn,
            searchHint = if (!demo && !loggedIn && (category != null || superMode)) {
                "登录后可实时搜索抖音「${if (superMode) "超级福袋" else category?.label.orEmpty()}」直播间，当前仅筛选已发现结果"
            } else null,
            retryingRoomIds = retrying,
            retryNotice = combined.notice,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        // 每秒跳动，让“开奖倒计时”筛选随剩余时间实时更新
        viewModelScope.launch {
            while (true) {
                delay(1_000)
                nowTick.value = System.currentTimeMillis()
            }
        }
        // 登录成功后若已选中分类/超级福袋，自动按当前分类补一次定向搜索
        viewModelScope.launch {
            sessionStore.cookie.drop(1).collect { cookie ->
                val keyword = currentKeyword()
                if (keyword != null && DouyinSessionStore.isLoggedInCookie(cookie) &&
                    !repository.isDemoData.value
                ) {
                    delay(600)
                    while (repository.isRefreshing.value) delay(300)
                    repository.refresh(keyword)
                }
            }
        }
    }

    /** 选择奖品分类：更新筛选并立即按该分类关键词搜寻相关福袋直播间 */
    fun selectCategory(category: PrizeCategory?) {
        superOnly.value = false
        selectedCategory.value = category
        triggerSearch(currentKeyword())
    }

    /** 选择“超级福袋”：只展示超级福袋，并按“超级福袋”关键词搜寻 */
    fun selectSuperFilter() {
        selectedCategory.value = null
        superOnly.value = true
        triggerSearch(SUPER_KEYWORD)
    }

    /** 选择开奖倒计时筛选项（2/4/6/8/10 分钟内），null 表示不限 */
    fun selectCountdown(minutes: Int?) {
        countdownMinutes.value = minutes
    }

    /** 清空全部分类、超级福袋与倒计时筛选 */
    fun clearFilters() {
        selectedCategory.value = null
        superOnly.value = false
        countdownMinutes.value = null
    }

    fun selectSort(sortMode: RoomSort) {
        sort.value = sortMode
    }

    /** 重新读取指定直播间的福袋明细（刷新后列表即可展示福袋内容与开奖倒计时） */
    fun retryRoomDetail(roomId: String) {
        if (roomId in retryingRoomIds.value) return
        retryingRoomIds.value = retryingRoomIds.value + roomId
        viewModelScope.launch {
            val ok = runCatching { repository.refreshRoomDetail(roomId) }.getOrDefault(false)
            retryingRoomIds.value = retryingRoomIds.value - roomId
            val notice = if (ok) "已重新读取福袋内容，列表已更新" else "仍未读取到福袋内容，请确认网络或登录态后重试"
            retryNotice.value = notice
            launch {
                delay(3500)
                if (retryNotice.value == notice) retryNotice.value = null
            }
        }
    }

    fun refresh() {
        val keyword = if (DouyinSessionStore.isLoggedInCookie(sessionStore.cookie.value)) currentKeyword() else null
        searchJob?.cancel()
        searchJob = viewModelScope.launch { repository.refresh(keyword) }
    }

    private fun currentKeyword(): String? = when {
        superOnly.value -> SUPER_KEYWORD
        selectedCategory.value != null -> selectedCategory.value?.searchKeyword
        else -> null
    }

    /** 切换分类后重新搜索；真实数据仅在已登录时发起关键词搜索，未登录仅做本地筛选 */
    private fun triggerSearch(keyword: String?) {
        if (keyword == null) return
        if (repository.isDemoData.value) return
        val loggedIn = DouyinSessionStore.isLoggedInCookie(sessionStore.cookie.value)
        if (!loggedIn) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            repository.refresh(keyword)
        }
    }

    private fun roomComparator(sortMode: RoomSort): Comparator<LiveRoom> {
        // 仍有福袋进行中的直播间排在前面（含仅捕获到福袋信号、明细未知的房间）
        val ongoingFirst = compareBy<LiveRoom> { if (it.ongoingBags.isEmpty()) 1 else 0 }
        return when (sortMode) {
            RoomSort.SOONEST -> ongoingFirst
                .thenBy { it.nextBagEndMillis ?: Long.MAX_VALUE }
                .thenByDescending { it.onlineCount }

            RoomSort.HOTTEST -> ongoingFirst.thenByDescending { it.onlineCount }
        }
    }

    companion object {
        const val SUPER_KEYWORD = "超级福袋"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LuckyBagApp
                HomeViewModel(app.container.repository, app.container.sessionStore)
            }
        }
    }
}
