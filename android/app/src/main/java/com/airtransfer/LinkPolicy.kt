package com.airtransfer

import java.net.URI

/**
 * Aturan keamanan link yang dikirim antar perangkat.
 * Link hanya dibuka otomatis kalau https dan domainnya ada di daftar tepercaya.
 */
object LinkPolicy {

    /** Domain tepercaya (domain itu sendiri atau subdomain-nya). */
    val TRUSTED_DOMAINS = listOf("tiktok.com", "youtube.com", "youtu.be", "instagram.com")

    private const val MAX_LENGTH = 2048
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    enum class Verdict { TRUSTED, UNTRUSTED, INVALID }

    /** Mengambil link pertama dari teks bagikan (mis. "Lihat video ini https://vm.tiktok.com/xxx"). */
    fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = URL_REGEX.find(text) ?: return null
        val url = match.value.trimEnd('.', ',', ')', ']', '!', '?', ';')
        return if (url.length <= MAX_LENGTH) url else null
    }

    fun hostOf(url: String): String? = try {
        URI(url).host?.lowercase()
    } catch (e: Exception) {
        null
    }

    fun evaluate(url: String): Verdict {
        if (url.isEmpty() || url.length > MAX_LENGTH) return Verdict.INVALID

        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return Verdict.INVALID
        }

        val scheme = uri.scheme?.lowercase() ?: return Verdict.INVALID
        if (scheme != "https" && scheme != "http") return Verdict.INVALID

        val host = uri.host?.lowercase() ?: return Verdict.INVALID

        // https://tiktok.com@situs-lain.com -> host sebenarnya situs-lain.com
        if (uri.rawUserInfo != null) return Verdict.UNTRUSTED

        // Hanya ASCII biasa: menolak huruf mirip (homograf) dan punycode.
        if (!host.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '.' }) {
            return Verdict.UNTRUSTED
        }
        if (host.contains("xn--")) return Verdict.UNTRUSTED

        if (scheme != "https") return Verdict.UNTRUSTED
        if (uri.port != -1 && uri.port != 443) return Verdict.UNTRUSTED

        val trusted = TRUSTED_DOMAINS.any { host == it || host.endsWith(".$it") }
        return if (trusted) Verdict.TRUSTED else Verdict.UNTRUSTED
    }
}
