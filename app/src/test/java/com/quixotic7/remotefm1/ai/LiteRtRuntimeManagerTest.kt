// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
package com.quixotic7.remotefm1.ai

import android.content.ComponentCallbacks2
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteRtRuntimeManagerTest {
    @Test
    fun shouldEvictOnTrim_matchesMemoryPressureThresholds() {
        assertFalse(LiteRtRuntimeManager.shouldEvictOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
        assertTrue(LiteRtRuntimeManager.shouldEvictOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertTrue(LiteRtRuntimeManager.shouldEvictOnTrim(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
        assertTrue(LiteRtRuntimeManager.shouldEvictOnTrim(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertTrue(LiteRtRuntimeManager.shouldEvictOnTrim(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertTrue(LiteRtRuntimeManager.shouldEvictOnTrim(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }

    @Test
    fun trimListeners_registerInvokeAndUnregister() {
        var seenLevel = -1
        LiteRtRuntimeManager.registerTrimListener("test_listener") { seenLevel = it }
        try {
            LiteRtRuntimeManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
            assertEquals(-1, seenLevel)

            LiteRtRuntimeManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
            assertEquals(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW, seenLevel)

            seenLevel = -1
            LiteRtRuntimeManager.unregisterTrimListener("test_listener")
            LiteRtRuntimeManager.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
            assertEquals(-1, seenLevel)
        } finally {
            LiteRtRuntimeManager.unregisterTrimListener("test_listener")
        }
    }

    @Test
    fun fitFloatBuffer_handlesExactPadTruncateAndInvalidTarget() {
        val exact = floatArrayOf(1f, 2f, 3f)
        assertSame(exact, LiteRtRuntimeManager.fitFloatBuffer(exact, 3))
        assertSame(exact, LiteRtRuntimeManager.fitFloatBuffer(exact, 0))
        assertSame(exact, LiteRtRuntimeManager.fitFloatBuffer(exact, -4))

        assertArrayEquals(floatArrayOf(1f, 2f, 3f, 0f, 0f), LiteRtRuntimeManager.fitFloatBuffer(exact, 5), 1e-6f)
        assertArrayEquals(floatArrayOf(1f, 2f), LiteRtRuntimeManager.fitFloatBuffer(exact, 2), 1e-6f)
    }
}
