package com.dake.luckybagradar

import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.JoinCondition
import com.dake.luckybagradar.data.LiveRoom
import com.dake.luckybagradar.data.LiveRoomDataSource
import com.dake.luckybagradar.data.LuckyBag
import com.dake.luckybagradar.data.PrizeCategory

/** 模拟真实数据源返回的房间（含“仅有福袋信号”与“有完整明细”两种情况），用于界面截图测试 */
object RealSampleRooms {
    fun source(now: Long = System.currentTimeMillis()): LiveRoomDataSource = object : LiveRoomDataSource {
        override suspend fun fetchRooms(keyword: String?): List<LiveRoom> = listOf(
            LiveRoom(
                id = "real-unknown",
                roomId = "7720118395789708073",
                webRid = "508806883196",
                title = "情感直播连线第一名.......",
                anchorName = "苏晨情感电台",
                anchorId = "suchen",
                avatarSeed = "苏晨情感电台".hashCode(),
                avatarUrl = null,
                fansCount = 1_185_585L,
                onlineCount = 8_513L,
                zone = "聊天",
                tags = listOf("情感"),
                luckyBags = listOf(
                    LuckyBag(
                        id = "dy-7720118395789708073-signal",
                        prizeName = "福袋进行中",
                        prizeDesc = "奖品与倒计时需进入直播间查看",
                        category = PrizeCategory.OTHER,
                        totalCount = 0,
                        participants = 0,
                        startTimeMillis = now,
                        endTimeMillis = 0,
                        condition = JoinCondition.ANYONE,
                        status = BagStatus.ONGOING,
                        detailAvailable = false,
                    )
                ),
            ),
            LiveRoom(
                id = "real-known",
                roomId = "7720103058746755894",
                webRid = "421527298234",
                title = "新品口红专场 关注即可参与福袋",
                anchorName = "美妆小橙",
                anchorId = "meizhuang",
                avatarSeed = "美妆小橙".hashCode(),
                avatarUrl = null,
                fansCount = 340_000L,
                onlineCount = 2_910L,
                zone = "带货",
                tags = listOf("美妆"),
                luckyBags = listOf(
                    LuckyBag(
                        id = "dy-7720103058746755894-1",
                        prizeName = "大牌口红礼盒",
                        prizeDesc = "关注主播即可参与 · 口令：新年快乐",
                        category = PrizeCategory.BEAUTY,
                        totalCount = 3,
                        participants = 1_286,
                        startTimeMillis = now - 60_000,
                        endTimeMillis = now + 4 * 60_000,
                        condition = JoinCondition.COMMENT,
                        status = BagStatus.ONGOING,
                    )
                ),
            ),
        )
    }
}
