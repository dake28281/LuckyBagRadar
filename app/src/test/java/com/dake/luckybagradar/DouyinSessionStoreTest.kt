package com.dake.luckybagradar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dake.luckybagradar.data.CookieCipher
import com.dake.luckybagradar.data.DouyinSessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DouyinSessionStoreTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs
        get() = context.getSharedPreferences("douyin_session", Context.MODE_PRIVATE)

    @Before
    fun resetPrefs() {
        prefs.edit().clear().commit()
    }

    @Test
    fun isLoggedInCookie_requiresSessionCookie() {
        assertFalse(DouyinSessionStore.isLoggedInCookie(""))
        assertFalse(DouyinSessionStore.isLoggedInCookie("ttwid=abc; msToken=xyz"))
        assertTrue(
            DouyinSessionStore.isLoggedInCookie(
                "ttwid=abc; sessionid=0123456789abcdef; msToken=xyz"
            )
        )
        assertTrue(DouyinSessionStore.isLoggedInCookie("sid_tt=abcdefghijklmnop"))
    }

    @Test
    fun normalizeCookie_dedupesAndCleansWhitespace() {
        val normalized = DouyinSessionStore.normalizeCookie(
            " ttwid=abc ; sessionid=11111111; \n ttwid=def ; empty= ; "
        )
        assertEquals("ttwid=def; sessionid=11111111", normalized)
    }

    @Test
    fun mergeCookies_mergesMultipleDomains() {
        val merged = DouyinSessionStore.mergeCookies(
            "ttwid=abc; sessionid=11111111",
            "sessionid=22222222; msToken=xyz",
            null,
        )
        assertTrue(merged.contains("ttwid=abc"))
        assertTrue(merged.contains("sessionid=22222222"))
        assertTrue(merged.contains("msToken=xyz"))
        assertFalse(merged.contains("11111111"))
    }

    @Test
    fun redactCookie_keepsOnlyCookieNames() {
        assertEquals(
            "ttwid=***; sessionid=***; msToken=***",
            DouyinSessionStore.redactCookie("ttwid=abc; sessionid=super-secret; msToken=xyz"),
        )
        assertEquals("", DouyinSessionStore.redactCookie(""))
    }

    @Test
    fun updateCookie_neverStoresPlaintextOnDisk() {
        val store = DouyinSessionStore(context)
        store.updateCookie("ttwid=abc; sessionid=0123456789abcdef; msToken=xyz")
        assertTrue(store.isLoggedIn)

        val rawValues = prefs.all.values.joinToString("|")
        assertFalse(rawValues.contains("0123456789abcdef"))
        assertFalse(rawValues.contains("ttwid=abc"))
        assertFalse(prefs.contains("cookie"))

        if (CookieCipher().isAvailable) {
            assertTrue(prefs.contains("cookie_enc"))
            // 重新加载可解密还原，证明密文可正常读写
            val reloaded = DouyinSessionStore(context)
            assertTrue(reloaded.isLoggedIn)
            assertEquals(store.cookie.value, reloaded.cookie.value)
        }
    }

    @Test
    fun legacyPlaintextCookie_isEncryptedAndRemovedOnLoad() {
        prefs.edit()
            .putString("cookie", "ttwid=abc; sessionid=0123456789abcdef")
            .putLong("updated_at", 123L)
            .commit()

        val store = DouyinSessionStore(context)
        assertTrue(store.isLoggedIn)
        assertFalse(prefs.contains("cookie"))
        assertFalse(prefs.all.values.joinToString("|").contains("0123456789abcdef"))
    }

    @Test
    fun clear_removesStoredCookieAndKey() {
        val store = DouyinSessionStore(context)
        store.updateCookie("ttwid=abc; sessionid=0123456789abcdef")
        store.clear()

        assertFalse(store.isLoggedIn)
        assertFalse(prefs.contains("cookie_enc"))
        assertFalse(prefs.contains("cookie"))
        assertEquals("", store.cookie.value)
        // 重启后也无法恢复登录态
        assertFalse(DouyinSessionStore(context).isLoggedIn)
    }
}
