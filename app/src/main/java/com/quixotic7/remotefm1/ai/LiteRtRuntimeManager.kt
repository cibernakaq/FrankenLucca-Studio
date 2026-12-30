// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 FrankenLucca Studio Contributors
// Unified LiteRT runtime manager: shared Environment, cached CompiledModel + pre-allocated TensorBuffers,
// safe buffer fitting, and onTrimMemory() eviction across Forge, Mosaic, and AI runners.
package com.quixotic7.remotefm1.ai

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object LiteRtRuntimeManager {
    private const val TAG = "LiteRtRuntimeManager"

    data class CachedModelEntry(
        val key: String,
        val model: CompiledModel,
        val inputBuffers: List<TensorBuffer>,
        val outputBuffers: List<TensorBuffer>,
        val delegateLabel: String,
        val expectedInputSizes: IntArray,
    ) : AutoCloseable {
        override fun close() {
            inputBuffers.forEach { runCatching { it.close() } }
            outputBuffers.forEach { runCatching { it.close() } }
            runCatching { model.close() }
        }
    }

    private val lock = Any()
    private var sharedEnv: Environment? = null
    private var sharedEnvLibDir: String? = null
    private val modelCache = LinkedHashMap<String, CachedModelEntry>(4, 0.75f, true)
    private val trimListeners = ConcurrentHashMap<String, (Int) -> Unit>()

    /** Builds LiteRT Environment options pointing to packaged vendor NPU dispatch/compiler libs. */
    fun buildEnvOptions(nativeLibraryDir: String?): Map<Environment.Option, String> {
        val dir = nativeLibraryDir?.trim().orEmpty()
        if (dir.isEmpty()) return emptyMap()
        return mapOf(
            Environment.Option.DispatchLibraryDir to dir,
            Environment.Option.CompilerPluginLibraryDir to dir,
        )
    }

    /** Creates a standalone Environment (for runners that own their lifecycle), using consistent options. */
    fun createEnvironment(context: Context): Environment? {
        val opts = buildEnvOptions(context.applicationInfo?.nativeLibraryDir)
        return try {
            if (opts.isNotEmpty()) Environment.create(context, opts) else Environment.create(context)
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Custom Environment.create failed (${e.message}), retrying default") }
            try {
                Environment.create(context)
            } catch (e2: Exception) {
                runCatching { Log.w(TAG, "Default Environment.create failed: ${e2.message}") }
                null
            }
        }
    }

    /** Acquires or reuses the shared Environment for cached model execution. */
    fun getOrCreateSharedEnvironment(context: Context): Environment? = synchronized(lock) {
        val libDir = context.applicationInfo?.nativeLibraryDir.orEmpty()
        val existing = sharedEnv
        if (existing != null && sharedEnvLibDir == libDir) return existing
        if (existing != null) {
            evictModelsLocked()
            runCatching { existing.close() }
            sharedEnv = null
        }
        val created = createEnvironment(context) ?: return null
        sharedEnv = created
        sharedEnvLibDir = libDir
        created
    }

    /** Pure helper: returns true when an Android trim level should evict cached LiteRT models. */
    fun shouldEvictOnTrim(level: Int): Boolean =
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN

    /** Pure helper: fits [src] to [targetSize] (pads with 0f or truncates; no-op if target <= 0 or exact). */
    fun fitFloatBuffer(src: FloatArray, targetSize: Int): FloatArray {
        if (targetSize <= 0 || src.size == targetSize) return src
        return FloatArray(targetSize) { i -> if (i < src.size) src[i] else 0f }
    }

    /** Probes expected element counts for a model's input TensorBuffers once at load time. */
    fun probeInputSizes(buffers: List<TensorBuffer>): IntArray = IntArray(buffers.size) { i ->
        runCatching { buffers[i].readFloat().size }
            .getOrElse { runCatching { buffers[i].readInt8().size }.getOrDefault(0) }
    }

    /** Runs [block] against a cached [CompiledModel] and its pre-allocated buffers (avoids per-atom reloads). */
    fun <T> withCachedModel(
        context: Context,
        modelFile: File,
        delegateOrder: List<Pair<Accelerator, String>>,
        maxCachedModels: Int = 3,
        block: (CompiledModel, List<TensorBuffer>, List<TensorBuffer>, String, IntArray) -> T,
    ): T? = synchronized(lock) {
        if (!modelFile.isFile) return null
        val key = "${modelFile.absolutePath}:${modelFile.lastModified()}:${modelFile.length()}"
        val cached = modelCache[key] ?: loadIntoCacheLocked(context, modelFile, key, delegateOrder, maxCachedModels)
            ?: return null
        try {
            block(cached.model, cached.inputBuffers, cached.outputBuffers, cached.delegateLabel, cached.expectedInputSizes)
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Cached model run failed for ${modelFile.name}: ${e.message}") }
            modelCache.remove(key)?.close()
            null
        }
    }

    @SuppressLint("RestrictedApi")
    private fun loadIntoCacheLocked(
        context: Context,
        modelFile: File,
        key: String,
        delegateOrder: List<Pair<Accelerator, String>>,
        maxCachedModels: Int,
    ): CachedModelEntry? {
        val env = getOrCreateSharedEnvironment(context) ?: return null
        while (modelCache.size >= maxCachedModels.coerceAtLeast(1)) {
            val eldest = modelCache.entries.iterator().next()
            eldest.value.close()
            modelCache.remove(eldest.key)
        }
        for ((acc, label) in delegateOrder) {
            val loaded = try {
                val opts = CompiledModel.Options(acc).apply {
                    if (acc == Accelerator.NPU || acc == Accelerator.GPU) disableAutoFallbackToCpu()
                }
                val cm = CompiledModel.create(modelFile.absolutePath, opts, env)
                val inBufs = cm.createInputBuffers()
                val outBufs = cm.createOutputBuffers()
                val sizes = probeInputSizes(inBufs)
                CachedModelEntry(key, cm, inBufs, outBufs, label, sizes)
            } catch (e: Exception) {
                runCatching { Log.w(TAG, "Load ${modelFile.name} on $label failed: ${e.message}") }
                null
            }
            if (loaded != null) {
                modelCache[key] = loaded
                return loaded
            }
        }
        return null
    }

    fun registerTrimListener(id: String, listener: (Int) -> Unit) {
        trimListeners[id] = listener
    }

    fun unregisterTrimListener(id: String) {
        trimListeners.remove(id)
    }

    /** Handles Android Activity/Application `onTrimMemory(level)`. */
    fun onTrimMemory(level: Int) {
        if (!shouldEvictOnTrim(level)) return
        releaseAll()
        for ((id, listener) in trimListeners) {
            try {
                listener(level)
            } catch (e: Exception) {
                runCatching { Log.w(TAG, "Trim listener '$id' threw: ${e.message}") }
            }
        }
    }

    /** Closes all cached models, buffers, and the shared LiteRT Environment. */
    fun releaseAll() = synchronized(lock) {
        evictModelsLocked()
        runCatching { sharedEnv?.close() }
        sharedEnv = null
        sharedEnvLibDir = null
    }

    private fun evictModelsLocked() {
        for (entry in modelCache.values) {
            entry.close()
        }
        modelCache.clear()
    }
}
