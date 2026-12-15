# FrankenLucca Studio `5.2.2` (`versionCode = 43`) — Patch Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.22`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.22) (`cibernakaq/FrankenLucca`)

## Patch Fixes (`5.2.2`)

- **External MIDI `+1 Octave` Boundary & `DualKeybed` Fix:**
  - Fixed `hostMidi()` in `native/rfmcore/RFMEngine.cpp` so normal external MIDI notes `0..127` route uniformly via `toFirmware()` with consistent `12 * transpose` matching (`midiNoteSent[16][128]` Note-Off & CC 120/123 panic cleanup) instead of splitting `F3..G5` through the panel `midiKeys` `song.octave` offset — eliminating sudden `+1 octave` pitch jumps when playing lower notes in polyphonic passages.
  - Stopped `LaunchedEffect(latestExtNote, ...)` in `DualKeybed.kt` (`COMPACT_TEST`) from shifting `compactOctShift` across `EV_KEY`/raw-MIDI transitions.
- **Paired `#32 P5` De-Click & Release Patch Core (`v5.22`):**
  - Updated embedded `libfm1core_frankenlucca.so` (`v5.22`, `arm64-v8a` `FELUCCA_CPU2=1`) fixing onset clicks on `#32 P5` (`P5 MARIMBA`, etc.), overly long release tails ending in a cutoff snap (`NOISE BREEZE`, `SLOW SWEEP`), and 8-track `midi_sel_on` bitmask tracking.

## Verification

- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest`):** Passed (`0` failures, `5.2.2 / code 43`).
- **Signed Release APK (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.2.2.apk` verified on physical tablet `OPD2514` (`1b0f0788`) without `DEBUGGABLE` flag and with companion Data Packs intact.
- **Paired Core Audits:** `test_p5_noclick_release` (`56/56`, `fails=0`), `test_audio_quality_master_qc --strict`, `test_all64_rms_audit`, `test_all_engines_melody_poly_audit`, `test_all69_preset_distinctness`, `test_all69_noclick_poly_seq`, and `test_multicore_voice_safety` (`0` failures).
