// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
//
// The data tests' helpers: the real LZFSE on the JVM (native/lzfse built for this Mac with cc into a temp folder, the
// JNI loaded with System.load), else a stand-in codec (Deflater) so the format and library logic still run; a clock
// the test moves; temp folders.
package com.quixotic7.remotefm1.data

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.Inflater

/** a clock the test moves (seconds since 1970) */
class TestClock(var t: Double)

object LzfseHost {
    /** the host build loaded (once); false when there's no compiler or no sources */
    val loaded: Boolean by lazy { build() }

    private fun build(): Boolean {
        val src = listOf(File("../native/lzfse"), File("native/lzfse")).firstOrNull { File(it, "lzfse_jni.c").isFile }
            ?: return false
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        val isWin = osName.contains("win")
        val os = when {
            isWin -> "win32"
            osName.contains("mac") -> "darwin"
            else -> "linux"
        }
        val out = Files.createTempDirectory("rfm-lzfse").toFile()
        val includeFlags = resolveJniIncludes(os, isWin, out) ?: return false
        val cc = resolveCompiler(isWin) ?: return false
        val lib = File(out, when {
            isWin -> "rfmlzfse.dll"
            os == "darwin" -> "librfmlzfse.dylib"
            else -> "librfmlzfse.so"
        })
        val cmd = mutableListOf(cc, "-O2", "-shared")
        if (!isWin) cmd += "-fPIC"
        cmd += includeFlags
        cmd += listOf("-o", lib.path, File(src, "lzfse_jni.c").path)
        cmd += File(src, "src").listFiles()!!.filter { it.name.endsWith(".c") }.map { it.path }
        val ok = runCatching {
            val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val log = p.inputStream.bufferedReader().readText()
            p.waitFor(120, TimeUnit.SECONDS) && p.exitValue() == 0 || run { System.err.println(log); false }
        }.getOrDefault(false)
        return ok && Lzfse.loadFrom(lib.path)
    }

    private fun resolveJniIncludes(os: String, isWin: Boolean, out: File): List<String>? {
        val homes = listOfNotNull(System.getProperty("java.home"), System.getenv("JAVA_HOME"))
            .flatMap { h ->
                val f = File(h)
                listOfNotNull(File(f, "include"), f.parentFile?.let { File(it, "include") })
            }
        val jdkInc = homes.firstOrNull { File(it, "jni.h").isFile && File(it, os).isDirectory }
        if (jdkInc != null) return listOf("-I${jdkInc.path}", "-I${File(jdkInc, os).path}")
        if (!isWin) return null

        // Android Studio's JBR ships without include/jni.h; reuse NDK's jni.h in a temp include dir
        // (isolated from NDK's Android libc headers) with Windows dllexport visibility.
        val ndkJni = findAndroidSdk()?.let { sdk ->
            File(sdk, "ndk").listFiles()
                ?.sortedByDescending { it.name }
                ?.map { File(it, "toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/include/jni.h") }
                ?.firstOrNull { it.isFile }
        } ?: return null
        val incDir = File(out, "include").apply { mkdirs() }
        val patched = ndkJni.readText().replace(
            Regex("""#define\s+JNIEXPORT\b.*"""),
            "#define JNIEXPORT __declspec(dllexport)"
        )
        File(incDir, "jni.h").writeText(patched)
        return listOf("-I${incDir.path}")
    }

    private fun findAndroidSdk(): File? = listOfNotNull(
        System.getenv("ANDROID_HOME"),
        System.getenv("ANDROID_SDK_ROOT"),
        File(System.getProperty("user.home"), "AppData/Local/Android/Sdk").path
    ).map(::File).firstOrNull { File(it, "ndk").isDirectory }

    private fun resolveCompiler(isWin: Boolean): String? {
        if (!isWin) return "cc"
        val fixed = listOf(
            "C:\\Program Files\\LLVM\\bin\\clang.exe",
            "C:\\Program Files (x86)\\LLVM\\bin\\clang.exe"
        ).firstOrNull { File(it).isFile }
        if (fixed != null) return fixed

        val pathDirs = System.getenv("PATH")?.split(File.pathSeparator).orEmpty()
        for (name in listOf("clang.exe", "gcc.exe", "cc.exe")) {
            val hit = pathDirs.map { File(it, name) }.firstOrNull { it.isFile }
            if (hit != null) return hit.path
        }
        return findAndroidSdk()?.let { sdk ->
            File(sdk, "ndk").listFiles()
                ?.sortedByDescending { it.name }
                ?.map { File(it, "toolchains/llvm/prebuilt/windows-x86_64/bin/clang.exe") }
                ?.firstOrNull { it.isFile }
                ?.path
        }
    }
}

/** a stand-in for LZFSE where none can be built (the format's logic tested; not iOS-compatible) */
object FakeCodec : FlashCodec {
    override fun compress(raw: ByteArray): ByteArray? {
        val d = Deflater(9).apply { setInput(raw); finish() }
        val buf = ByteArray(raw.size + 1024)
        val n = d.deflate(buf)
        return if (d.finished()) buf.copyOf(n) else null
    }

    override fun decompress(z: ByteArray, size: Int): ByteArray? = runCatching {
        val i = Inflater().apply { setInput(z) }
        val out = ByteArray(size + 1)
        val n = i.inflate(out)
        if (!i.finished() || n != size) null else out.copyOf(n)
    }.getOrNull()
}

object TestCodec {
    /** the real LZFSE when it builds here, else the stand-in */
    val codec: FlashCodec get() = if (LzfseHost.loaded) Lzfse else FakeCodec
}

fun tempDir(prefix: String = "rfm-data"): File = Files.createTempDirectory(prefix).toFile().also { it.deleteOnExit() }
