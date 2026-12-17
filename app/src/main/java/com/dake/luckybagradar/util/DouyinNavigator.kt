package com.dake.luckybagradar.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.dake.luckybagradar.data.LiveRoom

/**
 * 跳转抖音直播间：
 * 1. 点击“进入直播间观看”优先通过深链 snssdk1128://live?room_id=xxx 直接唤起抖音 APP（指定包名，避免打开浏览器）；
 * 2. 深链失败时尝试用抖音 APP 打开直播间网页链接（App Links）；
 * 3. 未安装抖音时回退到浏览器打开 https://live.douyin.com/{webRid}；
 * 4. 都失败时返回 FAILED，由调用方提示用户复制链接。
 */
object DouyinNavigator {

    private const val DOUYIN_PACKAGE = "com.ss.android.ugc.aweme"
    private const val DOUYIN_LITE_PACKAGE = "com.ss.android.ugc.aweme.lite"

    /** 抖音正式版优先，其次极速版 */
    private val DOUYIN_PACKAGES = listOf(DOUYIN_PACKAGE, DOUYIN_LITE_PACKAGE)

    enum class Result { OPENED_APP, OPENED_WEB, FAILED }

    fun liveWebUrl(room: LiveRoom): String = "https://live.douyin.com/${room.webRid}"

    fun liveDeepLink(room: LiveRoom): String =
        "snssdk1128://live?room_id=${room.roomId}&user_id=${room.anchorId}&from=webview&refer=web"

    fun isDouyinInstalled(context: Context): Boolean = douyinPackages(context).isNotEmpty()

    private fun douyinPackages(context: Context): List<String> =
        DOUYIN_PACKAGES.filter { pkg ->
            runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }
                .getOrDefault(false)
        }

    fun openLiveRoom(context: Context, room: LiveRoom): Result {
        // 1. 直接拉起抖音 APP：先深链，再用直播间网页链接兜底（均限定在抖音包内解析）
        for (pkg in douyinPackages(context)) {
            if (startView(context, Uri.parse(liveDeepLink(room)), packageName = pkg)) {
                return Result.OPENED_APP
            }
            if (startView(context, Uri.parse(liveWebUrl(room)), packageName = pkg)) {
                return Result.OPENED_APP
            }
        }
        // 2. 未安装抖音：用浏览器打开网页版直播间
        if (startView(context, Uri.parse(liveWebUrl(room)))) return Result.OPENED_WEB
        return Result.FAILED
    }

    fun copyLink(context: Context, room: LiveRoom) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("抖音直播间", liveWebUrl(room)))
        Toast.makeText(context, "直播间链接已复制", Toast.LENGTH_SHORT).show()
    }

    private fun startView(context: Context, uri: Uri, packageName: String? = null): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (packageName != null) setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
