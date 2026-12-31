// SPDX-License-Identifier: GPL-3.0-only
// The app: Kotlin + Compose (AGP 9's built-in Kotlin) and the native engine (native/CMakeLists.txt: librfmcore.so,
// libfm1core_frankenlucca.so float32 MC core, librfmlzfse.so, and wasm3 for #63 USER DSP).
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
}

// (A8) The release key, outside the repo: a properties file with storeFile, storePassword, keyAlias, keyPassword.
// Default ~/.android-keys/remotefm1-release.properties; -PRFM_SIGNING_PROPS=... or the env var RFM_SIGNING_PROPS
// picks another. Without it a release build stops (never signed with the debug key).
val signingProps: File = file(
    (project.findProperty("RFM_SIGNING_PROPS") ?: System.getenv("RFM_SIGNING_PROPS")
        ?: "${System.getProperty("user.home")}/.android-keys/remotefm1-release.properties").toString()
)
val releaseSigning: Properties? = if (!signingProps.isFile) null else Properties().also { p ->
    FileInputStream(signingProps).use { p.load(it) }
}

android {
    namespace = "com.quixotic7.remotefm1"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "org.frankenlucca.studio"
        minSdk = 29
        targetSdk = 36
        versionCode = 96
        versionName = "5.5.25"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    signingConfigs {
        if (releaseSigning != null) create("release") {
            storeFile = file(releaseSigning.getProperty("storeFile"))
            storePassword = releaseSigning.getProperty("storePassword")
            keyAlias = releaseSigning.getProperty("keyAlias")
            keyPassword = releaseSigning.getProperty("keyPassword")
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    buildTypes {
        release {
            // Wave 2 (v5.5.15): R8 enabled with explicit JNI, @JavascriptInterface, and LiteRT keep rules.
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        prefab = true
        buildConfig = true      // (A8) BuildConfig.DEBUG: the test-only launch extras are ignored in release builds
    }
    externalNativeBuild {
        cmake {
            path = file("../native/CMakeLists.txt")
            version = "3.31.6"
        }
    }
    packaging {
        jniLibs { useLegacyPackaging = true }
    }
    lint {
        // v5.5.17 LTS: 0 lint errors enforced in CI.
        abortOnError = true
        checkReleaseBuilds = false
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    baseline = rootProject.file("config/detekt/baseline.xml")
}

// (A8) a release build without the key stops here
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        if (releaseSigning == null) throw GradleException(
            "No release key: $signingProps not found. Set RFM_SIGNING_PROPS (Gradle property or env var) to the " +
                "properties file with storeFile, storePassword, keyAlias, keyPassword."
        )
    }
}

// (A8) the release APK under its public name: build/release/FrankenLuccaStudio-<versionName>.apk
val releaseApk = tasks.register<Copy>("releaseApk") {
    description = "Builds the signed release APK and copies it to build/release/FrankenLuccaStudio-<version>.apk"
    dependsOn("assembleRelease")
    from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    into(rootProject.layout.projectDirectory.dir("build/release"))
    rename { "FrankenLuccaStudio-${android.defaultConfig.versionName}.apk" }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation(libs.oboe)
    implementation(libs.litert)
    implementation(libs.litert.api)
    implementation(libs.litert.gpu)
    implementation(libs.litert.npu.runtime.qualcomm)
    implementation(libs.litert.npu.runtime.mediatek)
    // (A6) the firmwares' web managers: WebView's document-start script
    implementation("androidx.webkit:webkit:1.14.0")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // (A3) org.json on the JVM for the theme tests; Compose UI tests on the emulator
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

if (rootProject.file("gradle/verifyVersions.gradle.kts").exists()) {
    apply(from = "../gradle/verifyVersions.gradle.kts")
}
