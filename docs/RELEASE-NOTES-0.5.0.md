# RemoteFM1 for Android 0.5.0

Emulator Workstation release designed alongside **Felucca Unleashed v0.50**, moving RemoteFM1Android to a pure **Emulator-Only / Zero Built-in Firmwares** architecture with desktop-inspired synthesizer ergonomics, dynamic display scaling, high-contrast workstation themes, and Plug & Play Novation Launchkey 49 MK4 support.

## What's New in 0.5.0
- **Emulator-Only / Zero Built-in Firmwares (`AppModel`, `SheetPages`, `app/build.gradle.kts`):**
  - Removed all 6 bundled C++ `.so` cores (`buildCores` removed, `FirmwareCenter` initialized with `emptyList()`), shrinking the host to a clean dynamic `.rfm1` WebAssembly workstation.
  - Launches directly in **Emulator** mode (`Source.TABLET`) with no `Sound source` switcher or `Built in` tile section clutter; prompts users to import `.rfm1` firmwares (such as `Felucca Unleashed`) in **Firmware**.
- **Workstation Desktop Ergonomics (`WorkstationControls`, `FaceplateLayout`):**
  - **8 Simultaneous Rotary Knobs (`WorkstationKnobDeck`):** Instant switching via `WorkstationBankPill` between **`PANEL 8`** (`Master`, `Select`, `Presets`, `Algo`, `KN1..KN4`) and **`MACROS 1–8`** (`TIMB`, `ENV`, `FILT`, `CHAR`, `MOTN`, `SPAC`, `DRIV`, `PTCH` → MIDI CC 56–63), plus a persistent **`SEL` / `VAL` / `MST %`** quick-navigation bar (`WorkstationQuickNavBar`).
  - **Direct Console Strip & 1-Tap Actions:** Direct buttons (`EDIT`, `ENV`, `LFO`, `FX`, `ARP`, `SEQ`, `SEL`, `SAVE`, `GLO`, `HOME`, `PLAY`, `REC`) paired with dedicated **`HELP`** (`[GLO + EDIT]` chord) and **`PANIC`** (releases screen holds and sends MIDI CC 123 All Notes Off on channels 1–16).
- **Pitch Bend & Modulation Wheels (`PitchModWheels`):**
  - Dedicated left-side wheel bay (`WorkstationWheelBay`) with a spring-return 14-bit **Pitch Bend** wheel (`0x2000` center) and a latched **Modulation** wheel (`CC 1`, `0..127`).
- **Dual-Mode Keybed (`DualKeybed`, `KeybedSettings`) `<= 40%` Viewport Budget:**
  - **`Compact Test` (`COMPACT_TEST`, default):** Slim audition strip (`<= 25%` visual key height) tailored for external MIDI keyboard setups, with octave shift and note-hold toggle.
  - **`2-Row 8-Oct` (`DUAL_ROW_8OCT`):** Two stacked keyboard rows spanning **C0–C8** with range overview strip and adjustable horizontal zoom (**8–28 naturals/row** via **Settings › Keys** or the keybed bar).
- **Display Scale Settings (`DisplayScale`, `ScreenFilm`, `SheetPages`):**
  - Configurable **Settings › Display › Screen scale (480×360)** across **`1×`**, **`1.25×`**, **`1.50×`** *(default)*, **`1.75×`**, and **`2×`** (`rfm1.displayScale`), proportionally clamped inside the center display bay.
  - Double-tapping the display no longer toggles expanded mode, keeping `touch1` canvas gestures predictable.
- **Workstation Themes (`tokens.json`, `Theme`):**
  - Added **`Studio Gray`**, **`High Contrast Dark`**, and **`High Contrast Light`** presets alongside `Tangerine`, `Midnight`, `Mint`, `Lilac`, and `Cream`.
- **Novation Launchkey 49 MK4 Plug & Play (`LaunchkeyProfile`, `AppMidi`):**
  - Auto-maps Launchkey MK4 encoders **CC 21–28 → CC 56–63** (`TIMB..PTCH`), Transport **CC 115/116/117 → `PLAY`/`REC`**, and Scene/Arp Snapshots **CC 104–107 → CC 90** (`slots 0..3`), while leaving MIDI Learn and explicit mappings in full control.
- **Monotonic Version Guard (`versions.lock.json`, `gradle/verifyVersions.gradle.kts`):**
  - Enforces `versionCode >= min_expected_code` and `versionName >= min_expected_name` on every Gradle build via `verifyVersions`.

## Install
1. Download `RemoteFM1-0.5.0.apk` on your Android phone or tablet (Android 10+ on `arm64-v8a`).
2. Allow your browser or file manager to install unknown apps if prompted.
3. Samsung devices: temporarily disable **Auto Blocker** while installing.
4. Installs over earlier `cibernakaq` releases (`v0.3.x`–`v0.4.x`), preserving saved states, `/data/` cores, and settings (signed with certificate SHA-256 `60ee8f057c44037b88963bcc4a63fae24508857f48e60d57e2e86504c8981c58`).
5. Import your `.rfm1` firmware in **Firmware › Add firmware file…** or **Get more firmware**.

## Recommended Paired Core
- **Felucca Unleashed `v0.50`** (`felucca_unleashed-0.50.rfm1`): https://github.com/cibernakaq/Felucca-Unleashed/releases/tag/v0.50

## Verification Summary (`v0.5.0` + `Felucca Unleashed v0.50`)
- **`.\gradlew.bat verifyVersions testDebugUnitTest releaseApk`:** `338` unit tests (`330` passed, `0` failed, `8` skipped for optional external fixtures); signed `RemoteFM1-0.5.0.apk`.
- **`.\gradlew.bat connectedDebugAndroidTest` on OnePlus Pad `OPD2514` (`Android 17`):** `133` tests (`0` failures, `0` errors, `12` skipped built-in/physical-FM1/simulator suites).
- **`PerfTest` (`guard=1`, `seconds=12`) with `felucca_unleashed-0.50.rfm1` on `OPD2514`:** **`6.498×` offline real-time** (`1319 µs` avg / `3686 µs` max per render block), **`0` underruns**, **`0` xruns**.
- **Live Release APK Visual Check (`OPD2514`):** verified Workstation `8`-knob deck, `1.50×` default `480×360` scale, `Settings` (`1×..2×` + `Compact Test` / `2-Row 8-Oct` toggle), `SAVE > PRESETS` `13`-row layout, and `ARP PRO` / `ARP SEQ` / `ARP TAP` pages.
