# FrankenLucca Studio `5.5.1` (`versionCode = 72`) — Release Notes

**Release Date:** 2026-12-28
**Paired Core:** [FrankenLucca Unleashed `v5.50`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.50)

## Highlights
- **LiteRT 2.4.1 GPU + NPU Runtime Wiring:**
  - Added `com.google.ai.edge.litert:litert-gpu:2.4.1` (ML Drift GPU accelerator for float32 `P4`/`P5`/`P6` packs).
  - Wired `LiteRtForgeBackend.buildEnvOptions(nativeLibraryDir)` passing explicit `Environment.Option.DispatchLibraryDir` and `Environment.Option.CompilerPluginLibraryDir` in both `NpuForgeRunner.kt` and `MosaicEmbeddingIndexer.kt`, with proper `env.close()` lifecycle cleanup.
  - Verified APK packaging (`lib/arm64-v8a/`): `libLiteRt.so`, `libLiteRtClGlAccelerator.so`, `libLiteRtCompilerPlugin_MediaTek.so`, `libLiteRtDispatch_MediaTek.so`, `libLiteRtCompilerPlugin_Qualcomm.so`, `libLiteRtDispatch_Qualcomm.so`, `liblitert_jni.so`, and `librfmcore.so`.
- **`DECK` Tab Bar Fix (`StudioDeckScreen.kt`):** Tightened `SignalChainRibbon` spacing and typography (`spacedBy(1.dp)`, `padding(horizontal = 2.dp)`, `fontSize = dsp(10.5f)`, `letterSpacing = dsp(0f)`, `softWrap = false`) to eliminate the `4 · MOD` tab bar ellipsis.
- **Official AI Pack Downloader Sync:** Updated pinned official `P4`/`P5`/`P6` `.tflite` download URLs in `ForgeOfficialPackDownloader.kt` to point to `v5.50`.
- **Embedded Core `v5.50`:** Includes the live-voice Seamless Sound Switching (`SSS`) ghost-tail fix (`ui.c:2353`) that brought Core `--profile dsp` to **`28/28 PASS`** with `0/73` loudness regressions.

## Artifact & Desktop Verification (100% Desktop-Only Mode)
- **Signed Release APK:** `FrankenLuccaStudio-5.5.1.apk` — **`51,256,601 bytes`** (`+1,590,291 B` / **`+1.52 MiB`** vs `5.5.0`'s `49,666,310 B`).
- **JVM Unit Tests (`testDebugUnitTest`):** **`523/523 PASS`** (`0` failures, `0` errors, `0` skipped), including `litertEnvOptionsIncludeNativeLibraryDirWhenPresent` and `pinnedUrl` `/v5.50/` validation.
- **Version Parity (`check_versions.py --target all`):** **4/4 ok** (`v5.50` / `5.5.1`, `code = 72`).

> **Pending Hardware Verification:** Physical `OPD2514` silicon verification of LiteRT ML Drift GPU / NPU acceleration and live visual `4 · MOD` tab inspection are queued for when the tablet leaves Remote Desktop-Only Mode.
