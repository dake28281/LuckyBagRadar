package com.dake.luckybagradar.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlin.random.Random

/**
 * 福袋数据仓库：负责拉取直播间数据，并驱动"现场感"模拟：
 * - 每秒为进行中的福袋增加少量参与人数；
 * - 倒计时归零时自动将该福袋置为已开奖，并生成中奖名单。
 */
class LuckyBagRepository(
    private val remoteSource: LiveRoomDataSource,
    private val fallbackSource: LiveRoomDataSource = MockLiveRoomDataSource(),
    private val scope: CoroutineScope,
    /** remoteSource 本身是否为演示数据源（用于界面上的“演示数据”标记） */
    private val remoteIsDemo: Boolean = false,
    private val random: Random = Random.Default,
) {
    private val _rooms = MutableStateFlow<List<LiveRoom>>(emptyList())
    val rooms: StateFlow<List<LiveRoom>> = _rooms.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** 当前展示的是否为内置演示数据（正式数据源不可用时自动回退） */
    private val _isDemoData = MutableStateFlow(true)
    val isDemoData: StateFlow<Boolean> = _isDemoData.asStateFlow()

    private val refreshMutex = Mutex()
    private var tickerJob: Job? = null

    /** 启动：首次拉取 + 开启每秒心跳 */
    fun start() {
        scope.launch { refresh() }
        if (tickerJob?.isActive != true) {
            tickerJob = scope.launch {
                while (currentCoroutineContext().isActive) {
                    delay(TICK_MS)
                    tick()
                }
            }
        }
    }

    /** 停止每秒心跳（测试时可调用） */
    fun stop() {
        tickerJob?.cancel()
        tickerJob = null
    }

    suspend fun refresh() {
        if (!refreshMutex.tryLock()) return
        try {
            _isRefreshing.value = true
            val remote = runCatching { remoteSource.fetchRooms() }.getOrNull()
            if (!remote.isNullOrEmpty()) {
                _isDemoData.value = remoteIsDemo
                _rooms.value = remote
            } else {
                // 正式数据源未配置/不可用：回退到演示数据，保证界面始终可用
                _isDemoData.value = true
                _rooms.value = fallbackSource.fetchRooms()
            }
        } finally {
            _isRefreshing.value = false
            refreshMutex.unlock()
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        var anyChanged = false
        val updated = _rooms.value.map { room ->
            var roomChanged = false
            val bags = room.luckyBags.map { bag ->
                if (bag.status != BagStatus.ONGOING) return@map bag
                when {
                    now >= bag.endTimeMillis -> {
                        roomChanged = true
                        bag.copy(status = BagStatus.DRAWN, winners = WinnerFactory.pick(bag))
                    }

                    else -> {
                        val inc = random.nextInt(0, 4)
                        if (inc > 0 && bag.participants < MAX_PARTICIPANTS) {
                            roomChanged = true
                            bag.copy(participants = (bag.participants + inc).coerceAtMost(MAX_PARTICIPANTS))
                        } else {
                            bag
                        }
                    }
                }
            }
            if (roomChanged) {
                anyChanged = true
                room.copy(luckyBags = bags)
            } else {
                room
            }
        }
        if (anyChanged) _rooms.value = updated
    }

    companion object {
        private const val TICK_MS = 1_000L
        private const val MAX_PARTICIPANTS = 99_999
    }
}
