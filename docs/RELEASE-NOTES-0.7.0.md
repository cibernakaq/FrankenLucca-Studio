# FrankenLucca Studio 0.7.0

Standalone Workstation release designed alongside **FrankenLucca Unleashed v0.70** (companion `.rfm1` WebAssembly core and native **VST3 / CLAP / LV2** DAW plugins), introducing bidirectional live hardware parameter sync (`ED_CRV op 113/114`), latching `M1..M8` Macro action buttons, a visual `SMAT 40` Mod Matrix Grid (`MOD GRID`, `ED_CRV op 115`), a **57-engine** workstation switcher with **`#57 SEEDS`**, expanded tactile performance surfaces (`4×4 RGB Pads` and `16-Step Skiff`), and an ergonomic horizontal `RibbonStrip` (`PITCH`, `MOD`, `XYZ`, `SPICE / DICE`) directly above the bottom performance bay.

## What's New in 0.7.0

### 1. Two-Way Live Hardware Sync (`ED_CRV op 113/114`) & Latching `M1..M8` Macros
- **Live Parameter Telemetry (`ED_CRV op 113`, `0x71` — `WorkstationTelemPoller` & `WorkstationParamDeck`):**
  - Polls and receives real-time 8-slot firmware parameter labels (e.g., `CUT`, `RES`, `ATK`, `1 LVL`) and normalized `0..127` values, updating `KN1..KN4` (Row 1) and `K5..K8` (Row 2) rotary rings and labels dynamically while holding local drag updates during active user gestures (`SlotTelem`, `WorkstationSysExReply.Telemetry`).
  - Synchronizes active track (`T1..T4`), active engine ID, `ARP LATCH` state, and Compare A/B status continuously from the running core (and clears telemetry cleanly on core unload/switch).
- **Hardware Compare A/B (`ED_CRV op 114`, `0x72` — `QuickComparePill`):**
  - Integrated `CMP` / `CMP A` / `CMP B` pill in `WorkstationQuickNavBar` alongside `SEL`, `VAL`, `MST %`, and `MOD`: tap to capture Snapshot A (`mode 1`) or toggle `A <-> B` (`mode 2`), and long-press to capture a fresh Snapshot A (`mode 1`). Also includes `WorkstationSysEx.compareQuery()` (`mode 0`) and `WorkstationSysEx.compareDiscard()` (`mode 3`).
- **Latching `M1..M8` Macro Action Buttons (`CC 56..63` — `MacroActionButton`):**
  - Dedicated `M1..M8` latching toggle buttons aligned to each macro rotary encoder (`TIMB`, `ENV`, `FILT`, `CHAR`, `MOTN`, `SPAC`, `DRIV`, `PTCH`), toggling cleanly between `0` and `127` on MIDI `CC 56..63` in sync with `WorkstationParamDeck` and Launchkey MK4 encoder mapping.

### 2. Visual `SMAT 40` Mod Matrix Grid (`MOD GRID`, `ED_CRV op 115`)
- **Full Interactive `40`-Slot Matrix (`ModMatrixOverlay`, `ED_CRV op 115` / `0x73`):**
  - Opened via the `MOD` pill (`QuickModGridPill`) in `WorkstationQuickNavBar`, reading all `40` slots (`0..19` and `20..39`) for the active track via `WorkstationSysEx.smatReadRange`.
  - Covers **`60` modulation sources** (`OFF` through `FLAV`, `SMAT_SOURCES`) and **`111` modulation destinations** (`OFF` through `FLAVR`, including `M1 A..M40 A`, categorized in the picker under `ALL`, `VOICE/ENV`, `ENGINE`, `FX/INS`, and `M1-40`).
  - Supports **`5` curves** (`LIN`, `EXP`, `LOG`, `S-CRV`, `STEP`), **`4` polarities** (`BI`, `UNI`, `ABS`, `GATE`), a bipolar **`-100..+100` amount slider** with quick-zero tap, per-slot **`BYPASS` (`ON`/`BYP`)** and **`CLR`** (`smatWriteSlot`), `ALL 40` vs `ACTIVE ONLY` filtering, manual `REFRESH`/`SYNC`, `CLEAR TRACK` (`smatClearTrack`), and direct **`T1..T4` track switching** inside the overlay.

### 3. 57-Engine Workstation Switcher (`FRANKENLUCCA_ENGINES`)
- **Updated Engine Switcher & 6-Family Modal (`WorkstationEngineSwitcher`, `WorkstationEnginePickerOverlay`):**
  - Expands `< ENG | ENGINE | ENG >` stepping and the 6-family modal picker to **`57` selectable engines** (`Analog & Bass` 14, `FM, PD & Organ` 7, `Wavetable, Hybrid & Ensemble` 14, `Mutable & Physical` 8, `Sample, Granular & Vocal` 11, `Drums & Percussion` 3), adding **`#57 SEEDS`** under **Wavetable, Hybrid & Ensemble**.

### 4. Expanded Tactile Performance Surfaces (`Settings › Keys` — `PerformanceSurfaces.kt`, `KeybedSettings.kt`)
- **Four Selectable Bottom Surfaces (`HostKeybedMode`):**
  1. **`Compact Test`** *(default, `compact`)*: slim audition key strip (`C0..C8` / step numbers) tailored for external MIDI setups.
  2. **`2-Row 8-Oct`** (`dual8`): dual stacked keyboard rows spanning `C0..C8` with adjustable horizontal zoom (`8–28` keys/row).
  3. **`4×4 RGB Pads`** (`pads4x4`, `Pads4x4SubMode`): multi-touch velocity-sensitive (`56..127` by Y position) RGB pad matrix with four performance sub-modes:
     - **`Scale & Chords`** (`SCALE`): top 2 rows play diatonic triads (`I..VIII`) and bottom 2 rows play single scale notes across 8 scales (`Major`, `Minor`, `Dorian`, `Phrygian`, `Lydian`, `Mixolydian`, `Harm Min`, `Min Pent`), configurable root (`C..B`) and octave (`1..5`).
     - **`GM Drums`** (`DRUM`): 16 GM drum pads (**MIDI notes `36..51`**, `KICK`..`RIDE`) routable to Active Track (`ACT`) or `CH 10`.
     - **`Arp Snaps & Favs`** (`ARP 1-8`): 8 Arp Snapshots (`CC 90`, recall `0..7` / `SAVE` `64..71`) + 8 Waypoints Favs (`ED_CRV op 108` + scene `CC 80..87`).
     - **`Waypoints Favs`** (`WP FAV`): 8 Waypoints Favs, 4 Corner capture/morph triggers (`CRN A..D`), and Orbit LFO modes (`ORB OFF`, `CIRCLE`, `FIG 8`, `WANDER`).
  4. **`16-Step Skiff`** (`skiff16`, `StepStrip16View`): 16 illuminated sequencer step pads across 4 pages (`PG 1..4`, steps `1..64`), live playhead LED tracking, and selectable **`STEP` / `TOUCH` (`rfm1_touch` footer) / `MIDI`** dispatch modes.

### 5. Horizontal `RibbonStrip` (`PITCH`, `MOD`, `XYZ`, `SPICE / DICE`)
- **Ergonomic Placement Within Viewport Budget (`WorkstationRibbonStrip`, `RibbonStrip.kt`, `FaceplateLayout.kt`):**
  - Positioned directly above the bottom performance surface (`keybed`) and aligned to its width (`24–30 dp` on tablets, `18–22 dp` on phones), while preserving **`(keybed.h + ribbonStrip.h) / ref.h <= 40%`** (`MAX_KEYBED_HEIGHT_RATIO = 0.40f`) and zero overlap across all four `FaceplateLayout.Kind` form factors and all five `DisplayScale` presets (`1×..2×`).
  - **Four Performance Modes (`RibbonMode`):**
    - **`PITCH`**: spring-back bipolar 14-bit Pitch Bend (`-8192..+8191`, center detent `0x2000`).
    - **`MOD`**: sticky Modulation Bar (`CC 1`, `0..127`).
    - **`XYZ`**: dual-axis **X (`CC 74` Brightness)** + **Z (`CC 71` Resonance)** pad with optional **Channel Aftertouch** toggle.
    - **`SPICE / DICE`**: MiniFreak-inspired Spice intensity ribbon (**`CC 16`**, `0..127`) paired with **DICE** tap (`WorkstationSysEx.mutate()`) and long-press (`WorkstationSysEx.undo()`).

## Architecture & Companion Compatibility (`0.7.0` ↔ `FrankenLucca Unleashed v0.70`)

- **Standalone Android Host (`org.frankenlucca.studio`, `versionCode = 13`, `versionName = "0.7.0"`):**
  - Zero bundled native `.so` cores; runs `.rfm1` WebAssembly cores via `wasm3` (`32 MiB` linear memory) with `480×360` (`4:3`) `fb1` rendering, `touch1` screen interaction, `ain1` audio-in, and SAF `/data/` storage (`fs1`).
- **Paired Firmware & Native DAW Plugins:**
  - Built and version-locked (`versions.lock.json`) against **`FrankenLucca Unleashed v0.70`** (`frankenlucca_unleashed-0.70.rfm1`).
  - Shares the same `ED_CRV` (`op 112..115`) workstation control, telemetry, Compare A/B, and `SMAT 40` protocols, `57`-engine roster (`#57 SEEDS`), and patch/preset ecosystem with **FrankenLucca Unleashed `v0.70`** and its native **VST3 / CLAP / LV2** DAW plugin builds.

## Install

1. Download **`FrankenLuccaStudio-0.7.0.apk`** (and `FrankenLuccaStudio-0.7.0.apk.sha256` when published) on your Android 10+ (`arm64-v8a`) phone or tablet.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily disable **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-0.7.0.apk`**, tap **Install**, and import **`frankenlucca_unleashed-0.70.rfm1`** via **Firmware › Add firmware file…** or **Get more firmware**.
5. Optional integrity verification:
   - `shasum -a 256 -c FrankenLuccaStudio-0.7.0.apk.sha256` (or `certutil -hashfile FrankenLuccaStudio-0.7.0.apk SHA256` on Windows)
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Recommended Paired Core

- **FrankenLucca Unleashed `v0.70`** (`frankenlucca_unleashed-0.70.rfm1` + native **VST3 / CLAP / LV2** DAW plugins): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v0.70

## Test Coverage (`0.7.0`)

- **PC-First JVM Unit Test Suites (`app/src/test`):**
  - `VersionGuardTest` (locks `0.7.0` / `versionCode = 13` ↔ `FrankenLucca Unleashed 0.70` in `versions.lock.json`)
  - `WorkstationTelemetryTest` (`ED_CRV op 113/114` telemetry + Compare A/B encode/decode, `SlotTelem`, `MacroActionButton` latch logic)
  - `ModMatrixTest` (`ED_CRV op 115` `SMAT 40` bulk read/write/clear SysEx, `60` sources, `111` destinations, `5` curves, `4` polarities, `-100..+100` clamp, `ACTIVE ONLY` filter)
  - `WorkstationSysExTest` (`ED_CRV op 112` controls and all `57` engines including `#57 SEEDS`)
  - `PerformanceSurfacesTest` (all 4 `HostKeybedMode`s, `4×4 RGB Pads` scales/triads/GM drums/Arp Snaps/Waypoints Favs/Corner/Orbit, `16-Step Skiff` pages & `STEP`/`TOUCH`/`MIDI` math)
  - `RibbonStripTest` (`WorkstationRibbonStrip` placement, `<= 40%` combined bottom-group height invariant across all device kinds and `DisplayScale` presets, zero overlaps, and `PITCH`/`MOD`/`XYZ`/`SPICE` encoding)
  - Plus `WorkstationLayoutTest`, `DualKeybedTest`, `DisplayScaleTest`, `LaunchkeyProfileTest`, `FirmwareLibraryTest`, `MidiMapTest`, `MidiSettingsTest`, `OmxTest`, and `ManagerListTest`.
- **Android Instrumentation Suites (`app/src/androidTest`, targeting `frankenlucca_unleashed-0.70.rfm1` via `FirmwareTestFiles`):**
  - `WorkstationUiTest` (`WorkstationFaceplateUiTest` & `WorkstationAppUiTest`: 8-knob bank toggle, nav knobs, 4:3 display aspect, `Settings › Keys` switching across `Compact Test`, `2-Row 8-Oct`, `4×4 RGB Pads`, and `16-Step Skiff`, plus `RibbonStrip`, `MOD`, and `CMP` pill visibility)
  - `CoreTest`, `PerfTest`, `FrankenLuccaStressTest`, `AudioControlDeviceTest`, `LinkTest`, `MidiDevicesTest`, `PanelMidiTest`, `OmxScreenTest`, and `ManagerTest`.

Run locally on Windows (PowerShell):

```powershell
.\gradlew.bat verifyVersions testDebugUnitTest --no-daemon --console=plain
.\gradlew.bat connectedDebugAndroidTest
```
