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
    /** 当前生效的搜索关键词（空表示未搜索） */
    val searchQuery: String = "",
    /** 是否正在执行关键词搜索 */
    val isSearching: Boolean = false,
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

private data class RepoFlags(
    val refreshing: Boolean,
    val demo: Boolean,
    val searching: Boolean,
    val loaded: Boolean,
)

private data class RetryFilterState(
    val filter: HomeFilter,
    val now: Long,
    val retrying: Set<String>,
    val notice: String?,
    val searchQuery: String,
)

class HomeViewModel(
    private val repository: LuckyBagRepository,
    private val sessionStore: DouyinSessionStore,
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<PrizeCategory?>(null)
    private val superOnly = MutableStateFlow(false)
    private val countdownMinutes = MutableStateFlow<Int?>(null)
    private val searchQuery = MutableStateFlow("")
    private val repoFlags = combine(
        repository.isRefreshing,
        repository.isDemoData,
        repository.isSearching,
        repository.hasLoaded,
    ) { refreshing, demo, searching, loaded ->
        RepoFlags(refreshing, demo, searching, loaded)
    }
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
        repoFlags,
        combine(filters, nowTick, retryingRoomIds, retryNotice, searchQuery) { filter, now, retrying, notice, query ->
            RetryFilterState(filter, now, retrying, notice, query)
        },
    ) { rooms, flags, combined ->
        val filter = combined.filter
        val now = combined.now
        val retrying = combined.retrying
        val category = filter.category
        val superMode = filter.superOnly
        val query = combined.searchQuery
        val refreshing = flags.refreshing
        val demo = flags.demo
        val searching = flags.searching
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
            loading = !flags.loaded,
            rooms = visible,
            selectedCategory = category,
            superOnly = superMode,
            searchQuery = query,
            isSearching = searching,
            countdownMinutes = filter.countdownMinutes,
            ongoingBagCount = ongoingBags,
            sort = filter.sort,
            isRefreshing = refreshing,
            isDemoData = demo,
            isLoggedIn = loggedIn,
            searchHint = when {
                !demo && !loggedIn && query.isNotBlank() && visible.isEmpty() && !searching ->
                    "未登录时仅能搜索直播分区与已发现房间，登录后可搜索抖音全站「$query」直播间"

                !demo && !loggedIn && (category != null || superMode) ->
                    "登录后可实时搜索抖音「${if (superMode) "超级福袋" else category?.label.orEmpty()}」直播间，当前仅筛选已发现结果"

                else -> null
            },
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
        // 登录成功后：若处于搜索模式则立即重跑关键词搜索；否则若已选中分类/超级福袋，补一次定向搜索
        viewModelScope.launch {
            sessionStore.cookie.drop(1).collect { cookie ->
                if (!DouyinSessionStore.isLoggedInCookie(cookie) || repository.isDemoData.value) {
                    return@collect
                }
                val query = searchQuery.value
                val keyword = if (query.isBlank()) currentKeyword() else null
                if (query.isBlank() && keyword == null) return@collect
                delay(600)
                while (repository.isRefreshing.value) delay(300)
                if (query.isNotBlank() && query == searchQuery.value) {
                    repository.search(query)
                } else if (keyword != null) {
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

    /** 提交关键词搜索：搜索相关且正在福袋抽奖的直播间（如“鼠标”） */
    fun submitSearch(raw: String) {
        val query = raw.trim()
        if (query.isEmpty()) {
            clearSearch()
            return
        }
        // 搜索时清掉分类/超级福袋条件，避免与关键词叠加导致结果为空；倒计时筛选保留
        selectedCategory.value = null
        superOnly.value = false
        searchQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch { repository.search(query) }
    }

    /** 退出搜索模式，恢复正常福袋列表 */
    fun clearSearch() {
        if (searchQuery.value.isEmpty()) return
        searchQuery.value = ""
        searchJob?.cancel()
        searchJob = viewModelScope.launch { repository.clearSearch() }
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
        val keyword = if (searchQuery.value.isBlank() &&
            DouyinSessionStore.isLoggedInCookie(sessionStore.cookie.value)
        ) {
            currentKeyword()
        } else null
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
        // 搜索模式下类别筛选只做本地过滤，不覆盖当前关键词搜索结果
        if (searchQuery.value.isNotBlank()) return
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
