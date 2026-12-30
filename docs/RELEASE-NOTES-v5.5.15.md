# FrankenLucca Studio `5.5.15` (`versionCode = 86`) — Wave 2 (P1) Performance, R8 & Unified LiteRT

Paired Core release: **[FrankenLucca Unleashed `v5.61`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.61)**.

## Highlights
- **Single Shared `wasm3` DSO (`libfl_wasm3.so`):**
  - Deduplicated `wasm3` into a single 16 KB-aligned shared library (`NativeLibs.loadCore()`) linked by both `librfmcore.so` and `libfm1core_frankenlucca.so`.
- **Unified `LiteRtRuntimeManager` & `onTrimMemory()`:**
  - Centralized LiteRT `Environment` creation, LRU `CompiledModel` + pre-allocated `TensorBuffer` caching, and `MainActivity.onTrimMemory(level)` eviction.
  - Eliminated per-step buffer churn and fixed the `fitBuffer()` no-op in `NpuForgeRunner.kt`.
  - Cached compiled embedder models across all 64 atoms in `MosaicEmbeddingIndexer.kt`.
  - Unified `Environment` creation across `BasicPitchRunner`, `HexagonQnnRunner`, `RaveNeuralBridge`, and `SymbolicGrooveBridge`.
- **Consolidated JSON Layer:**
  - Unified `firmware/MiniJson.kt` and `install/MiniJson.kt` onto `data/Json.kt` (removing ~275 lines of duplicate parser/writer code, adding `ByteArray` & non-finite safety) with `JsonConsolidationTest`.
- **`AppModel` & Jetpack Compose Performance:**
  - Offloaded `/proc/self/statm` RAM polling to a daemon background executor and added raw-string diffing (`statusRaw()`) to skip redundant `JSONObject` allocations at 15 Hz.
  - Added `@Immutable` annotations in `FaceplateState.kt`, `derivedStateOf` in `DeckVisualizers.kt`, and `drawWithCache` across `DeckSrcOscVisualizer`, `DeckFilterBodeVisualizer`, and `MsegTouchCanvas`.
- **R8 Shrinking & Android GitHub Actions CI:**
  - Enabled **`isMinifyEnabled = true`** with explicit keep rules in `app/proguard-rules.pro` (JNI methods, `RemoteFolderHost`, `BasicPitchRunner.handle`, WebView `@JavascriptInterface`, and LiteRT).
  - Added `.github/workflows/android-ci.yml` running `testDebugUnitTest` + `lintDebug` on every push/PR.

## Direct Download
- **[FrankenLuccaStudio-5.5.15.apk](https://github.com/cibernakaq/FrankenLucca-Studio/releases/download/v5.5.15/FrankenLuccaStudio-5.5.15.apk)** (signed `arm64-v8a` Release APK + `.sha256`).
