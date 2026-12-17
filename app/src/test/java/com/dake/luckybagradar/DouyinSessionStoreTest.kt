package com.dake.luckybagradar

import com.dake.luckybagradar.data.DouyinSessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DouyinSessionStoreTest {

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
}
