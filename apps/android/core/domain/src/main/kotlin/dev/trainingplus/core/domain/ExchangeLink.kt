package dev.trainingplus.core.domain

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** `opentraining://import?d=<base64url(gzip(json))>` links for sharing small items as plain text. */
object ExchangeLink {
    const val PREFIX = "opentraining://import?d="

    /** Encoded links are capped so they survive chat apps and SMS gateways. */
    const val MAX_LINK_CHARS = 32 * 1024

    /** Returns null when the item is too large for a link; share the file instead. */
    fun encode(json: String): String? {
        val bytes =
            ByteArrayOutputStream().also {
                    out ->
                GZIPOutputStream(out).use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.toByteArray()
        val link = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return link.takeIf { it.length <= MAX_LINK_CHARS }
    }

    fun decode(data: String): String {
        if (data.length > MAX_LINK_CHARS) throw ExchangeException("This import link is too long.")
        val bytes =
            try {
                Base64.getUrlDecoder().decode(data.trim())
            } catch (_: IllegalArgumentException) {
                throw ExchangeException("This import link is damaged.")
            }
        return try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > ExchangeLimits.MAX_BYTES) throw ExchangeException("This import link expands to more than 5 MB.")
                }
                out.toString(Charsets.UTF_8.name())
            }
        } catch (error: java.io.IOException) {
            throw ExchangeException("This import link is damaged.")
        }
    }
}
