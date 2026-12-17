package com.dake.luckybagradar.data

import com.dake.luckybagradar.util.ABogus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 抖音直播网页端真实数据源。
 *
 * 搜寻规则（多路发现 + 分类定向搜索）：
 * 1. **推荐 Feed**：并行拉取多轮 `GET /webcast/feed/`，找出 `has_ongoing_lottery == true` 的直播间；
 * 2. **内容分区页**：抓取 `https://live.douyin.com/categorynew/{分区}` 的 SSR 数据，
 *    覆盖聊天 / 音乐 / 游戏 / 二次元 / 舞蹈 / 文化 / 生活 / 运动 8 个分区，
 *    从页面内嵌房间数据中筛选正在发福袋的直播间（结果按 TTL 缓存，减少流量）；
 * 3. **关键词搜索**：登录态下请求 `https://www.douyin.com/aweme/v1/web/live/search/`（带 `a_bogus` 签名），
 *    按关键词（如“美妆 福袋”“超级福袋”）定向搜索相关直播间；搜索结果中未携带福袋信号的房间
 *    会用 `lottery_info` 复核，确认正在进行才展示。
 *
 * 福袋明细：
 * - `GET /webcast/lottery/melon/lottery_info/` 获取奖品、开奖时间、参与人数、参与条件等，
 *   需要登录态 Cookie + `msToken`/`a_bogus` + `Referer: https://live.douyin.com/<webRid>`；
 * - 福袋类型识别：接口标记 / 文本含“超级福袋”，或电商直播间（带货）内的抽奖，标记为超级福袋；
 * - 未登录或接口不返回明细时，只生成 `detailAvailable = false` 的福袋占位，不伪造任何数字。
 */
class DouyinWebDataSource(
    private val client: OkHttpClient = defaultClient(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    /** 登录态 Cookie 提供者（来自 App 内 WebView 登录后的本地存储） */
    private val cookieProvider: () -> String = { "" },
    /** 并行拉取 Feed 的轮数（每轮约 20 个房间）；分区页与关键词搜索会进一步扩充结果 */
    private val feedRounds: Int = 2,
    /** 每批并行请求数 */
    private val batchSize: Int = 4,
    private val userAgent: String = USER_AGENT,
) : LiveRoomDataSource {

    private data class CachedRoom(
        var snapshot: RoomSnapshot,
        val lastSeenAt: Long,
        var detail: LuckyBag? = null,
        var detailAt: Long = 0L,
        var lastAttemptAt: Long = 0L,
        /** 最近一次从直播间弹幕中提取的福袋内容依据 */
        var chatEvidence: List<ChatEvidence> = emptyList(),
        var chatAt: Long = 0L,
    )

    private data class BuiltRoom(
        val snapshot: RoomSnapshot,
        val bag: LuckyBag,
        val freshDetail: Boolean,
        val attempted: Boolean,
        val chatEvidence: List<ChatEvidence> = emptyList(),
        val chatUpdated: Boolean = false,
    )

    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, CachedRoom>()
    private var lastCookie: String? = null

    /** 弹幕接口需要的 ttwid（未登录时也可从首页 Set-Cookie 获取），内存缓存 */
    private var cachedTtwid: String? = null
    private var cachedTtwidAt: Long = 0L
    /** 限制弹幕接口并发数，避免一次刷新对数十个直播间同时发起大量请求 */
    private val chatSemaphore = Semaphore(4)

    /** 内容分区页抓取结果缓存（减少重复下载大页面） */
    private var categorySnapshots: List<RoomSnapshot> = emptyList()
    private var categoryFetchedAt: Long = 0L

    override suspend fun fetchRooms(keyword: String?): List<LiveRoom> = withContext(Dispatchers.IO) {
        val now = clock()
        val cookie = cookieProvider().trim()
        val loggedIn = DouyinSessionStore.isLoggedInCookie(cookie)

        // 三路并行发现：推荐 Feed + 内容分区页 + （登录态）关键词搜索
        val discovered = LinkedHashMap<String, RoomSnapshot>()
        val (feedResult, categoryList) = coroutineScope {
            val feed = async { runCatching { fetchFeedSnapshots(now, cookie) } }
            val categories = async {
                runCatching { fetchCategorySnapshots(now, cookie) }.getOrDefault(emptyList())
            }
            feed.await() to categories.await()
        }
        feedResult.onSuccess { snapshots ->
            snapshots.forEach { (id, snapshot) -> discovered.putIfAbsent(id, snapshot) }
        }
        categoryList.forEach { snapshot -> discovered.putIfAbsent(snapshot.roomId, snapshot) }

        if (!keyword.isNullOrBlank() && loggedIn) {
            val searched = runCatching { searchSnapshots(keyword, now, cookie) }.getOrDefault(emptyList())
            searched.forEach { snapshot -> discovered.putIfAbsent(snapshot.roomId, snapshot) }
        }

        if (discovered.isEmpty()) {
            if (feedResult.isFailure && categoryList.isEmpty()) {
                throw feedResult.exceptionOrNull() ?: IOException("抖音直播 Feed 请求失败")
            }
            throw IOException("当前未发现正在进行福袋的直播间")
        }

        // 登录态变化（登录/退出）时清空明细缓存，强制重新拉取
        synchronized(cacheLock) {
            if (lastCookie != cookie) {
                lastCookie = cookie
                cache.values.forEach {
                    it.detail = null
                    it.detailAt = 0L
                    it.lastAttemptAt = 0L
                    it.chatEvidence = emptyList()
                    it.chatAt = 0L
                }
            }
        }

        val knownList: List<CachedRoom> = synchronized(cacheLock) {
            discovered.forEach { (id, snapshot) ->
                val old = cache[id]
                if (old != null) {
                    // 已确认有福袋信号的旧快照优先，避免关键词候选覆盖掉已有信号
                    val merged = if (old.snapshot.signalKnown && !snapshot.signalKnown) {
                        old.snapshot.copy(
                            title = snapshot.title,
                            anchorName = snapshot.anchorName,
                            avatarUrl = snapshot.avatarUrl ?: old.snapshot.avatarUrl,
                            fansCount = if (snapshot.fansCount > 0) snapshot.fansCount else old.snapshot.fansCount,
                            onlineCount = if (snapshot.onlineCount > 0) snapshot.onlineCount else old.snapshot.onlineCount,
                            isEcommerce = old.snapshot.isEcommerce || snapshot.isEcommerce,
                        )
                    } else {
                        snapshot.copy(
                            signalKnown = old.snapshot.signalKnown || snapshot.signalKnown,
                        )
                    }
                    cache[id] = old.copy(snapshot = merged, lastSeenAt = now)
                } else {
                    cache[id] = CachedRoom(snapshot = snapshot, lastSeenAt = now)
                }
            }
            val iterator = cache.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next().value
                if (now - entry.lastSeenAt > CACHE_TTL_MS) iterator.remove()
            }
            while (cache.size > MAX_ROOMS) {
                val oldest = cache.entries.minByOrNull { it.value.lastSeenAt } ?: break
                cache.remove(oldest.key)
            }
            cache.values.map { it.copy() }
        }

        val built = coroutineScope {
            knownList.map { cached ->
                async {
                    val snapshot = cached.snapshot
                    val inFeed = discovered.containsKey(snapshot.roomId)
                    // 登录态下：缓存房间按需重试/刷新明细（至少间隔 DETAIL_REFRESH_MS）；
                    // 未登录时只对当轮发现的房间请求明细，避免无意义的高频请求
                    val retryInterval = if (cached.detail == null) DETAIL_RETRY_MS else DETAIL_REFRESH_MS
                    val staleForLogin = loggedIn &&
                        now - cached.lastAttemptAt > retryInterval &&
                        (cached.detail == null || now - cached.detailAt > retryInterval)
                    val needsVerify = !snapshot.signalKnown &&
                        (cached.detail == null || cached.detail?.status != BagStatus.ONGOING)
                    val shouldFetch = inFeed || staleForLogin || needsVerify
                    var fetched: LuckyBag? = null
                    if (shouldFetch) {
                        fetched = runCatching { fetchLotteryBag(snapshot, now, cookie) }.getOrNull()
                    }
                    // 福袋内容依据：从直播间弹幕中提取参与条件（未登录也可读取）
                    // 当轮发现的房间 45s 刷新一次，其余已确认房间首次读取后 3 分钟刷新一次
                    val chatInterval = if (inFeed) CHAT_REFRESH_MS else CHAT_STALE_MS
                    val needChat = (inFeed || shouldFetch || snapshot.signalKnown) &&
                        now - cached.chatAt > chatInterval
                    val freshChats = if (needChat) {
                        chatSemaphore.withPermit {
                            runCatching { fetchRoomChats(snapshot, cookie, now) }.getOrDefault(emptyList())
                        }
                    } else {
                        emptyList()
                    }
                    val chatEvidence = if (freshChats.isNotEmpty()) freshChats else cached.chatEvidence
                    val chatUpdated = freshChats.isNotEmpty()
                    val cachedBag = cached.detail?.let { bag ->
                        if (bag.status == BagStatus.ONGOING && bag.detailAvailable &&
                            bag.endTimeMillis in 1 until now
                        ) {
                            bag.copy(status = BagStatus.DRAWN)
                        } else {
                            bag
                        }
                    }
                    val resolved = fetched ?: cachedBag
                    if (resolved == null) {
                        // 关键词搜索候选未复核到有效福袋明细：不展示，避免虚假结果
                        if (!snapshot.signalKnown) return@async null
                        BuiltRoom(
                            snapshot = snapshot,
                            bag = attachChatEvidence(unknownDetailBag(snapshot, now), chatEvidence),
                            freshDetail = false,
                            attempted = shouldFetch,
                            chatEvidence = chatEvidence,
                            chatUpdated = chatUpdated,
                        )
                    } else {
                        BuiltRoom(
                            snapshot = snapshot,
                            bag = attachChatEvidence(resolved, chatEvidence),
                            freshDetail = fetched != null,
                            attempted = shouldFetch,
                            chatEvidence = chatEvidence,
                            chatUpdated = chatUpdated,
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val result = ArrayList<LiveRoom>(built.size)
        synchronized(cacheLock) {
            built.forEach { item ->
                val snapshot = item.snapshot
                val bag = item.bag
                val entry = cache[snapshot.roomId]
                if (entry != null) {
                    if (item.attempted) entry.lastAttemptAt = now
                    if (item.chatUpdated && item.chatEvidence.isNotEmpty()) {
                        entry.chatEvidence = item.chatEvidence
                        entry.chatAt = now
                    }
                    if (item.freshDetail && bag.detailAvailable) {
                        entry.detail = bag
                        entry.detailAt = now
                        // 通过 lottery_info 复核成功的搜索候选，升级为已确认房间
                        if (!entry.snapshot.signalKnown) {
                            entry.snapshot = entry.snapshot.copy(signalKnown = true)
                        }
                    }
                }
                // 已开奖超过保留时间、且本轮未再出现的房间移除，避免列表残留过期房间
                val drawnExpired = bag.detailAvailable && bag.status == BagStatus.DRAWN &&
                    bag.endTimeMillis > 0 && now - bag.endTimeMillis > DRAWN_KEEP_MS &&
                    !discovered.containsKey(snapshot.roomId)
                if (drawnExpired) {
                    cache.remove(snapshot.roomId)
                } else {
                    result.add(buildLiveRoom(snapshot, bag))
                }
            }
        }
        result.sortedByDescending { it.onlineCount }
    }

    /**
     * 强制重新读取指定直播间的福袋明细（忽略缓存间隔），跳过缓存直接请求 lottery_info 与直播间弹幕。
     * 即使 lottery_info 未返回明细，只要从弹幕里读到福袋参与条件/内容，也会返回带弹幕依据的房间。
     */
    override suspend fun refreshRoomDetail(roomId: String): LiveRoom? = withContext(Dispatchers.IO) {
        val now = clock()
        val cookie = cookieProvider().trim()
        val snapshot = synchronized(cacheLock) { cache[roomId]?.snapshot } ?: return@withContext null
        val chats = runCatching { fetchRoomChats(snapshot, cookie, now) }.getOrDefault(emptyList())
        val fetched = runCatching { fetchLotteryBag(snapshot, now, cookie, chats) }.getOrNull()
        val bag = when {
            fetched != null -> fetched
            chats.isNotEmpty() -> attachChatEvidence(unknownDetailBag(snapshot, now), chats)
            else -> return@withContext null
        }
        val hasDetail = bag.detailAvailable
        synchronized(cacheLock) {
            val entry = cache[roomId] ?: return@withContext null
            if (hasDetail) {
                entry.detail = bag
                entry.detailAt = now
                if (!entry.snapshot.signalKnown) {
                    entry.snapshot = entry.snapshot.copy(signalKnown = true)
                }
            }
            if (chats.isNotEmpty()) {
                entry.chatEvidence = chats
                entry.chatAt = now
            }
            entry.lastAttemptAt = now
        }
        buildLiveRoom(snapshot.copy(signalKnown = snapshot.signalKnown || hasDetail), bag)
    }

    /** 并行分批拉取 Feed，仅保留带进行中福袋的房间快照 */
    private suspend fun fetchFeedSnapshots(now: Long, cookie: String): LinkedHashMap<String, RoomSnapshot> {
        val snapshots = LinkedHashMap<String, RoomSnapshot>()
        var anyFeedOk = false
        val rounds = feedRounds.coerceAtLeast(1)
        coroutineScope {
            (0 until rounds).toList().chunked(batchSize.coerceAtLeast(1)).forEach { chunk ->
                chunk.map {
                    async {
                        runCatching { getBody(feedUrl(), REFERER_HOME, cookie) }.getOrNull()
                    }
                }.awaitAll().forEach { body ->
                    if (body == null) return@forEach
                    anyFeedOk = true
                    parseFeedRooms(body, now).forEach { snapshot ->
                        snapshots.putIfAbsent(snapshot.roomId, snapshot)
                    }
                }
            }
        }
        if (!anyFeedOk) throw IOException("抖音直播 Feed 请求失败")
        return snapshots
    }

    /** 抓取内容分区页（带内存缓存），解析其中正在发福袋的直播间 */
    private suspend fun fetchCategorySnapshots(now: Long, cookie: String): List<RoomSnapshot> {
        if (categorySnapshots.isNotEmpty() && now - categoryFetchedAt < CATEGORY_DISCOVERY_TTL_MS) {
            return categorySnapshots
        }
        val fetched = LinkedHashMap<String, RoomSnapshot>()
        var anyOk = false
        coroutineScope {
            CATEGORY_IDS.chunked(batchSize.coerceAtLeast(1)).forEach { chunk ->
                chunk.map { id ->
                    async {
                        runCatching { getBody(categoryUrl(id), REFERER_HOME, cookie) }.getOrNull()
                    }
                }.awaitAll().forEach { html ->
                    if (html == null) return@forEach
                    anyOk = true
                    parseCategoryPage(html).forEach { snapshot ->
                        fetched.putIfAbsent(snapshot.roomId, snapshot)
                    }
                }
            }
        }
        if (anyOk) {
            categorySnapshots = fetched.values.toList()
            categoryFetchedAt = now
        }
        return categorySnapshots
    }

    /** 登录态下按关键词搜索直播间（带 a_bogus 签名），解析搜索结果中的房间 */
    private suspend fun searchSnapshots(keyword: String, now: Long, cookie: String): List<RoomSnapshot> {
        val signedUrl = ABogus.signUrl(searchUrl(keyword), cookie, userAgent)
        val body = runCatching { getBody(signedUrl, REFERER_WWW, cookie) }.getOrNull() ?: return emptyList()
        return parseSearchRooms(body, now)
    }

    private fun buildLiveRoom(snapshot: RoomSnapshot, bag: LuckyBag): LiveRoom {
        val tags = extractHashtags(snapshot.title)
        return LiveRoom(
            id = snapshot.roomId,
            roomId = snapshot.roomId,
            webRid = snapshot.webRid,
            title = snapshot.title,
            anchorName = snapshot.anchorName,
            anchorId = snapshot.anchorId,
            avatarSeed = snapshot.anchorName.hashCode(),
            avatarUrl = snapshot.avatarUrl,
            fansCount = snapshot.fansCount,
            onlineCount = snapshot.onlineCount,
            zone = deriveZone(snapshot.title),
            tags = tags,
            luckyBags = listOf(bag),
        )
    }

    /**
     * 拉取单个直播间的福袋明细；未登录或接口未返回明细时返回 null。
     * 兼容 `data.lottery_info` / `data.lotteries[]` 等多种返回结构，并支持 count_down 倒计时兜底。
     */
    private fun fetchLotteryBag(
        snapshot: RoomSnapshot,
        now: Long,
        cookie: String,
        chatEvidence: List<ChatEvidence> = emptyList(),
    ): LuckyBag? {
        val referer = "$REFERER_HOME${snapshot.webRid}"
        val msToken = ABogus.extractMsToken(cookie) ?: ABogus.randomMsToken()
        // 请求 query 中的 msToken 与 Cookie 保持一致，避免被平台判定为无效请求
        val requestCookie = upsertCookie(cookie, "msToken", msToken)
        for (queryFrom in intArrayOf(1, 0)) {
            val signedUrl = ABogus.signUrl(
                lotteryUrl(snapshot.roomId, queryFrom),
                requestCookie,
                userAgent,
                msTokenOverride = msToken,
            )
            val body = runCatching { getBody(signedUrl, referer, requestCookie) }.getOrNull() ?: continue
            val root = runCatching { JSONObject(body) }.getOrNull() ?: continue
            if (root.optInt("status_code", 0) != 0) continue
            val data = root.optJSONObject("data") ?: continue
            val info = findLotteryInfo(data, now) ?: continue
            val serverNow = root.optJSONObject("extra")?.optLong("now", 0L)?.takeIf { it > 0 }
            val bag = parseLotteryBag(info, snapshot, now, serverNow, chatEvidence)
            if (bag != null) return bag
        }
        return null
    }

    /**
     * 拉取直播间公屏弹幕并提取福袋内容依据。
     * 接口：`GET /webcast/im/fetch/?resp_content_type=protobuf...`，响应为 protobuf 二进制；
     * 未登录时仅需 ttwid 即可读取（首次访问首页从 Set-Cookie 获取）。
     */
    private fun fetchRoomChats(snapshot: RoomSnapshot, cookie: String, now: Long): List<ChatEvidence> {
        val requestCookie = ensureTtwid(cookie, now)
        val referer = "$REFERER_HOME${snapshot.webRid}"
        val raw = getBytes(imFetchUrl(snapshot.roomId), referer, requestCookie)
        return selectChatEvidence(parseImChats(raw))
    }

    /** 确保请求携带 ttwid：优先用登录态 Cookie，其次内存缓存，最后访问首页获取 */
    private fun ensureTtwid(cookie: String, now: Long): String {
        if (cookie.contains("ttwid=")) return cookie
        val cached = cachedTtwid
        if (cached != null && now - cachedTtwidAt < TTWID_TTL_MS) {
            return if (cookie.isEmpty()) cached else "$cookie; $cached"
        }
        val fetched = runCatching { fetchTtwidCookie() }.getOrNull()
        if (!fetched.isNullOrEmpty()) {
            cachedTtwid = fetched
            cachedTtwidAt = now
            return if (cookie.isEmpty()) fetched else "$cookie; $fetched"
        }
        return cookie
    }

    private fun fetchTtwidCookie(): String? {
        val request = Request.Builder()
            .url(REFERER_HOME)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.headers("Set-Cookie").firstNotNullOfOrNull { header ->
                val pair = header.substringBefore(';').trim()
                pair.takeIf { it.startsWith("ttwid=") && it.length > "ttwid=".length }
            }
        }
    }

    private fun attachChatEvidence(bag: LuckyBag, chats: List<ChatEvidence>): LuckyBag {
        if (chats.isEmpty()) return bag
        val conditionChat = chats.firstOrNull { it.isCondition }
        val inferred = conditionChat?.condition?.takeIf { it != JoinCondition.ANYONE }
        if (!bag.detailAvailable) {
            // 未识别到参与条件类弹幕时，不把普通闲聊当作福袋内容，仅保留弹幕列表供详情页展示
            if (conditionChat == null) return bag.copy(chatEvidence = chats)
            return bag.copy(
                prizeDesc = "弹幕参与条件：${extractChatCondition(conditionChat.content)}",
                condition = inferred ?: bag.condition,
                chatEvidence = chats,
            )
        }
        val condition = if (bag.condition == JoinCondition.ANYONE && inferred != null) inferred else bag.condition
        val conditionText = conditionChat?.let { extractChatCondition(it.content) }
        val desc = if (!conditionText.isNullOrEmpty() &&
            !bag.prizeDesc.contains("弹幕条件") && !bag.prizeDesc.contains("口令：")
        ) {
            "${bag.prizeDesc} · 弹幕条件：$conditionText"
        } else {
            bag.prizeDesc
        }
        return bag.copy(condition = condition, prizeDesc = desc, chatEvidence = chats)
    }

    private fun upsertCookie(cookie: String, name: String, value: String): String {
        val pairs = LinkedHashMap<String, String>()
        DouyinSessionStore.parseCookiePairs(cookie).forEach { (k, v) -> pairs[k] = v }
        pairs[name] = value
        return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    /** 从 lottery_info 响应 data 中提取福袋对象（兼容多种返回结构） */
    private fun findLotteryInfo(data: JSONObject, now: Long): JSONObject? {
        val direct = data.optJSONObject("lottery_info")
        if (direct != null && direct.length() > 0 && hasDrawInfo(direct)) return direct

        for (key in listOf("lottery_info_list", "lotteries", "lottery_list", "lottery_infos")) {
            val arr = data.optJSONArray(key) ?: continue
            val candidates = (0 until arr.length())
                .mapNotNull { arr.optJSONObject(it) }
                .filter { hasDrawInfo(it) }
            if (candidates.isNotEmpty()) {
                return candidates.firstOrNull { it.optLong("draw_time", 0L) * 1000L > now }
                    ?: candidates.first()
            }
        }
        return findLotteryObjectRecursively(data, now)
    }

    private fun hasDrawInfo(info: JSONObject): Boolean =
        info.optLong("draw_time", 0L) > 0 || info.optLong("count_down", 0L) > 0

    private fun findLotteryObjectRecursively(obj: JSONObject, now: Long): JSONObject? {
        val all = ArrayList<JSONObject>()
        collectLotteryObjects(obj, all, 0)
        return all.firstOrNull { it.optLong("draw_time", 0L) * 1000L > now } ?: all.firstOrNull()
    }

    private fun collectLotteryObjects(obj: JSONObject, out: MutableList<JSONObject>, depth: Int) {
        if (depth > 8) return
        if (hasDrawInfo(obj) &&
            (obj.has("prize_info") || obj.has("lucky_count") || obj.has("candidate_num"))
        ) {
            out.add(obj)
        }
        val keys = obj.keys()
        while (keys.hasNext()) {
            when (val value = obj.opt(keys.next())) {
                is JSONObject -> collectLotteryObjects(value, out, depth + 1)
                is JSONArray -> for (i in 0 until value.length()) {
                    value.optJSONObject(i)?.let { collectLotteryObjects(it, out, depth + 1) }
                }
            }
        }
    }

    private fun unknownDetailBag(snapshot: RoomSnapshot, now: Long): LuckyBag = LuckyBag(
        id = "dy-${snapshot.roomId}-signal",
        prizeName = if (snapshot.isEcommerce) "超级福袋进行中" else "福袋进行中",
        prizeDesc = "福袋内容未读取到，可点击重新读取或进入直播间查看",
        category = PrizeCategory.OTHER,
        totalCount = 0,
        participants = 0,
        startTimeMillis = now,
        endTimeMillis = 0,
        condition = JoinCondition.ANYONE,
        status = BagStatus.ONGOING,
        winners = emptyList(),
        detailAvailable = false,
        // 电商直播间使用超级福袋替代实物福袋；无明细时依旧给出类型标记
        isSuper = snapshot.isEcommerce,
    )

    private fun getBody(url: String, referer: String, cookie: String): String {
        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                val builder = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Referer", referer)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                    .header("Cache-Control", "no-cache")
                    .header("Pragma", "no-cache")
                if (cookie.isNotEmpty()) {
                    builder.header("Cookie", cookie)
                }
                client.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body?.string().orEmpty()
                    if (body.isNotBlank()) return body
                    lastError = IOException("空响应")
                }
            } catch (e: IOException) {
                lastError = e
            }
            if (attempt == 0) Thread.sleep(350)
        }
        throw lastError ?: IOException("请求失败")
    }

    /** 请求二进制响应（弹幕接口返回 protobuf） */
    private fun getBytes(url: String, referer: String, cookie: String): ByteArray {
        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                val builder = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Referer", referer)
                    .header("Accept", "*/*")
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                if (cookie.isNotEmpty()) {
                    builder.header("Cookie", cookie)
                }
                client.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val bytes = response.body?.bytes()
                    if (bytes != null && bytes.isNotEmpty()) return bytes
                    lastError = IOException("空响应")
                }
            } catch (e: IOException) {
                lastError = e
            }
            if (attempt == 0) Thread.sleep(350)
        }
        throw lastError ?: IOException("请求失败")
    }

    private fun imFetchUrl(roomId: String): String = "$REFERER_HOME" +
        "webcast/im/fetch/?resp_content_type=protobuf&did_rule=3&device_id=&app_name=douyin_web" +
        "&endpoint=live_pc&support_wrds=1&user_unique_id=&identity=audience&need_persist_msg_count=15" +
        "&insert_task_id=&live_reason=&room_id=$roomId&version_code=180800&last_rtt=0&live_id=1" +
        "&aid=6383&fetch_rule=1&cursor=&internal_ext=&device_platform=web&cookie_enabled=true" +
        "&screen_width=1920&screen_height=1080&browser_language=zh-CN&browser_platform=Win32" +
        "&browser_name=Mozilla&browser_version=" + URLEncoder.encode(userAgent, "UTF-8") +
        "&browser_online=true&tz_name=Asia/Shanghai"

    private fun feedUrl(): String = "$REFERER_HOME" +
        "webcast/feed/?aid=6383&app_name=douyin_web&live_id=1&device_platform=web&language=zh-CN" +
        "&browser_language=zh-CN&enter_from=page_refresh&cookie_enabled=true&screen_width=2560" +
        "&screen_height=1440&browser_platform=Win32&browser_name=Chrome&browser_version=131.0.0.0" +
        "&channel=channel_pc_web&request_tag_from=web&need_map=1&liveid=1&is_draw=1&inner_from_drawer=0" +
        "&custom_count=20&action=load_more&action_type=loadmore" +
        "&enter_source=web_homepage_hot_web_live_card&source_key=web_homepage_hot_web_live_card"

    private fun categoryUrl(categoryId: String): String = "$REFERER_HOME" + "categorynew/$categoryId"

    private fun searchUrl(keyword: String): String {
        val kw = URLEncoder.encode(keyword, "UTF-8").replace("+", "%20")
        return "https://www.douyin.com/aweme/v1/web/live/search/?device_platform=webapp&aid=6383" +
            "&channel=channel_pc_web&search_channel=aweme_live_search&enable_history=1&keyword=$kw" +
            "&search_source=normal_search&query_correct_type=1&is_filter_search=0&from_group_id=" +
            "&offset=0&count=20&need_filter_settings=1&pc_client_type=1&version_code=170400&version_name=17.4.0" +
            "&cookie_enabled=true&screen_width=2560&screen_height=1440&browser_language=zh-CN" +
            "&browser_platform=Win32&browser_name=Chrome&browser_version=131.0.0.0&browser_online=true" +
            "&engine_name=Blink&engine_version=131.0.0.0&os_name=Windows&os_version=10" +
            "&cpu_core_num=8&device_memory=8&platform=PC"
    }

    private fun lotteryUrl(roomId: String, queryFrom: Int = 1): String = "$REFERER_HOME" +
        "webcast/lottery/melon/lottery_info/?aid=6383&app_name=douyin_web&live_id=1" +
        "&device_platform=web&language=zh-CN&enter_from=web_live&cookie_enabled=true" +
        "&screen_width=2560&screen_height=1440&browser_language=zh-CN&browser_platform=Win32" +
        "&browser_name=Chrome&browser_version=131.0.0.0&room_id=$roomId&query_from=$queryFrom"

    companion object {
        private const val REFERER_HOME = "https://live.douyin.com/"
        private const val REFERER_WWW = "https://www.douyin.com/"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        /** 发现的房间在内存中保留多久（未再出现在任何发现渠道中时） */
        private const val CACHE_TTL_MS = 15 * 60 * 1000L
        private const val MAX_ROOMS = 80
        private const val DETAIL_REFRESH_MS = 45 * 1000L
        private const val DETAIL_RETRY_MS = 25 * 1000L
        private const val DRAWN_KEEP_MS = 2 * 60 * 1000L

        /** 直播间弹幕（福袋内容依据）刷新间隔：避免每次刷新都对同一房间重复请求 */
        private const val CHAT_REFRESH_MS = 45 * 1000L
        /** 非当轮发现的缓存房间弹幕刷新间隔 */
        private const val CHAT_STALE_MS = 3 * 60 * 1000L
        /** ttwid 内存缓存时间 */
        private const val TTWID_TTL_MS = 30 * 60 * 1000L
        /** 每个福袋最多保留的弹幕依据条数 */
        private const val MAX_CHAT_EVIDENCE = 5

        /** 内容分区页抓取结果缓存时间 */
        private const val CATEGORY_DISCOVERY_TTL_MS = 15 * 60 * 1000L
        internal val CATEGORY_IDS = listOf("4_101", "4_102", "4_103", "4_104", "4_105", "4_106", "4_107", "4_108")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(16, TimeUnit.SECONDS)
            .build()

        /** 一个带进行中福袋的直播间快照 */
        internal data class RoomSnapshot(
            val roomId: String,
            val webRid: String,
            val title: String,
            val anchorName: String,
            val anchorId: String,
            val avatarUrl: String?,
            val fansCount: Long,
            val onlineCount: Long,
            /** 是否电商（带货）直播间：用于识别超级福袋 */
            val isEcommerce: Boolean = false,
            /** 是否已由接口确认“正在发福袋”；关键词搜索候选为 false，需明细复核 */
            val signalKnown: Boolean = true,
        )

        /** 解析 Feed JSON，仅返回 `has_ongoing_lottery` 为真的直播间 */
        internal fun parseFeedRooms(json: String, now: Long): List<RoomSnapshot> {
            val result = ArrayList<RoomSnapshot>()
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return result
            val data = root.optJSONArray("data") ?: return result
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val room = item.optJSONObject("data") ?: continue
                val benefit = room.optJSONObject("others")
                    ?.optJSONObject("web_enter_benefit_point_data")
                if (!truthy(benefit?.opt("has_ongoing_lottery"))) continue
                snapshotFromRoom(room, webRidOverride = null)?.let { result.add(it) }
            }
            return result
        }

        /**
         * 解析直播分区页（categorynew）内嵌 SSR 数据，返回其中正在发福袋的直播间。
         * 页面数据位于 `self.__pace_f.push([1,"..."])` 的 JS 字符串中，需要先反转义再解析。
         */
        internal fun parseCategoryPage(html: String): List<RoomSnapshot> {
            val result = LinkedHashMap<String, RoomSnapshot>()
            val prefix = "self.__pace_f.push([1,\""
            var searchFrom = 0
            while (true) {
                val idx = html.indexOf(prefix, searchFrom)
                if (idx < 0) break
                val start = idx + prefix.length
                // 手工扫描 JS 字符串直到未转义的结束引号（避免大文本正则回溯导致 StackOverflow）
                var i = start
                while (i < html.length) {
                    val c = html[i]
                    if (c == '\\') {
                        i += 2
                        continue
                    }
                    if (c == '"') break
                    i++
                }
                if (i >= html.length) break
                val raw = html.substring(start, i)
                searchFrom = i + 1
                if (!raw.contains("roomsData")) continue
                val decoded = runCatching {
                    JSONTokener("\"" + raw + "\"").nextValue() as? String
                }.getOrNull() ?: continue
                val body = extractFirstJsonObject(decoded) ?: continue
                val root = runCatching { JSONObject(body) }.getOrNull() ?: continue
                val items = root.optJSONObject("roomsData")?.optJSONArray("data") ?: continue
                for (j in 0 until items.length()) {
                    val item = items.optJSONObject(j) ?: continue
                    val room = item.optJSONObject("room") ?: continue
                    val benefit = room.optJSONObject("others")
                        ?.optJSONObject("web_enter_benefit_point_data")
                    if (!truthy(benefit?.opt("has_ongoing_lottery"))) continue
                    val webRid = item.optString("web_rid").takeIf { it.matches(DIGITS) }
                        ?: item.optString("uniq_id").takeIf { it.matches(DIGITS) }
                    val snapshot = snapshotFromRoom(room, webRidOverride = webRid) ?: continue
                    result.putIfAbsent(snapshot.roomId, snapshot)
                }
            }
            return result.values.toList()
        }

        /**
         * 解析直播间搜索接口返回的 JSON。
         * 搜索接口结构可能随版本变化，这里递归遍历所有 JSON 节点，
         * 兼容 `{room:{...}, web_rid:...}`、`data[].data` 等布局；
         * 搜索结果中无福袋信号的房间标记 `signalKnown = false`，后续用 lottery_info 复核。
         */
        internal fun parseSearchRooms(json: String, now: Long): List<RoomSnapshot> {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
            if (root.optInt("status_code", 0) != 0) return emptyList()
            val result = LinkedHashMap<String, RoomSnapshot>()
            val seen = HashSet<JSONObject>()

            fun visit(obj: JSONObject, parentWebRid: String?) {
                if (!seen.add(obj)) return
                val wrapperRoom = obj.optJSONObject("room")
                if (wrapperRoom != null) {
                    val webRid = obj.optString("web_rid").takeIf { it.matches(DIGITS) }
                        ?: obj.optString("uniq_id").takeIf { it.matches(DIGITS) }
                        ?: parentWebRid
                    snapshotFromRoom(wrapperRoom, webRidOverride = webRid)?.let { snapshot ->
                        if (snapshot.signalKnown) result[snapshot.roomId] = snapshot
                        else result.putIfAbsent(snapshot.roomId, snapshot)
                    }
                }
                if (obj.has("id_str") && obj.optJSONObject("owner") != null) {
                    snapshotFromRoom(obj, webRidOverride = parentWebRid)?.let { snapshot ->
                        if (snapshot.signalKnown) result[snapshot.roomId] = snapshot
                        else result.putIfAbsent(snapshot.roomId, snapshot)
                    }
                }
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    when (val value = obj.opt(key)) {
                        is JSONObject -> visit(value, parentWebRid)
                        is JSONArray -> {
                            for (i in 0 until value.length()) {
                                val child = value.optJSONObject(i)
                                if (child != null) visit(child, parentWebRid)
                            }
                        }
                        is String -> {
                            // 部分布局把房间数据以字符串形式放在 rawdata 等字段中
                            if (value.length > 40 && value.startsWith("{") &&
                                (key.contains("rawdata", true) || key.contains("room", true) ||
                                    key.contains("live", true))
                            ) {
                                runCatching { JSONObject(value) }.getOrNull()?.let { visit(it, parentWebRid) }
                            }
                        }
                    }
                }
            }
            visit(root, null)
            return result.values.toList()
        }

        /** 从房间 JSON 对象提取直播间快照；无进行中福袋信号时返回 signalKnown=false 的候选 */
        private fun snapshotFromRoom(room: JSONObject, webRidOverride: String?): RoomSnapshot? {
            val roomId = room.optString("id_str").takeIf { it.matches(DIGITS) }
                ?: room.optLong("id", 0L).takeIf { it > 0 }?.toString()
                ?: return null
            val owner = room.optJSONObject("owner")
                ?: room.optJSONObject("owner_user")
                ?: room.optJSONObject("anchor")
                ?: return null
            val webRid = webRidOverride?.takeIf { it.matches(DIGITS) }
                ?: owner.optString("web_rid").takeIf { it.matches(DIGITS) }
                // 缺省时退回房间号，保证至少能通过深链进入直播间
                ?: roomId
            val benefit = room.optJSONObject("others")
                ?.optJSONObject("web_enter_benefit_point_data")
            if (benefit != null && !truthy(benefit.opt("has_ongoing_lottery"))) return null
            val online = room.optLong("user_count", 0L).takeIf { it > 0 }
                ?: parseCount(room.optJSONObject("stats")?.optString("user_count_str")).takeIf { it > 0 }
                ?: parseCount(room.optJSONObject("room_view_stats")?.optString("display_value")).takeIf { it > 0 }
                ?: 0L
            val fans = owner.optJSONObject("follow_info")?.optLong("follower_count", 0L)
                ?.takeIf { it > 0 }
                ?: parseCount(owner.optJSONObject("follow_info")?.optString("follower_count_str")).takeIf { it > 0 }
                ?: 0L
            // 注意：普通直播间也会带默认 ecom_data，不能用 ecom_data 是否存在判断电商直播
            val ecommerce = truthy(room.opt("has_commerce_goods")) ||
                truthy(room.opt("sell_goods")) ||
                truthy(room.optJSONObject("room_cart")?.opt("contain_cart"))
            return RoomSnapshot(
                roomId = roomId,
                webRid = webRid,
                title = room.optString("title").trim().ifEmpty { "抖音直播间" },
                anchorName = owner.optString("nickname").trim().ifEmpty { "抖音主播" },
                anchorId = owner.optString("display_id")
                    .ifEmpty { owner.optString("short_id") }
                    .ifEmpty { owner.optString("id_str") },
                avatarUrl = firstAvatarUrl(owner),
                fansCount = fans,
                onlineCount = online,
                isEcommerce = ecommerce,
                signalKnown = benefit != null,
            )
        }

        /** 从文本中提取第一个完整且括号配对的 JSON 对象字符串 */
        private fun extractFirstJsonObject(text: String): String? {
            val start = text.indexOf('{')
            if (start < 0) return null
            var depth = 0
            var inString = false
            var escaped = false
            for (i in start until text.length) {
                val c = text[i]
                if (inString) {
                    when {
                        escaped -> escaped = false
                        c == '\\' -> escaped = true
                        c == '"' -> inString = false
                    }
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) return text.substring(start, i + 1)
                        }
                    }
                }
            }
            return null
        }

        /** 解析 lottery_info 为 LuckyBag（未返回有效明细时返回 null） */
        internal fun parseLotteryBag(
            info: JSONObject,
            snapshot: RoomSnapshot,
            now: Long,
            serverNowMillis: Long? = null,
            chatEvidence: List<ChatEvidence> = emptyList(),
        ): LuckyBag? {
            val currentSeconds = info.optLong("current_time", 0L).takeIf { it > 0L }
                ?: serverNowMillis?.let { it / 1000L }
                ?: (now / 1000L)
            val countDown = info.optLong("count_down", 0L)
            val drawSeconds = info.optLong("draw_time", 0L).takeIf { it > 0L }
                ?: (currentSeconds + countDown).takeIf { countDown > 0L }
                ?: return null
            val drawMillis = drawSeconds * 1000L
            val startSeconds = info.optLong("start_time", 0L).takeIf { it > 0L }
                ?: (drawSeconds - countDown).takeIf { countDown > 0L }
            val startMillis = if (startSeconds != null && startSeconds > 0) startSeconds * 1000L else now
            val prizeInfo = info.optJSONObject("prize_info")
            val prizeName = prizeInfo?.optString("name")?.trim().orEmpty().ifEmpty { "抖音福袋" }
            val prizeDesc = prizeInfo?.optString("prize_description")?.trim().orEmpty()
            val prizeCount = info.optInt("prize_count", 0)
            val luckyCount = info.optInt("lucky_count", 0)
            val totalCount = when {
                luckyCount > 0 -> luckyCount
                prizeCount > 0 -> prizeCount
                else -> 1
            }
            val participants = info.optInt("candidate_num", 0).coerceAtLeast(0)
            val conditions = info.optJSONArray("conditions")
            val conditionInfo = parseCondition(conditions)
            // 弹幕中的福袋参与条件：接口未返回口令/参与方式时，以弹幕内容作为依据补充
            val chatConditionChat = chatEvidence.firstOrNull { it.isCondition }
            val chatConditionText = chatConditionChat?.let { extractChatCondition(it.content) }
            val desc = buildString {
                if (prizeDesc.isNotEmpty()) append(prizeDesc)
                if (conditionInfo.second.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append("口令：").append(conditionInfo.second)
                } else if (!chatConditionText.isNullOrEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append("弹幕条件：").append(chatConditionText)
                }
                if (isEmpty()) append("点击福袋参与抽奖")
            }
            val condition = when {
                conditionInfo.first != JoinCondition.ANYONE -> conditionInfo.first
                chatConditionChat?.condition != null &&
                    chatConditionChat.condition != JoinCondition.ANYONE -> chatConditionChat.condition
                else -> conditionInfo.first
            }
            val lotteryId = info.optString("lottery_id_str")
                .ifEmpty { info.optLong("lottery_id", 0L).takeIf { it > 0 }?.toString().orEmpty() }
                .ifEmpty { "${snapshot.roomId}-$drawSeconds" }
            val winners = parseWinners(info, prizeName, drawMillis)
            val category = classifyPrize(prizeName + " " + prizeDesc)
            val isSuper = detectSuperBag(info, snapshot, prizeName, prizeDesc, category)
            return LuckyBag(
                id = "dy-${snapshot.roomId}-$lotteryId",
                prizeName = prizeName,
                prizeDesc = desc,
                category = category,
                totalCount = totalCount,
                participants = participants,
                startTimeMillis = startMillis,
                endTimeMillis = drawMillis,
                condition = condition,
                status = if (drawMillis > now) BagStatus.ONGOING else BagStatus.DRAWN,
                winners = winners,
                detailAvailable = true,
                isSuper = isSuper,
                chatEvidence = chatEvidence,
            )
        }

        /**
         * 解析 `webcast/im/fetch/` 的 protobuf 响应，提取其中的公屏弹幕
         * （`WebcastChatMessage`：payload 字段 2 为用户、字段 3 为弹幕文本；用户字段 3 为昵称）。
         */
        internal fun parseImChats(raw: ByteArray): List<ChatEvidence> {
            val root = ProtoReader.parse(raw)
            val result = ArrayList<ChatEvidence>()
            for (msgBytes in ProtoReader.bytes(root, 1)) {
                val envelope = ProtoReader.parse(msgBytes)
                val method = ProtoReader.firstString(envelope, 1) ?: continue
                if (method != "WebcastChatMessage") continue
                val payloadBytes = ProtoReader.firstBytes(envelope, 2) ?: continue
                val payload = ProtoReader.maybeGunzip(payloadBytes)
                val chat = ProtoReader.parse(payload)
                val content = ProtoReader.firstString(chat, 3)?.trim().orEmpty()
                if (content.isEmpty() || content.length > 120) continue
                val nickname = ProtoReader.firstBytes(chat, 2)
                    ?.let { ProtoReader.firstString(ProtoReader.parse(it), 3) }
                    ?.trim().orEmpty()
                    .ifEmpty { "观众" }
                result.add(chatEvidenceFrom(nickname, content))
            }
            return result
        }

        /** 将一条弹幕转为福袋内容依据，并判断是否属于参与条件类弹幕 */
        internal fun chatEvidenceFrom(nickname: String, content: String): ChatEvidence {
            val isCondition = isConditionChat(content)
            return ChatEvidence(
                nickname = nickname,
                content = content.trim(),
                isCondition = isCondition,
                condition = if (isCondition) inferConditionFromChat(content) else null,
            )
        }

        /** 判断弹幕是否在说明福袋参与条件（如“发送弹幕 xx 参与抽奖”“口令：xx”） */
        internal fun isConditionChat(content: String): Boolean {
            val c = content.trim()
            if (c.length < 2) return false
            if (c.contains("口令") || c.contains("暗号")) return true
            if (c.contains("发送弹幕") || c.contains("发弹幕") || c.contains("刷弹幕")) return true
            if (Regex("(参与条件|参与方式|抽奖规则|抽奖条件|福袋规则)").containsMatchIn(c)) return true
            val aboutBag = c.contains("福袋") || c.contains("抽奖") || c.contains("奖品") || c.contains("开奖")
            val aboutRule = c.contains("参与") || c.contains("关注") || c.contains("点赞") ||
                c.contains("粉丝团") || c.contains("评论") || c.contains("分享") ||
                Regex("(扣|打|发|刷)\\s*[0-9１一]").containsMatchIn(c)
            return aboutBag && aboutRule
        }

        /** 从参与条件弹幕中提取具体口令/内容（如“发送弹幕「福袋」参与抽奖”→“福袋”） */
        internal fun extractChatCondition(content: String): String {
            val c = content.trim()
            val bracket = Regex("[「『【\\[“\"']([^」』】\\]”\"'，。！？\\s]{1,16})[」』】\\]”\"']")
                .findAll(c)
                .map { it.groupValues[1].trim() }
                .firstOrNull { it.isNotEmpty() && !isGenericConditionWord(it) }
            if (bracket != null) return bracket
            val keyword = Regex("(?:口令|暗号|关键词)[：:\\s]*([^\\s，。！？!]{1,16})")
                .find(c)?.groupValues?.get(1)?.let { trimConditionTail(it) }
            if (!keyword.isNullOrEmpty()) return keyword
            val send = Regex("(?:发送|发|刷|打|扣)(?:指定)?(?:弹幕|评论)?[：:\\s]*([^\\s，。！？!]{1,12})")
                .find(c)?.groupValues?.get(1)?.let { trimConditionTail(it) }
            if (!send.isNullOrEmpty() && !isGenericConditionWord(send)) return send
            return c
        }

        private fun trimConditionTail(raw: String): String =
            raw.replace(Regex("(参与抽奖|参与|抽奖|即可|就能|可参与|抽奖啦).*$"), "").trim()

        private fun isGenericConditionWord(word: String): Boolean = word in setOf(
            "抽奖", "参与", "参与抽奖", "直播间", "主播", "即可", "关注", "评论", "弹幕", "点赞", "粉丝团",
        )

        /** 从弹幕文案推断参与方式 */
        internal fun inferConditionFromChat(content: String): JoinCondition {
            val c = content
            val follow = c.contains("关注")
            val fans = c.contains("粉丝团") || c.contains("加团")
            val comment = c.contains("评论") || c.contains("弹幕") || c.contains("口令") ||
                c.contains("暗号") || Regex("(扣|打|发|刷)\\s*[0-9１一]").containsMatchIn(c)
            return when {
                follow && fans -> JoinCondition.FOLLOW_AND_FANS
                fans -> if (comment) JoinCondition.FOLLOW_AND_FANS else JoinCondition.FANS_CLUB
                comment -> JoinCondition.COMMENT
                follow -> JoinCondition.FOLLOW
                else -> JoinCondition.ANYONE
            }
        }

        /** 条件类弹幕优先，其余近期弹幕按原顺序补充，去重并限制条数 */
        internal fun selectChatEvidence(messages: List<ChatEvidence>, maxItems: Int = MAX_CHAT_EVIDENCE): List<ChatEvidence> {
            if (messages.isEmpty()) return emptyList()
            val ordered = messages.filter { it.isCondition } + messages.filter { !it.isCondition }
            val seen = HashSet<String>()
            val out = ArrayList<ChatEvidence>(maxItems)
            for (item in ordered) {
                if (!seen.add(item.content)) continue
                out.add(item)
                if (out.size >= maxItems) break
            }
            return out
        }

        /**
         * 判断是否为超级福袋：
         * 1. 接口返回中带 super 相关标记且为真；
         * 2. 奖品名称/描述/直播间标题明确出现“超级福袋”；
         * 3. 电商（带货）直播间内的福袋：平台规则下电商直播使用“超级福袋”替代实物福袋。
         */
        internal fun detectSuperBag(
            info: JSONObject,
            snapshot: RoomSnapshot,
            prizeName: String,
            prizeDesc: String,
            category: PrizeCategory = PrizeCategory.OTHER,
        ): Boolean {
            val text = "$prizeName $prizeDesc ${snapshot.title}"
            if (text.contains("超级福袋")) return true
            if (hasTruthySuperFlag(info)) return true
            if (snapshot.isEcommerce) return true
            return false
        }

        /** 递归检查 JSON 中是否存在为真的 super*lottery/bag/prize 标记 */
        private fun hasTruthySuperFlag(obj: JSONObject): Boolean {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val lower = key.lowercase()
                val value = obj.opt(key)
                val looksSuper = lower.contains("super") &&
                    (lower.contains("lottery") || lower.contains("bag") ||
                        lower.contains("lucky") || lower.contains("prize") ||
                        lower.contains("fudai") || lower == "is_super")
                if (looksSuper && truthy(value)) return true
                if (value is JSONObject && hasTruthySuperFlag(value)) return true
                if (value is JSONArray) {
                    for (i in 0 until value.length()) {
                        val child = value.optJSONObject(i)
                        if (child != null && hasTruthySuperFlag(child)) return true
                    }
                }
            }
            return false
        }

        /** 部分接口版本会在 lottery_info 内返回中奖用户列表，存在则解析（不存在返回空） */
        private fun parseWinners(info: JSONObject, prizeName: String, drawMillis: Long): List<Winner> {
            val result = ArrayList<Winner>()
            for (key in listOf("lucky_users", "winner_list", "winners", "lucky_user_list")) {
                val arr = info.optJSONArray(key) ?: continue
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val user = obj.optJSONObject("user") ?: obj
                    val nickname = user.optString("nickname")
                        .ifEmpty { user.optString("user_nickname") }
                        .ifEmpty { obj.optString("nickname") }
                        .ifEmpty { obj.optString("user_nickname") }
                        .trim()
                    if (nickname.isNotEmpty()) {
                        result.add(Winner(nickname = nickname, prizeName = prizeName, drawTimeMillis = drawMillis))
                    }
                }
                if (result.isNotEmpty()) break
            }
            return result
        }

        private fun parseCondition(conditions: JSONArray?): Pair<JoinCondition, String> {
            if (conditions == null) return JoinCondition.ANYONE to ""
            val types = HashSet<Int>()
            var comment = ""
            for (i in 0 until conditions.length()) {
                val c = conditions.optJSONObject(i) ?: continue
                val type = c.optInt("type", 0)
                types.add(type)
                if (type == 3 && comment.isEmpty()) comment = c.optString("content").trim()
            }
            val condition = when {
                types.contains(7) || types.contains(8) ->
                    if (types.contains(3)) JoinCondition.FOLLOW_AND_FANS else JoinCondition.FANS_CLUB
                types.contains(3) -> JoinCondition.COMMENT
                else -> JoinCondition.ANYONE
            }
            return condition to comment
        }

        internal fun classifyPrize(text: String): PrizeCategory {
            val lower = text.lowercase()
            fun hasAny(vararg keys: String) = keys.any { lower.contains(it) }
            return when {
                hasAny(
                    "手机", "iphone", "ipad", "华为", "小米", "耳机", "充电宝", "键盘",
                    "鼠标", "数码", "相机", "平板", "手表", "音箱", "笔记本",
                ) -> PrizeCategory.DIGITAL

                hasAny("口红", "面膜", "精华", "护肤", "香水", "粉底", "美妆", "眼影", "防晒", "洗面奶") ->
                    PrizeCategory.BEAUTY

                hasAny("零食", "美食", "水果", "生鲜", "车厘子", "咖啡", "奶茶", "大闸蟹", "小龙虾", "蛋糕", "吃") ->
                    PrizeCategory.FOOD

                hasAny("红包", "现金", "抖币", "钻石", "金币") -> PrizeCategory.RED_PACKET

                hasAny("卫衣", "鞋", "包包", "背包", "托特包", "衣服", "裤", "裙", "服饰", "穿搭", "外套", "帽") ->
                    PrizeCategory.FASHION

                hasAny("会员", "月卡", "点券", "兑换券", "卡券", "券", "流量") -> PrizeCategory.COUPON
                hasAny("手办", "游戏", "周边", "皮肤", "电竞") -> PrizeCategory.GAMING
                hasAny("杯", "四件套", "家居", "收纳", "纸巾", "香薰", "电器", "锅", "枕头") ->
                    PrizeCategory.HOME

                else -> PrizeCategory.OTHER
            }
        }

        private fun deriveZone(title: String): String = when {
            listOf("带货", "秒杀", "福利", "特惠", "好物", "专场", "抢购", "优惠", "折").any { title.contains(it) } -> "带货"
            listOf("游戏", "王者", "和平精英", "英雄联盟", "lol", "吃鸡", "开黑", "电竞").any { title.contains(it, true) } -> "游戏"
            listOf("美食", "吃播", "做饭", "烘焙", "探店", "烧烤").any { title.contains(it) } -> "美食"
            listOf("音乐", "唱歌", "翻唱", "点歌", "电台", "歌").any { title.contains(it) } -> "音乐"
            listOf("户外", "钓鱼", "旅行", "风景", "徒步", "露营").any { title.contains(it) } -> "户外"
            else -> "聊天"
        }

        private fun extractHashtags(title: String): List<String> =
            Regex("#([^\\s#]+)").findAll(title).map { it.groupValues[1] }.take(3).toList()

        private fun firstAvatarUrl(owner: JSONObject): String? {
            for (key in listOf("avatar_thumb", "avatar_medium", "avatar_large")) {
                val url = owner.optJSONObject(key)?.optJSONArray("url_list")?.optString(0).orEmpty()
                if (url.startsWith("http")) return url
            }
            return null
        }

        private fun truthy(value: Any?): Boolean = when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            is String -> value.isNotEmpty() && value != "0" && value != "false"
            else -> false
        }

        /** 解析 "7502" / "2万+" / "1.2万" 这类计数文本 */
        internal fun parseCount(text: String?): Long {
            val raw = text?.trim().orEmpty()
            if (raw.isEmpty()) return 0L
            val multiplier = when {
                raw.contains("亿") -> 100_000_000.0
                raw.contains("万") || raw.contains("w", true) -> 10_000.0
                else -> 1.0
            }
            val number = Regex("\\d+(\\.\\d+)?").find(raw)?.value?.toDoubleOrNull() ?: return 0L
            return (number * multiplier).toLong()
        }

        private val DIGITS = Regex("\\d+")
    }
}
