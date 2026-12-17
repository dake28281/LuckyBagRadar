package com.dake.luckybagradar

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.dake.luckybagradar.ui.detail.DetailScreen
import com.dake.luckybagradar.ui.home.HomeScreen
import com.dake.luckybagradar.ui.theme.LuckyBagTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * 在 JVM 上用 Robolectric 原生图形渲染界面并导出 PNG，便于无设备时检查视觉效果。
 * 运行：./gradlew testDebugUnitTest --tests "*ScreenshotTest*"
 * 输出目录：/tmp/shots
 *
 * 注意：界面里有每秒跳动的倒计时，测试里关闭自动推进时钟（autoAdvance=false），
 * 改为手动 pump 主线程 Looper 与帧时钟。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = TestLuckyBagApp::class)
class ScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("/tmp/shots").apply { mkdirs() }

    @Before
    fun setUp() {
        composeRule.mainClock.autoAdvance = false
        ShadowLooper.idleMainLooper()
        // 停掉仓库的每秒心跳，避免截图过程中列表数据变化导致节点失效
        (composeRule.activity.application as LuckyBagApp).container.repository.stop()
    }

    private fun pump(rounds: Int = 4) {
        repeat(rounds) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeBy(200)
            Thread.sleep(40)
        }
    }

    private fun waitForText(text: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            pump()
            val ready = composeRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
            if (ready) break
            Thread.sleep(100)
        }
        pump(6)
    }

    private fun save(name: String) {
        pump(3)
        ShadowLooper.idleMainLooper()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        composeRule.runOnUiThread { view.draw(canvas) }
        FileOutputStream(File(outDir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun homeScreen() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("个福袋进行中")
        save("01_home")
    }

    @Test
    fun homeSearchMouse() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("个福袋进行中")
        composeRule.onNodeWithTag("search_input").performTextInput("鼠标")
        pump(3)
        composeRule.onNodeWithTag("search_submit").performClick()
        // 演示数据源在 viewModelScope（主线程调度器）中带有模拟网络延迟，需推进主线程时钟
        ShadowLooper.idleMainLooper(700, TimeUnit.MILLISECONDS)
        waitForText("搜索「鼠标」")
        waitForText("电竞鼠标")
        save("13_home_search_mouse")
    }

    @Test
    fun homeFilterPanelExpanded() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("个福袋进行中")
        composeRule.onNodeWithTag("filter_toggle").performClick()
        pump(6)
        save("10_home_filter_expanded")
    }

    @Test
    fun homeFilteredByBeautyCategory() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("个福袋进行中")
        composeRule.onNodeWithTag("filter_toggle").performClick()
        pump(4)
        composeRule.onNodeWithText("美妆护肤").performClick()
        pump(6)
        save("02_home_filtered_beauty")
    }

    @Test
    fun homeFilteredBySuperBag() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("个福袋进行中")
        composeRule.onNodeWithTag("filter_toggle").performClick()
        pump(4)
        composeRule.onNodeWithTag("filter_super").performClick()
        pump(6)
        save("05_home_super_filter")
    }

    @Test
    fun homeFilteredByCountdown() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("个福袋进行中")
        composeRule.onNodeWithTag("filter_toggle").performClick()
        pump(4)
        composeRule.onNodeWithTag("countdown_4").performClick()
        pump(6)
        save("09_home_countdown_filter")
    }

    @Test
    fun detailScreen() {
        composeRule.setContent {
            LuckyBagTheme { DetailScreen(roomId = "room-04", onBack = {}, onOpenLogin = {}) }
        }
        waitForText("进入直播间观看")
        save("03_detail_top")

        // 0 头部卡片 / 1 分类筛选 / 2 列表标题 / 3 福袋1 / 4 福袋2(已开奖) / 5 福袋3
        composeRule.onNode(
            hasScrollAction() and hasAnyDescendant(hasText("全部福袋", substring = true))
        ).performScrollToIndex(4)
        pump(6)
        save("04_detail_winners")
        // 再往上滑一段，查看底部已开奖福袋与中奖名单末尾
        composeRule.onNode(
            hasScrollAction() and hasAnyDescendant(hasText("中奖名单", substring = true))
        ).performTouchInput { swipeUp() }
        pump(6)
        save("05_detail_bottom")
    }
}
