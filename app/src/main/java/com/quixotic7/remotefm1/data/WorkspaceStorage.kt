// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// v5.32 Unified Workspace Storage Manager:
//   - Single workspace root holding States/, Backups/, Config/, and RemoteFM1/data/*
//   - Supports SAF User Folder (ACTION_OPEN_DOCUMENT_TREE) AND Recommended Default App Workspace
//     (getExternalFilesDir("FrankenLuccaWorkspace")) so Core C /data/* works from second 1.
//   - Safe non-destructive copy migration when switching folders (source is NEVER deleted).
package com.quixotic7.remotefm1.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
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
    const val CORE_FW_ID = "felucca_unleashed"

    private val CORE_DATA_AREAS = listOf(
        "projects",
        "patterns",
        "songs",
        "midi",
        "phrases",
        "presets",
        "tunings",
        "samples",
        "wavetables",
        "soundfonts",
        "dsp",
        "ai_models",
    )

    private val CORE_SUBDIRS = listOf(
        "States",
        "Backups",
        "Config",
    ) + CORE_DATA_AREAS.map { "data/$it" }

    fun mode(ctx: Context): WorkspaceMode {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = WorkspaceMode.of(prefs.getString(KEY_MODE, null))
        if (raw == WorkspaceMode.UNCONFIGURED && DataFolder.uri(ctx) != null) {
            prefs.edit().putString(KEY_MODE, WorkspaceMode.SAF_USER_TREE.raw).apply()
            return WorkspaceMode.SAF_USER_TREE
        }
        return raw
    }

    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)

    fun publicDocumentsRoot(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), DEFAULT_DIR_NAME)

    fun legacyAppExternalRoot(ctx: Context): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(base, DEFAULT_DIR_NAME)
    }

    fun defaultRoot(ctx: Context): File =
        if (!isInstrumentationRunning() && hasAllFilesAccess()) publicDocumentsRoot()
        else legacyAppExternalRoot(ctx)

    fun allFilesAccessIntent(ctx: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${ctx.packageName}"),
        )

    fun ensureDefaultLayout(root: File): File {
        for (sub in CORE_SUBDIRS) {
            File(root, sub).mkdirs()
        }
        // Non-destructively migrate any files placed in legacy RemoteFM1/data/... into clean top-level data/<area>/
        for (area in CORE_DATA_AREAS) {
            val targetDir = File(root, "data/$area")
            for (legacyDir in listOf(File(root, "RemoteFM1/data/$CORE_FW_ID/$area"), File(root, "RemoteFM1/data/$area"))) {
                if (legacyDir.isDirectory && legacyDir != targetDir) {
                    legacyDir.listFiles()?.forEach { src ->
                        if (src.isFile) {
                            val dst = File(targetDir, src.name)
                            if (!dst.exists()) {
                                runCatching { src.copyTo(dst, overwrite = false) }
                            }
                        }
                    }
                }
            }
        }
        return root
    }

    fun forgeModelSearchDirs(root: File): List<File> =
        listOf(File(root, "data/ai_models"), File(root, "data/models"))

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
        val target = defaultRoot(ctx)
        ensureDefaultLayout(target)
        if (!isInstrumentationRunning() && hasAllFilesAccess()) {
            val legacy = legacyAppExternalRoot(ctx)
            if (legacy.isDirectory && legacy != target) {
                copyNonDestructive(FileTree(legacy), FileTree(target))
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, WorkspaceMode.DEFAULT_APP_EXTERNAL.raw)
            .apply()
        return target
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
