package com.local.geminiusage.scraper

import android.webkit.CookieManager
import org.json.JSONArray

/**
 * Parses and seeds Google session cookies directly into Android's [CookieManager] so users can
 * authenticate without going through an interactive WebView sign-in flow if they prefer.
 *
 * Accepts:
 * 1. Raw HTTP Cookie header (`Cookie: __Secure-1PSID=...; SID=...; HSID=...`)
 * 2. Semicolon-separated pairs (`__Secure-1PSID=...; __Secure-1PSIDTS=...`)
 * 3. Netscape cookies.txt lines (`domain flag path secure expiry name value`)
 * 4. Cookie-Editor / DevTools JSON array (`[{"name":"__Secure-1PSID","value":"...","domain":".google.com"}]`)
 */
object SessionCookieImporter {

    private val TARGET_ORIGINS = listOf(
        "https://.google.com",
        "https://gemini.google.com"
    )

    fun importCookies(rawInput: String): Int {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return 0

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)

        val pairs: List<CookieEntry> = when {
            trimmed.startsWith("[") -> parseJsonCookies(trimmed)
            trimmed.contains("\t") -> parseNetscapeCookies(trimmed)
            else -> parseHeaderCookies(trimmed)
        }

        if (pairs.isEmpty()) return 0

        var imported = 0
        for (entry in pairs) {
            if (entry.name.isBlank() || entry.value.isBlank()) continue
            val isSecure = entry.secure || entry.name.startsWith("__Secure-") || entry.name.startsWith("__Host-")
            val domainAttr = when {
                entry.name.startsWith("__Host-") -> ""
                entry.domain.isNotBlank() -> "; Domain=${entry.domain}"
                else -> "; Domain=.google.com"
            }
            val secureAttr = if (isSecure) "; Secure" else ""
            val setCookieLine = "${entry.name}=${entry.value}; Path=/$domainAttr$secureAttr"

            val origins = if (entry.name.startsWith("__Host-")) {
                listOf("https://gemini.google.com")
            } else {
                TARGET_ORIGINS
            }
            for (origin in origins) {
                cm.setCookie(origin, setCookieLine)
            }
            imported++
        }

        cm.flush()
        return imported
    }

    private data class CookieEntry(
        val name: String,
        val value: String,
        val domain: String = ".google.com",
        val secure: Boolean = true
    )

    private fun parseJsonCookies(jsonText: String): List<CookieEntry> {
        return runCatching {
            val arr = JSONArray(jsonText)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val value = obj.optString("value", "").trim()
                    val domain = obj.optString("domain", ".google.com").trim()
                    val secure = obj.optBoolean("secure", true)
                    if (name.isNotBlank() && value.isNotBlank()) {
                        add(CookieEntry(name, value, domain, secure))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseNetscapeCookies(text: String): List<CookieEntry> {
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val cols = line.split('\t')
                if (cols.size >= 7) {
                    val domain = cols[0].trim()
                    val secure = cols[3].equals("TRUE", ignoreCase = true)
                    val name = cols[5].trim()
                    val value = cols[6].trim()
                    if (domain.contains("google.com") && name.isNotBlank()) {
                        CookieEntry(name, value, domain, secure)
                    } else null
                } else null
            }
            .toList()
    }

    private fun parseHeaderCookies(text: String): List<CookieEntry> {
        val cleaned = text
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("; ")
            .removePrefix("Cookie:")
            .removePrefix("cookie:")
            .trim()

        val ignoreAttrs = setOf("path", "domain", "expires", "max-age", "samesite", "secure", "httponly", "priority")

        return cleaned.split(';')
            .mapNotNull { token ->
                val part = token.trim()
                val eq = part.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                val name = part.substring(0, eq).trim()
                val value = part.substring(eq + 1).trim()
                if (name.lowercase() in ignoreAttrs || value.isBlank()) null
                else CookieEntry(name = name, value = value)
            }
    }
}
