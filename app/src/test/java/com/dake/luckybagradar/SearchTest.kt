package com.dake.luckybagradar

import com.dake.luckybagradar.data.BagStatus
import com.dake.luckybagradar.data.JoinCondition
import com.dake.luckybagradar.data.LiveRoom
import com.dake.luckybagradar.data.LuckyBag
import com.dake.luckybagradar.data.MockLiveRoomDataSource
import com.dake.luckybagradar.data.PrizeCategory
import com.dake.luckybagradar.data.roomMatchesKeyword
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    @Test
    fun mockSearchRooms_findsRoomByPrizeKeyword() = runBlocking {
        val rooms = MockLiveRoomDataSource().searchRooms("鼠标")
        assertEquals(1, rooms.size)
        assertEquals("room-04", rooms.first().id)
        assertTrue(rooms.first().luckyBags.any { it.prizeName.contains("鼠标") && it.status == BagStatus.ONGOING })
    }

    @Test
    fun mockSearchRooms_returnsEmptyForUnmatchedKeyword() = runBlocking {
        val rooms = MockLiveRoomDataSource().searchRooms("不存在的关键词xyz")
        assertTrue(rooms.isEmpty())
    }

    @Test
    fun roomMatchesKeyword_requiresOngoingBagAndAllTokens() {
        val now = System.currentTimeMillis()
        fun room(title: String, bag: LuckyBag) = LiveRoom(
            id = "1", roomId = "1", webRid = "1", title = title,
            anchorName = "主播", anchorId = "a", avatarSeed = 0,
            fansCount = 0, onlineCount = 0, zone = "数码", tags = emptyList(),
            luckyBags = listOf(bag),
        )
        val ongoing = LuckyBag(
            id = "b1", prizeName = "无线游戏鼠标", prizeDesc = "关注参与",
            category = PrizeCategory.DIGITAL, totalCount = 1, participants = 10,
            startTimeMillis = now, endTimeMillis = now + 60_000,
            condition = JoinCondition.FOLLOW, status = BagStatus.ONGOING,
        )
        val drawn = ongoing.copy(id = "b2", status = BagStatus.DRAWN, endTimeMillis = now - 60_000)

        assertTrue(roomMatchesKeyword(room("数码专场", ongoing), "鼠标"))
        assertTrue(roomMatchesKeyword(room("数码专场", ongoing), "无线 鼠标"))
        assertFalse(roomMatchesKeyword(room("数码专场", ongoing), "鼠标 键盘"))
        assertFalse(roomMatchesKeyword(room("数码专场", drawn), "鼠标"))
    }
}
