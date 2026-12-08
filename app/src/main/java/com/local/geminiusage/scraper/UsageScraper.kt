package com.local.geminiusage.scraper

import android.webkit.WebSettings
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.local.geminiusage.data.ScrapeResult
import com.local.geminiusage.data.SyncStatus
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Isolated JavaScript scraping, MutationObserver push bridge, and DOM inspection logic
 * for https://gemini.google.com/usage.
 *
 * Primary strategy anchors strictly to the page's section headings ("Current usage" for Session,
 * "Weekly limit" for Weekly) and parses each line individually so Session & Weekly never swap
 * and reset times never bleed into adjacent UI text.
 */
object UsageScraper {

    const val USAGE_URL: String = "https://gemini.google.com/usage"
    const val JS_BRIDGE_NAME: String = "GeminiQuotaBridge"

    private const val FALLBACK_DESKTOP_MOBILE_UA: String =
        "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun sanitizeUserAgent(defaultUserAgent: String?): String {
        if (defaultUserAgent.isNullOrBlank()) return FALLBACK_DESKTOP_MOBILE_UA
        return defaultUserAgent
            .replace(Regex(""";\s*wv\b"""), "")
            .replace(" wv)", ")")
            .replace(Regex("""\bVersion/\d+\.\d+\s*"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    /**
     * Enables native Android WebAuthn / Passkey prompts inside WebView when supported by the
     * device's Android System WebView APK (WebView 124+ via AndroidX WebKit).
     */
    fun enablePasskeySupportIfAvailable(settings: WebSettings): Boolean {
        return runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
                WebSettingsCompat.setWebAuthenticationSupport(
                    settings,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER
                )
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    val EXTRACTION_JS: String = """
        (function() {
          try {
            var url = window.location.href || '';
            var title = document.title || '';
            var bodyText = (document.body && document.body.innerText) ? document.body.innerText : '';
            var lowerUrl = url.toLowerCase();
            var lowerBody = bodyText.toLowerCase();

            // 1. Detect Google sign-in redirect or unauthenticated prompt
            if (
              lowerUrl.indexOf('accounts.google.com') !== -1 ||
              lowerUrl.indexOf('servicelogin') !== -1 ||
              lowerUrl.indexOf('/signin') !== -1 ||
              (lowerBody.indexOf('sign in') !== -1 && lowerBody.indexOf('%') === -1 && lowerBody.indexOf('usage') === -1)
            ) {
              return JSON.stringify({
                status: 'SIGN_IN_REQUIRED',
                sessionRemainingPercent: null,
                sessionResetCountdown: '',
                weeklyRemainingPercent: null,
                weeklyResetCountdown: '',
                matchedBy: 'auth-redirect',
                url: url,
                title: title
              });
            }

            var lines = bodyText.split(/\r?\n/).map(function(s) { return s.trim(); }).filter(Boolean);

            function toRemaining(val, lineText) {
              var low = (lineText || '').toLowerCase();
              if (low.indexOf('remaining') !== -1 || low.indexOf('left') !== -1 || low.indexOf('available') !== -1) {
                return val;
              }
              // Gemini usage page displays "XX% used"
              return 100 - val;
            }

            function cleanResetLine(line) {
              if (!line) return '';
              // Match strictly the reset phrase on this single line, stopping at time/date/duration
              var patterns = [
                /(?:resets?|refreshes?|renews?)\s+(?:(?:mon|tue|wed|thu|fri|sat|sun|jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|tomorrow)[a-z.,\s]*\d{0,2}(?:\s+at\s+\d{1,2}:\d{2}\s*(?:am|pm)?)?)/i,
                /(?:resets?|refreshes?|renews?)\s+at\s+\d{1,2}(?::\d{2})?\s*(?:am|pm)?/i,
                /(?:resets?|refreshes?|renews?)\s+in\s+(?:\d+\s*d(?:ays?)?\s*)?(?:\d+\s*h(?:rs?|ours?)?\s*)?(?:\d+\s*m(?:ins?|inutes?)?)?/i,
                /(?:resets?|refreshes?|renews?)\s+on\s+[a-z]{3,9}\s+\d{1,2}(?:\s+at\s+\d{1,2}:\d{2}\s*(?:am|pm)?)?/i
              ];
              for (var i = 0; i < patterns.length; i++) {
                var m = line.match(patterns[i]);
                if (m) return m[0].replace(/\s+/g, ' ').trim();
              }
              if (/^(?:resets?|refreshes?|renews?)\b/i.test(line)) {
                return line.slice(0, 36).trim();
              }
              return '';
            }

            function parseSection(sectionLines) {
              var rem = null;
              var reset = '';
              for (var i = 0; i < sectionLines.length; i++) {
                var ln = sectionLines[i];
                if (rem === null) {
                  var pm = ln.match(/\b(\d{1,3})\s*%\s*(used|consumed|remaining|left|available)?/i);
                  if (pm) {
                    var v = parseInt(pm[1], 10);
                    if (v >= 0 && v <= 100) {
                      rem = toRemaining(v, ln);
                    }
                  }
                }
                if (!reset && /^(?:resets?|refreshes?|renews?)\b/i.test(ln)) {
                  reset = cleanResetLine(ln);
                }
              }
              return { rem: rem, reset: reset };
            }

            function isSessionHeader(ln) {
              return /^(?:current\s+usage|session(?:\s+limit|\s+usage)?|5[\s-]*hour(?:\s+limit)?)\b/i.test(ln);
            }

            function isWeeklyHeader(ln) {
              return /^(?:weekly(?:\s+limit|\s+usage)?|7[\s-]*day(?:\s+limit)?)\b/i.test(ln);
            }

            function isStopHeader(ln) {
              return /^(?:get\s+\d+x|upgrade|manage\s+plan|learn\s+more|billing|faq)\b/i.test(ln);
            }

            var sessionPct = null;
            var sessionReset = '';
            var weeklyPct = null;
            var weeklyReset = '';
            var matchedBy = [];

            // 2. Primary strategy: Section-anchored line slicing ("Current usage" vs "Weekly limit")
            var sessionIdx = -1;
            var weeklyIdx = -1;
            for (var idx = 0; idx < lines.length; idx++) {
              if (sessionIdx === -1 && isSessionHeader(lines[idx])) sessionIdx = idx;
              if (weeklyIdx === -1 && isWeeklyHeader(lines[idx])) weeklyIdx = idx;
            }

            if (sessionIdx !== -1) {
              var sEnd = Math.min(lines.length, sessionIdx + 6);
              for (var si = sessionIdx + 1; si < sEnd; si++) {
                if (isWeeklyHeader(lines[si]) || isStopHeader(lines[si])) {
                  sEnd = si;
                  break;
                }
              }
              var sParsed = parseSection(lines.slice(sessionIdx, sEnd));
              if (sParsed.rem !== null) {
                sessionPct = sParsed.rem;
                sessionReset = sParsed.reset;
                matchedBy.push('section-session');
              }
            }

            if (weeklyIdx !== -1) {
              var wEnd = Math.min(lines.length, weeklyIdx + 6);
              for (var wi = weeklyIdx + 1; wi < wEnd; wi++) {
                if (isSessionHeader(lines[wi]) || isStopHeader(lines[wi])) {
                  wEnd = wi;
                  break;
                }
              }
              var wParsed = parseSection(lines.slice(weeklyIdx, wEnd));
              if (wParsed.rem !== null) {
                weeklyPct = wParsed.rem;
                weeklyReset = wParsed.reset;
                matchedBy.push('section-weekly');
              }
            }

            // 3. Fallback: bounded progressbar inspection (never crosses into a container holding both sections)
            if (sessionPct === null) {
              var bars = document.querySelectorAll('[role="progressbar"], progress, [aria-valuenow]');
              for (var b = 0; b < bars.length; b++) {
                var el = bars[b];
                var rawVal = el.getAttribute('aria-valuenow') || el.getAttribute('value');
                var rawMax = el.getAttribute('aria-valuemax') || el.getAttribute('max') || '100';
                if (rawVal === null || rawVal === '') continue;
                var num = parseFloat(rawVal);
                var maxNum = parseFloat(rawMax) || 100;
                if (isNaN(num) || maxNum <= 0) continue;
                var pct = Math.round((num / maxNum) * 100);
                if (pct < 0 || pct > 100) continue;

                var card = el.parentElement;
                for (var d = 0; d < 4 && card && card.parentElement; d++) {
                  var pTxt = (card.parentElement.innerText || '').toLowerCase();
                  if (pTxt.indexOf('current usage') !== -1 && pTxt.indexOf('weekly limit') !== -1) {
                    break;
                  }
                  if (pTxt.length <= 260) card = card.parentElement; else break;
                }
                var cardLines = ((card && card.innerText) ? card.innerText : '').split(/\r?\n/).map(function(s) { return s.trim(); }).filter(Boolean);
                var cardLow = cardLines.join(' ').toLowerCase();
                var rem = toRemaining(pct, cardLow);
                var rst = '';
                for (var cl = 0; cl < cardLines.length; cl++) {
                  if (/^(?:resets?|refreshes?)\b/i.test(cardLines[cl])) {
                    rst = cleanResetLine(cardLines[cl]);
                    break;
                  }
                }
                if (cardLow.indexOf('weekly') !== -1 && weeklyPct === null) {
                  weeklyPct = rem;
                  weeklyReset = rst;
                  matchedBy.push('bar-weekly');
                } else if (sessionPct === null) {
                  sessionPct = rem;
                  sessionReset = rst;
                  matchedBy.push('bar-session');
                }
              }
            }

            // 4. Final fallback: first percentage on page
            if (sessionPct === null && weeklyPct === null) {
              var anyRes = parseSection(lines);
              if (anyRes.rem !== null) {
                sessionPct = anyRes.rem;
                sessionReset = anyRes.reset;
                matchedBy.push('fallback-first');
              }
            }

            var ok = (sessionPct !== null || weeklyPct !== null);
            return JSON.stringify({
              status: ok ? 'OK' : 'PARSE_ERROR',
              sessionRemainingPercent: sessionPct,
              sessionResetCountdown: sessionReset,
              weeklyRemainingPercent: weeklyPct,
              weeklyResetCountdown: weeklyReset,
              matchedBy: matchedBy.length ? matchedBy.join(', ') : 'none',
              url: url,
              title: title
            });
          } catch (e) {
            return JSON.stringify({
              status: 'PARSE_ERROR',
              sessionRemainingPercent: null,
              sessionResetCountdown: '',
              weeklyRemainingPercent: null,
              weeklyResetCountdown: '',
              matchedBy: 'js-exception: ' + String(e),
              url: window.location.href || '',
              title: document.title || ''
            });
          }
        })();
    """.trimIndent()

    val DOM_INSPECTOR_JS: String = """
        (function() {
          try {
            var lines = [];
            lines.push('URL: ' + (window.location.href || ''));
            lines.push('Title: ' + (document.title || ''));

            var bodyText = (document.body && document.body.innerText) ? document.body.innerText : '';
            var rawLines = bodyText.split(/\r?\n/).map(function(s) { return s.trim(); }).filter(Boolean);
            lines.push('Body lines (' + rawLines.length + '):');
            for (var j = 0; j < Math.min(rawLines.length, 30); j++) {
              lines.push('  [' + j + '] ' + rawLines[j].slice(0, 120));
            }
            return lines.join('\n');
          } catch (e) {
            return 'DOM Inspector error: ' + String(e);
          }
        })();
    """.trimIndent()

    /**
     * Installs an event-driven MutationObserver on the current document that runs EXTRACTION_JS
     * immediately and on DOM mutations (debounced to 120ms), pushing results straight to
     * window.GeminiQuotaBridge.onScrapeJson(json) the instant quota or sign-in state settles.
     */
    val INSTALL_OBSERVER_JS: String = """
        (function() {
          if (window.__geminiQuotaObserverInstalled) return 'already-installed';
          window.__geminiQuotaObserverInstalled = true;
          var timer = null;
          var lastDelivered = '';

          function checkNow() {
            try {
              var rawJson = $EXTRACTION_JS;
              if (!rawJson || rawJson === lastDelivered) return;
              var parsed = JSON.parse(rawJson);
              if (parsed.status === 'OK' || parsed.status === 'SIGN_IN_REQUIRED') {
                lastDelivered = rawJson;
                if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onScrapeJson) {
                  window.$JS_BRIDGE_NAME.onScrapeJson(rawJson);
                }
              }
            } catch (err) {}
          }

          checkNow();

          var target = document.documentElement || document.body;
          if (target && typeof MutationObserver !== 'undefined') {
            var obs = new MutationObserver(function() {
              if (timer) clearTimeout(timer);
              timer = setTimeout(checkNow, 120);
            });
            obs.observe(target, { childList: true, subtree: true, characterData: true, attributes: true });
          }
          setInterval(checkNow, 900);
          return 'installed';
        })();
    """.trimIndent()

    fun parseJsResult(rawJsValue: String?): ScrapeResult {
        if (rawJsValue.isNullOrBlank() || rawJsValue == "null") {
            return ScrapeResult(
                status = SyncStatus.PARSE_ERROR,
                sessionRemainingPercent = null,
                sessionResetCountdown = "",
                weeklyRemainingPercent = null,
                weeklyResetCountdown = "",
                rawDebugSummary = "WebView returned empty/null JS result."
            )
        }

        return try {
            val decoded = JSONTokener(rawJsValue).nextValue()
            val json = when (decoded) {
                is String -> JSONObject(decoded)
                is JSONObject -> decoded
                else -> return ScrapeResult(
                    status = SyncStatus.PARSE_ERROR,
                    sessionRemainingPercent = null,
                    sessionResetCountdown = "",
                    weeklyRemainingPercent = null,
                    weeklyResetCountdown = "",
                    rawDebugSummary = "Unexpected JS payload: $rawJsValue"
                )
            }

            val statusStr = json.optString("status", "PARSE_ERROR")
            val status = runCatching { SyncStatus.valueOf(statusStr) }
                .getOrDefault(SyncStatus.PARSE_ERROR)

            val sessionRem = if (json.isNull("sessionRemainingPercent")) null
            else json.optInt("sessionRemainingPercent", -1).takeIf { it in 0..100 }
            val sessionReset = json.optString("sessionResetCountdown", "").trim()

            val weeklyRem = if (json.isNull("weeklyRemainingPercent")) null
            else json.optInt("weeklyRemainingPercent", -1).takeIf { it in 0..100 }
            val weeklyReset = json.optString("weeklyResetCountdown", "").trim()

            val matchedBy = json.optString("matchedBy", "unknown")
            val url = json.optString("url", "")
            val title = json.optString("title", "")

            val summary = buildString {
                appendLine("Status: $status (matchedBy: $matchedBy)")
                appendLine("Session: ${sessionRem?.let { "$it% left" } ?: "N/A"} · ${sessionReset.ifBlank { "no reset" }}")
                appendLine("Weekly:  ${weeklyRem?.let { "$it% left" } ?: "N/A"} · ${weeklyReset.ifBlank { "no reset" }}")
                appendLine("URL: $url")
                if (title.isNotBlank()) appendLine("Title: $title")
            }.trim()

            ScrapeResult(
                status = status,
                sessionRemainingPercent = sessionRem,
                sessionResetCountdown = sessionReset,
                weeklyRemainingPercent = weeklyRem,
                weeklyResetCountdown = weeklyReset,
                rawDebugSummary = summary
            )
        } catch (e: Exception) {
            ScrapeResult(
                status = SyncStatus.PARSE_ERROR,
                sessionRemainingPercent = null,
                sessionResetCountdown = "",
                weeklyRemainingPercent = null,
                weeklyResetCountdown = "",
                rawDebugSummary = "Failed to parse JS result: ${e.message}\nRaw: $rawJsValue"
            )
        }
    }

    fun decodeJsString(rawJsValue: String?): String {
        if (rawJsValue.isNullOrBlank() || rawJsValue == "null") return "(empty)"
        return runCatching {
            val value = JSONTokener(rawJsValue).nextValue()
            value?.toString() ?: rawJsValue
        }.getOrDefault(rawJsValue)
    }
}
