package com.dake.luckybagradar.data

import kotlinx.coroutines.delay

/**
 * 内置演示数据源。
 *
 * 每次拉取都会以“当前时间”为基准重新生成开奖时间：
 * - seconds > 0 的福袋为进行中，倒计时 seconds 秒后开奖；
 * - seconds < 0 的福袋为已开奖，开奖时间为 |seconds| 秒之前，并附带中奖名单。
 */
class MockLiveRoomDataSource : LiveRoomDataSource {

    override suspend fun fetchRooms(keyword: String?): List<LiveRoom> {
        delay(320) // 模拟网络耗时
        val now = System.currentTimeMillis()
        return roomSpecs.mapIndexed { index, spec -> buildRoom(spec, index, now) }
    }
}

private data class BagSpec(
    val prize: String,
    val cat: PrizeCategory,
    val count: Int,
    val participants: Int,
    /** 正数：距开奖的秒数；负数：已开奖的秒数（绝对值） */
    val seconds: Long,
    val cond: JoinCondition = JoinCondition.FOLLOW,
    val desc: String? = null,
    val isSuper: Boolean = false,
)

private data class RoomSpec(
    val roomId: String,
    val webRid: String,
    val anchor: String,
    val title: String,
    val fans: Long,
    val online: Long,
    val zone: String,
    val tags: List<String>,
    val bags: List<BagSpec>,
)

private fun defaultDesc(category: PrizeCategory): String = when (category) {
    PrizeCategory.DIGITAL -> "官方正品，全国包邮"
    PrizeCategory.BEAUTY -> "专柜同款，私信登记发货"
    PrizeCategory.FOOD -> "产地直发，新鲜包邮"
    PrizeCategory.FASHION -> "当季新款，尺码可选"
    PrizeCategory.COUPON -> "电子卡券，开奖后自动到账"
    PrizeCategory.GAMING -> "官方周边，48 小时内发货"
    PrizeCategory.RED_PACKET -> "现金红包，24 小时内到账"
    PrizeCategory.HOME -> "品质家居，全国包邮"
    PrizeCategory.OTHER -> "直播间福袋奖品，以主播公布为准"
}

private fun buildBag(id: String, spec: BagSpec, now: Long): LuckyBag {
    val ongoing = spec.seconds > 0
    val endTime = if (ongoing) now + spec.seconds * 1000L else now - (-spec.seconds) * 1000L
    val startTime = if (ongoing) now - 5 * 60_000L else endTime - 10 * 60_000L
    val base = LuckyBag(
        id = id,
        prizeName = spec.prize,
        prizeDesc = spec.desc ?: defaultDesc(spec.cat),
        category = spec.cat,
        totalCount = spec.count,
        participants = spec.participants,
        startTimeMillis = startTime,
        endTimeMillis = endTime,
        condition = spec.cond,
        status = if (ongoing) BagStatus.ONGOING else BagStatus.DRAWN,
        isSuper = spec.isSuper,
        // 演示数据：展示“福袋内容依据来自直播间弹幕”的效果
        chatEvidence = when {
            spec.cond == JoinCondition.COMMENT -> listOf(
                ChatEvidence(
                    nickname = "主播",
                    content = "发送弹幕「福袋」参与抽奖",
                    isCondition = true,
                    condition = JoinCondition.COMMENT,
                ),
            )
            spec.isSuper && spec.cond == JoinCondition.FOLLOW_AND_FANS -> listOf(
                ChatEvidence(
                    nickname = "主播",
                    content = "关注并加入粉丝团，发送弹幕「福袋」参与抽奖",
                    isCondition = true,
                    condition = JoinCondition.FOLLOW_AND_FANS,
                ),
            )
            else -> emptyList()
        },
    )
    return if (ongoing) base else base.copy(winners = WinnerFactory.pick(base))
}

private fun buildRoom(spec: RoomSpec, index: Int, now: Long): LiveRoom {
    return LiveRoom(
        id = "room-${(index + 1).toString().padStart(2, '0')}",
        roomId = spec.roomId,
        webRid = spec.webRid,
        title = spec.title,
        anchorName = spec.anchor,
        anchorId = spec.roomId.takeLast(6),
        avatarSeed = index,
        fansCount = spec.fans,
        onlineCount = spec.online,
        zone = spec.zone,
        tags = spec.tags,
        luckyBags = spec.bags.mapIndexed { bagIndex, bag ->
            buildBag("${spec.roomId}-$bagIndex", bag, now)
        },
    )
}

private val roomSpecs: List<RoomSpec> = listOf(
    RoomSpec(
        roomId = "7382910465123", webRid = "820177093",
        anchor = "数码小王子阿凯",
        title = "iPhone 17 Pro 首发开箱！今晚福袋送不停",
        fans = 1_286_000, online = 82_000, zone = "带货", tags = listOf("数码", "开箱"),
        bags = listOf(
            BagSpec("iPhone 17 Pro 256G", PrizeCategory.DIGITAL, 1, 1286, 200, JoinCondition.FOLLOW_AND_FANS, isSuper = true),
            BagSpec("索尼 WH-1000XM6 耳机", PrizeCategory.DIGITAL, 2, 2431, -180, JoinCondition.FANS_CLUB),
            BagSpec("磁吸充电宝", PrizeCategory.DIGITAL, 5, 642, 38 * 60, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465124", webRid = "820177094",
        anchor = "美妆种草机七七",
        title = "秋冬换季护肤专场｜福袋抽大牌口红",
        fans = 863_000, online = 31_000, zone = "带货", tags = listOf("美妆", "护肤"),
        bags = listOf(
            BagSpec("大牌口红礼盒", PrizeCategory.BEAUTY, 3, 892, 45, JoinCondition.FOLLOW, isSuper = true),
            BagSpec("小棕瓶精华 50ml", PrizeCategory.BEAUTY, 1, 1534, 12 * 60, JoinCondition.FOLLOW_AND_FANS),
            BagSpec("补水面膜 10 片装", PrizeCategory.BEAUTY, 10, 2103, -600, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465125", webRid = "820177095",
        anchor = "深夜食堂老王",
        title = "夜市探店直播！福袋请你吃大餐",
        fans = 452_000, online = 16_000, zone = "美食", tags = listOf("美食", "探店"),
        bags = listOf(
            BagSpec("零食大礼包", PrizeCategory.FOOD, 5, 738, 6 * 60 + 12, JoinCondition.FOLLOW),
            BagSpec("阳澄湖大闸蟹礼券", PrizeCategory.FOOD, 2, 1876, -240, JoinCondition.FANS_CLUB),
        ),
    ),
    RoomSpec(
        roomId = "7382910465126", webRid = "820177096",
        anchor = "王者荣耀小杰",
        title = "王者巅峰赛冲分，福袋送限定手办",
        fans = 2_037_000, online = 124_000, zone = "游戏", tags = listOf("游戏", "王者荣耀"),
        bags = listOf(
            BagSpec("限定手办", PrizeCategory.GAMING, 2, 5230, 18 * 60, JoinCondition.FANS_CLUB),
            BagSpec("100 元游戏点券", PrizeCategory.COUPON, 10, 8821, -900, JoinCondition.COMMENT),
            BagSpec("电竞鼠标", PrizeCategory.GAMING, 3, 2140, 65 * 60, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465127", webRid = "820177097",
        anchor = "潮流穿搭阿泽",
        title = "冬季羽绒服上新，福袋抽联名卫衣",
        fans = 328_000, online = 9_860, zone = "穿搭", tags = listOf("穿搭", "潮牌"),
        bags = listOf(
            BagSpec("联名款卫衣", PrizeCategory.FASHION, 3, 576, 9 * 60 + 30, JoinCondition.FOLLOW),
            BagSpec("经典帆布鞋", PrizeCategory.FASHION, 2, 1204, -400, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465128", webRid = "820177098",
        anchor = "户外老陈",
        title = "川西自驾实况！福袋抽现金红包",
        fans = 675_000, online = 23_000, zone = "户外", tags = listOf("户外", "自驾"),
        bags = listOf(
            BagSpec("现金红包 66 元", PrizeCategory.RED_PACKET, 10, 3620, 2 * 60, JoinCondition.FOLLOW),
            BagSpec("316 保温杯", PrizeCategory.HOME, 5, 890, 40 * 60, JoinCondition.FOLLOW_AND_FANS),
            BagSpec("现金红包 8.8 元", PrizeCategory.RED_PACKET, 20, 4410, -300, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465129", webRid = "820177099",
        anchor = "游戏宅小胖",
        title = "Steam 新游通宵局，福袋送点券",
        fans = 189_000, online = 6_420, zone = "游戏", tags = listOf("游戏", "Steam"),
        bags = listOf(
            BagSpec("100 元游戏点券", PrizeCategory.COUPON, 5, 412, 4 * 60 + 44, JoinCondition.FOLLOW),
            BagSpec("限定手办", PrizeCategory.GAMING, 1, 967, -500, JoinCondition.FANS_CLUB),
        ),
    ),
    RoomSpec(
        roomId = "7382910465130", webRid = "820177100",
        anchor = "甜品师小鹿",
        title = "手工蛋糕教学，福袋抽现金红包",
        fans = 551_000, online = 11_000, zone = "美食", tags = listOf("烘焙", "甜品"),
        bags = listOf(
            BagSpec("现金红包 66 元", PrizeCategory.RED_PACKET, 5, 1103, 33, JoinCondition.FOLLOW),
            BagSpec("咖啡买一送一券", PrizeCategory.COUPON, 30, 480, 15 * 60, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465131", webRid = "820177101",
        anchor = "家电测评阿伟",
        title = "扫地机器人横评，福袋抽保温杯",
        fans = 740_000, online = 28_000, zone = "数码", tags = listOf("家电", "测评"),
        bags = listOf(
            BagSpec("316 保温杯", PrizeCategory.HOME, 5, 1268, 7 * 60, JoinCondition.FOLLOW),
            BagSpec("磁吸充电宝", PrizeCategory.DIGITAL, 3, 2290, -420, JoinCondition.FANS_CLUB),
        ),
    ),
    RoomSpec(
        roomId = "7382910465132", webRid = "820177102",
        anchor = "汉服小姐姐阿璃",
        title = "国风汉服走秀，福袋抽联名款",
        fans = 1_124_000, online = 45_000, zone = "穿搭", tags = listOf("汉服", "国风"),
        bags = listOf(
            BagSpec("通勤托特包", PrizeCategory.FASHION, 3, 1876, 11 * 60, JoinCondition.FOLLOW),
            BagSpec("香薰礼盒", PrizeCategory.HOME, 5, 3420, -700, JoinCondition.FOLLOW_AND_FANS),
        ),
    ),
    RoomSpec(
        roomId = "7382910465133", webRid = "820177103",
        anchor = "健身教练大熊",
        title = "居家燃脂直播课，福袋抽运动装备",
        fans = 296_000, online = 8_730, zone = "运动", tags = listOf("健身", "燃脂"),
        bags = listOf(
            BagSpec("运动水杯", PrizeCategory.HOME, 10, 645, 5 * 60 + 20, JoinCondition.FOLLOW),
            BagSpec("现金红包 8.8 元", PrizeCategory.RED_PACKET, 20, 1520, -200, JoinCondition.COMMENT),
        ),
    ),
    RoomSpec(
        roomId = "7382910465134", webRid = "820177104",
        anchor = "数码测评君",
        title = "笔记本选购指南，福袋送机械键盘",
        fans = 413_000, online = 19_000, zone = "数码", tags = listOf("数码", "笔记本"),
        bags = listOf(
            BagSpec("机械键盘", PrizeCategory.DIGITAL, 2, 932, 14 * 60, JoinCondition.FOLLOW),
            BagSpec("视频会员月卡", PrizeCategory.COUPON, 10, 1408, 2 * 60 + 8, JoinCondition.COMMENT),
        ),
    ),
    RoomSpec(
        roomId = "7382910465135", webRid = "820177105",
        anchor = "吃货阿May",
        title = "广州早茶探店！福袋抽早茶代金券",
        fans = 638_000, online = 21_000, zone = "美食", tags = listOf("美食", "早茶"),
        bags = listOf(
            BagSpec("智利车厘子 2kg", PrizeCategory.FOOD, 2, 1012, 52, JoinCondition.FOLLOW),
            BagSpec("外卖红包 20 元券", PrizeCategory.COUPON, 50, 2876, -360, JoinCondition.FOLLOW_AND_FANS),
            BagSpec("零食大礼包", PrizeCategory.FOOD, 3, 388, 30 * 60, JoinCondition.FOLLOW),
        ),
    ),
    RoomSpec(
        roomId = "7382910465136", webRid = "820177106",
        anchor = "豆豆妈育儿记",
        title = "宝宝秋冬穿搭分享，福袋抽四件套",
        fans = 227_000, online = 7_210, zone = "生活", tags = listOf("母婴", "生活"),
        bags = listOf(
            BagSpec("全棉四件套", PrizeCategory.HOME, 2, 534, 16 * 60, JoinCondition.FANS_CLUB),
        ),
    ),
    RoomSpec(
        roomId = "7382910465137", webRid = "820177107",
        anchor = "音乐人阿澈",
        title = "深夜点歌直播间，福袋抽现金红包",
        fans = 952_000, online = 56_000, zone = "娱乐", tags = listOf("音乐", "点歌"),
        bags = listOf(
            BagSpec("现金红包 8.8 元", PrizeCategory.RED_PACKET, 30, 3280, 108, JoinCondition.FOLLOW),
            BagSpec("咖啡买一送一券", PrizeCategory.COUPON, 20, 1190, 9 * 60, JoinCondition.COMMENT),
        ),
    ),
    RoomSpec(
        roomId = "7382910465138", webRid = "820177108",
        anchor = "球鞋鉴定师老K",
        title = "球鞋开箱鉴定，福袋抽联名帆布鞋",
        fans = 519_000, online = 14_000, zone = "潮流", tags = listOf("球鞋", "鉴定"),
        bags = listOf(
            BagSpec("联名帆布鞋", PrizeCategory.FASHION, 2, 806, 3 * 60 + 55, JoinCondition.FOLLOW_AND_FANS, isSuper = true),
            BagSpec("现金红包 66 元", PrizeCategory.RED_PACKET, 5, 2044, -260, JoinCondition.FANS_CLUB),
            BagSpec("潮牌卫衣", PrizeCategory.FASHION, 1, 455, 25 * 60, JoinCondition.FOLLOW),
        ),
    ),
)
