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
 * 1. 已安装抖音 -> 尝试深链 snssdk1128://live?room_id=xxx；
 * 2. 否则（或深链失败）-> 用浏览器打开 https://live.douyin.com/{webRid} 网页版直播间；
 * 3. 都失败时返回 FAILED，由调用方提示用户复制链接。
 */
object DouyinNavigator {

    private const val DOUYIN_PACKAGE = "com.ss.android.ugc.aweme"

    enum class Result { OPENED_APP, OPENED_WEB, FAILED }

    fun liveWebUrl(room: LiveRoom): String = "https://live.douyin.com/${room.webRid}"

    fun liveDeepLink(room: LiveRoom): String =
        "snssdk1128://live?room_id=${room.roomId}&user_id=${room.anchorId}&from=webview&refer=web"

    fun isDouyinInstalled(context: Context): Boolean =
        context.packageManager.getLaunchIntentForPackage(DOUYIN_PACKAGE) != null

    fun openLiveRoom(context: Context, room: LiveRoom): Result {
        if (isDouyinInstalled(context)) {
            val opened = startView(context, Uri.parse(liveDeepLink(room)))
            if (opened) return Result.OPENED_APP
        }
        val openedWeb = startView(context, Uri.parse(liveWebUrl(room)))
        return if (openedWeb) Result.OPENED_WEB else Result.FAILED
    }

    fun copyLink(context: Context, room: LiveRoom) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("抖音直播间", liveWebUrl(room)))
        Toast.makeText(context, "直播间链接已复制", Toast.LENGTH_SHORT).show()
    }

    private fun startView(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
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
