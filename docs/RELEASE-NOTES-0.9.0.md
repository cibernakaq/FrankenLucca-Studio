# FrankenLucca Studio 0.9.0

Flagship Android Tablet + Budget 3+ Octave MIDI Controller Workstation release paired with **FrankenLucca Unleashed `v0.90`** (`libfm1core_frankenlucca.so` native ARM64 multi-core, `.rfm1` WebAssembly, and native **VST3 / CLAP / LV2** DAW plugins). Version `0.9.0` introduces the **`Sound Lab`** drawer (`ED_CRV op 118` — `MANUAL`, `Q1..Q4` Quick Recall, `JN-80 / VOICE` panel, and live **`VITALIS` Visual Wavetable Editor**), **`PARAM 8`** live cyan modulation arcs and amber `JOIN` catch arrows, GPU-accelerated **`Display Tone`** (`Soft Studio` default) calibration paired with low-glare dark chassis themes (**`Dark Slate`**, **`Warm Graphite`**, **`Nocturne Ash`**), an unobstructed `4:3` LCD without protective sticker overlay, the **`NATIVE 2C`** dual-core status badge, enlarged `4×4 RGB Pads` spacing, and the **62-engine** synthesis roster adding **`#62 FAUNA`**.

## What's New in 0.9.0

### 1. `Sound Lab` (`ED_CRV op 118`) — `MANUAL`, `Q1..Q4`, `JN-80 / VOICE` & `VITALIS WT`
- **Dedicated `LAB` Pill & Sheet (`SoundLabPanel.kt`, `WorkstationControls.kt`):**
  - Open **`Sound Lab`** directly from the quick-nav **`LAB`** pill or **Controls › Sound Lab**.
  - **`MANUAL` Snapshot (`Op 118 subop 1`):** Syncs current physical panel knob positions to the active track (`T1..T4`).
  - **`Q1..Q4` Quick Recall (`Op 118 subop 2`):** Four instant engine + preset memory slots with active status dots; tap to recall, or long-press / toggle **`SAVE`** to store.
- **`JN-80 / VOICE` Panel (`Op 118 subop 3`):**
  - **`Voice Alloc` (`STEAL` | `ACTIVE`):** Selects between classic voice stealing and active-priority allocation.
  - **`Takeover` (`JUMP` | `JOIN`):** Toggles immediate parameter jumps vs smooth catch-up pickup.
  - **`Voice Spread` (`0..100%`):** Controls per-voice stereo panning width.
  - **`LCD Tone` (`Soft` | `Night` | `Vivid`):** Bidirectional sync between firmware tone state and **Settings › Display**.
  - **Juno Analog Controls:** **`Juno VCA`** (`ENV` | `GATE`), **`Juno VCF Invert`** switch, **`Juno Chorus`** (`OFF` | `I` | `II` | `I+II`), and **`LFO Delay`** (`0..127`).
- **`VITALIS WT` Visual Wavetable Editor (`#61 VITALIS`):**
  - Select factory/user **`WT Bank`** (`FACT`, `USR1..USR4`), **`Edit Target`** (`USR1..USR4`), **`Frame`** (`F1..F8`), and **`FM / RM Osc`** (`OFF` | `FM` | `RM`) + **`Osc Mod Amt`** (`0..127`).
  - **`Wave Lines` (`Op 118 subop 4`):** Touch-drawable 32-node curve painter interpolated to 256 signed 14-bit samples (`16` SysEx chunks) with **`Sine`**, **`Saw`**, **`Square`**, and **`Fold`** presets.
  - **`Harmonics` (`Op 118 subop 5`):** Interactive 64-bar partial magnitude graph (`0..127`, `4` SysEx chunks) with **`Sine`**, **`Saw`**, **`Square`**, and **`Fold`** presets.
  - **`Audio → WT` (`Op 118 subop 6`):** Extracts live audio into `USR1..USR4` using **`Blend`**, **`Pitch Splice`**, or **`Vocode`** mode.

### 2. `PARAM 8` Live Modulation Arcs & `JOIN` Directional Catch Arrows
- **Live Modulation Rings (`Parts.kt`, `WorkstationControls.kt`):**
  - `PARAM 8` rotary encoders (`KN1..KN4` and `K5..K8`) render real-time **outer cyan modulation arcs** (`modDelta`) showing LFO and envelope modulation excursions around the current value.
- **`JOIN` Soft-Takeover Catch Indicators (`KnobJoinCatchBadge`):**
  - When **`Takeover = JOIN`** is enabled and a knob has not yet crossed the stored patch target, an **amber `▲` / `▼` catch arc and directional badge** (`joinDir`) indicates which direction to turn to pick up the parameter cleanly.

### 3. `Display Tone` GPU Calibration, Low-Glare Chassis Themes & Unobstructed LCD
- **GPU `ColorMatrix` `Display Tone` (`FaceplateState.kt`, `SheetPages.kt`):**
  - Defaults to **`Soft Studio`** (`78%` saturation, `86%` brightness, `95%` contrast) to reduce eye strain on high-luminance tablet panels without CPU pixel copies.
  - Includes **`Soft Studio`**, **`Night Dim`** (`68%` sat / `74%` bri / `92%` contrast), **`Vivid 100%`** (`100%` / `100%`), and **`Warm Amber`** (`75%` sat / `85%` bri, warm amber gain) presets, plus manual **Saturation (`40..100%`)** and **Brightness (`50..100%`)** sliders in **Settings › Display**.
- **Low-Glare Dark Chassis Themes (`assets/tokens.json`):**
  - Adds **`Dark Slate`**, **`Warm Graphite`**, and **`Nocturne Ash`** studio-calibrated dark gray faceplate palettes.
- **Unobstructed `4:3` (`480×360`) Display (`ScreenFilm.kt`, `FaceplateState.kt`):**
  - Removes the default screen-protector film sticker overlay (`ScreenProtector` off by default) for unobstructed edge-to-edge LCD visibility and touch interaction.

### 4. `NATIVE 2C` Badge, Enlarged `4×4 RGB Pads` Spacing & `#62 FAUNA` (`62` Engines)
- **`NATIVE 2C` Status Chip (`PanelChip.NATIVE_2C`):**
  - Clearly identifies dual-core native ARM64 execution (`libfm1core_frankenlucca.so` + `fl_cpu2`) in the top status row alongside `WASM`, `FM-1 linked`, and `FM-1 in use`.
- **Enlarged `4×4 RGB Pads` Spacing (`PerformanceSurfaces.kt`):**
  - Refined `Pads4x4Geometry` inter-pad gaps (`gap`) and margin padding (`pad`) improve multi-finger drum, chord, sample, and punch-in FX ergonomics on tablet touchscreens.
- **62 Selectable Synthesis Engines (`FRANKENLUCCA_ENGINES`):**
  - Adds **`#62 FAUNA`** (*Mutable & Physical*, 10 engines in family) to `< ENG | ENGINE | ENG >` stepping and the 6-family modal picker alongside `#58 FRODHES`, `#59 BS-MONO`, `#60 GRIMM`, and `#61 VITALIS`.

## Recommended Paired Core & Companion Packs

- **FrankenLucca Unleashed `v0.90`** (`frankenlucca_unleashed-0.90.rfm1`, native `libfm1core_frankenlucca.so`, native **VST3 / CLAP / LV2** DAW plugins, and `felucca_unleashed-surge_data_pack.zip`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v0.90

## Install

1. Download **`FrankenLuccaStudio-0.9.0.apk`** and **`FrankenLuccaStudio-0.9.0.apk.sha256`** on your Android 10+ (`arm64-v8a`) tablet or phone.
2. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
3. **Samsung devices:** temporarily disable **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
4. Open **`FrankenLuccaStudio-0.9.0.apk`**, tap **Install**, and optionally import additional `.rfm1` cores via **Firmware › Add firmware file…** or **Get more firmware**.
5. Integrity verification:
   - `shasum -a 256 -c FrankenLuccaStudio-0.9.0.apk.sha256` (or `certutil -hashfile FrankenLuccaStudio-0.9.0.apk SHA256` on Windows)
   - `FrankenLuccaStudio-0.9.0.apk` SHA-256: `f0180dcb0dcd378ad8b3f7ce6b40e040415561614b9c98a038360f24c61c6ad9`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`

## Verification & Test Coverage (`0.9.0`)

- **Version Guard & Release Build (`app/build.gradle.kts`, `versions.lock.json`):**
  - `versionCode = 15`, `versionName = "0.9.0"`, paired core `felucca_unleashed = "0.90"` (`verifyVersions` + `releaseApk` -> `build/release/FrankenLuccaStudio-0.9.0.apk`).
  - `compileDebugAndroidTestKotlin` compiled cleanly for all instrumentation suites.
- **PC-First JVM Unit Test Suites (`testDebugUnitTest`: `395` tests, `0` failures, `8` skipped):**
  - `WorkstationSysExTest`, `WorkstationTelemetryTest`, `WorkstationTrackChannelTest`, `WorkstationLayoutTest`, `ModMatrixTest`, `Pads4x4RgbModesTest`, `PerformanceSurfacesTest`, `RibbonStripTest`, `DualKeybedTest`, `DisplayScaleTest`, `FaceplateTest`, `SkinTest`, `MidiControllerProfilesTest`, `LaunchkeyProfileTest`, `MidiMapTest`, `MidiSettingsTest`, `VersionGuardTest`, `FirmwareLibraryTest`, `OmxTest`, `MoveTest`, `AudioControlTest`, and `ManagerListTest`.
- **Android Instrumentation Suites (`app/src/androidTest`):**
  - `WorkstationUiTest`, `FaceplateUiTest`, `CoreTest`, `CoresTest`, `PerfTest`, `FrankenLuccaStressTest`, `AudioControlDeviceTest`, `PanelMidiTest`, `WiringTest`, `LinkTest`, `MidiDevicesTest`, `OmxScreenTest`, and `ManagerTest`.
