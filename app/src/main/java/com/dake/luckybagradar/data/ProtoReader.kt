package com.dake.luckybagradar.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * 极简 protobuf 二进制读取器（仅用于解析抖音直播 `webcast/im/fetch/` 弹幕响应）。
 *
 * 不依赖 protobuf 运行库：按 wire type 拆分 `(字段号, 类型, 值)`，
 * 支持 varint / length-delimited / 32-bit / 64-bit，并对 gzip 压缩的 payload 自动解压。
 */
internal object ProtoReader {

    data class Field(
        val number: Int,
        val wireType: Int,
        val varint: Long = 0L,
        val bytes: ByteArray = ByteArray(0),
    )

    /** 解析一段 protobuf 数据为字段列表；遇到不支持的 wire type（如 group）时安全停止 */
    fun parse(buf: ByteArray, start: Int = 0, end: Int = buf.size): List<Field> {
        val out = ArrayList<Field>()
        var i = start
        while (i < end) {
            val key = readVarint(buf, i, end) ?: break
            i = key.second
            val number = (key.first ushr 3).toInt()
            val wireType = (key.first and 7L).toInt()
            when (wireType) {
                0 -> {
                    val v = readVarint(buf, i, end) ?: break
                    i = v.second
                    out.add(Field(number, wireType, varint = v.first))
                }
                2 -> {
                    val len = readVarint(buf, i, end) ?: break
                    i = len.second
                    val size = len.first.toInt()
                    if (size < 0 || i + size > end) break
                    out.add(Field(number, wireType, bytes = buf.copyOfRange(i, i + size)))
                    i += size
                }
                1 -> {
                    if (i + 8 > end) break
                    out.add(Field(number, wireType, bytes = buf.copyOfRange(i, i + 8)))
                    i += 8
                }
                5 -> {
                    if (i + 4 > end) break
                    out.add(Field(number, wireType, bytes = buf.copyOfRange(i, i + 4)))
                    i += 4
                }
                else -> break
            }
        }
        return out
    }

    fun bytes(fields: List<Field>, number: Int): List<ByteArray> =
        fields.filter { it.number == number && it.wireType == 2 }.map { it.bytes }

    fun firstBytes(fields: List<Field>, number: Int): ByteArray? =
        fields.firstOrNull { it.number == number && it.wireType == 2 }?.bytes

    fun firstString(fields: List<Field>, number: Int): String? =
        firstBytes(fields, number)?.let { decodeUtf8(it) }

    /** 将字节数组按 UTF-8 解码；非法/二进制内容返回 null */
    fun decodeUtf8(bytes: ByteArray): String? {
        val text = String(bytes, Charsets.UTF_8)
        if (text.contains('\uFFFD')) return null
        return text
    }

    /** 若 payload 为 gzip 压缩（1f 8b 开头）则解压 */
    fun maybeGunzip(bytes: ByteArray): ByteArray {
        if (bytes.size < 2) return bytes
        if (bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
        return runCatching {
            GZIPInputStream(ByteArrayInputStream(bytes)).use(InputStream::readBytes)
        }.getOrDefault(bytes)
    }

    // ---------------- 编码工具（单元测试构造 protobuf 样本用） ----------------

    fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
    }

    fun writeStringField(out: ByteArrayOutputStream, number: Int, value: String) {
        writeBytesField(out, number, value.toByteArray(Charsets.UTF_8))
    }

    fun writeBytesField(out: ByteArrayOutputStream, number: Int, value: ByteArray) {
        writeVarint(out, ((number shl 3) or 2).toLong())
        writeVarint(out, value.size.toLong())
        out.write(value)
    }

    fun writeVarintField(out: ByteArrayOutputStream, number: Int, value: Long) {
        writeVarint(out, ((number shl 3) or 0).toLong())
        writeVarint(out, value)
    }

    private fun readVarint(buf: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var i = start
        while (i < end && shift < 64) {
            val b = buf[i].toInt() and 0xFF
            i++
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result to i
            shift += 7
        }
        return null
    }
}
