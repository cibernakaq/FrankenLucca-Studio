# FrankenLucca Studio `5.4.7` (Android) — Release Notes

Major usability, audio routing, and control coherence release (`versionCode = 68`) bundling **[FrankenLucca Unleashed `v5.46`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.46)**.

## What's New in `5.4.7` (`code = 68`)

### 1. Automatic Bluetooth A2DP / BLE Speaker Routing
- Eliminated the synthetic `AudioOut(id = 0)` sentinel in `AppModel.pushAudio()` so newly connected Bluetooth speakers are immediately detected and selected instead of being masked against the previous output.
- `AudioOutput.kt` marks Bluetooth outputs explicitly (`isBluetooth`); `AudioControl.kt` automatically applies safe Bluetooth streaming settings (`Shared`, `>= 4` bursts, `usbSafe = true`, configurable `btSettleMs = 350 ms` settle delay for A2DP/BLE transport negotiation).
- `RFMOboe.cpp` validates the resolved stream device ID so mismatches trigger a clean retry instead of silently staying on the built-in speaker.
- Re-tapping an already selected output inside **MIDI & audio** (`SheetPages.kt`) triggers `forceReopenAudio()` for instant manual recovery.

### 2. Curated & Customizable 10-Slot OLED Side Rails
- Reorganized the left and right OLED side rails around daily high-value controls (`RailSlotAction` in `WorkstationControls.kt`):
  - **Left Rail (defaults):** `PAGE −`, `PAGE +` (fixed `WorkstationSysEx.pageStep(±1)`), `PRST −`, `PRST +`, `FAV ★`.
  - **Right Rail (defaults):** `XYZ 3D`, `MUTE`, `CLICK`, `CMP A/B`, `VOC` (compact popover with `VOC MIC` & `VOC FILE`).
- **Long-press any rail slot** to rebind it across `17` available actions (`PAGE −/+`, `PRST −/+`, `FAV ★`, `XYZ 3D`, `MUTE`, `CLICK`, `CMP A/B`, `VOC`, `VOC MIC`, `VOC FILE`, `FINE`, `STEP-1`, `LATCH`, `MANUAL`, `PANIC`), persisted in `SharedPreferences("rfm1")`.

### 3. Engine-Aware `XYZ 3D` Matrix & Interactive `Z:BAR` Default Slider
- Added `WorkstationSysEx.xyzQuerySchema()` / `xyzAutoApply()` (`ED_CRV op 62 act=2/3`) and `FaceplateUi.xyzSchema`: switching tracks or engines refreshes valid continuous `E1..E8` parameter names and curated universal targets right in the `XYZ` corner HUD and `MAP` drawer.
- Fixed `MAP` destination labels/IDs (`0=OFF, 1=PITCH, 2=CUT, 3=SHP, 4=AMP, 5=PAN, 7=DIST, 10=REV`).
- Added **`Z:BAR`** (`XyzZSource.SLIDER`) as the default `Z` depth source: the right-side vertical meter is now a widened (`36–48 dp`) multi-touch interactive slider with live `%` readout so users can drag `XY` and dial `Z` independently.
- Fixed `GRIDS` to steer `ED_CRV op 87 ns=2` (no `CC 16..18` hijack of `EN_K1..K3`) and `PLATE-2D` to non-destructive `CC 85..87`.

### 4. Upgraded `RibbonStrip`: `PITCH | MOD | MORPH | SPICE`
- Replaced the redundant `XYZ` ribbon mode with sticky **`MORPH`** (`RibbonStripSpec.morphPosSysEx()`, fixed to **`ED_CRV op 94 sub 53`** to drive `CROSS-MORPH` or `WaveScan` live).
- Wired **`SPICE`** drag directly to `patternSpiceSysEx(activeChannel, spicePct)` (`>= 15 ms` throttle) and track-aware **`DICE`** tap/undo (auto-arming `35%` spice when zero).

### 5. Bundled Core `v5.46` & Cumulative `5.4.6` Features
- Includes `v5.46` Core fixes (`#54 LYRIC-VOX` 72-harmonic Fant-LF/parallel-5F overhaul + `--profile vocal` 14/14, `ED_CRV op 90..93` & `op 97..98` anti-hijack restoring **1-tap Smart `MUTATE`**, `HYPER8 v2`, `Linear MIDI` & `FAUNA v2`, stereo post-insert Track Color stage, float32 `PARALLEL`/`SPLIT_LH` FX routing, `.f12` persistence).
- Carries forward `5.4.6` additions: `FlAutoDeckCard` (`FL-AUTO`), `Ola4DspDeckCard` (`WaveScan`, `TUBE RACK`, `DUELL VA`, `ADDITIVE-512`, `FOA/VBAP`, `FEM 3D`, `MOSAIC`), MediaTek NeuroPilot + Qualcomm Hexagon NPU graceful degradation, Surge XT Taxonomy v2 preset browser (`KEEP OPEN`), `MIDI LIB` `256`-song rescan + `SPLIT -> SONG`, Custom `USR` Phrases, and `CLEAN ALL`.

## Verification
- `.\gradlew.bat testDebugUnitTest releaseApk --no-daemon`: **`511/511` PASS**
- Signed Release APK (`FrankenLuccaStudio-5.4.7.apk`, `versionCode = 68`) live-verified on **`OPD2514` (`1b0f0788`)** with zero `DEBUGGABLE` flag, zero `.test` packages, and `States/` + `RemoteFM1/` preserved.
- Bundled Core `v5.46` passed `audit 6/6`, `quick 11/11`, `sbc 6/6`, `speech 3/3`, `vocal 3/3`, `clarity 73/73`, and `master_qc --strict` (`3,540` presets, `0` errors).
