# FrankenLucca Studio 0.6.0

Standalone Workstation release designed alongside **FrankenLucca Unleashed v0.60**, moving the host to independent **`org.frankenlucca.studio`** branding and minimalist dual-project iconography while adding a true `4:3` (`480×360`) boot-time display, a dedicated 8-knob parameter deck directly under the LCD (`KN1..KN4` + `K5..K8` via `ED_CRV 112`) with always-visible navigation knobs, a 56-engine switcher and flagship performance strip, sculpted synthesizer keys with 5 independent `KeybedTheme`s, and full `frankenlucca_unleashed-0.60.rfm1` stress verification.

## What's New in 0.6.0

- **Minimalist Dual-Project Icons & Standalone Branding (`org.frankenlucca.studio`, `app/build.gradle.kts`, `mipmap-*`):**
  - Rebranded from *RemoteFM1* to **FrankenLucca Studio** (`app_name = "FrankenLucca Studio"`) with an independent **`applicationId = "org.frankenlucca.studio"`** and release artifact **`FrankenLuccaStudio-0.6.0.apk`** (`versionCode = 12`, `versionName = "0.6.0"`).
  - Added minimalist dual-project launcher iconography (`docs/assets/frankenlucca-studio-icon.svg` and `mipmap-*` adaptive foreground/background/monochrome icons).
- **True `4:3` (`480×360`) `1.50×` Screen from Initial Boot (`FaceplateLayout`, `Faceplate`, `Parts`):**
  - Fixed empty-state square aspect (`resolveWorkstationSourceDims`, `workstationDisplayRect`, `DisplayView`) so the LCD initializes at true `4:3` (`480×360`) and `1.50×` default scale before the first firmware frame arrives, scaling cleanly across `1×..2×` on tablet and phone viewports without control overlaps.
- **Dedicated 8 Parameter Knobs Under LCD + Always-Visible Nav Knobs (`WorkstationParamDeck`, `WorkstationNavKnobDeck`):**
  - **`WorkstationParamDeck` (`PARAM 8` / `MACROS 1–8`):** Renders 8 simultaneous rotary knobs directly below the LCD — **`KN1..KN4`** (Row 1) plus **`K5..K8`** (Row 2 via `ED_CRV 112` / `WorkstationSysEx.knobRow2`) — switching cleanly with **`MACROS 1–8`** (`TIMB`, `ENV`, `FILT`, `CHAR`, `MOTN`, `SPAC`, `DRIV`, `PTCH` → MIDI `CC 56..63`).
  - **`WorkstationNavKnobDeck` & `WorkstationQuickNavBar`:** Keeps **`MASTER`**, **`SELECT`**, **`PRESETS`**, and **`ALGORITHM`** dedicated and always accessible alongside quick `SEL` / `VAL` / `MST %` pills.
- **Quick 56-Engine Switcher & Flagship Controls (`WorkstationControls`, `FaceplateState`):**
  - **`WorkstationEngineSwitcher` & `WorkstationEnginePickerOverlay`:** Direct `< ENG | ENGINE | ENG >` stepping plus a 6-family **56-engine** modal picker (`Analog & Bass`, `FM, PD & Organ`, `Wavetable, Hybrid & Ensemble`, `Mutable & Physical`, `Sample, Granular & Vocal`, `Drums & Percussion`).
  - **Direct Performance & Transport Controls:** 1-tap **`T1..T4`** part select buttons (`WorkstationPartStrip`), **`ARP LATCH`** (`LATCH`), **`TAP TEMPO`** (`TAP`), **`MUTATE`** / **`UNDO`** (`WorkstationPerformanceStrip`), **`HELP`** (`[GLO + EDIT]`), **`PLAY`** / **`REC`**, and **`PANIC`** (`CC 123` All Notes Off across channels 1–16).
- **Sculpted Synthesizer Keys & 5 Independent `KeybedTheme`s (`DualKeybed`, `KeybedSettings`):**
  - Sculpted physical-inspired synthesizer key rendering with recessed rail, bevel highlights, lip depth, and active glow across both **`Compact Test`** (`COMPACT_TEST`, default) and **`2-Row 8-Oct`** (`DUAL_ROW_8OCT`, `C0..C8` zoom `8–28` naturals/row).
  - Five independent **`KeybedTheme`** presets: **`Classic Ivory`** *(default)*, **`Match Chassis`**, **`Dark Obsidian`**, **`Warm Amber`**, and **`High Contrast`**.
- **Zero Legacy Built-in / External Fixtures & PC-First + Android CLI Testing:**
  - Verified **`0` bundled native `.so` cores** inside the APK (`RfmEngine.scan` reports `0` built-in cores; all synthesis runs via `.rfm1` WebAssembly).
  - Migrated `androidTest` 100% from legacy `amb-1.3.rfm1` fixtures to **`frankenlucca_unleashed-0.60.rfm1`** (`FirmwareTestFiles`).
  - Validated with a PC-first Gradle JVM gate, **`Android CLI`** (`android.exe`), and real-device Oboe stress testing on OnePlus Pad `OPD2514`.

## Upgrade & Side-by-Side Coexistence (`org.frankenlucca.studio`)

- **Coexists Safely with Upstream `Quixotic7/RemoteFM1Android`:** Starting in `0.6.0`, FrankenLucca Studio uses **`applicationId = "org.frankenlucca.studio"`** instead of upstream's `com.quixotic7.remotefm1`. You can keep upstream `RemoteFM1` and `FrankenLucca Studio` installed side-by-side on the same Android phone or tablet without package collisions, certificate conflicts, or affecting the upstream developer.
- **Migrating from `0.5.0` (`cibernakaq` builds):** Because `0.5.0` still shared `com.quixotic7.remotefm1`, installing `0.6.0` creates a separate `org.frankenlucca.studio` app entry. Back up your `/data/` folder and states in `0.5.0` (**Settings › Your data › Back up everything**) before importing them into `FrankenLucca Studio 0.6.0`, then import `frankenlucca_unleashed-0.60.rfm1` in **Firmware**.

## Install

1. Download **`FrankenLuccaStudio-0.6.0.apk`** (and optionally `FrankenLuccaStudio-0.6.0.apk.sha256`) on your Android 10+ (`arm64-v8a`) phone or tablet.
2. Verify the APK SHA-256 checksum (optional):
   - Expected APK SHA-256: `2c6ac818c7aed2f13ce01399b038ca40ed227565fd1a6bf69a9a6308b8210136`
   - Expected release certificate SHA-256: `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`
3. Allow your browser or file manager to install unknown apps if prompted (**Settings › Apps › Special app access › Install unknown apps**).
4. **Samsung devices:** temporarily disable **Auto Blocker** while installing (**Settings › Security and privacy › Auto Blocker**), then turn it back on.
5. Open **`FrankenLuccaStudio-0.6.0.apk`**, tap **Install**, and import **`frankenlucca_unleashed-0.60.rfm1`** via **Firmware › Add firmware file…** or **Get more firmware**.

## Recommended Paired Core

- **FrankenLucca Unleashed `v0.60`** (`frankenlucca_unleashed-0.60.rfm1`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v0.60

## Verification Summary (`v0.6.0` + `FrankenLucca Unleashed v0.60`)

- **PC-First JVM Gate (`.\gradlew.bat verifyVersions testDebugUnitTest --no-daemon`):** **`350` JVM unit tests (`0` failures)** including `VersionGuardTest`, `DisplayScaleTest`, `ThemeTest`, `WorkstationLayoutTest`, `DualKeybedTest`, `KeybedSettings` / `KeybedTheme` coverage, `LaunchkeyProfileTest`, `FirmwareLibraryTest`, `MidiMapTest`, `MidiSettingsTest`, `OmxTest`, and `ManagerListTest`.
- **Android CLI (`android.exe`) & Real-Device `OPD2514` (`Android 17`) Instrumentation:**
  - **`CoreTest`:** **`6.267×`** offline real-time render speed on `frankenlucca_unleashed-0.60.rfm1` (`0` bundled native `.so` cores verified).
  - **`PerfTest` (`guard=1`, `seconds=12`):** **`4.147×`** offline real-time speed, **`0` xruns**.
  - **`FrankenLuccaStressTest`:** **`0` underruns** across **`3,921` Oboe callbacks / `531,360` frames** under simultaneous SysEx control sweeps, multi-note chords, and rapid sequences on **`FM6 PAD`**, **`VA PRO`**, **`SURGE`**, and **`HYPER8`**.
