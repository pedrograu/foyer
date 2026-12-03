package io.github.pedrograu.foyer.update

import org.json.JSONObject

data class Release(val version: String, val apkUrl: String)

object Releases {
    const val REPO = "pedrograu/foyer"
    const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

    // The APK URL is built, not read from the answer, so it can only point at this repository.
    fun parseLatest(json: String): Release? {
        val root = JSONObject(json)
        if (root.optBoolean("draft") || root.optBoolean("prerelease")) return null
        val version = root.optString("tag_name").removePrefix("v")
        if (parts(version) == null) return null
        val apk = "foyer-$version.apk"
        val assets = root.optJSONArray("assets") ?: return null
        val hasApk = (0 until assets.length()).any { assets.optJSONObject(it)?.optString("name") == apk }
        return if (hasApk) release(version) else null
    }

    fun release(version: String) = Release(version, "https://github.com/$REPO/releases/download/v$version/foyer-$version.apk")

    fun isNewer(candidate: String, current: String): Boolean {
        val a = parts(candidate) ?: return false
        val b = parts(current) ?: return false
        for (i in 0..2) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    private fun parts(version: String): List<Int>? =
        version.split('.').takeIf { it.size == 3 }?.map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }

    fun sha256Hex(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
