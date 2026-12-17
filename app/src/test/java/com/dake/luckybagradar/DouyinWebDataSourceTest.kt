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

    @Test
    fun parseCategoryPage_extractsLotteryRoomsFromSsrPayload() {
        val payload = """{"roomsData":{"data":[
            {"web_rid":"123456","room":{"id_str":"7720000000000000001","title":"带货专场 福袋","stats":{"user_count_str":"2万"},
              "owner":{"nickname":"带货主播","id_str":"11","avatar_thumb":{"url_list":["https://example.com/a.jpg"]},
              "follow_info":{"follower_count":5000}},
              "has_commerce_goods":true,
              "others":{"web_enter_benefit_point_data":{"has_ongoing_lottery":true}}}},
            {"web_rid":"654321","room":{"id_str":"7720000000000000002","title":"没有福袋",
              "owner":{"nickname":"路人"},
              "others":{"web_enter_benefit_point_data":{"has_ongoing_lottery":false}}}}
        ]}}"""
        val escaped = payload.replace("\"", "\\\"").replace("\n", " ")
        val html = "<html><script>self.__pace_f.push([1,\"f:$escaped\"])</script></html>"
        val rooms = DouyinWebDataSource.parseCategoryPage(html)
        assertEquals(1, rooms.size)
        val room = rooms.first()
        assertEquals("7720000000000000001", room.roomId)
        assertEquals("123456", room.webRid)
        assertEquals("带货专场 福袋", room.title)
        assertEquals("带货主播", room.anchorName)
        assertEquals(20_000L, room.onlineCount)
        assertEquals(5_000L, room.fansCount)
        assertTrue(room.isEcommerce)
        assertTrue(room.signalKnown)
    }

    @Test
    fun parseSearchRooms_marksConfirmedAndCandidateRooms() {
        val rawRoom = """{"room":{"id_str":"7720000000000000011","title":"搜索到的福袋间",
            "owner":{"nickname":"主播B","web_rid":"222333"},
            "others":{"web_enter_benefit_point_data":{"has_ongoing_lottery":true}}}}"""
        val json = """{
          "status_code": 0,
          "data": [
            {"lives": {"rawdata": ${JSONObject.quote(rawRoom)}}},
            {"room": {"id_str": "7720000000000000012", "title": "候选直播间",
              "has_commerce_goods": true,
              "owner": {"nickname": "主播C"}}, "web_rid": "444555"}
          ]
        }"""
        val rooms = DouyinWebDataSource.parseSearchRooms(json, 1_000L)
        assertEquals(2, rooms.size)
        val confirmed = rooms.first { it.roomId == "7720000000000000011" }
        assertEquals("222333", confirmed.webRid)
        assertTrue(confirmed.signalKnown)
        val candidate = rooms.first { it.roomId == "7720000000000000012" }
        assertEquals("444555", candidate.webRid)
        assertTrue(!candidate.signalKnown)
        assertTrue(candidate.isEcommerce)
    }

    @Test
    fun parsePartitionSearch_returnsMatchingPartitions() {
        val json = """
            {"status_code":0,"data":{"SearchResult":[
              {"partition":{"id_str":"1011032","type":1,"title":"三角洲行动"}},
              {"partition":{"id_str":"1010045","type":"1","title":"王者荣耀"}},
              {"partition":{"id_str":"1010045","type":1,"title":"重复分区"}},
              {"partition":{}}
            ]}}
        """.trimIndent()
        val hits = DouyinWebDataSource.parsePartitionSearch(json)
        assertEquals(2, hits.size)
        assertEquals("1011032", hits[0].id)
        assertEquals("1", hits[0].type)
        assertEquals("三角洲行动", hits[0].title)
        assertEquals("1010045", hits[1].id)
        assertEquals("王者荣耀", hits[1].title)
    }

    @Test
    fun parsePartitionSearch_returnsEmptyForNoResult() {
        val json = """{"status_code":0,"data":{"SearchResult":[]}}"""
        assertTrue(DouyinWebDataSource.parsePartitionSearch(json).isEmpty())
        assertTrue(DouyinWebDataSource.parsePartitionSearch("""{"status_code":2483,"status_msg":"请先登录"}""").isEmpty())
    }

    @Test
    fun parseSearchRooms_parsesRawdataStringWithTruncationMarker() {
        val raw = """{"id_str":"7720195536833268521","title":"三角洲行动 福袋","user_count":1024,""" +
            """"status":2,"owner":{"nickname":"测试主播","web_rid":"335610475439","display_id":"test","follower_count":1200}}"""
        val json = org.json.JSONObject().apply {
            put("status_code", 0)
            put("data", org.json.JSONArray().put(
                org.json.JSONObject().apply {
                    put("type", 1)
                    put("lives", org.json.JSONObject().put("rawdata", "$raw..."))
                }
            ))
        }.toString()
        val rooms = DouyinWebDataSource.parseSearchRooms(json, 1_000L)
        assertEquals(1, rooms.size)
        assertEquals("7720195536833268521", rooms[0].roomId)
        assertEquals("335610475439", rooms[0].webRid)
        assertEquals("三角洲行动 福袋", rooms[0].title)
        assertEquals("测试主播", rooms[0].anchorName)
        assertTrue(!rooms[0].signalKnown)
    }

    @Test
    fun parseSearchRooms_returnsEmptyWhenNotLoggedIn() {
        val json = """{"status_code": 2483, "status_msg": "请先登录，再继续搜索吧"}"""
        assertTrue(DouyinWebDataSource.parseSearchRooms(json, 1_000L).isEmpty())
    }

    @Test
    fun detectSuperBag_usesFlagsTextAndEcommerceRoom() {
        val now = 1_797_480_000_000L
        val normal = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "1", webRid = "2", title = "普通直播间", anchorName = "a", anchorId = "a",
            avatarUrl = null, fansCount = 0, onlineCount = 0,
        )
        val ecom = normal.copy(title = "带货直播间", isEcommerce = true)
        val info = JSONObject(
            """{"draw_time": ${(now + 60_000) / 1000}, "prize_info": {"name": "神秘大奖"}, "lucky_count": 1}"""
        )
        val normalBag = DouyinWebDataSource.parseLotteryBag(info, normal, now)!!
        assertTrue(!normalBag.isSuper)
        val ecomBag = DouyinWebDataSource.parseLotteryBag(info, ecom, now)!!
        assertTrue(ecomBag.isSuper)

        val flagged = JSONObject(
            """{"draw_time": ${(now + 60_000) / 1000}, "super_lottery": true, "prize_info": {"name": "好礼"}}"""
        )
        val flaggedBag = DouyinWebDataSource.parseLotteryBag(flagged, normal, now)!!
        assertTrue(flaggedBag.isSuper)

        val byText = JSONObject(
            """{"draw_time": ${(now + 60_000) / 1000}, "prize_info": {"name": "超级福袋大奖"}}"""
        )
        val textBag = DouyinWebDataSource.parseLotteryBag(byText, normal, now)!!
        assertTrue(textBag.isSuper)
    }

    @Test
    fun parseLotteryBag_fallsBackToCountDownWhenDrawTimeMissing() {
        val now = 1_797_492_000_000L
        val snapshot = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "1", webRid = "2", title = "普通直播间", anchorName = "a", anchorId = "a",
            avatarUrl = null, fansCount = 0, onlineCount = 0,
        )
        val info = JSONObject(
            """{"count_down": 600, "lucky_count": 3, "candidate_num": 12, "prize_info": {"name": "大牌口红"}}"""
        )
        val bag = DouyinWebDataSource.parseLotteryBag(info, snapshot, now, serverNowMillis = now)!!
        assertEquals(now + 600_000L, bag.endTimeMillis)
        assertEquals(now, bag.startTimeMillis)
        assertTrue(bag.detailAvailable)
        assertEquals("大牌口红", bag.prizeName)
        assertEquals(PrizeCategory.BEAUTY, bag.category)
    }

    @Test
    fun parseLotteryBag_usesCurrentTimeFieldForCountDown() {
        val now = 1_797_492_000_000L
        val snapshot = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "1", webRid = "2", title = "普通直播间", anchorName = "a", anchorId = "a",
            avatarUrl = null, fansCount = 0, onlineCount = 0,
        )
        val info = JSONObject(
            """{"count_down": 120, "current_time": 1797492000, "lucky_count": 1, "prize_info": {"name": "零食大礼包"}}"""
        )
        val bag = DouyinWebDataSource.parseLotteryBag(info, snapshot, now)!!
        assertEquals(1_797_492_120_000L, bag.endTimeMillis)
    }

    @Test
    fun parsePartitionRooms_keepsOnlyOngoingLotteryRooms() {
        val json = """
            {
              "status_code": 0,
              "data": {
                "data": [
                  {
                    "web_rid": "924359664771",
                    "room": {
                      "id_str": "7720175243751263010",
                      "title": "新人主播第一次开播！",
                      "user_count": 3200,
                      "lottery_finish_time": 1797496000,
                      "owner": {
                        "id_str": "111",
                        "display_id": "anchor_a",
                        "nickname": "主播A",
                        "web_rid": "924359664771",
                        "follow_info": {"follower_count": 12000}
                      },
                      "others": {
                        "web_enter_benefit_point_data": {"has_ongoing_lottery": true}
                      }
                    }
                  },
                  {
                    "web_rid": "222",
                    "room": {
                      "id_str": "7720175243751263999",
                      "title": "无福袋房间",
                      "owner": {"id_str": "222", "nickname": "主播B", "web_rid": "222"},
                      "others": {
                        "web_enter_benefit_point_data": {"has_ongoing_lottery": false}
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val rooms = DouyinWebDataSource.parsePartitionRooms(json)
        assertEquals(1, rooms.size)
        val room = rooms.first()
        assertEquals("7720175243751263010", room.roomId)
        assertEquals("924359664771", room.webRid)
        assertEquals(1797496000000L, room.lotteryFinishMillis)
        assertTrue(room.signalKnown)
    }

    @Test
    fun parseFeedRooms_readsLotteryFinishTimeForCountdownFallback() {
        val now = 1_797_492_000_000L
        val json = """
            {
              "status_code": 0,
              "data": [
                {
                  "type": 1,
                  "data": {
                    "id_str": "7720118395789708073",
                    "title": "带开奖时间的福袋直播间",
                    "user_count": 8800,
                    "lottery_finish_time": ${(now + 180_000) / 1000},
                    "owner": {
                      "id_str": "681319011989655",
                      "display_id": "suchen",
                      "nickname": "苏晨情感电台",
                      "web_rid": "508806883196",
                      "follow_info": {"follower_count": 123456}
                    },
                    "others": {
                      "web_enter_benefit_point_data": {"has_ongoing_lottery": true}
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val rooms = DouyinWebDataSource.parseFeedRooms(json, now)
        assertEquals(1, rooms.size)
        assertEquals(now + 180_000L, rooms.first().lotteryFinishMillis)
    }
}
