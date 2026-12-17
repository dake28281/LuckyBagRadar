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
import com.dake.luckybagradar.data.LuckyBagRepository
import com.dake.luckybagradar.data.PrizeCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    val ongoingBagCount: Int = 0,
    val sort: RoomSort = RoomSort.SOONEST,
    val isRefreshing: Boolean = false,
    val isDemoData: Boolean = true,
    val isLoggedIn: Boolean = false,
)

class HomeViewModel(
    private val repository: LuckyBagRepository,
    private val sessionStore: DouyinSessionStore,
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<PrizeCategory?>(null)
    private val sort = MutableStateFlow(RoomSort.SOONEST)

    private val filters = combine(selectedCategory, sort, sessionStore.cookie) { category, sortMode, cookie ->
        Triple(category, sortMode, cookie)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.rooms,
        repository.isRefreshing,
        repository.isDemoData,
        filters,
    ) { rooms, refreshing, demo, filter ->
        val (category, sortMode, cookie) = filter
        val visible = rooms
            .filter { room -> category == null || room.hasCategory(category) }
            .sortedWith(roomComparator(sortMode))
        val ongoingBags = visible.sumOf { room ->
            room.luckyBags.count { bag ->
                bag.status == BagStatus.ONGOING && (category == null || bag.category == category)
            }
        }
        HomeUiState(
            loading = rooms.isEmpty(),
            rooms = visible,
            selectedCategory = category,
            ongoingBagCount = ongoingBags,
            sort = sortMode,
            isRefreshing = refreshing,
            isDemoData = demo,
            isLoggedIn = DouyinSessionStore.isLoggedInCookie(cookie),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectCategory(category: PrizeCategory?) {
        selectedCategory.value = category
    }

    fun selectSort(sortMode: RoomSort) {
        sort.value = sortMode
    }

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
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
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LuckyBagApp
                HomeViewModel(app.container.repository, app.container.sessionStore)
            }
        }
    }
}
