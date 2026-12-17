package com.dake.luckybagradar.data

/**
 * 直播间福袋数据源抽象。
 *
 * 实现类：
 * - [DouyinWebDataSource]：抖音直播网页端实时数据（真实房间 + 福袋信号/明细）；
 * - [MockLiveRoomDataSource]：内置演示数据，真实数据不可用时自动回退。
 */
interface LiveRoomDataSource {
    /**
     * 拉取当前带有福袋的直播间列表。
     * @param keyword 非空时额外按该关键词搜索抖音直播间（登录态下生效），用于切换分类时的定向搜寻
     */
    suspend fun fetchRooms(keyword: String? = null): List<LiveRoom>

    /**
     * 按关键词搜索正在发福袋的直播间（如“鼠标”）。
     * 只返回与关键词相关、且确认有进行中福袋的直播间。
     */
    suspend fun searchRooms(keyword: String): List<LiveRoom> =
        fetchRooms(null).filter { roomMatchesKeyword(it, keyword) }

    /**
     * 强制重新读取指定直播间的福袋明细（忽略缓存间隔，用于“重新读取”按钮）。
     * 读取成功返回更新后的直播间，失败或不支持时返回 null。
     */
    suspend fun refreshRoomDetail(roomId: String): LiveRoom? = null
}

/** 判断直播间是否与搜索词相关（标题 / 主播 / 分区 / 标签 / 福袋奖品与描述），且仍有进行中的福袋 */
fun roomMatchesKeyword(room: LiveRoom, keyword: String): Boolean {
    val tokens = keyword.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return false
    if (room.luckyBags.none { it.status == BagStatus.ONGOING }) return false
    val text = buildString {
        append(room.title).append(' ')
        append(room.anchorName).append(' ')
        append(room.zone).append(' ')
        append(room.tags.joinToString(" ")).append(' ')
        room.luckyBags.forEach { bag ->
            append(bag.prizeName).append(' ')
            append(bag.prizeDesc).append(' ')
            append(bag.category.label).append(' ')
        }
    }.lowercase()
    return tokens.all { text.contains(it.lowercase()) }
}

/** 根据福袋信息生成中奖名单（演示数据 / 开奖瞬间使用） */
object WinnerFactory {
    private val pool = listOf(
        "小鱼干", "风吹半夏", "可乐加冰", "夜航星", "一颗柠檬", "阿柴不吃鱼",
        "芝士就是力量", "晚风轻拂", "Momo", "南城以南", "橘子汽水", "打工人小张",
        "月亮不睡我不睡", "芋泥波波", "山海皆可平", "Cici", "北岛以北", "星球坠落",
        "奶茶三分糖", "一只考拉", "程序员老王", "Luna", "白日梦想家", "番茄炒蛋",
        "喜鹊登枝", "半糖去冰", "小熊软糖", "林深见鹿",
    )

    fun pick(bag: LuckyBag): List<Winner> {
        val count = bag.totalCount.coerceIn(1, 10)
        val seed = bag.id.hashCode().let { if (it < 0) -it else it } % pool.size
        return List(count) { index ->
            Winner(
                nickname = pool[(seed + index * 3) % pool.size],
                prizeName = bag.prizeName,
                drawTimeMillis = bag.endTimeMillis,
            )
        }
    }
}
