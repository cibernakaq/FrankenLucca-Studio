// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Thin compatibility facade delegating JSON parsing/writing to the unified com.quixotic7.remotefm1.data.Json engine.
package com.quixotic7.remotefm1.firmware

import com.quixotic7.remotefm1.data.Json
import com.quixotic7.remotefm1.data.JsonError
import java.io.IOException

object MiniJson {
    class ParseError(msg: String) : IOException(msg)

    fun parse(text: String): Any? = try {
        Json.parse(text)
    } catch (e: JsonError) {
        throw ParseError(e.message ?: "JSON parse error")
    }

    fun parse(bytes: ByteArray): Any? = parse(String(bytes, Charsets.UTF_8))

    /** [v] as JSON; [pretty]: 2-space indents; object keys sorted when [sortKeys]. */
    fun write(v: Any?, pretty: Boolean = false, sortKeys: Boolean = false): String =
        Json.write(v, pretty = pretty, sortKeys = sortKeys, escapeSlash = false)
}

// ---- reading a parsed value: typed fields, absent or the wrong type as null

@Suppress("UNCHECKED_CAST")
internal fun Any?.obj(): Map<String, Any?>? = this as? Map<String, Any?>
internal fun Any?.arr(): List<Any?>? = this as? List<Any?>
internal fun Map<String, Any?>.str(k: String): String? = this[k] as? String
internal fun Map<String, Any?>.int(k: String): Long? = when (val v = this[k]) {
    is Long -> v
    is Double -> if (v == Math.rint(v)) v.toLong() else null
    else -> null
}
internal fun Map<String, Any?>.bool(k: String): Boolean? = this[k] as? Boolean

/** a field that is absent or null is fine (null), one of another type is not ([WrongType]) */
internal class WrongType(k: String) : IOException("JSON: $k has the wrong type")
internal fun Map<String, Any?>.optStr(k: String): String? = when (val v = this[k]) {
    null -> null
    is String -> v
    else -> throw WrongType(k)
}
internal fun Map<String, Any?>.optInt(k: String): Long? = when (val v = this[k]) {
    null -> null
    else -> int(k) ?: throw WrongType(k)
}
internal fun Map<String, Any?>.optBool(k: String): Boolean? = when (val v = this[k]) {
    null -> null
    is Boolean -> v
    else -> throw WrongType(k)
}
