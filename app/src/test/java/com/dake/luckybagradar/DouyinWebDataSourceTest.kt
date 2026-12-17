package com.dake.luckybagradar

import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.ChatEvidence
import com.dake.luckybagradar.data.DouyinWebDataSource
import com.dake.luckybagradar.data.JoinCondition
import com.dake.luckybagradar.data.PrizeCategory
import com.dake.luckybagradar.data.ProtoReader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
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
    fun parseImChats_parsesProtoChatMessagesIncludingGzipPayload() {
        fun chatPayload(nickname: String, content: String): ByteArray {
            val user = ByteArrayOutputStream().also {
                ProtoReader.writeVarintField(it, 1, 12345L)
                ProtoReader.writeStringField(it, 3, nickname)
            }.toByteArray()
            return ByteArrayOutputStream().also {
                ProtoReader.writeBytesField(it, 2, user)
                ProtoReader.writeStringField(it, 3, content)
            }.toByteArray()
        }

        fun gzip(bytes: ByteArray): ByteArray =
            ByteArrayOutputStream().also { out ->
                GZIPOutputStream(out).use { it.write(bytes) }
            }.toByteArray()

        fun envelope(method: String, payload: ByteArray, msgId: Long): ByteArray = ByteArrayOutputStream().also {
            ProtoReader.writeStringField(it, 1, method)
            ProtoReader.writeBytesField(it, 2, payload)
            ProtoReader.writeVarintField(it, 3, msgId)
        }.toByteArray()

        val condition = chatPayload("主播***", "发送弹幕「福袋」参与抽奖")
        val normal = chatPayload("观众***", "哈哈哈哈")
        val roomMsg = ByteArrayOutputStream().also {
            ProtoReader.writeStringField(it, 1, "欢迎来到直播间")
        }.toByteArray()
        val raw = ByteArrayOutputStream().also { root ->
            ProtoReader.writeBytesField(root, 1, envelope("WebcastChatMessage", gzip(condition), 101L))
            ProtoReader.writeBytesField(root, 1, envelope("WebcastChatMessage", normal, 102L))
            ProtoReader.writeBytesField(root, 1, envelope("WebcastRoomMessage", roomMsg, 103L))
        }.toByteArray()

        val chats = DouyinWebDataSource.parseImChats(raw)
        assertEquals(2, chats.size)
        val first = chats[0]
        assertEquals("主播***", first.nickname)
        assertEquals("发送弹幕「福袋」参与抽奖", first.content)
        assertTrue(first.isCondition)
        assertEquals(JoinCondition.COMMENT, first.condition)
        assertEquals("福袋", DouyinWebDataSource.extractChatCondition(first.content))
        val second = chats[1]
        assertEquals("观众***", second.nickname)
        assertEquals("哈哈哈哈", second.content)
        assertTrue(!second.isCondition)
    }

    @Test
    fun chatConditionDetectionAndExtraction() {
        assertTrue(DouyinWebDataSource.isConditionChat("发送弹幕「福袋」参与抽奖"))
        assertTrue(DouyinWebDataSource.isConditionChat("口令：万事顺意"))
        assertTrue(DouyinWebDataSource.isConditionChat("关注主播并加入粉丝团参与福袋抽奖"))
        assertTrue(!DouyinWebDataSource.isConditionChat("哈哈哈哈"))
        assertTrue(!DouyinWebDataSource.isConditionChat("大家晚上好"))

        assertEquals("福袋", DouyinWebDataSource.extractChatCondition("发送弹幕「福袋」参与抽奖"))
        assertEquals("福袋", DouyinWebDataSource.extractChatCondition("发送弹幕福袋参与抽奖"))
        assertEquals("万事顺意", DouyinWebDataSource.extractChatCondition("口令：万事顺意 参与抽奖"))
        assertEquals("666", DouyinWebDataSource.extractChatCondition("参与方式：发送弹幕 666"))
        assertEquals(JoinCondition.COMMENT, DouyinWebDataSource.inferConditionFromChat("发送弹幕「福袋」参与抽奖"))
        assertEquals(JoinCondition.FOLLOW_AND_FANS, DouyinWebDataSource.inferConditionFromChat("关注主播并加入粉丝团参与福袋抽奖"))
        assertEquals(JoinCondition.FOLLOW, DouyinWebDataSource.inferConditionFromChat("关注主播参与福袋抽奖"))

        val selected = DouyinWebDataSource.selectChatEvidence(
            listOf(
                ChatEvidence("a", "大家好", isCondition = false),
                ChatEvidence("b", "发送弹幕「福袋」参与抽奖", isCondition = true, condition = JoinCondition.COMMENT),
                ChatEvidence("c", "大家好", isCondition = false),
            ),
        )
        assertEquals(2, selected.size)
        assertTrue(selected.first().isCondition)
    }

    @Test
    fun parseLotteryBag_usesChatConditionAsBagContentEvidence() {
        val now = 1_797_492_000_000L
        val snapshot = DouyinWebDataSource.Companion.RoomSnapshot(
            roomId = "1", webRid = "2", title = "零食直播间", anchorName = "a", anchorId = "a",
            avatarUrl = null, fansCount = 0, onlineCount = 0,
        )
        val info = JSONObject(
            """{"draw_time": ${(now + 120_000) / 1000}, "prize_info": {"name": "零食大礼包"}, "lucky_count": 2}"""
        )
        val evidence = DouyinWebDataSource.parseImChats(
            ByteArrayOutputStream().also { root ->
                val user = ByteArrayOutputStream().also { ProtoReader.writeStringField(it, 3, "主播***") }.toByteArray()
                val payload = ByteArrayOutputStream().also {
                    ProtoReader.writeBytesField(it, 2, user)
                    ProtoReader.writeStringField(it, 3, "发送弹幕「福袋」参与抽奖")
                }.toByteArray()
                val envelope = ByteArrayOutputStream().also {
                    ProtoReader.writeStringField(it, 1, "WebcastChatMessage")
                    ProtoReader.writeBytesField(it, 2, payload)
                    ProtoReader.writeVarintField(it, 3, 1L)
                }.toByteArray()
                ProtoReader.writeBytesField(root, 1, envelope)
            }.toByteArray()
        )
        val bag = DouyinWebDataSource.parseLotteryBag(info, snapshot, now, chatEvidence = evidence)!!
        assertEquals(JoinCondition.COMMENT, bag.condition)
        assertTrue(bag.prizeDesc.contains("弹幕条件：福袋"))
        assertEquals(1, bag.chatEvidence.size)
        assertTrue(bag.hasChatEvidence)
        assertEquals("发送弹幕「福袋」参与抽奖", bag.chatCondition)
    }
}
