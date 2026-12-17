package com.dake.luckybagradar

/** 真实数据样式截图测试用 Application：注入静态“实时数据”样例 */
class TestRealLuckyBagApp : LuckyBagApp() {
    override fun createContainer(): AppContainer =
        AppContainer(this, useRealData = true, dataSourceOverride = RealSampleRooms.source())
}
