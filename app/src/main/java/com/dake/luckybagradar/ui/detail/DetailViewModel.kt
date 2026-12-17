package com.dake.luckybagradar.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.LiveRoom
import com.dake.luckybagradar.data.LuckyBag
import com.dake.luckybagradar.data.LuckyBagRepository
import com.dake.luckybagradar.data.PrizeCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DetailUiState(
    /** 仓库数据是否已完成首次加载（用于区分“加载中”与“直播间不存在”） */
    val loaded: Boolean = false,
    val room: LiveRoom? = null,
    val isDemoData: Boolean = true,
    /** 该直播间福袋涉及的奖品分类 */
    val categories: List<PrizeCategory> = emptyList(),
    val selectedCategory: PrizeCategory? = null,
    /** 按分类过滤后的福袋，进行中在前、已开奖在后 */
    val bags: List<LuckyBag> = emptyList(),
    val ongoingCount: Int = 0,
    val drawnCount: Int = 0,
)

class DetailViewModel(
    private val repository: LuckyBagRepository,
    private val roomId: String,
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<PrizeCategory?>(null)

    val uiState: StateFlow<DetailUiState> = combine(
        repository.rooms,
        repository.isDemoData,
        selectedCategory,
    ) { rooms, isDemo, category ->
        val room = rooms.firstOrNull { it.id == roomId }
            ?: return@combine DetailUiState(loaded = rooms.isNotEmpty(), isDemoData = isDemo)

        val categories = room.luckyBags
            .map { it.category }
            .distinct()
            .sortedBy { it.ordinal }
        // 若当前选中的分类在该直播间不存在，则自动回到“全部”
        val effectiveCategory = category?.takeIf { it in categories }
        val bags = room.luckyBags
            .filter { effectiveCategory == null || it.category == effectiveCategory }
            .sortedWith(
                compareBy<LuckyBag> { it.status != BagStatus.ONGOING }
                    .thenBy { it.endTimeMillis }
            )

        DetailUiState(
            loaded = true,
            room = room,
            isDemoData = isDemo,
            categories = categories,
            selectedCategory = effectiveCategory,
            bags = bags,
            ongoingCount = bags.count { it.status == BagStatus.ONGOING },
            drawnCount = bags.count { it.status == BagStatus.DRAWN },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    fun selectCategory(category: PrizeCategory?) {
        selectedCategory.value = category
    }

    /** 强制重新读取当前直播间的福袋明细；返回是否成功读取到 */
    suspend fun retryRoomDetail(): Boolean = repository.refreshRoomDetail(roomId)

    companion object {
        fun factory(repository: LuckyBagRepository, roomId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { DetailViewModel(repository, roomId) }
            }
    }
}
