# FrankenLucca Studio `5.5.7` (`versionCode = 78`) — Release Notes

**Paired Core:** FrankenLucca Unleashed `v5.53` (unchanged)

## Highlights

- **GPU-First LiteRT 2.4.1 (ML Drift) + XNNPACK CPU Primary Path (`NpuForgeRunner.kt`, `MosaicEmbeddingIndexer.kt`):**
  - Switches default accelerator order to **`GPU → opportunistic NPU → CPU`** (`DEFAULT_FORGE_DELEGATE_ORDER`) in both Studio Forge (`P5`/`P6`) and `MOSAIC` (`P4`) indexing — hitting hardware Adreno ML Drift GPU (`1–2 ms` verified on `OPD2514` / `SM8850P`) immediately with zero wasted failed NPU compile attempts.
  - Preserves opportunistic NPU probing for devices/OS builds that expose public vendor NPU runtimes while documenting why proprietary `com.qualcomm.qti:qnn-runtime` (`~50 MB`) is intentionally excluded from `GPL-3.0-only` APKs (Bionic `/vendor/lib64/` isolation + Android 10+ W^X + license compatibility).
- **Accurate Studio Forge UI & Immediate Post-NPU `NativeLog` (`NpuForgeDeckCard.kt`):**
  - Updates card header to **`STUDIO FORGE (AI · GPU/NPU)`**, displays active badge **`GPU · ML DRIFT`** (and **`GPU · 1ms`** after probing) via `SiliconProbeReport.activeHardwareSummary()`, and adds a concise GPL-3.0 note when `GPU` is active and `NPU` is unavailable.
  - Moves `captureOwnLiteRtLogcat(8)` into `onAfterNpuProbe` so `NativeLog:` captures the exact NPU compiler/dispatch log lines before GPU/CPU logs overwrite the ring tail.

## Verification

- Desktop-only verification (`OPD2514` untouched): `check_versions.py --target all`, `audit_static_invariants.py`, Android `testDebugUnitTest` (incl. `defaultDelegateOrderPrioritizesGpuOverOpportunisticNpu` & `probeInvokesPostNpuCallbackBeforeGpuAndCpuRun`), and signed Release APK (`FrankenLuccaStudio-5.5.7.apk`).
