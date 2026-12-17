package com.dake.luckybagradar.data

/**
 * 福袋奖品分类，用于首页与详情页的分类筛选。
 * [accent] 为 ARGB 色值，UI 层转换为 Compose Color。
 */
enum class PrizeCategory(
    val label: String,
    val emoji: String,
    val accent: Long,
    /** 切换分类时用于抖音直播搜索的关键词 */
    val searchKeyword: String,
) {
    DIGITAL("手机数码", "📱", 0xFF4C8DFF, "手机 福袋"),
    BEAUTY("美妆护肤", "💄", 0xFFFF6FA5, "美妆 福袋"),
    FOOD("美食生鲜", "🍜", 0xFFFFA630, "美食 福袋"),
    FASHION("服饰鞋包", "👟", 0xFFA57BFF, "服饰 福袋"),
    COUPON("虚拟卡券", "🎫", 0xFF2ED3A0, "会员卡券 福袋"),
    GAMING("游戏周边", "🎮", 0xFF7C8CFF, "游戏 福袋"),
    RED_PACKET("现金红包", "🧧", 0xFFFF4D5E, "红包 福袋"),
    HOME("家居百货", "🏠", 0xFF3FC8D6, "家居 福袋"),
    /** 未能从接口获取奖品名称时的兜底分类 */
    OTHER("其他", "🎁", 0xFF8E8EA0, "福袋"),
}

enum class BagStatus {
    /** 进行中，可参与 */
    ONGOING,

    /** 已开奖，展示中奖名单 */
    DRAWN,
}

enum class JoinCondition(val label: String) {
    FOLLOW("关注主播"),
    FANS_CLUB("加入粉丝团"),
    COMMENT("发送指定评论"),
    FOLLOW_AND_FANS("关注并加粉丝团"),
    ANYONE("点击参与"),
}

data class Winner(
    val nickname: String,
    val prizeName: String,
    val drawTimeMillis: Long,
)

/**
 * 直播间弹幕（福袋内容依据）。
 * 抖音网页端福袋明细受登录态/风控限制时，从直播间公屏弹幕中提取主播发布的
 * “发送弹幕 xx 参与抽奖”等参与条件，作为福袋内容的依据展示。
 */
data class ChatEvidence(
    /** 弹幕发送者昵称（抖音网页端已做脱敏） */
    val nickname: String,
    val content: String,
    /** 是否为福袋参与条件类弹幕（如含“发送弹幕 / 口令 / 参与条件”等） */
    val isCondition: Boolean = false,
    /** 从弹幕中推断出的参与方式 */
    val condition: JoinCondition? = null,
)

/**
 * 一个福袋（一场抽奖）。
 */
data class LuckyBag(
    val id: String,
    val prizeName: String,
    val prizeDesc: String,
    val category: PrizeCategory,
    /** 奖品份数，即中奖名额 */
    val totalCount: Int,
    /** 当前参与人数 */
    val participants: Int,
    val startTimeMillis: Long,
    /** 开奖时间 */
    val endTimeMillis: Long,
    val condition: JoinCondition,
    val status: BagStatus,
    val winners: List<Winner> = emptyList(),
    /**
     * 是否拿到了福袋的完整明细（奖品、倒计时、参与人数等）。
     * 真实数据源在抖音网页端未返回福袋明细时为 false，界面会提示进入直播间查看。
     */
    val detailAvailable: Boolean = true,
    /**
     * 是否为“超级福袋”（抖音电商直播间专属抽奖工具）。
     * 识别依据：接口明确标记 / 奖品含“超级福袋”，或电商直播间内带完整明细的抽奖。
     */
    val isSuper: Boolean = false,
    /**
     * 直播间弹幕中的福袋内容依据（参与条件弹幕优先，其次是近期弹幕）。
     * 由网页端 `webcast/im/fetch/` 弹幕接口解析得到。
     */
    val chatEvidence: List<ChatEvidence> = emptyList(),
) {
    /** 弹幕中的福袋参与条件文案（仅取条件类弹幕，无则为 null） */
    val chatCondition: String?
        get() = chatEvidence.firstOrNull { it.isCondition }?.content

    /** 是否读取到了弹幕内容依据 */
    val hasChatEvidence: Boolean
        get() = chatEvidence.isNotEmpty()
}

/**
 * 一个抖音直播间及其正在/曾经进行的福袋。
 */
data class LiveRoom(
    val id: String,
    /** 直播间数字房间号，用于 snssdk1128://live?room_id= 深链 */
    val roomId: String,
    /** 网页版房间号，用于 https://live.douyin.com/{webRid} */
    val webRid: String,
    val title: String,
    val anchorName: String,
    val anchorId: String,
    /** 头像底色种子（UI 据此生成渐变头像） */
    val avatarSeed: Int,
    /** 真实头像地址（真实数据源提供，UI 优先加载该图） */
    val avatarUrl: String? = null,
    val fansCount: Long,
    val onlineCount: Long,
    /** 直播分区，如 带货 / 游戏 / 美食 */
    val zone: String,
    val tags: List<String>,
    val luckyBags: List<LuckyBag>,
) {
    val ongoingBags: List<LuckyBag>
        get() = luckyBags.filter { it.status == BagStatus.ONGOING }

    /** 最近一个即将开奖的福袋的开奖时间（忽略倒计时未知的福袋） */
    val nextBagEndMillis: Long?
        get() = ongoingBags.filter { it.endTimeMillis > 0 }.minOfOrNull { it.endTimeMillis }

    /** 该直播间是否包含指定分类的福袋 */
    fun hasCategory(category: PrizeCategory): Boolean =
        luckyBags.any { it.category == category }
}
