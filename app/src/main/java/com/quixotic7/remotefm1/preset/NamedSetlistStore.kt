// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio contributors
// Named Setlists (Multi-Bank Favorites) persisted under "preset_setlists_v1" JSON.
package com.quixotic7.remotefm1.preset

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PresetSetlist(
    val id: String,
    val name: String,
    val presetKeys: List<String>,
)

object NamedSetlistStore {
    private const val PREFS_NAME = "rfm1.setlists"
    private const val PREFS_KEY = "preset_setlists_v1"

    private var appCtx: Context? = null
    private val _setlists = MutableStateFlow<List<PresetSetlist>>(emptyList())
    val setlists: StateFlow<List<PresetSetlist>> = _setlists.asStateFlow()

    fun init(ctx: Context) {
        if (appCtx != null) return
        appCtx = ctx.applicationContext
        val raw = appCtx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.getString(PREFS_KEY, null)
        _setlists.value = fromJson(raw)
    }

    private fun save(next: List<PresetSetlist>) {
        _setlists.value = next
        appCtx?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putString(PREFS_KEY, toJson(next))?.apply()
    }

    fun create(name: String): PresetSetlist {
        val clean = name.trim().ifEmpty { "Setlist ${_setlists.value.size + 1}" }
        val item = PresetSetlist(id = UUID.randomUUID().toString(), name = clean, presetKeys = emptyList())
        save(_setlists.value + item)
        return item
    }

    fun rename(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        save(_setlists.value.map { if (it.id == id) it.copy(name = clean) else it })
    }

    fun delete(id: String) {
        save(_setlists.value.filterNot { it.id == id })
    }

    fun addPreset(setlistId: String, key: String) {
        save(_setlists.value.map {
            if (it.id == setlistId && key !in it.presetKeys) it.copy(presetKeys = it.presetKeys + key) else it
        })
    }

    fun removePreset(setlistId: String, key: String) {
        save(_setlists.value.map {
            if (it.id == setlistId) it.copy(presetKeys = it.presetKeys.filterNot { k -> k == key }) else it
        })
    }

    fun movePreset(setlistId: String, fromIdx: Int, toIdx: Int) {
        save(_setlists.value.map { sl ->
            if (sl.id != setlistId) sl
            else {
                val list = sl.presetKeys.toMutableList()
                if (fromIdx in list.indices && toIdx in list.indices && fromIdx != toIdx) {
                    val item = list.removeAt(fromIdx)
                    list.add(toIdx, item)
                }
                sl.copy(presetKeys = list)
            }
        })
    }

    fun contains(setlistId: String, key: String): Boolean =
        _setlists.value.firstOrNull { it.id == setlistId }?.presetKeys?.contains(key) == true

    fun toJson(list: List<PresetSetlist>): String {
        val arr = JSONArray()
        for (sl in list) {
            val obj = JSONObject()
                .put("id", sl.id)
                .put("name", sl.name)
                .put("keys", JSONArray(sl.presetKeys))
            arr.put(obj)
        }
        return arr.toString()
    }

    fun fromJson(raw: String?): List<PresetSetlist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { continue }
                    val name = o.optString("name").ifBlank { "Setlist ${i + 1}" }
                    val kArr = o.optJSONArray("keys") ?: JSONArray()
                    val keys = buildList {
                        for (j in 0 until kArr.length()) {
                            val k = kArr.optString(j)
                            if (k.isNotBlank()) add(k)
                        }
                    }
                    add(PresetSetlist(id, name, keys))
                }
            }
        }.getOrDefault(emptyList())
    }
}
