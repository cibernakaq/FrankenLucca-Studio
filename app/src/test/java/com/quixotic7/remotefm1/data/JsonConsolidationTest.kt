// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JsonConsolidationTest {
    @Test
    fun dataJson_roundTripsNestedAndNonFinite() {
        val src = mapOf(
            "b" to listOf(1L, 2.5, true, null, "a/b"),
            "a" to Double.NaN,
            "c" to Double.POSITIVE_INFINITY,
        )
        val pretty = Json.write(src, pretty = true, sortKeys = true, escapeSlash = true)
        assertTrue(pretty.contains("\\/"))
        assertTrue(pretty.indexOf("\"a\"") < pretty.indexOf("\"b\""))
        @Suppress("UNCHECKED_CAST")
        val parsed = Json.parse(pretty.toByteArray(Charsets.UTF_8)) as Map<String, Any?>
        assertEquals(null, parsed["a"])
        assertEquals(null, parsed["c"])
        assertEquals(listOf(1L, 2.5, true, null, "a/b"), parsed["b"])
    }

    @Test
    fun firmwareMiniJson_delegatesWithCompactUnsortedUnescapedDefaults() {
        val m = linkedMapOf("z" to 1, "url" to "https://example.com/a", "a" to 2)
        val txt = com.quixotic7.remotefm1.firmware.MiniJson.write(m)
        assertEquals("{\"z\":1,\"url\":\"https://example.com/a\",\"a\":2}", txt)
        @Suppress("UNCHECKED_CAST")
        val back = com.quixotic7.remotefm1.firmware.MiniJson.parse(txt) as Map<String, Any?>
        assertEquals(1L, back["z"])
        assertEquals("https://example.com/a", back["url"])
        try {
            com.quixotic7.remotefm1.firmware.MiniJson.parse("{bad")
            fail("Expected ParseError")
        } catch (_: com.quixotic7.remotefm1.firmware.MiniJson.ParseError) {
            // expected
        }
    }

    @Test
    fun installMiniJson_convertsNumbersToDoubleAndMapsError() {
        @Suppress("UNCHECKED_CAST")
        val m = com.quixotic7.remotefm1.install.MiniJson.parse("""{"n":42,"arr":[1,2.5]}""") as Map<String, Any?>
        assertTrue(m["n"] is Double)
        assertEquals(42.0, m["n"] as Double, 0.0)
        @Suppress("UNCHECKED_CAST")
        val arr = m["arr"] as List<Any?>
        assertTrue(arr[0] is Double)
        assertEquals(1.0, arr[0] as Double, 0.0)
        try {
            com.quixotic7.remotefm1.install.MiniJson.parse("{bad")
            fail("Expected install.JsonError")
        } catch (_: com.quixotic7.remotefm1.install.JsonError) {
            // expected
        }
    }

    @Test
    fun depthLimit_rejectsDeeplyNestedJson() {
        val deep = "[".repeat(70) + "]".repeat(70)
        try {
            Json.parse(deep)
            fail("Expected JsonError for nesting > 64")
        } catch (_: JsonError) {
            // expected
        }
    }
}
