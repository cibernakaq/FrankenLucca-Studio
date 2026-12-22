// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.32 Unified Workspace Storage Manager:
//   - Single workspace root holding States/, Backups/, Config/, and RemoteFM1/data/*
//   - Supports SAF User Folder (ACTION_OPEN_DOCUMENT_TREE) AND Recommended Default App Workspace
//     (getExternalFilesDir("FrankenLuccaWorkspace")) so Core C /data/* works from second 1.
//   - Safe non-destructive copy migration when switching folders (source is NEVER deleted).
package com.quixotic7.remotefm1.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

enum class WorkspaceMode(val raw: String) {
    UNCONFIGURED("none"),
    DEFAULT_APP_EXTERNAL("default"),
    SAF_USER_TREE("saf");

    companion object {
        fun of(raw: String?): WorkspaceMode = entries.firstOrNull { it.raw == raw } ?: UNCONFIGURED
    }
}

data class WorkspaceMigrationReport(
    val copied: Int,
    val skippedExisting: Int,
    val failed: Int,
)

object WorkspaceStorage {
    private const val PREFS = "rfm.data"
    private const val KEY_MODE = "workspace_mode"
    private const val DEFAULT_DIR_NAME = "FrankenLuccaWorkspace"

    private val CORE_SUBDIRS = listOf(
        "States",
        "Backups",
        "Config",
        "RemoteFM1/data/projects",
        "RemoteFM1/data/patterns",
        "RemoteFM1/data/songs",
        "RemoteFM1/data/midi",
        "RemoteFM1/data/presets",
        "RemoteFM1/data/tunings",
        "RemoteFM1/data/samples",
        "RemoteFM1/data/wavetables",
        "RemoteFM1/data/soundfonts",
        "RemoteFM1/data/dsp",
    )

    fun mode(ctx: Context): WorkspaceMode {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = WorkspaceMode.of(prefs.getString(KEY_MODE, null))
        if (raw == WorkspaceMode.UNCONFIGURED && DataFolder.uri(ctx) != null) {
            prefs.edit().putString(KEY_MODE, WorkspaceMode.SAF_USER_TREE.raw).apply()
            return WorkspaceMode.SAF_USER_TREE
        }
        return raw
    }

    fun defaultRoot(ctx: Context): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(base, DEFAULT_DIR_NAME)
    }

    fun ensureDefaultLayout(root: File): File {
        for (sub in CORE_SUBDIRS) {
            File(root, sub).mkdirs()
        }
        return root
    }

    fun needsOnboarding(ctx: Context): Boolean {
        if (isInstrumentationRunning()) return false
        return mode(ctx) == WorkspaceMode.UNCONFIGURED
    }

    fun isInstrumentationRunning(): Boolean =
        runCatching {
            Class.forName("androidx.test.platform.app.InstrumentationRegistry")
                .getMethod("getInstrumentation")
                .invoke(null) != null
        }.getOrDefault(false)

    fun selectDefaultWorkspace(ctx: Context): File {
        val root = ensureDefaultLayout(defaultRoot(ctx))
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, WorkspaceMode.DEFAULT_APP_EXTERNAL.raw)
            .apply()
        return root
    }

    fun onSafFolderPicked(ctx: Context, tree: Uri, migrateExisting: Boolean = true): Pair<Boolean, WorkspaceMigrationReport?> {
        val prevMode = mode(ctx)
        val prevDefault = if (prevMode == WorkspaceMode.DEFAULT_APP_EXTERNAL) defaultRoot(ctx) else null
        val ok = DataFolder.set(ctx, tree)
        if (!ok) return false to null
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, WorkspaceMode.SAF_USER_TREE.raw)
            .apply()
        val report = if (migrateExisting && prevDefault != null && prevDefault.isDirectory) {
            copyNonDestructive(FileTree(prevDefault), SafTree(ctx.contentResolver, tree))
        } else {
            null
        }
        return true to report
    }

    fun activeTree(ctx: Context): DataTree? = when (mode(ctx)) {
        WorkspaceMode.SAF_USER_TREE -> DataFolder.uri(ctx)?.let { SafTree(ctx.contentResolver, it) }
        WorkspaceMode.DEFAULT_APP_EXTERNAL -> FileTree(ensureDefaultLayout(defaultRoot(ctx)))
        WorkspaceMode.UNCONFIGURED -> null
    }

    fun activeLocationLabel(ctx: Context): String = when (mode(ctx)) {
        WorkspaceMode.SAF_USER_TREE -> {
            val u = DataFolder.uri(ctx)
            if (u == null) {
                "SAF permission lost — re-select folder"
            } else {
                val docId = runCatching { DocumentsContract.getTreeDocumentId(u) }.getOrNull() ?: u.lastPathSegment ?: "User folder"
                "User Folder (SAF): $docId"
            }
        }
        WorkspaceMode.DEFAULT_APP_EXTERNAL -> "Default Workspace: ${defaultRoot(ctx).path}"
        WorkspaceMode.UNCONFIGURED -> "Not configured yet"
    }

    /** Copies all files from [src] to [dst] without overwriting existing files and never deleting [src]. */
    fun copyNonDestructive(src: DataTree, dst: DataTree): WorkspaceMigrationReport {
        var copied = 0
        var skipped = 0
        var failed = 0
        for (rel in src.files("")) {
            if (dst.exists(rel)) {
                skipped++
                continue
            }
            val bytes = src.read(rel)
            if (bytes == null) {
                failed++
                continue
            }
            runCatching { dst.write(rel, bytes) }
                .onSuccess { copied++ }
                .onFailure { failed++ }
        }
        return WorkspaceMigrationReport(copied = copied, skippedExisting = skipped, failed = failed)
    }

    fun hasSafPermissionLost(ctx: Context): Boolean =
        mode(ctx) == WorkspaceMode.SAF_USER_TREE && DataFolder.uri(ctx) == null
}
