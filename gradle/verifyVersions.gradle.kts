// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 RemoteFM1 contributors
// Self-contained monotonic version guard applied by app/build.gradle.kts:
// asserts android.defaultConfig.versionCode >= min_expected_code and
// android.defaultConfig.versionName >= min_expected_name from rootProject/versions.lock.json.

import groovy.json.JsonSlurper
import org.gradle.api.GradleException

val verifyVersions = tasks.register("verifyVersions") {
    group = "verification"
    description = "Verifies Android versionCode and versionName satisfy monotonic floor in versions.lock.json"
    val lockFile = rootProject.file("versions.lock.json")
    val extContainer = project.extensions
    val projectPath = project.path
    inputs.file(lockFile)

    doLast {
        fun parseVersionTuple(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            val parts = cleaned.split(".")
            if (parts.size != 3 || parts.any { it.isEmpty() || !it.all(Char::isDigit) }) {
                throw GradleException("verifyVersions: invalid major.minor.patch version '$raw'")
            }
            return parts.map { it.toInt() }
        }

        fun compareVersionTuples(actual: List<Int>, expected: List<Int>): Int {
            val len = maxOf(actual.size, expected.size)
            for (i in 0 until len) {
                val a = actual.getOrElse(i) { 0 }
                val b = expected.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return 0
        }

        if (!lockFile.isFile) {
            throw GradleException("verifyVersions: missing lock file ${lockFile.absolutePath}")
        }

        @Suppress("UNCHECKED_CAST")
        val root = JsonSlurper().parse(lockFile) as? Map<String, Any?>
            ?: throw GradleException("verifyVersions: invalid JSON in ${lockFile.name}")
        @Suppress("UNCHECKED_CAST")
        val androidLock = root["remote_fm1_android"] as? Map<String, Any?>
            ?: throw GradleException("verifyVersions: missing 'remote_fm1_android' in ${lockFile.name}")

        val minExpectedCode = (androidLock["min_expected_code"] as? Number)?.toInt()
            ?: throw GradleException("verifyVersions: missing integer 'min_expected_code' in ${lockFile.name}")
        val minExpectedName = androidLock["min_expected_name"] as? String
            ?: throw GradleException("verifyVersions: missing string 'min_expected_name' in ${lockFile.name}")

        val androidExt = extContainer.findByName("android")
            ?: throw GradleException("verifyVersions: 'android' extension not found on $projectPath")
        val defaultConfig = androidExt.javaClass.getMethod("getDefaultConfig").invoke(androidExt)
            ?: throw GradleException("verifyVersions: android.defaultConfig is null on $projectPath")
        val actualCode = (defaultConfig.javaClass.getMethod("getVersionCode").invoke(defaultConfig) as? Number)?.toInt()
            ?: throw GradleException("verifyVersions: android.defaultConfig.versionCode is null")
        val actualName = defaultConfig.javaClass.getMethod("getVersionName").invoke(defaultConfig) as? String
            ?: throw GradleException("verifyVersions: android.defaultConfig.versionName is null")

        if (actualCode < minExpectedCode) {
            throw GradleException(
                "verifyVersions: android.defaultConfig.versionCode ($actualCode) < min_expected_code ($minExpectedCode)"
            )
        }

        val actualTuple = parseVersionTuple(actualName)
        val minTuple = parseVersionTuple(minExpectedName)
        if (compareVersionTuples(actualTuple, minTuple) < 0) {
            throw GradleException(
                "verifyVersions: android.defaultConfig.versionName ('$actualName') < min_expected_name ('$minExpectedName')"
            )
        }

        logger.lifecycle(
            "verifyVersions: OK (versionName=$actualName >= $minExpectedName, versionCode=$actualCode >= $minExpectedCode)"
        )
    }
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(verifyVersions)
}
