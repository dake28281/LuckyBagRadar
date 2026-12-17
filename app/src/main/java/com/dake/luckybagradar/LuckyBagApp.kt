package com.dake.luckybagradar

import android.app.Application
import android.content.Context
import com.dake.luckybagradar.data.DouyinWebDataSource
import com.dake.luckybagradar.data.LiveRoomDataSource
import com.dake.luckybagradar.data.LuckyBagRepository
import com.dake.luckybagradar.data.MockLiveRoomDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

open class LuckyBagApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        container.repository.start()
    }

    /** 测试可覆写为仅使用演示数据的容器，保证截图稳定 */
    protected open fun createContainer(): AppContainer = AppContainer(this)
}

/** 简单的依赖容器：全局唯一的仓库实例 */
class AppContainer(
    context: Context,
    useRealData: Boolean = BuildConfig.USE_REAL_DOUYIN_DATA,
    dataSourceOverride: LiveRoomDataSource? = null,
) {

    @Suppress("unused")
    private val appContext = context.applicationContext

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val dataSource: LiveRoomDataSource =
        dataSourceOverride ?: if (useRealData) DouyinWebDataSource() else MockLiveRoomDataSource()

    val repository: LuckyBagRepository = LuckyBagRepository(
        remoteSource = dataSource,
        scope = appScope,
        remoteIsDemo = !useRealData,
    )
}
