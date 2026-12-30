// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Thin compatibility facade delegating releases.json parsing to com.quixotic7.remotefm1.data.Json,
// preserving this package's contract of returning numeric literals as Double and throwing install.JsonError.
package com.quixotic7.remotefm1.install

import com.quixotic7.remotefm1.data.Json

class JsonError(why: String) : Exception(why)

object MiniJson {
    fun parse(text: String): Any? = try {
        toDoubleNumbers(Json.parse(text))
    } catch (e: com.quixotic7.remotefm1.data.JsonError) {
        throw JsonError(e.message ?: "JSON parse error")
    }

    private fun toDoubleNumbers(v: Any?): Any? = when (v) {
        is Long -> v.toDouble()
        is Int -> v.toDouble()
        is Map<*, *> -> LinkedHashMap<String, Any?>(v.size).apply {
            for ((k, x) in v) put(k.toString(), toDoubleNumbers(x))
        }
        is List<*> -> ArrayList<Any?>(v.size).apply {
            for (x in v) add(toDoubleNumbers(x))
        }
        else -> v
    }
}
