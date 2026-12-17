package com.dake.luckybagradar.util

import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Locale
import kotlin.random.Random

/**
 * 抖音网页端请求签名算法 a_bogus（纯 Kotlin 实现，算法与网页端 webmssdk 保持一致）。
 *
 * 组成：
 * 1. SM3 摘要（参数、UA、请求体）；
 * 2. 基于固定密钥表的 RC4 + 自定义 Base64 编码；
 * 3. 时间戳、随机数、屏幕信息、固定字段按固定置换表拼接后做混淆；
 * 4. 结果附带随机 msToken 一起作为 query 参数。
 *
 * 说明：仅用于构造 `lottery_info`、分类列表等需要签名的只读网页接口请求，
 * 与 App 内 WebView 登录后拿到的登录态 Cookie 配合使用。
 */
object ABogus {

    private const val AB_ALPHABET =
        "Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe"
    private const val UA_ALPHABET =
        "ckdp1h4ZKsUB80/Mfvw36XIgR25+WQAlEi7NLboqYTOPuzmFjJnryx9HVGDaStCe"
    private const val MS_TOKEN_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"

    private val SCREEN_WIN = "2056|1080|2056|1201|2056|1201|2056|1329|Win32"
    private val SCREEN_MAC = "2056|1080|2056|1201|2056|1201|2056|1329|MacIntel"
    private val PERM = intArrayOf(
        9, 18, 30, 35, 47, 4, 44, 19, 10, 23,
        12, 40, 25, 42, 3, 22, 38, 21, 5, 45,
        1, 29, 6, 43, 33, 14, 36, 37, 2, 46,
        15, 48, 31, 26, 16, 13, 8, 41, 27, 17,
        39, 20, 11, 0, 34, 7, 50, 51, 53, 54,
    )

    private val secureRandom = SecureRandom()

    /** 可注入的熵源，方便单元测试固定输出 */
    data class Entropy(
        val timestamp1: Long,
        val timestamp2: Long,
        val nowMs: Long,
        val nextByte: (limit: Int) -> Int,
    )

    fun defaultEntropy(): Entropy {
        val now = System.currentTimeMillis()
        return Entropy(
            timestamp1 = now,
            timestamp2 = now - Random.nextInt(0, 10),
            nowMs = now,
            nextByte = { limit -> if (limit <= 1) 0 else Random.nextInt(limit) },
        )
    }

    /**
     * 生成 a_bogus 签名。
     * @param rawUrl 已带 query（含 msToken）的完整 URL
     * @param data 请求体（GET 传空串）
     * @param userAgent 必须与请求头里的 User-Agent 完全一致
     */
    fun generate(
        rawUrl: String,
        data: String = "",
        userAgent: String,
        entropy: Entropy = defaultEntropy(),
    ): String {
        val idx = rawUrl.indexOf('?')
        require(idx >= 0) { "rawUrl 必须包含 query" }
        val params = rawUrl.substring(idx + 1) + "dhzx"
        val body = data + "dhzx"

        val parHash1 = sm3(params.toByteArray(Charsets.UTF_8))
        val parArr = sm3(parHash1)
        val dataHash1 = sm3(body.toByteArray(Charsets.UTF_8))
        val dataArr = sm3(dataHash1)

        val uaSalt = 1
        val uaTable = initTable(byteArrayOf(0, 1, uaSalt.toByte()))
        val uaEnc = customBase64(rc4(uaTable, userAgent.toByteArray(Charsets.UTF_8)), UA_ALPHABET)
        val browserArr = sm3(uaEnc.toByteArray(Charsets.UTF_8))

        val screenStr = if (userAgent.contains("Win")) SCREEN_WIN else SCREEN_MAC
        val numBytes = screenStr.toByteArray(Charsets.UTF_8)
        val dateTime3 = (
            ((entropy.nowMs - 1721836800000L) / 1000L / 60L / 60L / 24L / 14L) and 0xFF
            ).toInt()

        val r1 = entropy.nextByte(65535)
        val r1Lo = r1 and 255
        val r1Hi = (r1 shr 8) and 255
        val r2Lo = entropy.nextByte(240) and 255
        val r2Hi = (entropy.nextByte(255) and 77) or 2 or 16 or 32 or 128
        val arr0 = intArrayOf(
            (r1Lo and 170) or (1 and 85), (r1Lo and 85) or (1 and 170),
            (r1Hi and 170) or (0 and 85), (r1Hi and 85) or (0 and 170),
            (r2Lo and 170) or (1 and 85), (r2Lo and 85) or (1 and 170),
            (r2Hi and 170) or (0 and 85), (r2Hi and 85) or (0 and 170),
        )

        val t1 = entropy.timestamp1
        val t2 = entropy.timestamp2
        val lastNumOne = "${(t1 + 3) and 0xFF},".toByteArray(Charsets.UTF_8)

        val arr = IntArray(55)
        arr[0] = 41
        arr[1] = dateTime3
        arr[2] = 5
        arr[3] = ((t1 - t2 + 3) and 0xFF).toInt()
        for (k in 0 until 6) {
            arr[4 + k] = ((t1 ushr (8 * k)) and 0xFF).toInt()
        }
        arr[10] = 1; arr[11] = 0; arr[12] = 1; arr[13] = 0; arr[14] = 1; arr[15] = 0
        arr[16] = 0; arr[17] = 0; arr[18] = uaSalt; arr[19] = 0; arr[20] = 0; arr[21] = 0
        arr[22] = parArr[9].toInt() and 0xFF
        arr[23] = parArr[18].toInt() and 0xFF
        arr[24] = 3
        arr[25] = parArr[3].toInt() and 0xFF
        arr[26] = dataArr[10].toInt() and 0xFF
        arr[27] = dataArr[19].toInt() and 0xFF
        arr[28] = 4
        arr[29] = dataArr[4].toInt() and 0xFF
        arr[30] = browserArr[11].toInt() and 0xFF
        arr[31] = browserArr[21].toInt() and 0xFF
        arr[32] = 5
        arr[33] = browserArr[5].toInt() and 0xFF
        for (k in 0 until 6) {
            arr[34 + k] = ((t2 ushr (8 * k)) and 0xFF).toInt()
        }
        arr[40] = 3
        arr[41] = 6241 and 255
        arr[42] = (6241 shr 8) and 255
        arr[43] = 0; arr[44] = 0
        arr[45] = 6383 and 255
        arr[46] = (6383 shr 8) and 255
        arr[47] = 0; arr[48] = 0
        arr[49] = numBytes.size
        arr[50] = numBytes.size and 255
        arr[51] = (numBytes.size shr 8) and 255
        arr[52] = lastNumOne.size
        arr[53] = lastNumOne.size and 255
        arr[54] = (lastNumOne.size shr 8) and 255

        var lastNum = 0
        for (b in arr0) lastNum = lastNum xor b
        for (i in 0 until 55) {
            if (i == 24 || i == 28 || i == 32 || i == 49 || i == 52) continue
            lastNum = lastNum xor arr[i]
        }

        val payload = ByteArray(PERM.size + numBytes.size + lastNumOne.size + 1)
        var payloadLen = 0
        for (p in PERM) payload[payloadLen++] = (arr[p] and 0xFF).toByte()
        System.arraycopy(numBytes, 0, payload, payloadLen, numBytes.size)
        payloadLen += numBytes.size
        System.arraycopy(lastNumOne, 0, payload, payloadLen, lastNumOne.size)
        payloadLen += lastNumOne.size
        payload[payloadLen++] = (lastNum and 0xFF).toByte()

        val arr29 = ByteArray(arr0.size + 4 * (payload.size / 3 + 1) + 4)
        var arr29Len = 0
        for (b in arr0) arr29[arr29Len++] = (b and 0xFF).toByte()
        var i = 0
        while (i < payload.size) {
            if (i + 2 >= payload.size) {
                while (i < payload.size) arr29[arr29Len++] = payload[i++]
                break
            }
            val rnd = entropy.nextByte(1000) and 255
            val a0 = payload[i].toInt() and 255
            val a1 = payload[i + 1].toInt() and 255
            val a2 = payload[i + 2].toInt() and 255
            arr29[arr29Len++] = ((rnd and 145) or (a0 and 110)).toByte()
            arr29[arr29Len++] = ((rnd and 66) or (a1 and 189)).toByte()
            arr29[arr29Len++] = ((rnd and 44) or (a2 and 211)).toByte()
            arr29[arr29Len++] = ((a0 and 145) or (a1 and 66) or (a2 and 44)).toByte()
            i += 3
        }

        val topR1 = entropy.nextByte(65535) and 255
        val topR2 = entropy.nextByte(40) and 255
        val topHeader = byteArrayOf(
            ((topR1 and 170) or (3 and 85)).toByte(),
            ((topR1 and 85) or (3 and 170)).toByte(),
            ((topR2 and 170) or (82 and 85)).toByte(),
            ((topR2 and 85) or (82 and 170)).toByte(),
        )
        val encrypted = rc4(initTable(byteArrayOf(211.toByte())), arr29.copyOf(arr29Len))
        val garbled = ByteArray(4 + encrypted.size)
        System.arraycopy(topHeader, 0, garbled, 0, 4)
        System.arraycopy(encrypted, 0, garbled, 4, encrypted.size)
        return customBase64(garbled, AB_ALPHABET)
    }

    /**
     * 给 URL 追加 msToken 与 a_bogus 签名参数。
     * @param cookie 登录态 Cookie（若其中带有 msToken 会复用，否则随机生成）
     */
    fun signUrl(
        baseUrl: String,
        cookie: String,
        userAgent: String,
        msTokenOverride: String? = null,
    ): String {
        val msToken = msTokenOverride?.takeIf { it.isNotEmpty() }
            ?: extractMsToken(cookie)
            ?: randomMsToken()
        val sep = if (baseUrl.contains('?')) "&" else "?"
        val unsigned = baseUrl + sep + "msToken=" + urlEncode(msToken)
        val sig = generate(unsigned, "", userAgent)
        return unsigned + "&a_bogus=" + urlEncode(sig)
    }

    fun extractMsToken(cookie: String): String? =
        cookie.split(';').firstNotNullOfOrNull { part ->
            val trimmed = part.trim()
            val idx = trimmed.indexOf('=')
            if (idx <= 0) null
            else if (trimmed.substring(0, idx).trim() == "msToken") {
                trimmed.substring(idx + 1).trim().takeIf { it.isNotEmpty() }
            } else null
        }

    fun randomMsToken(length: Int = 120): String {
        val buf = ByteArray(length)
        secureRandom.nextBytes(buf)
        return buildString(length) {
            for (b in buf) append(MS_TOKEN_ALPHABET[(b.toInt() and 0xFF) % MS_TOKEN_ALPHABET.length])
        }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    // ---------------- SM3 ----------------

    fun sm3(input: ByteArray): ByteArray {
        val reg = intArrayOf(
            0x7380166f, 0x4914b2b9.toInt(), 0x172442d7, 0xda8a0600.toInt(),
            0xa96f30bc.toInt(), 0x163138aa, 0xe38dee4d.toInt(), 0xb0fb0e4e.toInt(),
        )
        val bitLen = input.size.toLong() * 8
        val paddedSize = ((input.size + 9 + 63) / 64) * 64
        val padded = ByteArray(paddedSize)
        System.arraycopy(input, 0, padded, 0, input.size)
        padded[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[paddedSize - 8 + i] = ((bitLen ushr (56 - 8 * i)) and 0xFF).toByte()
        }

        val w = IntArray(132)
        var off = 0
        while (off < paddedSize) {
            for (i in 0 until 16) {
                val p = off + 4 * i
                w[i] = ((padded[p].toInt() and 0xFF) shl 24) or
                    ((padded[p + 1].toInt() and 0xFF) shl 16) or
                    ((padded[p + 2].toInt() and 0xFF) shl 8) or
                    (padded[p + 3].toInt() and 0xFF)
            }
            for (i in 16 until 68) {
                var x = w[i - 16] xor w[i - 9] xor Integer.rotateLeft(w[i - 3], 15)
                x = x xor Integer.rotateLeft(x, 15) xor Integer.rotateLeft(x, 23)
                w[i] = x xor Integer.rotateLeft(w[i - 13], 7) xor w[i - 6]
            }
            for (i in 0 until 64) w[i + 68] = w[i] xor w[i + 4]

            val v = reg.copyOf()
            for (j in 0 until 64) {
                val tj = if (j < 16) 2043430169 else 2055708042.toInt()
                val ss1 = Integer.rotateLeft(
                    Integer.rotateLeft(v[0], 12) + v[4] + Integer.rotateLeft(tj, j % 32),
                    7,
                )
                val ss2 = ss1 xor Integer.rotateLeft(v[0], 12)
                val ff = if (j < 16) {
                    v[0] xor v[1] xor v[2]
                } else {
                    (v[0] and v[1]) or (v[0] and v[2]) or (v[1] and v[2])
                }
                val gg = if (j < 16) {
                    v[4] xor v[5] xor v[6]
                } else {
                    (v[4] and v[5]) or (v[4].inv() and v[6])
                }
                val tt1 = ff + v[3] + ss2 + w[j + 68]
                val tt2 = gg + v[7] + ss1 + w[j]
                v[3] = v[2]
                v[2] = Integer.rotateLeft(v[1], 9)
                v[1] = v[0]
                v[0] = tt1
                v[7] = v[6]
                v[6] = Integer.rotateLeft(v[5], 19)
                v[5] = v[4]
                v[4] = tt2 xor Integer.rotateLeft(tt2, 9) xor Integer.rotateLeft(tt2, 17)
            }
            for (i in 0 until 8) reg[i] = reg[i] xor v[i]
            off += 64
        }

        val out = ByteArray(32)
        for (i in 0 until 8) {
            out[4 * i] = (reg[i] ushr 24).toByte()
            out[4 * i + 1] = (reg[i] ushr 16).toByte()
            out[4 * i + 2] = (reg[i] ushr 8).toByte()
            out[4 * i + 3] = reg[i].toByte()
        }
        return out
    }

    // ---------------- RC4 / Base64 ----------------

    private fun initTable(key: ByteArray): IntArray {
        val nums = IntArray(256) { 255 - it }
        var prev = 0
        for (i in 0 until 256) {
            val num1 = prev * nums[i]
            prev = (num1 + prev + (key[i % key.size].toInt() and 0xFF)) % 256
            val tmp = nums[i]
            nums[i] = nums[prev]
            nums[prev] = tmp
        }
        return nums
    }

    private fun rc4(table: IntArray, data: ByteArray): ByteArray {
        val s = table.copyOf()
        var n4 = 0
        val out = ByteArray(data.size)
        for (i in data.indices) {
            val ch = data[i].toInt() and 0xFF
            val n2 = (i + 1) % 256
            n4 = (n4 + s[n2]) % 256
            val old = s[n2]
            s[n2] = s[n4]
            s[n4] = old
            val n7 = (s[n2] + old) % 256
            out[i] = (ch xor s[n7]).toByte()
        }
        return out
    }

    private fun customBase64(data: ByteArray, alphabet: String): String {
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val rem = data.size - i
            val b0 = data[i].toInt() and 0xFF
            if (rem >= 3) {
                val b1 = data[i + 1].toInt() and 0xFF
                val b2 = data[i + 2].toInt() and 0xFF
                val base = (b0 shl 16) or (b1 shl 8) or b2
                sb.append(alphabet[(base and 0xFC0000) shr 18])
                sb.append(alphabet[(base and 0x03F000) shr 12])
                sb.append(alphabet[(base and 0x000FC0) shr 6])
                sb.append(alphabet[base and 0x3F])
            } else if (rem == 2) {
                val b1 = data[i + 1].toInt() and 0xFF
                val base = (b0 shl 16) or (b1 shl 8)
                sb.append(alphabet[(base and 0xFC0000) shr 18])
                sb.append(alphabet[(base and 0x03F000) shr 12])
                sb.append(alphabet[(base and 0x000FC0) shr 6])
                sb.append('=')
            } else {
                val base = b0 shl 16
                sb.append(alphabet[(base and 0xFC0000) shr 18])
                sb.append(alphabet[(base and 0x03F000) shr 12])
                sb.append("==")
            }
            i += 3
        }
        return sb.toString()
    }

    @Suppress("unused")
    private fun ByteArray.hex(): String = joinToString("") { String.format(Locale.US, "%02x", it) }
}
