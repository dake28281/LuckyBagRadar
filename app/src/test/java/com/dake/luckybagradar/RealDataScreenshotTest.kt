package com.dake.luckybagradar

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/** 渲染真实数据模式下的界面状态（仅福袋信号 / 有完整明细），输出到 /tmp/shots/06~08 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = TestRealLuckyBagApp::class)
class RealDataScreenshotTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("/tmp/shots").apply { mkdirs() }

    @Before
    fun setUp() {
        composeRule.mainClock.autoAdvance = false
        ShadowLooper.idleMainLooper()
        (composeRule.activity.application as LuckyBagApp).container.repository.stop()
    }

    private fun pump(rounds: Int = 4) {
        repeat(rounds) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeBy(200)
            Thread.sleep(30)
        }
    }

    private fun waitForText(text: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            pump()
            val ready = composeRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
            if (ready) break
            Thread.sleep(80)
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
    fun realHome() {
        composeRule.setContent {
            LuckyBagTheme { HomeScreen(onRoomClick = {}, onLoginClick = {}) }
        }
        waitForText("点击进直播间查看")
        save("06_real_home")
    }

    @Test
    fun realDetailUnknownSignal() {
        composeRule.setContent {
            LuckyBagTheme { DetailScreen(roomId = "real-unknown", onBack = {}, onOpenLogin = {}) }
        }
        waitForText("进入直播间观看")
        save("07_real_detail_unknown")
    }

    @Test
    fun realDetailKnownBag() {
        composeRule.setContent {
            LuckyBagTheme { DetailScreen(roomId = "real-known", onBack = {}, onOpenLogin = {}) }
        }
        waitForText("进入直播间观看")
        save("08_real_detail_known")
    }
}
