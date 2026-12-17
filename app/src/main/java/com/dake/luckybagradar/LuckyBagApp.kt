package com.dake.luckybagradar

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.dake.luckybagradar.data.DouyinSessionStore
import com.dake.luckybagradar.data.DouyinWebDataSource
import com.dake.luckybagradar.data.LiveRoomDataSource
import com.dake.luckybagradar.data.LuckyBagRepository
import com.dake.luckybagradar.data.MockLiveRoomDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class LuckyBagApp : Application() {

    lateinit var container: AppContainer
        private set

    private var startedActivityCount = 0

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        container.repository.start()
        registerForegroundTracking()
    }

    /** 测试可覆写为仅使用演示数据的容器，保证截图稳定 */
    protected open fun createContainer(): AppContainer = AppContainer(this)

    /**
     * 前后台监听：所有 Activity 都退到后台时暂停仓库的定时轮询，
     * 回到前台后立即刷新一次并恢复轮询。
     */
    private fun registerForegroundTracking() {
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
                if (startedActivityCount == 1) {
                    container.repository.onForegroundChanged(true)
                }
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0) {
                    container.repository.onForegroundChanged(false)
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}

/** 简单的依赖容器：全局唯一的仓库实例与登录态存储 */
class AppContainer(
    context: Context,
    useRealData: Boolean = BuildConfig.USE_REAL_DOUYIN_DATA,
    dataSourceOverride: LiveRoomDataSource? = null,
) {

    private val appContext = context.applicationContext

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 抖音登录态（Cookie）加密本地存储 */
    val sessionStore = DouyinSessionStore(appContext)

    private val dataSource: LiveRoomDataSource =
        dataSourceOverride ?: if (useRealData) {
            DouyinWebDataSource(cookieProvider = { sessionStore.cookie.value })
        } else {
            MockLiveRoomDataSource()
        }

    val repository: LuckyBagRepository = LuckyBagRepository(
        remoteSource = dataSource,
        scope = appScope,
        remoteIsDemo = !useRealData,
    )

    /** 登录态发生变化后立即重新拉取数据 */
    fun onSessionChanged() {
        appScope.launch { repository.refresh() }
    }
}
