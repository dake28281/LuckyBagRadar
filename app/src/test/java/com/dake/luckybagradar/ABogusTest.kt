package com.dake.luckybagradar

import com.dake.luckybagradar.util.ABogus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** a_bogus 签名算法的确定性向量测试（参考实现为同算法的 Python/Go 版本） */
class ABogusTest {

    private fun fixedEntropy(t1: Long, t2: Long, now: Long, seed: Long): ABogus.Entropy {
        var state = seed
        return ABogus.Entropy(
            timestamp1 = t1,
            timestamp2 = t2,
            nowMs = now,
            nextByte = { limit ->
                state = (state * 1103515245L + 12345L) and 0x7FFFFFFFL
                if (limit <= 1) 0 else (state % limit).toInt()
            },
        )
    }

    @Test
    fun sm3_matchesKnownVectors() {
        assertEquals(
            "66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0",
            ABogus.sm3("abc".toByteArray()).toHex(),
        )
        assertEquals(
            "1ab21d8355cfa17f8e61194831e81a8f22bec8c728fefb747ed035eb5082aa2b",
            ABogus.sm3(ByteArray(0)).toHex(),
        )
    }

    @Test
    fun generate_matchesReferenceVectors() {
        val ua1 = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        val url1 = "https://live.douyin.com/webcast/lottery/melon/lottery_info/" +
            "?aid=6383&app_name=douyin_web&live_id=1&device_platform=web&language=zh-CN" +
            "&enter_from=web_live&cookie_enabled=true&screen_width=2560&screen_height=1440" +
            "&browser_language=zh-CN&browser_platform=Win32&browser_name=Chrome" +
            "&browser_version=131.0.0.0&room_id=7720128956548008754&query_from=1&msToken=ABCDEF123"
        val sig1 = ABogus.generate(
            rawUrl = url1,
            data = "",
            userAgent = ua1,
            entropy = fixedEntropy(1797484719000, 1797484718994, 1797484719000, 1),
        )
        assertEquals(
            "m6UVg7XLYdAcPdKtmcZre1NlIHVANsuyYMTOWO5TedQULqeOr8PCunb3Jxwp47L0CRZsh117gnFlYDdcpGUwpH9kumkvS8kjbUIn98mLZ1wvYl40gHfwCuzNCJaTU50E0CojJARII08cIx5UDHNkUcA7C/ixsQJdBHHCpdUGi2z22eT9BHq2uNtDEXFKBYI4qE==",
            sig1,
        )

        val ua2 = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.0 Safari/605.1.15"
        val url2 = "https://live.douyin.com/webcast/web/partition/detail/room/v2/" +
            "?aid=6383&count=15&offset=0&partition=102&partition_type=4&msToken=xyz"
        val sig2 = ABogus.generate(
            rawUrl = url2,
            data = "{\"x\":1}",
            userAgent = ua2,
            entropy = fixedEntropy(1800000000123, 1800000000100, 1800000000456, 42),
        )
        assertEquals(
            "E74fhtyLQpWfcV/bmO/RCvMlqg6MNTSyW-T/W7oPrrsEL70P0SxDNqwejOoj412JRuZhilVH0VFfbDVPqzXqkKnkwmkfSi465uxAVg0o01qDbUT0gqRTCzTNHJGbUbzE0Oo6JAU6U08aIxOULNPTUa-77/irsYkdMqH5pQRaN2F12tG90ZMpPuvWJDSeU43hQ07yHAb=",
            sig2,
        )
    }

    @Test
    fun signUrl_appendsMsTokenAndABogus() {
        val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
        val signed = ABogus.signUrl(
            baseUrl = "https://live.douyin.com/webcast/lottery/melon/lottery_info/?aid=6383&room_id=1",
            cookie = "ttwid=abc; msToken=MY_TOKEN_123; sessionid=xyz",
            userAgent = ua,
        )
        assertTrue(signed.contains("msToken=MY_TOKEN_123"))
        assertTrue(signed.contains("&a_bogus="))
        assertTrue(signed.substringAfter("&a_bogus=").length > 100)
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
