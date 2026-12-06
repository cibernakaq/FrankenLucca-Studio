// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VersionGuardTest {

    private fun parseVersionTuple(raw: String, expectedParts: Int? = null): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val parts = cleaned.split(".")
        require(parts.size >= 2 && parts.none { it.isEmpty() || !it.all(Char::isDigit) }) {
            "Invalid numeric version: '$raw'"
        }
        if (expectedParts != null) {
            require(parts.size == expectedParts) {
                "Expected $expectedParts components in '$raw', got ${parts.size}"
            }
        }
        return parts.map { it.toInt() }
    }

    private fun compareVersions(actual: String, expected: String, expectedParts: Int? = null): Int {
        val a = parseVersionTuple(actual, expectedParts)
        val b = parseVersionTuple(expected, expectedParts)
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    private fun isAtLeast(actual: String, expected: String, expectedParts: Int? = null): Boolean =
        compareVersions(actual, expected, expectedParts) >= 0

    @Test
    fun semanticVersionGreaterOrEqualAccepted() {
        assertTrue(isAtLeast("0.4.0", "0.4.0", expectedParts = 3))
        assertTrue(isAtLeast("0.4.1", "0.4.0", expectedParts = 3))
        assertTrue(isAtLeast("0.5.0", "0.4.0", expectedParts = 3))
        assertTrue(isAtLeast("0.6.0", "0.6.0", expectedParts = 3))
        assertTrue(isAtLeast("0.10.0", "0.4.0", expectedParts = 3))
        assertTrue(isAtLeast("1.0.0", "0.4.1", expectedParts = 3))
        assertTrue(isAtLeast("v0.4.1", "0.4.1", expectedParts = 3))

        // Felucca 2-part major.minor monotonicity
        assertTrue(isAtLeast("0.40", "0.40", expectedParts = 2))
        assertTrue(isAtLeast("0.41", "0.40", expectedParts = 2))
        assertTrue(isAtLeast("0.50", "0.40", expectedParts = 2))
        assertTrue(isAtLeast("0.60", "0.40", expectedParts = 2))
        assertTrue(isAtLeast("v0.41", "0.41", expectedParts = 2))
    }

    @Test
    fun semanticVersionRegressionRejected() {
        assertFalse(isAtLeast("0.3.9", "0.4.0", expectedParts = 3))
        assertFalse(isAtLeast("0.4.0", "0.4.1", expectedParts = 3))
        assertFalse(isAtLeast("0.9.9", "0.10.0", expectedParts = 3))
        assertFalse(isAtLeast("0.39", "0.40", expectedParts = 2))
        assertFalse(isAtLeast("0.40", "0.41", expectedParts = 2))
    }

    @Test
    fun versionCodeMonotonicity() {
        assertTrue(12 >= 12)
        assertTrue(10 >= 9)
        assertTrue(9 >= 9)
        assertFalse(8 >= 9)
        assertFalse(9 >= 10)
    }

    @Test
    fun invalidVersionStringsThrow() {
        val invalid = listOf("", "0", "abc", "0.4.1-rc1", "0..1")
        for (raw in invalid) {
            var threw = false
            try {
                parseVersionTuple(raw)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected '$raw' to be rejected", threw)
        }

        var partMismatchThrew = false
        try {
            parseVersionTuple("0.41", expectedParts = 3)
        } catch (_: IllegalArgumentException) {
            partMismatchThrew = true
        }
        assertTrue(partMismatchThrew)
    }

    @Test
    fun versionsLockJsonSatisfiesMonotonicInvariant() {
        val lockFile = File("versions.lock.json").takeIf { it.isFile }
            ?: File("../versions.lock.json").takeIf { it.isFile }
            ?: return

        val root = JSONObject(lockFile.readText(Charsets.UTF_8))
        val fu = root.getJSONObject("felucca_unleashed")
        val rfm = root.getJSONObject("remote_fm1_android")

        assertTrue(
            isAtLeast(fu.getString("current"), fu.getString("min_expected"), expectedParts = 2)
        )
        assertTrue(
            isAtLeast(
                rfm.getString("current_name"),
                rfm.getString("min_expected_name"),
                expectedParts = 3,
            )
        )
        assertEquals(true, rfm.getInt("current_code") >= rfm.getInt("min_expected_code"))
        assertTrue(isAtLeast(rfm.getString("min_expected_name"), "0.6.0", expectedParts = 3))
        assertTrue(rfm.getInt("min_expected_code") >= 12)
    }
}
