package com.dake.luckybagradar

import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.DouyinWebDataSource
import com.dake.luckybagradar.data.JoinCondition
import com.dake.luckybagradar.data.PrizeCategory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DouyinWebDataSourceTest {

    private val feedJson = """
        {
          "status_code": 0,
          "data": [
            {
              "type": 1,
              "data": {
                "id_str": "7720118395789708073",
                "title": "情感直播连线 #情感 #连麦",
                "user_count": 7502,
                "stats": {"user_count_str": "7502"},
                "owner": {
                  "id_str": "681319011989655",
                  "display_id": "suchen",
                  "nickname": "苏晨情感电台",
                  "web_rid": "508806883196",
                  "avatar_thumb": {"url_list": ["https://example.com/avatar.jpg"]},
                  "follow_info": {"follower_count": 1185549}
                },
                "others": {
                  "web_enter_benefit_point_data": {"has_ongoing_lottery": true, "has_ongoing_lucky_money": false}
                }
              }
            },
            {
              "type": 1,
              "data": {
                "id_str": "10001",
                "title": "没有福袋的直播间",
                "owner": {"web_rid": "20002", "nickname": "路人"},
                "others": {
                  "web_enter_benefit_point_data": {"has_ongoing_lottery": false}
                }
              }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseFeedRooms_keepsOnlyRoomsWithOngoingLottery() {
        val rooms = DouyinWebDataSource.parseFeedRooms(feedJson, now = 1_000L)
        assertEquals(1, rooms.size)
        val room = rooms.first()
        assertEquals("7720118395789708073", room.roomId)
        assertEquals("508806883196", room.webRid)
        assertEquals("苏晨情感电台", room.anchorName)
        assertEquals("suchen", room.anchorId)
        assertEquals(1_185_549L, room.fansCount)
        assertEquals(7_502L, room.onlineCount)
        assertEquals("https://example.com/avatar.jpg", room.avatarUrl)
    }

    @Test
    fun parseLotteryBag_mapsRealFields() {
        val now = 1_797_480_000_000L
        val snapshot = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "7720118395789708073",
            webRid = "508806883196",
            title = "情感直播连线",
            anchorName = "苏晨情感电台",
            anchorId = "suchen",
            avatarUrl = null,
            fansCount = 100L,
            onlineCount = 50L,
        )
        val info = JSONObject(
            """
            {
              "lottery_id_str": "7592500106839919375",
              "draw_time": ${(now + 300_000) / 1000},
              "start_time": ${(now - 60_000) / 1000},
              "prize_info": {"name": "现金红包 66元", "prize_description": "关注主播即可参与"},
              "prize_count": 5,
              "lucky_count": 3,
              "candidate_num": 1286,
              "conditions": [{"type": 3, "content": "万事顺意"}, {"type": 7}]
            }
            """.trimIndent()
        )
        val bag = DouyinWebDataSource.parseLotteryBag(info, snapshot, now)
        assertNotNull(bag)
        bag!!
        assertEquals("现金红包 66元", bag.prizeName)
        assertEquals(PrizeCategory.RED_PACKET, bag.category)
        assertEquals(3, bag.totalCount)
        assertEquals(1286, bag.participants)
        assertEquals(BagStatus.ONGOING, bag.status)
        assertEquals(JoinCondition.FOLLOW_AND_FANS, bag.condition)
        assertTrue(bag.detailAvailable)
        assertTrue(bag.prizeDesc.contains("口令：万事顺意"))
        assertTrue(bag.winners.isEmpty())
    }

    @Test
    fun parseLotteryBag_returnsNullForEmptyData() {
        val snapshot = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "1", webRid = "2", title = "t", anchorName = "a", anchorId = "a",
            avatarUrl = null, fansCount = 0, onlineCount = 0,
        )
        assertEquals(null, DouyinWebDataSource.parseLotteryBag(JSONObject("{}"), snapshot, 1_000L))
    }

    @Test
    fun parseLotteryBag_parsesWinnersWhenProvided() {
        val now = 1_797_480_000_000L
        val snapshot = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "1", webRid = "2", title = "t", anchorName = "a", anchorId = "a",
            avatarUrl = null, fansCount = 0, onlineCount = 0,
        )
        val info = JSONObject(
            """
            {
              "lottery_id_str": "1001",
              "draw_time": ${(now - 10_000) / 1000},
              "prize_info": {"name": "口红"},
              "lucky_count": 2,
              "candidate_num": 888,
              "conditions": [{"type": 7}],
              "lucky_users": [
                {"nickname": "小幸运"},
                {"user": {"nickname": "锦鲤本鲤"}}
              ]
            }
            """.trimIndent()
        )
        val bag = DouyinWebDataSource.parseLotteryBag(info, snapshot, now)
        assertNotNull(bag)
        bag!!
        assertEquals(BagStatus.DRAWN, bag.status)
        assertEquals(2, bag.winners.size)
        assertEquals("小幸运", bag.winners[0].nickname)
        assertEquals("锦鲤本鲤", bag.winners[1].nickname)
    }

    @Test
    fun classifyAndCountHelpers() {
        assertEquals(PrizeCategory.DIGITAL, DouyinWebDataSource.classifyPrize("iPhone 17 Pro 手机"))
        assertEquals(PrizeCategory.GAMING, DouyinWebDataSource.classifyPrize("限定手办 游戏周边"))
        assertEquals(PrizeCategory.OTHER, DouyinWebDataSource.classifyPrize("神秘大奖"))
        assertEquals(20_000L, DouyinWebDataSource.parseCount("2万+"))
        assertEquals(7_502L, DouyinWebDataSource.parseCount("7502"))
        assertEquals(12_000L, DouyinWebDataSource.parseCount("1.2万"))
        assertEquals(0L, DouyinWebDataSource.parseCount(null))
    }
}
