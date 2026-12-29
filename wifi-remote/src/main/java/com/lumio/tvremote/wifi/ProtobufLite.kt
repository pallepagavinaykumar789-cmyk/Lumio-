package com.lumio.tvremote.wifi

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Minimal, zero-dependency Protocol Buffers wire-format encoder/decoder
 * tailored for Android TV Remote Protocol V2 length-delimited messages.
 */
object ProtobufLite {

    class Writer {
        private val out = ByteArrayOutputStream()

        fun varint(fieldNumber: Int, value: Long): Writer {
            writeTag(fieldNumber, wireType = 0)
            writeRawVarint(value)
            return this
        }

        fun varint(fieldNumber: Int, value: Int): Writer = varint(fieldNumber, value.toLong() and 0xFFFF_FFFFL)

        fun bytes(fieldNumber: Int, data: ByteArray): Writer {
            writeTag(fieldNumber, wireType = 2)
            writeRawVarint(data.size.toLong())
            out.write(data)
            return this
        }

        fun string(fieldNumber: Int, value: String): Writer =
            bytes(fieldNumber, value.toByteArray(StandardCharsets.UTF_8))

        fun message(fieldNumber: Int, body: Writer): Writer =
            bytes(fieldNumber, body.toByteArray())

        fun message(fieldNumber: Int, body: ByteArray): Writer =
            bytes(fieldNumber, body)

        fun toByteArray(): ByteArray = out.toByteArray()

        /**
         * Returns the message prefixed with its unsigned varint byte length,
         * matching Android TV Remote V2 TLS framing.
         */
        fun toDelimitedByteArray(): ByteArray {
            val payload = out.toByteArray()
            val framed = ByteArrayOutputStream(payload.size + 5)
            writeRawVarintTo(framed, payload.size.toLong())
            framed.write(payload)
            return framed.toByteArray()
        }

        private fun writeTag(fieldNumber: Int, wireType: Int) {
            writeRawVarint(((fieldNumber shl 3) or wireType).toLong())
        }

        private fun writeRawVarint(value: Long) {
            writeRawVarintTo(out, value)
        }

        private fun writeRawVarintTo(target: ByteArrayOutputStream, raw: Long) {
            var v = raw
            while ((v and 0x7FL.inv()) != 0L) {
                target.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            target.write((v and 0x7FL).toInt())
        }
    }

    sealed class FieldValue {
        data class Varint(val value: Long) : FieldValue()
        data class Bytes(val value: ByteArray) : FieldValue()
    }

    /**
     * Reads one varint-length-delimited frame from [input].
     * Returns null on clean EOF.
     */
    fun readDelimitedFrame(input: InputStream): ByteArray? {
        var length = 0
        var shift = 0
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (shift == 0) null else throw IllegalStateException("Truncated varint length header")
            }
            length = length or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
            if (shift > 28) throw IllegalStateException("Varint length header too large")
        }
        if (length < 0 || length > 1024 * 1024) {
            throw IllegalStateException("Invalid frame length: $length")
        }
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read == -1) throw IllegalStateException("Truncated protobuf frame ($offset/$length)")
            offset += read
        }
        return buf
    }

    fun decode(data: ByteArray): Map<Int, List<FieldValue>> {
        val result = mutableMapOf<Int, MutableList<FieldValue>>()
        var pos = 0
        while (pos < data.size) {
            val (tag, nextPos) = readVarint(data, pos)
            pos = nextPos
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            val field = when (wireType) {
                0 -> {
                    val (v, p) = readVarint(data, pos)
                    pos = p
                    FieldValue.Varint(v)
                }
                1 -> {
                    pos += 8
                    continue
                }
                2 -> {
                    val (lenLong, p) = readVarint(data, pos)
                    val len = lenLong.toInt()
                    val end = (p + len).coerceAtMost(data.size)
                    val slice = data.copyOfRange(p, end)
                    pos = end
                    FieldValue.Bytes(slice)
                }
                5 -> {
                    pos += 4
                    continue
                }
                else -> break
            }
            result.getOrPut(fieldNumber) { mutableListOf() }.add(field)
        }
        return result
    }

    fun getVarint(msg: Map<Int, List<FieldValue>>, field: Int): Long =
        (msg[field]?.firstOrNull() as? FieldValue.Varint)?.value ?: 0L

    fun getBytes(msg: Map<Int, List<FieldValue>>, field: Int): ByteArray? =
        (msg[field]?.firstOrNull() as? FieldValue.Bytes)?.value

    fun getString(msg: Map<Int, List<FieldValue>>, field: Int): String =
        getBytes(msg, field)?.toString(StandardCharsets.UTF_8).orEmpty()

    fun getMessage(msg: Map<Int, List<FieldValue>>, field: Int): Map<Int, List<FieldValue>>? =
        getBytes(msg, field)?.let { decode(it) }

    fun has(msg: Map<Int, List<FieldValue>>, field: Int): Boolean = msg.containsKey(field)

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int> {
        var value = 0L
        var shift = 0
        var pos = start
        while (pos < data.size) {
            val b = data[pos].toInt() and 0xFF
            pos++
            value = value or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return value to pos
            shift += 7
            if (shift > 63) throw IllegalStateException("Malformed varint")
        }
        throw IllegalStateException("Unexpected end of buffer while reading varint")
    }
}
