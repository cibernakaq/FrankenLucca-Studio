// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1.data

import com.quixotic7.remotefm1.folder.FileRemoteFolder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class WorkspaceStorageTest {
    @Test
    fun ensureDefaultLayoutCreatesFlatDataDirAndMigratesLegacyMidi() {
        val root = Files.createTempDirectory("fl-ws-test").toFile()
        try {
            val legacyFw = File(root, "RemoteFM1/data/${WorkspaceStorage.CORE_FW_ID}/midi").apply { mkdirs() }
            val legacyPlain = File(root, "RemoteFM1/data/midi").apply { mkdirs() }
            val pA = byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte(), 0, 0, 0, 6)
            val pB = byteArrayOf('M'.code.toByte(), 'T'.code.toByte(), 'h'.code.toByte(), 'd'.code.toByte(), 0, 0, 0, 7)
            val srcA = File(legacyFw, "a.mid").apply { writeBytes(pA) }
            val srcB = File(legacyPlain, "b.mid").apply { writeBytes(pB) }

            WorkspaceStorage.ensureDefaultLayout(root)

            val dstA = File(root, "data/midi/a.mid")
            val dstB = File(root, "data/midi/b.mid")
            assertTrue("Expected data/midi dir", dstA.parentFile!!.isDirectory)
            assertArrayEquals(pA, dstA.readBytes())
            assertArrayEquals(pB, dstB.readBytes())
            assertTrue("Legacy source A preserved", srcA.isFile)
            assertTrue("Legacy source B preserved", srcB.isFile)

            val rf = FileRemoteFolder(root, flatDataPrefix = "data/${WorkspaceStorage.CORE_FW_ID}")
            val out = arrayOfNulls<ByteArray>(1)
            val cnt = rf.list("data/${WorkspaceStorage.CORE_FW_ID}/midi", out)
            assertEquals(2, cnt)
        } finally {
            root.deleteRecursively()
        }
    }
}
