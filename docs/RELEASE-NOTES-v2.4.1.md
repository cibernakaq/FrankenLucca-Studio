# FrankenLucca Studio `2.4.1`

Point maintenance release (`versionCode = 30`) embedding **FrankenLucca Unleashed `v2.41`** (`libfm1core_frankenlucca.so` pure native `arm64-v8a` `float32` engine + **Google AI Edge LiteRT `2.4.1` + Qualcomm QNN Hexagon HTP NPU** + **Multi-ABI Plugdata/Faust `.wasm` MIDI Host**).

---

## What's New in `2.4.1`

- **Clean Default `HALL` & `PLATE` Reverb + Preserved Opt-In `SHIMR` / `CLOUD`:**
  - Fixes a Wave 3 reverb mode mapping bug in the embedded `v2.41` core (`fx.c`: `ul_fx_run_hook_rev`) where default `HALL` (`G_RTYPE = 2`) accidentally ran `W3FdnReverb` `mode = 2` (`+12 st` Shimmer feedback) and `PLATE` (`3`) ran `mode = 3` (`Cloud`), causing unwanted upper-octave shimmer late in preset decay tails across engines with `P_REV > 0`.
  - **`HALL` (`2`), `PLATE` (`3`), and `FDN8` (`4`) are now crystal clean by default**, while the exact Signalsmith `+12 st` Shimmer & Cloud textures remain 100% preserved across all 70 engines whenever you select **`FX › REVERB › TYPE = SHIMR` (`6`)** or **`CLOUD` (`8`)** (as well as **`FX › AFTER` `AFTERBURNER`**).
- **Carries All `2.4.0` Capabilities:**
  - Multi-ABI Plugdata (`hvcc`) & Faust (`.wasm`) real-time MIDI/MPE host (`ALL | CH 1 | MPE`, `1V | 2V | 4V` Faust polyphony, SAF `.wasm` + `.json` import, `/sdcard/Documents/felucca_unleashed/dsp/` scanning, `12` bundled procedural `.wasm` examples), plus MIDI-gated `HIDE KB` and Hexagon NPU `LiteRT 2.4.1`.

---

## Companion Packages & Verification

- **FrankenLucca Unleashed `v2.41`**: https://github.com/cibernakaq/FrankenLucca/releases/tag/v2.41
- **Verification (`2.4.1`, `versionCode = 30`):** `:app:verifyVersions` OK, `:app:testDebugUnitTest` (`59` suites, `402` tests, `0` failures, `0` skipped), `:app:connectedDebugAndroidTest` on `OPD2514 - 17` (`104` tests, `0` failures, `0` errors, `9` legacy `.rfm1`-retired skips).
- **Release Package Checksum:** `FrankenLuccaStudio-2.4.1.apk` (`39,944,767` bytes) SHA-256: `d1ef754e85de7d4512a6dd73db49103da143d6b4fd2ca27eac86ba947f916fd9`.

---

## Recommended Tablet Specs & Install

- **Minimum:** Android 10+ (`API 29+`, `arm64-v8a`), `4 GB` RAM, octa-core SoC.
- **Recommended:** Android 13+ (ADPF `PerformanceHintManager`), `8 GB+` RAM, octa-core `2.4 GHz+` (Snapdragon w/ Hexagon NPU / Tensor / Dimensity).

1. Download **`FrankenLuccaStudio-2.4.1.apk`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Open **`FrankenLuccaStudio-2.4.1.apk`** and tap **Install** (verify against `FrankenLuccaStudio-2.4.1.apk.sha256`).
