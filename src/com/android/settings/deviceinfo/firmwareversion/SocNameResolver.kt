/*
 * SPDX-FileCopyrightText: AresOS
 * SPDX-License-Identifier: GPL-3.0
 */

package com.android.settings.deviceinfo.firmwareversion

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemProperties
import android.provider.Settings
import android.text.Html
import android.util.Log
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Resolves the SoC name from cached NanoReview data or falls back to raw
 * system properties (`ro.soc.model` / `Build.SOC_MODEL`) until resolved online.
 */
object SocNameResolver {

    private const val TAG = "SocNameResolver"
    private const val PREFS_NAME = "ares_phone_info_prefs"
    private const val KEY_SOC_PREFIX = "soc_name_"
    private const val KEY_LAST_FAIL_PREFIX = "soc_fail_"
    private const val FAIL_COOLDOWN_MS = 5L * 60L * 1000L
    private const val TIMEOUT_MS = 8000

    private const val NANOREVIEW_SEARCH_URL = "https://nanoreview.net/api/search?limit=5&type=phone&q="
    private const val NANOREVIEW_PHONE_URL = "https://nanoreview.net/en/phone/"

    private val MARKETNAME_PROPS = listOf(
        "ro.product.marketname",
        "ro.product.odm.marketname",
        "ro.product.vendor.marketname",
        "ro.product.product.marketname",
    )

    private val SLUG_REGEX = Regex("^[a-z0-9-]+$")
    private val SOC_REGEX = Regex("""<strong>\s*SoC:\s*</strong>\s*([^<]+)""", RegexOption.IGNORE_CASE)
    private val TOKEN_REGEX = Regex("""[^a-z0-9+]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun resolveImmediate(context: Context): String? {
        val rawSoc = getRawSocModel()
        val cacheKey = buildCacheKey(context, rawSoc)
        return getPrefs(context)?.getString(KEY_SOC_PREFIX + cacheKey, null)
            ?.takeIf { it.isNotBlank() }
            ?: rawSoc
    }

    fun resolveDeviceMarketingName(context: Context): String? {
        firstMarketNameProp()?.let { return it }
        val model = Build.MODEL?.trim().orEmpty()
        getSettingsProviderDefaultName(context)
            ?.takeIf { !it.equals(model, ignoreCase = true) }
            ?.let { return it }
        getSettingsDeviceName(context)?.let { return it }
        return model.takeIf { isValidValue(it) }
    }

    /** Fetches and caches the SoC name from NanoReview if uncached and online. Must run off main thread. */
    fun fetchIfNeeded(context: Context): String? {
        val rawSoc = getRawSocModel()
        val queries = getSearchQueries(context)
        if (queries.isEmpty()) return null

        val cacheKey = "${queries.first()}|${rawSoc.orEmpty()}"
        val prefs = getPrefs(context) ?: return null
        if (!prefs.getString(KEY_SOC_PREFIX + cacheKey, null).isNullOrBlank()) return null

        val lastFail = prefs.getLong(KEY_LAST_FAIL_PREFIX + cacheKey, 0L)
        val elapsed = System.currentTimeMillis() - lastFail
        if (lastFail > 0L && elapsed in 0 until FAIL_COOLDOWN_MS) return null
        if (!isNetworkConnected(context)) return null

        return try {
            val resolved = queries.firstNotNullOfOrNull { queryNanoReview(it, rawSoc) }
            if (!resolved.isNullOrBlank()) {
                prefs.edit()
                    .putString(KEY_SOC_PREFIX + cacheKey, resolved)
                    .remove(KEY_LAST_FAIL_PREFIX + cacheKey)
                    .apply()
                resolved
            } else {
                recordFailure(prefs, cacheKey)
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to resolve SoC from NanoReview", e)
            recordFailure(prefs, cacheKey)
            null
        }
    }

    private fun recordFailure(prefs: SharedPreferences, cacheKey: String) {
        prefs.edit()
            .putLong(KEY_LAST_FAIL_PREFIX + cacheKey, System.currentTimeMillis())
            .apply()
    }

    private fun queryNanoReview(query: String, rawSoc: String?): String? {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val searchJson = httpGet(NANOREVIEW_SEARCH_URL + encoded) ?: return null
        val slug = pickBestSlug(searchJson, query, rawSoc) ?: return null
        val phoneHtml = httpGet(NANOREVIEW_PHONE_URL + slug) ?: return null
        val match = SOC_REGEX.find(phoneHtml)?.groupValues?.get(1) ?: return null
        return Html.fromHtml(match, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun pickBestSlug(jsonText: String, query: String, rawSoc: String?): String? {
        val queryTokens = tokenize(query)
        if (queryTokens.isEmpty() || !jsonText.trimStart().startsWith("[")) return null

        val array = JSONArray(jsonText)
        var bestSlug: String? = null
        var bestScore = Int.MAX_VALUE
        var bestHintMatch = false

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val slug = item.optString("slug").trim()
            val label = item.optString("label").ifBlank { item.optString("name") }.trim()
            if (!SLUG_REGEX.matches(slug) || label.isEmpty()) continue

            val labelTokens = tokenize(label)
            if (!labelTokens.containsAll(queryTokens)) continue

            val score = labelTokens.size - queryTokens.size
            val hintMatch = matchesSocHint(label, rawSoc)
            if (score < bestScore || (score == bestScore && hintMatch && !bestHintMatch)) {
                bestScore = score
                bestSlug = slug
                bestHintMatch = hintMatch
            }
        }
        return bestSlug
    }

    private fun matchesSocHint(label: String, rawSoc: String?): Boolean {
        val raw = rawSoc?.uppercase() ?: return false
        val lower = label.lowercase()
        return when {
            raw.startsWith("SM") || raw.startsWith("SDM") -> "snapdragon" in lower
            raw.startsWith("S5E") || raw.startsWith("EXYNOS") -> "exynos" in lower
            raw.startsWith("MT") -> "dimensity" in lower || "helio" in lower
            else -> false
        }
    }

    private fun getSearchQueries(context: Context): List<String> {
        val queries = linkedSetOf<String>()
        firstMarketNameProp()?.let { queries.add(it) }
        val model = Build.MODEL?.trim().orEmpty()
        getSettingsProviderDefaultName(context)
            ?.takeIf { !it.equals(model, ignoreCase = true) }
            ?.let { queries.add(it) }
        getSettingsDeviceName(context)
            ?.takeIf { !it.equals(model, ignoreCase = true) }
            ?.let { queries.add(it) }
        if (isValidValue(model)) queries.add(model)
        return queries.toList()
    }

    private fun firstMarketNameProp(): String? =
        MARKETNAME_PROPS
            .asSequence()
            .map { SystemProperties.get(it).trim() }
            .firstOrNull { isValidValue(it) }

    private fun getSettingsProviderDefaultName(context: Context): String? =
        try {
            val res = context.packageManager
                .getResourcesForApplication("com.android.providers.settings")
            val id = res.getIdentifier(
                "def_device_name_simple",
                "string",
                "com.android.providers.settings",
            )
            if (id != 0) res.getString(id, Build.MODEL).trim().takeIf { isValidValue(it) } else null
        } catch (_: Exception) {
            null
        }

    private fun getSettingsDeviceName(context: Context): String? =
        try {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
                ?.trim()
                ?.takeIf { isValidValue(it) }
        } catch (_: Exception) {
            null
        }

    private fun getRawSocModel(): String? =
        sequenceOf(
            { Build.SOC_MODEL },
            { SystemProperties.get("ro.soc.model") },
            { SystemProperties.get("ro.board.platform") },
            { Build.HARDWARE },
        )
            .mapNotNull { it()?.trim() }
            .firstOrNull { isValidValue(it) }

    private fun buildCacheKey(context: Context, rawSoc: String?): String {
        val primary = getSearchQueries(context).firstOrNull().orEmpty()
        return "$primary|${rawSoc.orEmpty()}"
    }

    private fun isValidValue(value: String): Boolean =
        value.isNotEmpty() && !value.equals(Build.UNKNOWN, ignoreCase = true)

    private fun getPrefs(context: Context): SharedPreferences? =
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Exception) {
            null
        }

    private fun isNetworkConnected(context: Context): Boolean =
        try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }

    private fun httpGet(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as? HttpURLConnection) ?: return null
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9")

            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            Log.w(TAG, "HTTP request failed: $urlString", e)
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun tokenize(value: String): Set<String> =
        value.lowercase()
            .split(TOKEN_REGEX)
            .filter { it.isNotEmpty() }
            .toSet()
}
