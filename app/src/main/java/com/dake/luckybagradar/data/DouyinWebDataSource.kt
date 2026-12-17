package com.dake.luckybagradar.data

import com.dake.luckybagradar.util.ABogus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 抖音直播网页端真实数据源。
 *
 * 数据链路（均来自 live.douyin.com）：
 * 1. `GET /webcast/feed/` 拉取当前直播推荐 Feed，返回真实直播间列表；
 *    其中 `others.web_enter_benefit_point_data.has_ongoing_lottery == true` 表示该直播间正在发福袋。
 * 2. 对带福袋的直播间调用 `GET /webcast/lottery/melon/lottery_info/` 获取福袋明细
 *    （奖品、开奖时间、参与人数、参与条件等）。该接口需要：
 *    - 登录态 Cookie（在 App 内登录抖音后获取，通过 [cookieProvider] 提供）；
 *    - `msToken` + `a_bogus` 请求签名（见 [ABogus]）；
 *    - `Referer: https://live.douyin.com/<webRid>`。
 *
 * 数据量优化：
 * - 并行拉取多轮 Feed 并去重，发现更多正在进行福袋的直播间；
 * - 在内存中缓存最近发现过的房间（TTL 内），后续刷新即使 Feed 轮换也能保留仍在进行福袋的房间；
 * - 对缓存中的房间按需刷新福袋明细（默认 90 秒一次），避免每个房间每秒都重复请求。
 *
 * 未登录或接口不返回明细时，只生成 `detailAvailable = false` 的福袋占位，不伪造任何数字。
 */
class DouyinWebDataSource(
    private val client: OkHttpClient = defaultClient(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    /** 登录态 Cookie 提供者（来自 App 内 WebView 登录后的本地存储） */
    private val cookieProvider: () -> String = { "" },
    /** 并行拉取 Feed 的轮数（每轮约 20 个房间），轮数越多发现的福袋直播间越多 */
    private val feedRounds: Int = 16,
    /** 每批并行请求数 */
    private val batchSize: Int = 4,
    private val userAgent: String = USER_AGENT,
) : LiveRoomDataSource {

    private data class CachedRoom(
        val snapshot: RoomSnapshot,
        val lastSeenAt: Long,
        var detail: LuckyBag? = null,
        var detailAt: Long = 0L,
        var lastAttemptAt: Long = 0L,
    )

    private data class BuiltRoom(
        val snapshot: RoomSnapshot,
        val bag: LuckyBag,
        val freshDetail: Boolean,
        val attempted: Boolean,
    )

    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, CachedRoom>()
    private var lastCookie: String? = null

    override suspend fun fetchRooms(): List<LiveRoom> = withContext(Dispatchers.IO) {
        val now = clock()
        val cookie = cookieProvider().trim()

        val discovered = fetchFeedSnapshots(now, cookie)
        if (discovered.isEmpty()) throw IOException("当前未发现正在进行福袋的直播间")

        // 登录态变化（登录/退出）时清空明细缓存，强制重新拉取
        synchronized(cacheLock) {
            if (lastCookie != cookie) {
                lastCookie = cookie
                cache.values.forEach {
                    it.detail = null
                    it.detailAt = 0L
                    it.lastAttemptAt = 0L
                }
            }
        }

        val knownList: List<CachedRoom> = synchronized(cacheLock) {
            discovered.forEach { (id, snapshot) ->
                val old = cache[id]
                if (old != null) {
                    cache[id] = old.copy(snapshot = snapshot, lastSeenAt = now)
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
                    // 未登录时只对 Feed 当轮发现的房间请求明细，避免无意义的高频请求
                    val staleForLogin = cookie.isNotEmpty() &&
                        now - cached.lastAttemptAt > DETAIL_REFRESH_MS &&
                        (cached.detail == null || now - cached.detailAt > DETAIL_REFRESH_MS)
                    val shouldFetch = inFeed || staleForLogin
                    var fetched: LuckyBag? = null
                    if (shouldFetch) {
                        fetched = runCatching { fetchLotteryBag(snapshot, now, cookie) }.getOrNull()
                    }
                    val cachedBag = cached.detail?.let { bag ->
                        if (bag.status == BagStatus.ONGOING && bag.detailAvailable &&
                            bag.endTimeMillis in 1 until now
                        ) {
                            bag.copy(status = BagStatus.DRAWN)
                        } else {
                            bag
                        }
                    }
                    val resolved = fetched ?: cachedBag ?: unknownDetailBag(snapshot, now)
                    BuiltRoom(
                        snapshot = snapshot,
                        bag = resolved,
                        freshDetail = fetched != null,
                        attempted = shouldFetch,
                    )
                }
            }.awaitAll()
        }

        val result = ArrayList<LiveRoom>(built.size)
        synchronized(cacheLock) {
            built.forEach { item ->
                val snapshot = item.snapshot
                val bag = item.bag
                val entry = cache[snapshot.roomId]
                if (entry != null) {
                    if (item.attempted) entry.lastAttemptAt = now
                    if (item.freshDetail && bag.detailAvailable) {
                        entry.detail = bag
                        entry.detailAt = now
                    }
                }
                // 已开奖超过保留时间、且本轮 Feed 不再出现的房间移除，避免列表残留过期房间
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

    /** 并行分批拉取 Feed，仅保留带进行中福袋的房间快照 */
    private suspend fun fetchFeedSnapshots(now: Long, cookie: String): LinkedHashMap<String, RoomSnapshot> {
        val snapshots = LinkedHashMap<String, RoomSnapshot>()
        var anyFeedOk = false
        val rounds = feedRounds.coerceAtLeast(1)
        coroutineScope {
            (0 until rounds).toList().chunked(batchSize.coerceAtLeast(1)).forEach { chunk ->
                chunk.map {
                    async {
                        runCatching { getJson(feedUrl(), REFERER_HOME, cookie) }.getOrNull()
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

    /** 拉取单个直播间的福袋明细；未登录或接口未返回明细时返回 null */
    private fun fetchLotteryBag(snapshot: RoomSnapshot, now: Long, cookie: String): LuckyBag? {
        val referer = "$REFERER_HOME${snapshot.webRid}"
        val signedUrl = ABogus.signUrl(lotteryUrl(snapshot.roomId), cookie, userAgent)
        val body = runCatching { getJson(signedUrl, referer, cookie) }.getOrNull() ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (root.optInt("status_code", 0) != 0) return null
        val data = root.optJSONObject("data") ?: return null
        val info = data.optJSONObject("lottery_info") ?: return null
        if (info.length() == 0) return null
        return parseLotteryBag(info, snapshot, now)
    }

    private fun unknownDetailBag(snapshot: RoomSnapshot, now: Long): LuckyBag = LuckyBag(
        id = "dy-${snapshot.roomId}-signal",
        prizeName = "福袋进行中",
        prizeDesc = "奖品与倒计时需进入直播间查看",
        category = PrizeCategory.OTHER,
        totalCount = 0,
        participants = 0,
        startTimeMillis = now,
        endTimeMillis = 0,
        condition = JoinCondition.ANYONE,
        status = BagStatus.ONGOING,
        winners = emptyList(),
        detailAvailable = false,
    )

    private fun getJson(url: String, referer: String, cookie: String): String {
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

    private fun feedUrl(): String = "$REFERER_HOME" +
        "webcast/feed/?aid=6383&app_name=douyin_web&live_id=1&device_platform=web&language=zh-CN" +
        "&browser_language=zh-CN&enter_from=page_refresh&cookie_enabled=true&screen_width=2560" +
        "&screen_height=1440&browser_platform=Win32&browser_name=Chrome&browser_version=131.0.0.0" +
        "&channel=channel_pc_web&request_tag_from=web&need_map=1&liveid=1&is_draw=1&inner_from_drawer=0" +
        "&custom_count=20&action=load_more&action_type=loadmore" +
        "&enter_source=web_homepage_hot_web_live_card&source_key=web_homepage_hot_web_live_card"

    private fun lotteryUrl(roomId: String): String = "$REFERER_HOME" +
        "webcast/lottery/melon/lottery_info/?aid=6383&app_name=douyin_web&live_id=1" +
        "&device_platform=web&language=zh-CN&enter_from=web_live&cookie_enabled=true" +
        "&screen_width=2560&screen_height=1440&browser_language=zh-CN&browser_platform=Win32" +
        "&browser_name=Chrome&browser_version=131.0.0.0&room_id=$roomId&query_from=1"

    companion object {
        private const val REFERER_HOME = "https://live.douyin.com/"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        /** 发现的房间在内存中保留多久（未再出现在 Feed 中时） */
        private const val CACHE_TTL_MS = 15 * 60 * 1000L
        private const val MAX_ROOMS = 40
        private const val DETAIL_REFRESH_MS = 90 * 1000L
        private const val DRAWN_KEEP_MS = 2 * 60 * 1000L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()

        /** Feed 中一个带进行中福袋的直播间快照 */
        internal data class RoomSnapshot(
            val roomId: String,
            val webRid: String,
            val title: String,
            val anchorName: String,
            val anchorId: String,
            val avatarUrl: String?,
            val fansCount: Long,
            val onlineCount: Long,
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

                val roomId = room.optString("id_str").takeIf { it.matches(Regex("\\d+")) }
                    ?: room.optLong("id").takeIf { it > 0 }?.toString()
                    ?: continue
                val owner = room.optJSONObject("owner") ?: continue
                val webRid = owner.optString("web_rid").takeIf { it.matches(Regex("\\d+")) } ?: continue
                val online = room.optLong("user_count", 0L).takeIf { it > 0 }
                    ?: parseCount(room.optJSONObject("stats")?.optString("user_count_str"))
                val fans = owner.optJSONObject("follow_info")?.optLong("follower_count", 0L)
                    ?.takeIf { it > 0 }
                    ?: parseCount(owner.optJSONObject("follow_info")?.optString("follower_count_str"))
                result.add(
                    RoomSnapshot(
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
                    )
                )
            }
            return result
        }

        /** 解析 lottery_info 为 LuckyBag（未返回有效明细时返回 null） */
        internal fun parseLotteryBag(info: JSONObject, snapshot: RoomSnapshot, now: Long): LuckyBag? {
            val drawSeconds = info.optLong("draw_time", 0L)
            if (drawSeconds <= 0L) return null
            val drawMillis = drawSeconds * 1000L
            val startSeconds = info.optLong("start_time", 0L)
            val startMillis = if (startSeconds > 0) startSeconds * 1000L else now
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
            val desc = buildString {
                if (prizeDesc.isNotEmpty()) append(prizeDesc)
                if (conditionInfo.second.isNotEmpty()) {
                    if (isNotEmpty()) append(" · ")
                    append("口令：").append(conditionInfo.second)
                }
                if (isEmpty()) append("点击福袋参与抽奖")
            }
            val lotteryId = info.optString("lottery_id_str")
                .ifEmpty { info.optLong("lottery_id", 0L).takeIf { it > 0 }?.toString().orEmpty() }
                .ifEmpty { "${snapshot.roomId}-$drawSeconds" }
            val winners = parseWinners(info, prizeName, drawMillis)
            return LuckyBag(
                id = "dy-${snapshot.roomId}-$lotteryId",
                prizeName = prizeName,
                prizeDesc = desc,
                category = classifyPrize(prizeName + " " + prizeDesc),
                totalCount = totalCount,
                participants = participants,
                startTimeMillis = startMillis,
                endTimeMillis = drawMillis,
                condition = conditionInfo.first,
                status = if (drawMillis > now) BagStatus.ONGOING else BagStatus.DRAWN,
                winners = winners,
                detailAvailable = true,
            )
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
    }
}
