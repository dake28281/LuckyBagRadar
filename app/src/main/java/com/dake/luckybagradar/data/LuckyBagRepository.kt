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
import kotlinx.coroutines.sync.withLock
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

    /** 是否正在执行关键词搜索（用于界面展示“搜索中”反馈） */
    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    /** 是否已完成至少一次加载（区分“首次加载中”与“加载完成但结果为空”） */
    private val _hasLoaded = MutableStateFlow(false)
    val hasLoaded: StateFlow<Boolean> = _hasLoaded.asStateFlow()

    private val refreshMutex = Mutex()
    /** 搜索与普通刷新互不阻塞：搜索有自己的互斥锁，避免排队等长轮询而“无反应” */
    private val searchMutex = Mutex()
    private var tickerJob: Job? = null
    private var pollJob: Job? = null
    private var resumeJob: Job? = null
    private var hasLoadedRemote = false

    /** App 是否处于前台：切到后台暂停定时轮询，减少无谓请求与平台风控风险 */
    @Volatile
    private var foreground = true

    /** 当前生效的搜索关键词；非空时刷新与轮询都只返回该关键词的搜索结果 */
    @Volatile
    private var activeSearchKeyword: String? = null

    /** 最近一次成功应用的搜索关键词（用于区分旧关键词结果） */
    @Volatile
    private var lastAppliedSearch: String? = null

    /** 启动：首次拉取 + 开启每秒心跳（真实数据模式下另开定时轮询） */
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
        if (!remoteIsDemo && pollJob?.isActive != true) {
            pollJob = scope.launch {
                while (currentCoroutineContext().isActive) {
                    delay(POLL_MS)
                    if (!foreground) continue
                    val searchKw = activeSearchKeyword
                    if (searchKw != null) search(searchKw, silent = true) else refresh()
                }
            }
        }
    }

    /**
     * 通知前后台切换：切到后台后定时轮询只等待、不再发起网络请求；
     * 回到前台立即刷新一次（带短暂防抖，避免 Activity 重建时重复请求）并恢复轮询。
     */
    fun onForegroundChanged(isForeground: Boolean) {
        if (foreground == isForeground) return
        foreground = isForeground
        resumeJob?.cancel()
        resumeJob = null
        if (isForeground) {
            resumeJob = scope.launch {
                delay(FOREGROUND_REFRESH_DEBOUNCE_MS)
                if (foreground) refresh()
            }
        }
    }

    /** 停止心跳与轮询（测试时可调用） */
    fun stop() {
        tickerJob?.cancel()
        tickerJob = null
        pollJob?.cancel()
        pollJob = null
        resumeJob?.cancel()
        resumeJob = null
    }

    /**
     * 刷新直播间数据。
     * 若当前处于搜索模式（[search] 已设置关键词），则静默重跑当前关键词搜索；
     * 否则按常规发现流程拉取，并在 [keyword] 非空时附带定向搜索（切换分类/超级福袋）。
     */
    suspend fun refresh(keyword: String? = null) {
        val searchKw = activeSearchKeyword
        if (searchKw != null) {
            search(searchKw, silent = true)
            return
        }
        if (!refreshMutex.tryLock()) return
        try {
            _isRefreshing.value = true
            try {
                doRefresh(keyword)
            } finally {
                _isRefreshing.value = false
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    /**
     * 按关键词搜索正在发福袋的直播间（如“三角洲”“鼠标”），进入搜索模式：
     * 列表只展示该关键词的结果，后台轮询与手动刷新都会保持该关键词。
     * 搜索立即清空旧列表并展示搜索中状态，不等待正在进行的普通刷新。
     * @param silent 轮询/刷新时静默更新，不清空当前结果、不闪加载态
     */
    suspend fun search(keyword: String, silent: Boolean = false) {
        val query = keyword.trim()
        if (query.isEmpty()) {
            clearSearch()
            return
        }
        val kwChanged = activeSearchKeyword != query
        activeSearchKeyword = query
        if (kwChanged) lastAppliedSearch = null
        _isSearching.value = true
        if (!silent) _rooms.value = emptyList()
        try {
            searchMutex.withLock {
                if (activeSearchKeyword != query) return
                val result = runCatching { remoteSource.searchRooms(query) }
                val remote = result.getOrNull()
                if (activeSearchKeyword != query) return
                when {
                    remote != null -> {
                        hasLoadedRemote = !remoteIsDemo
                        _isDemoData.value = remoteIsDemo
                        _rooms.value = remote
                        lastAppliedSearch = query
                    }

                    remoteIsDemo -> {
                        _isDemoData.value = true
                        _rooms.value = fallbackSource.searchRooms(query)
                        lastAppliedSearch = query
                    }

                    lastAppliedSearch == query && _rooms.value.isNotEmpty() -> {
                        // 同关键词的偶发失败：保留上一次搜索结果，避免列表闪空
                    }

                    else -> {
                        // 真实数据搜索失败且无可用缓存：展示空结果（界面给出空状态提示），不混入旧列表
                        _isDemoData.value = false
                        _rooms.value = emptyList()
                        lastAppliedSearch = query
                    }
                }
                _hasLoaded.value = true
            }
        } finally {
            if (activeSearchKeyword == query) _isSearching.value = false
        }
    }

    /** 退出搜索模式并恢复正常福袋发现列表 */
    suspend fun clearSearch() {
        activeSearchKeyword = null
        lastAppliedSearch = null
        _isSearching.value = false
        if (!refreshMutex.tryLock()) return
        try {
            _isRefreshing.value = true
            try {
                doRefresh(null)
            } finally {
                _isRefreshing.value = false
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    /** 常规发现刷新（调用方需持有 refreshMutex） */
    private suspend fun doRefresh(keyword: String?) {
        val remote = runCatching { remoteSource.fetchRooms(keyword) }.getOrNull()
        // 请求期间已切入搜索模式：丢弃普通列表结果，避免覆盖搜索结果
        if (activeSearchKeyword != null) return
        if (!remote.isNullOrEmpty()) {
            hasLoadedRemote = !remoteIsDemo
            _isDemoData.value = remoteIsDemo
            _rooms.value = remote
        } else if (!remoteIsDemo && hasLoadedRemote && _rooms.value.isNotEmpty()) {
            // 真实数据源偶发失败（限流/网络抖动）：保留上一次真实结果，不切回演示数据
        } else {
            // 首次加载失败：回退到演示数据，保证界面始终可用
            _isDemoData.value = true
            _rooms.value = fallbackSource.fetchRooms(keyword)
        }
        _hasLoaded.value = true
    }

    /**
     * 强制重新读取某个直播间的福袋明细（奖品、倒计时、参与人数）。
     * @return 是否成功读取到福袋明细
     */
    suspend fun refreshRoomDetail(roomId: String): Boolean {
        if (remoteIsDemo || _isDemoData.value) return false
        val updated = runCatching { remoteSource.refreshRoomDetail(roomId) }.getOrNull() ?: return false
        val hasContent = updated.luckyBags.any { it.detailAvailable }
        if (hasContent) {
            _rooms.value = _rooms.value.map { room -> if (room.id == updated.id) updated else room }
        }
        return hasContent
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        if (!_isDemoData.value) {
            // 真实数据不做任何模拟：只把倒计时已结束且明细可用的福袋标记为已开奖（名单以抖音内为准）
            val updated = _rooms.value.map { room ->
                var roomChanged = false
                val bags = room.luckyBags.map { bag ->
                    if (bag.status == BagStatus.ONGOING && bag.detailAvailable &&
                        bag.endTimeMillis in 1 until now
                    ) {
                        roomChanged = true
                        bag.copy(status = BagStatus.DRAWN)
                    } else {
                        bag
                    }
                }
                if (roomChanged) room.copy(luckyBags = bags) else room
            }
            _rooms.value = updated
            return
        }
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
        private const val POLL_MS = 60_000L
        private const val FOREGROUND_REFRESH_DEBOUNCE_MS = 400L
        private const val MAX_PARTICIPANTS = 99_999
    }
}
