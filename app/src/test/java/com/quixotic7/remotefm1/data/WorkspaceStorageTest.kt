// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
package com.quixotic7.remotefm1.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class WorkspaceStorageTest {
    @Test
    fun ensureDefaultLayoutCreatesAllUnifiedSubdirectories() {
        val root = Files.createTempDirectory("fl-ws-test").toFile()
        try {
            WorkspaceStorage.ensureDefaultLayout(root)
            assertTrue(File(root, "States").isDirectory)
            assertTrue(File(root, "Backups").isDirectory)
            assertTrue(File(root, "Config").isDirectory)
            assertTrue(File(root, "RemoteFM1/data/midi").isDirectory)
            assertTrue(File(root, "RemoteFM1/data/tunings").isDirectory)
            assertTrue(File(root, "RemoteFM1/data/projects").isDirectory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun copyNonDestructivePreservesExistingDestinationAndSourceFiles() {
        val src = Files.createTempDirectory("fl-ws-src").toFile()
        val dst = Files.createTempDirectory("fl-ws-dst").toFile()
        try {
            File(src, "States").mkdirs()
            File(src, "States/new.rfm1state").writeText("NEW")
            File(src, "States/shared.rfm1state").writeText("SRC_OLD")
            File(dst, "States").mkdirs()
            File(dst, "States/shared.rfm1state").writeText("DST_KEEP")

            val report = WorkspaceStorage.copyNonDestructive(FileTree(src), FileTree(dst))
            assertEquals(1, report.copied)
            assertEquals(1, report.skippedExisting)
            assertEquals(0, report.failed)
            assertEquals("NEW", File(dst, "States/new.rfm1state").readText())
            assertEquals("DST_KEEP", File(dst, "States/shared.rfm1state").readText())
            assertEquals("SRC_OLD", File(src, "States/shared.rfm1state").readText()) // source untouched!
        } finally {
            src.deleteRecursively()
            dst.deleteRecursively()
        }
    }
}
