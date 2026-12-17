package com.dake.luckybagradar

import android.app.Application
import android.content.Context
import com.dake.luckybagradar.data.LiveRoomDataSource
import com.dake.luckybagradar.data.LuckyBagRepository
import com.dake.luckybagradar.data.MockLiveRoomDataSource
import com.dake.luckybagradar.data.OfficialApiDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LuckyBagApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.repository.start()
    }
}

/** 简单的依赖容器：全局唯一的仓库实例 */
class AppContainer(context: Context) {

    @Suppress("unused")
    private val appContext = context.applicationContext

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val dataSource: LiveRoomDataSource =
        if (BuildConfig.USE_OFFICIAL_API) OfficialApiDataSource() else MockLiveRoomDataSource()

    val repository: LuckyBagRepository = LuckyBagRepository(
        remoteSource = dataSource,
        scope = appScope,
        remoteIsDemo = !BuildConfig.USE_OFFICIAL_API,
    )
}
