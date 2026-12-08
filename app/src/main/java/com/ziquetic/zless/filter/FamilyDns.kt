package com.ziquetic.zless.filter

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Asks Cloudflare's "1.1.1.1 for Families" resolver whether a domain is adult content or malware.
 * Blocked domains are answered with 0.0.0.0. Uses DNS over HTTPS (RFC 8484).
 * Only the domain name is sent, never the full address.
 */
class FamilyDns(
    private val transport: (ByteArray) -> ByteArray? = ::httpsTransport,
    private val clock: () -> Long = System::currentTimeMillis
) {
    enum class Verdict { ALLOWED, BLOCKED, UNKNOWN }

    private class Entry(val verdict: Verdict, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    /** A remembered answer, without touching the network. */
    fun cached(host: String): Verdict? =
        cache[host]?.takeIf { it.expiresAt > clock() }?.verdict

    /** Blocking network call: never use on the UI thread. UNKNOWN must be treated as blocked. */
    fun check(host: String): Verdict {
        cached(host)?.let { return it }
        val query = buildQuery(host) ?: return Verdict.UNKNOWN
        val response = transport(query) ?: transport(query) ?: return Verdict.UNKNOWN
        val verdict = parse(response)
        if (verdict != Verdict.UNKNOWN) {
            if (cache.size >= MAX_ENTRIES) cache.clear()
            cache[host] = Entry(verdict, clock() + CACHE_MILLIS)
        }
        return verdict
    }

    companion object {
        private const val ENDPOINT = "https://family.cloudflare-dns.com/dns-query"
        private const val CACHE_MILLIS = 10 * 60 * 1000L
        private const val MAX_ENTRIES = 2000
        private const val TYPE_A = 1
        private const val TYPE_AAAA = 28

        fun buildQuery(host: String): ByteArray? {
            val labels = host.split('.')
            if (host.length > 253 || labels.any { it.isEmpty() || it.length > 63 }) return null
            val out = ByteArrayOutputStream()
            // ID 0, recursion desired, one question.
            out.write(byteArrayOf(0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
            for (label in labels) {
                out.write(label.length)
                out.write(label.toByteArray(Charsets.US_ASCII))
            }
            out.write(byteArrayOf(0, 0, TYPE_A.toByte(), 0, 1))
            return out.toByteArray()
        }

        fun parse(message: ByteArray): Verdict {
            try {
                fun u8(at: Int) = message[at].toInt() and 0xFF
                fun u16(at: Int) = (u8(at) shl 8) or u8(at + 1)

                fun skipName(from: Int): Int {
                    var at = from
                    while (true) {
                        val length = u8(at)
                        if (length == 0) return at + 1
                        if (length and 0xC0 == 0xC0) return at + 2
                        at += length + 1
                    }
                }

                val flags = u16(2)
                val isResponse = flags and 0x8000 != 0
                val truncated = flags and 0x0200 != 0
                if (!isResponse || truncated) return Verdict.UNKNOWN
                when (flags and 0x000F) {
                    0 -> Unit
                    3 -> return Verdict.ALLOWED // no such domain: nothing can load anyway
                    else -> return Verdict.UNKNOWN
                }

                val questions = u16(4)
                val answers = u16(6)
                var at = 12
                repeat(questions) { at = skipName(at) + 4 }
                repeat(answers) {
                    at = skipName(at)
                    val type = u16(at)
                    val length = u16(at + 8)
                    val data = at + 10
                    if (data + length > message.size) return Verdict.UNKNOWN
                    val isAddress = (type == TYPE_A && length == 4) || (type == TYPE_AAAA && length == 16)
                    if (isAddress && (data until data + length).all { message[it].toInt() == 0 }) {
                        return Verdict.BLOCKED
                    }
                    at = data + length
                }
                return Verdict.ALLOWED
            } catch (_: IndexOutOfBoundsException) {
                return Verdict.UNKNOWN
            }
        }

        private fun httpsTransport(query: ByteArray): ByteArray? {
            var connection: HttpURLConnection? = null
            return try {
                connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 5000
                    readTimeout = 5000
                    instanceFollowRedirects = false
                    doOutput = true
                    setRequestProperty("Content-Type", "application/dns-message")
                    setRequestProperty("Accept", "application/dns-message")
                }
                connection.outputStream.use { it.write(query) }
                if (connection.responseCode != 200) null
                // Closing the stream (not disconnecting) lets the connection be reused.
                else connection.inputStream.use { it.readBytes() }
            } catch (_: IOException) {
                connection?.disconnect()
                null
            }
        }
    }
}
