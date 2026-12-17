package com.dake.luckybagradar.data

/**
 * 抖音开放平台数据源骨架 —— 真实数据接入点。
 *
 * 说明：
 * 抖音直播间的福袋（参与人数、开奖倒计时、中奖名单）属于直播间内互动数据，
 * 并未提供公开的免授权接口；稳定获取需要通过「抖音开放平台」申请相应能力
 * （直播开放服务 / 福袋任务），或使用已获授权的第三方数据服务。
 *
 * 接入步骤：
 * 1. 在抖音开放平台创建应用并申请直播相关权限，拿到 access_token；
 * 2. 调用直播间列表/详情接口，筛选出带有进行中福袋的直播间；
 * 3. 拉取每个福袋的奖品、参与人数、开奖时间，以及已开奖福袋的中奖名单；
 * 4. 将返回数据映射为 [LiveRoom] / [LuckyBag] 返回即可，UI 层无需任何改动；
 * 5. 把 app/build.gradle.kts 里的 USE_OFFICIAL_API 改为 true。
 *
 * 在拿到正式权限前，该数据源返回空列表，仓库会自动回退到内置演示数据。
 */
class OfficialApiDataSource(
    private val accessToken: String = "",
    private val baseUrl: String = "https://open.douyin.com",
) : LiveRoomDataSource {

    override suspend fun fetchRooms(): List<LiveRoom> {
        if (accessToken.isBlank()) return emptyList()

        // TODO: 在此发起真实网络请求（如 OkHttp / Ktor），并解析 JSON 映射为 LiveRoom 列表。
        //  示例（伪代码）：
        //  val rooms = api.getLiveRooms(accessToken)
        //  return rooms.mapNotNull { raw ->
        //      val bags = api.getLuckyBags(accessToken, raw.roomId).map { it.toLuckyBag() }
        //      if (bags.isEmpty()) null else raw.toLiveRoom(bags)
        //  }
        return emptyList()
    }
}
