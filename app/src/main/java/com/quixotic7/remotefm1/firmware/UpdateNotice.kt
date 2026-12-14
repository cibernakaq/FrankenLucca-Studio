// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Ported from RemoteFM1IOS d629aa0 RFMKit/Sources/RFMKit/UpdateNotice.swift (a67b1cf, 3ea5b25).
//
// The launch notice (the owner, 2026-11-02: testers kept sending feedback from old builds): at the app's launch, one
// dismissible message when a newer app build is out (release/android.json in this repository, read from GitHub: its
// "build" is the APK's versionCode) or RemoteFM1's own firmware here has an update (not the others': too many; they
// stay in Get firmware's list). Closed, it stays closed until something newer comes out (the dismissed set is kept).
package com.quixotic7.remotefm1.firmware

import java.net.HttpURLConnection
import java.net.URL

/** release/android.json or GitHub release metadata */
data class LatestBuild(val build: Int, val version: String? = null, val url: String? = null) {
    companion object {
        /** null: not one */
        fun parse(data: ByteArray): LatestBuild? {
            val m = runCatching { MiniJson.parse(data).obj() }.getOrNull() ?: return null
            val b = m.int("build") ?: return null
            return LatestBuild(b.toInt(), m.str("version"), m.str("url"))
        }

        /** Parse GitHub `/repos/.../releases/latest` JSON (`tag_name`, `html_url`). */
        fun parseGitHubRelease(data: ByteArray): LatestBuild? {
            val m = runCatching { MiniJson.parse(data).obj() }.getOrNull() ?: return null
            val tag = m.str("tag_name")?.trim()?.removePrefix("v")?.removePrefix("V")?.takeIf { it.isNotBlank() } ?: return null
            val html = m.str("html_url")?.takeIf { it.isNotBlank() } ?: UpdateNotice.STUDIO_RELEASES_WEB
            return LatestBuild(build = 0, version = tag, url = html)
        }
    }
}

data class UpdateNotice(
    val newBuild: Int?,                 // a newer app build (null: this one is the newest)
    val newVersion: String?,
    val url: String?,                   // where to get it (the GitHub release)
    val firmware: List<String>,         // firmware here with an update, by name
    val signature: String,              // what it tells, for "already closed"
) {
    val title: String get() = if (newBuild != null || newVersion != null) {
        "New FrankenLucca Studio Update${newVersion?.let { " (v$it)" } ?: ""}"
    } else {
        "Firmware updates"
    }

    fun message(current: Int): String {
        val s = ArrayList<String>()
        if (newBuild != null) {
            s.add("Build $newBuild${newVersion?.let { " ($it)" } ?: ""} is on GitHub; you have build $current. " +
                "Please update before sending feedback.")
        }
        if (firmware.isNotEmpty()) {
            val names = if (firmware.size > 3) firmware.take(3) + "${firmware.size - 3} more" else firmware
            val list = if (names.size > 1) names.dropLast(1).joinToString(", ") + " and " + names.last() else names[0]
            s.add("${if (firmware.size == 1) "An update" else "Updates"} for $list in Get firmware.")
        }
        return s.joinToString("\n\n")
    }

    fun messageForVersion(current: Int, currentVersion: String?): String {
        val s = ArrayList<String>()
        if (newBuild != null || newVersion != null) {
            val verNow = currentVersion?.takeIf { it.isNotBlank() }?.let { "v$it " } ?: ""
            val verNew = newVersion?.takeIf { it.isNotBlank() }?.let { "v$it" } ?: "build ${newBuild ?: current}"
            s.add(
                "FrankenLucca Studio $verNew is available on GitHub (installed: ${verNow}build $current).\n" +
                    "Hay una nueva versión $verNew disponible para actualizar de inmediato.",
            )
        }
        if (firmware.isNotEmpty()) {
            val names = if (firmware.size > 3) firmware.take(3) + "${firmware.size - 3} more" else firmware
            val list = if (names.size > 1) names.dropLast(1).joinToString(", ") + " and " + names.last() else names[0]
            s.add("${if (firmware.size == 1) "An update" else "Updates"} for $list in Get firmware.")
        }
        return s.joinToString("\n\n")
    }

    /** whether it was closed before (the same builds and versions); [stored] the kept signature */
    fun dismissed(stored: String?): Boolean = stored == signature

    companion object {
        /** the firmware whose updates the notice tells of: RemoteFM1's own */
        val FIRMWARE_IDS = setOf("remotefm1")
        const val LATEST_URL = "https://raw.githubusercontent.com/cibernakaq/FrankenLucca-Studio/main/release/android.json"
        const val STUDIO_RELEASES_API = "https://api.github.com/repos/cibernakaq/FrankenLucca-Studio/releases/latest"
        const val STUDIO_RELEASES_WEB = "https://github.com/cibernakaq/FrankenLucca-Studio/releases/latest"
        const val DISMISSED_KEY = "updateNotice.dismissed"

        fun compareSemver(a: String?, b: String?): Int {
            fun parts(v: String?): List<Int> = (v ?: "")
                .trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
                .split('.')
                .map { it.toIntOrNull() ?: 0 }
            val pa = parts(a)
            val pb = parts(b)
            val maxLen = maxOf(pa.size, pb.size)
            for (i in 0 until maxLen) {
                val ai = pa.getOrElse(i) { 0 }
                val bi = pb.getOrElse(i) { 0 }
                if (ai != bi) return ai.compareTo(bi)
            }
            return 0
        }

        /** what to tell, null: nothing new. [updates]: Get firmware's entries in the Update state (name, its version) */
        fun make(build: Int, latest: LatestBuild?, updates: List<Pair<String, String>>): UpdateNotice? {
            val nb = latest?.build?.takeIf { it > build }
            val fw = updates.sortedWith { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.first, b.first) }
            if (nb == null && fw.isEmpty()) return null
            val sig = "b${nb ?: 0}|" + fw.joinToString(",") { "${it.first} ${it.second}" }
            return UpdateNotice(nb, if (nb != null) latest.version else null, latest?.url, fw.map { it.first }, sig)
        }

        /** Version-aware check across both numeric `build` (`versionCode`) and semantic version (`tag_name`). */
        fun makeForApp(
            build: Int,
            currentVersion: String?,
            latest: LatestBuild?,
            updates: List<Pair<String, String>>,
        ): UpdateNotice? {
            val newerByBuild = (latest?.build ?: 0) > build
            val newerBySemver = !latest?.version.isNullOrBlank() && compareSemver(latest?.version, currentVersion) > 0
            val appNewer = newerByBuild || newerBySemver
            val nb = if (appNewer) (latest?.build?.takeIf { it > build } ?: (build + 1)) else null
            val nv = if (appNewer) latest?.version else null
            val url = if (appNewer) (latest?.url ?: STUDIO_RELEASES_WEB) else latest?.url
            val fw = updates.sortedWith { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.first, b.first) }
            if (!appNewer && fw.isEmpty()) return null
            val sig = "b${nb ?: 0}|v${nv.orEmpty()}|" + fw.joinToString(",") { "${it.first} ${it.second}" }
            return UpdateNotice(nb, nv, url, fw.map { it.first }, sig)
        }

        private fun fetchBytes(urlStr: String, timeoutMs: Int, accept: String? = null): ByteArray? = runCatching {
            val c = URL(urlStr).openConnection() as HttpURLConnection
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.useCaches = false
            c.setRequestProperty("Cache-Control", "no-cache")
            c.setRequestProperty("User-Agent", "FrankenLucca-Studio")
            if (accept != null) c.setRequestProperty("Accept", accept)
            try {
                if (c.responseCode != 200) null else c.inputStream.use { it.readBytes() }
            } finally {
                c.disconnect()
            }
        }.getOrNull()

        /** Checks `release/android.json` and GitHub Releases `/releases/latest`, picking the newest. */
        fun latest(timeoutMs: Int = 6000): LatestBuild? {
            val rawJson = fetchBytes(LATEST_URL, timeoutMs)?.let { LatestBuild.parse(it) }
            val ghRel = fetchBytes(STUDIO_RELEASES_API, timeoutMs, "application/vnd.github+json")
                ?.let { LatestBuild.parseGitHubRelease(it) }
            return when {
                rawJson != null && ghRel != null -> {
                    if (compareSemver(ghRel.version, rawJson.version) > 0) ghRel else rawJson
                }
                else -> rawJson ?: ghRel
            }
        }
    }
}
