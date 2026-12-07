package com.local.geminiusage.scraper

import android.webkit.CookieManager
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Lightweight zero-WebView HTTP fast-path for https://gemini.google.com/usage.
 *
 * Uses existing session cookies from Android's CookieManager over a direct HttpsURLConnection on
 * Dispatchers.IO (no Chromium startup, <1s latency, near-zero RAM/battery).
 *
 * Returns:
 * - ScrapeResult(OK) when SSR HTML or Wiz data clearly contains the usage sections
 * - ScrapeResult(SIGN_IN_REQUIRED) when cookies are missing or Google redirects to ServiceLogin
 * - null when the HTTP response succeeded (200) on gemini.google.com/usage as an unhydrated CSR
 *   shell so [LocalUsageFetcher] can transparently fall back to the MutationObserver WebView.
 */
object HttpFastPathScraper {

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_REDIRECTS = 5

    private val scriptStyleRegex = Regex(
        """<(script|style|noscript)\b[^>]*>[\s\S]*?</\1>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val blockTagRegex = Regex(
        """</?(div|p|section|article|header|footer|h[1-6]|li|tr|br|hr|main|aside|span)\b[^>]*>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val anyTagRegex = Regex("""<[^>]+>""")
    private val percentRegex = Regex(
        """\b(\d{1,3})\s*%\s*(used|consumed|remaining|left|available)?""",
        RegexOption.IGNORE_CASE
    )
    private val resetWordRegex = Regex("""^(?:resets?|refreshes?|renews?)\b""", RegexOption.IGNORE_CASE)
    private val sessionHeaderRegex = Regex(
        """^(?:current\s+usage|session(?:\s+limit|\s+usage)?|5[\s-]*hour(?:\s+limit)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val weeklyHeaderRegex = Regex(
        """^(?:weekly(?:\s+limit|\s+usage)?|7[\s-]*day(?:\s+limit)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val stopHeaderRegex = Regex(
        """^(?:get\s+\d+x|upgrade|manage\s+plan|learn\s+more|billing|faq)\b""",
        RegexOption.IGNORE_CASE
    )
    private val resetCleanPatterns = listOf(
        Regex(
            """(?:resets?|refreshes?|renews?)\s+(?:(?:mon|tue|wed|thu|fri|sat|sun|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|tomorrow)[a-z.,\s]*\d{0,2}(?:\s+at\s+\d{1,2}:\d{2}\s*(?:am|pm)?)?)""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """(?:resets?|refreshes?|renews?)\s+at\s+\d{1,2}(?::\d{2})?\s*(?:am|pm)?""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """(?:resets?|refreshes?|renews?)\s+in\s+(?:\d+\s*d(?:ays?)?\s*)?(?:\d+\s*h(?:rs?|ours?)?\s*)?(?:\d+\s*m(?:ins?|inutes?)?)?""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """(?:resets?|refreshes?|renews?)\s+on\s+[a-z]{3,9}\s+\d{1,2}(?:\s+at\s+\d{1,2}:\d{2}\s*(?:am|pm)?)?""",
            RegexOption.IGNORE_CASE
        )
    )

    fun hasGoogleSessionCookies(): Boolean {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return false
        val cookies = buildString {
            append(cm.getCookie(UsageScraper.USAGE_URL).orEmpty())
            append("; ")
            append(cm.getCookie("https://google.com").orEmpty())
        }
        return cookies.contains("SID=") ||
            cookies.contains("__Secure-1PSID=") ||
            cookies.contains("__Secure-3PSID=")
    }

    suspend fun tryScrape(): ScrapeResult? = withContext(Dispatchers.IO) {
        val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull()
            ?: return@withContext null

        val initialCookie = cookieManager.getCookie(UsageScraper.USAGE_URL).orEmpty().trim()
        if (initialCookie.isBlank() || !hasGoogleSessionCookies()) {
            return@withContext ScrapeResult(
                status = SyncStatus.SIGN_IN_REQUIRED,
                sessionRemainingPercent = null,
                sessionResetCountdown = "",
                weeklyRemainingPercent = null,
                weeklyResetCountdown = "",
                rawDebugSummary = "Status: SIGN_IN_REQUIRED (matchedBy: http-fast-no-session-cookies)"
            )
        }

        var currentUrl = UsageScraper.USAGE_URL
        var redirects = 0

        try {
            while (redirects <= MAX_REDIRECTS) {
                val urlObj = URL(currentUrl)
                val lowerUrl = currentUrl.lowercase(Locale.US)
                if (isAuthRedirectUrl(lowerUrl)) {
                    return@withContext ScrapeResult(
                        status = SyncStatus.SIGN_IN_REQUIRED,
                        sessionRemainingPercent = null,
                        sessionResetCountdown = "",
                        weeklyRemainingPercent = null,
                        weeklyResetCountdown = "",
                        rawDebugSummary = "Status: SIGN_IN_REQUIRED (matchedBy: http-fast-auth-redirect)\nURL: $currentUrl"
                    )
                }

                val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("User-Agent", UsageScraper.sanitizeUserAgent(null))
                    setRequestProperty(
                        "Accept",
                        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                    )
                    setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag())
                    setRequestProperty("Accept-Encoding", "gzip")
                    setRequestProperty("Cache-Control", "no-cache")
                    val cookieForUrl = cookieManager.getCookie(currentUrl).orEmpty()
                    if (cookieForUrl.isNotBlank()) {
                        setRequestProperty("Cookie", cookieForUrl)
                    }
                }

                try {
                    val code = conn.responseCode
                    persistResponseCookies(cookieManager, currentUrl, conn)

                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")
                            ?: return@withContext null
                        val resolved = URL(urlObj, location).toString()
                        if (isAuthRedirectUrl(resolved.lowercase(Locale.US))) {
                            cookieManager.flush()
                            return@withContext ScrapeResult(
                                status = SyncStatus.SIGN_IN_REQUIRED,
                                sessionRemainingPercent = null,
                                sessionResetCountdown = "",
                                weeklyRemainingPercent = null,
                                weeklyResetCountdown = "",
                                rawDebugSummary = "Status: SIGN_IN_REQUIRED (matchedBy: http-fast-302-signin)\nURL: $resolved"
                            )
                        }
                        currentUrl = resolved
                        redirects++
                        continue
                    }

                    if (code != HttpURLConnection.HTTP_OK) {
                        return@withContext null
                    }

                    val html = readBody(conn)
                    cookieManager.flush()
                    return@withContext parseHtmlPayload(html, currentUrl)
                } finally {
                    conn.disconnect()
                }
            }
            null
        } catch (_: Exception) {
            // Let LocalUsageFetcher decide whether network is down or WebView fallback should run
            null
        }
    }

    private fun isAuthRedirectUrl(lowerUrl: String): Boolean {
        return lowerUrl.contains("accounts.google.com") ||
            lowerUrl.contains("servicelogin") ||
            lowerUrl.contains("/signin")
    }

    private fun persistResponseCookies(
        cookieManager: CookieManager,
        url: String,
        conn: HttpURLConnection
    ) {
        val headers = conn.headerFields ?: return
        for ((key, values) in headers) {
            if (key != null && key.equals("Set-Cookie", ignoreCase = true)) {
                for (cookieVal in values) {
                    if (!cookieVal.isNullOrBlank()) {
                        cookieManager.setCookie(url, cookieVal)
                    }
                }
            }
        }
    }

    private fun readBody(conn: HttpURLConnection): String {
        val encoding = conn.contentEncoding?.lowercase(Locale.US).orEmpty()
        val rawStream = conn.inputStream
        val decodedStream = if (encoding.contains("gzip")) GZIPInputStream(rawStream) else rawStream
        return BufferedReader(InputStreamReader(decodedStream, Charsets.UTF_8)).use { reader ->
            val sb = StringBuilder()
            val buffer = CharArray(8192)
            var total = 0
            while (true) {
                val read = reader.read(buffer)
                if (read <= 0) break
                sb.append(buffer, 0, read)
                total += read
                // Cap at 1.5 MB so large bundles don't bloat heap
                if (total >= 1_500_000) break
            }
            sb.toString()
        }
    }

    internal fun parseHtmlPayload(html: String, finalUrl: String): ScrapeResult? {
        if (html.isBlank()) return null

        // Check if Google returned an inline unauthenticated Wiz page ("SNlM0e" missing AND sign-in prompt present)
        val hasWizAuthToken = html.contains("\"SNlM0e\"") || html.contains("SIDCC")
        val visibleLines = extractVisibleLines(html)
        val joinedLower = visibleLines.joinToString("\n").lowercase(Locale.US)

        if (!hasWizAuthToken &&
            joinedLower.contains("sign in") &&
            !joinedLower.contains("current usage") &&
            !joinedLower.contains("weekly limit") &&
            !joinedLower.contains("%")
        ) {
            return ScrapeResult(
                status = SyncStatus.SIGN_IN_REQUIRED,
                sessionRemainingPercent = null,
                sessionResetCountdown = "",
                weeklyRemainingPercent = null,
                weeklyResetCountdown = "",
                rawDebugSummary = "Status: SIGN_IN_REQUIRED (matchedBy: http-fast-unauthenticated-body)\nURL: $finalUrl"
            )
        }

        // 1. Parse visible SSR text lines using the exact same section-anchored rules as UsageScraper.EXTRACTION_JS
        val ssrParsed = parseLinesForQuotas(visibleLines, sourceTag = "http-fast-ssr", finalUrl = finalUrl)
        if (ssrParsed != null) return ssrParsed

        // 2. Inspect AF_initDataCallback / inline escaped text fragments in case SSR placed strings inside script payloads
        val scriptStringLines = extractCandidateLinesFromScripts(html)
        if (scriptStringLines.isNotEmpty()) {
            val scriptParsed = parseLinesForQuotas(
                scriptStringLines,
                sourceTag = "http-fast-wiz-data",
                finalUrl = finalUrl
            )
            if (scriptParsed != null) return scriptParsed
        }

        // Valid authenticated 200 shell, but quota numbers require JS execution -> return null to trigger fast WebView fallback
        return null
    }

    private fun extractVisibleLines(html: String): List<String> {
        val withoutScripts = scriptStyleRegex.replace(html, "\n")
        val withNewlines = blockTagRegex.replace(withoutScripts, "\n")
        val stripped = anyTagRegex.replace(withNewlines, " ")
        val decoded = decodeBasicEntities(stripped)
        return decoded
            .lineSequence()
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotBlank() }
            .toList()
    }

    private fun extractCandidateLinesFromScripts(html: String): List<String> {
        if (!html.contains("Current usage", ignoreCase = true) &&
            !html.contains("Weekly limit", ignoreCase = true)
        ) {
            return emptyList()
        }
        // Pull quoted strings from inline scripts near usage keywords
        val literalRegex = Regex(""""([^"\\]{2,120})"""")
        return literalRegex.findAll(html)
            .map { decodeBasicEntities(it.groupValues[1]).trim() }
            .filter { candidate ->
                sessionHeaderRegex.containsMatchIn(candidate) ||
                    weeklyHeaderRegex.containsMatchIn(candidate) ||
                    percentRegex.containsMatchIn(candidate) ||
                    resetWordRegex.containsMatchIn(candidate)
            }
            .toList()
    }

    private fun decodeBasicEntities(input: String): String {
        return input
            .replace("&nbsp;", " ")
            .replace("&#37;", "%")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("\\u0025", "%")
            .replace("\\n", "\n")
    }

    private fun parseLinesForQuotas(
        lines: List<String>,
        sourceTag: String,
        finalUrl: String
    ): ScrapeResult? {
        if (lines.isEmpty()) return null

        var sessionIdx = -1
        var weeklyIdx = -1
        for (i in lines.indices) {
            if (sessionIdx == -1 && sessionHeaderRegex.containsMatchIn(lines[i])) sessionIdx = i
            if (weeklyIdx == -1 && weeklyHeaderRegex.containsMatchIn(lines[i])) weeklyIdx = i
        }
        if (sessionIdx == -1 && weeklyIdx == -1) return null

        var sessionPct: Int? = null
        var sessionReset = ""
        var weeklyPct: Int? = null
        var weeklyReset = ""
        val matched = mutableListOf<String>()

        if (sessionIdx != -1) {
            var end = minOf(lines.size, sessionIdx + 6)
            for (i in (sessionIdx + 1) until end) {
                if (weeklyHeaderRegex.containsMatchIn(lines[i]) || stopHeaderRegex.containsMatchIn(lines[i])) {
                    end = i
                    break
                }
            }
            val (rem, rst) = parseSection(lines.subList(sessionIdx, end))
            if (rem != null) {
                sessionPct = rem
                sessionReset = rst
                matched.add("$sourceTag-session")
            }
        }

        if (weeklyIdx != -1) {
            var end = minOf(lines.size, weeklyIdx + 6)
            for (i in (weeklyIdx + 1) until end) {
                if (sessionHeaderRegex.containsMatchIn(lines[i]) || stopHeaderRegex.containsMatchIn(lines[i])) {
                    end = i
                    break
                }
            }
            val (rem, rst) = parseSection(lines.subList(weeklyIdx, end))
            if (rem != null) {
                weeklyPct = rem
                weeklyReset = rst
                matched.add("$sourceTag-weekly")
            }
        }

        if (sessionPct == null && weeklyPct == null) return null

        val summary = buildString {
            appendLine("Status: OK (matchedBy: ${matched.joinToString(", ")})")
            appendLine("Session: ${sessionPct?.let { "$it% left" } ?: "N/A"} · ${sessionReset.ifBlank { "no reset" }}")
            appendLine("Weekly:  ${weeklyPct?.let { "$it% left" } ?: "N/A"} · ${weeklyReset.ifBlank { "no reset" }}")
            appendLine("URL: $finalUrl")
        }.trim()

        return ScrapeResult(
            status = SyncStatus.OK,
            sessionRemainingPercent = sessionPct,
            sessionResetCountdown = sessionReset,
            weeklyRemainingPercent = weeklyPct,
            weeklyResetCountdown = weeklyReset,
            rawDebugSummary = summary
        )
    }

    private fun parseSection(sectionLines: List<String>): Pair<Int?, String> {
        var rem: Int? = null
        var reset = ""
        for (ln in sectionLines) {
            if (rem == null) {
                val m = percentRegex.find(ln)
                if (m != null) {
                    val v = m.groupValues[1].toIntOrNull()
                    if (v != null && v in 0..100) {
                        val low = ln.lowercase(Locale.US)
                        rem = if (low.contains("remaining") || low.contains("left") || low.contains("available")) {
                            v
                        } else {
                            100 - v
                        }
                    }
                }
            }
            if (reset.isEmpty() && resetWordRegex.containsMatchIn(ln)) {
                reset = cleanResetLine(ln)
            }
        }
        return rem to reset
    }

    private fun cleanResetLine(line: String): String {
        for (pattern in resetCleanPatterns) {
            val m = pattern.find(line)
            if (m != null) {
                return m.value.replace(Regex("""\s+"""), " ").trim()
            }
        }
        return if (resetWordRegex.containsMatchIn(line)) line.take(36).trim() else ""
    }
}
