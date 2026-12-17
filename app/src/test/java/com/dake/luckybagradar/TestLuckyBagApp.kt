package com.dake.luckybagradar

/** 截图测试用 Application：强制使用内置演示数据，保证界面渲染稳定可复现 */
class TestLuckyBagApp : LuckyBagApp() {
    override fun createContainer(): AppContainer = AppContainer(this, useRealData = false)
}
