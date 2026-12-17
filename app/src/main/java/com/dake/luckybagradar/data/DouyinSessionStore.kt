package com.dake.luckybagradar.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 抖音登录态（Cookie）本地存储。
 *
 * Cookie 由 App 内 WebView 登录后从 CookieManager 读取（或用户手动粘贴），
 * 仅保存在本机 SharedPreferences 中，用于给实时数据请求附上登录态。
 */
class DouyinSessionStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _cookie = MutableStateFlow(prefs.getString(KEY_COOKIE, "").orEmpty())
    val cookie: StateFlow<String> = _cookie.asStateFlow()

    private val _updatedAt = MutableStateFlow(prefs.getLong(KEY_UPDATED_AT, 0L))
    val updatedAt: StateFlow<Long> = _updatedAt.asStateFlow()

    val isLoggedIn: Boolean
        get() = isLoggedInCookie(_cookie.value)

    /** 保存新的 Cookie（会做规范化去重）；返回保存后的完整 Cookie */
    fun updateCookie(raw: String): String {
        val normalized = normalizeCookie(raw)
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString(KEY_COOKIE, normalized)
            .putLong(KEY_UPDATED_AT, now)
            .apply()
        _cookie.value = normalized
        _updatedAt.value = now
        return normalized
    }

    fun clear() {
        prefs.edit().remove(KEY_COOKIE).remove(KEY_UPDATED_AT).apply()
        _cookie.value = ""
        _updatedAt.value = 0L
    }

    companion object {
        private const val PREFS_NAME = "douyin_session"
        private const val KEY_COOKIE = "cookie"
        private const val KEY_UPDATED_AT = "updated_at"

        /** 判断 Cookie 中是否含有有效的登录凭证 */
        fun isLoggedInCookie(cookie: String): Boolean {
            val map = parseCookiePairs(cookie)
            return LOGIN_COOKIE_KEYS.any { key ->
                val value = map[key].orEmpty()
                value.length >= 8 && value != "0"
            }
        }

        /** 把 Cookie 字符串解析为 name -> value（同名后者覆盖前者） */
        fun parseCookiePairs(cookie: String): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            cookie.split(';').forEach { part ->
                val trimmed = part.trim()
                val idx = trimmed.indexOf('=')
                if (idx <= 0) return@forEach
                val name = trimmed.substring(0, idx).trim()
                val value = trimmed.substring(idx + 1).trim()
                if (name.isNotEmpty()) result[name] = value
            }
            return result
        }

        /** 规范化 Cookie：去掉换行与重复项，保证可直接放进 Cookie 请求头 */
        fun normalizeCookie(raw: String): String {
            val cleaned = raw.replace("\r", "").replace("\n", ";")
            val pairs = parseCookiePairs(cleaned)
            return pairs.entries
                .filter { it.key.isNotEmpty() && it.value.isNotEmpty() }
                // 过滤掉 cookie 名里可能出现的非法字符
                .filter { entry -> entry.key.none { it.isWhitespace() || it == '=' } }
                .joinToString("; ") { "${it.key}=${it.value}" }
        }

        /** 合并多个来源的 Cookie（例如 www.douyin.com 与 live.douyin.com 两个域） */
        fun mergeCookies(vararg cookies: String?): String {
            val merged = LinkedHashMap<String, String>()
            cookies.filterNotNull().forEach { c ->
                merged.putAll(parseCookiePairs(c))
            }
            return merged.entries
                .filter { it.value.isNotEmpty() }
                .joinToString("; ") { "${it.key}=${it.value}" }
        }

        private val LOGIN_COOKIE_KEYS = listOf("sessionid", "sessionid_ss", "sid_tt")
    }
}
