---
description: Thin Kotlin/Jetpack Compose Android host rules and flagship hardware UI standards for FrankenLucca Studio.
---

# FrankenLucca Studio (`RemoteFM1Android`) — Android Host Rules

## Thin Host Contract (Zero Core Duplication)
- **Kotlin/Jetpack Compose is strictly the UI & OS host** for the portable C/C++ `FrankenLucca Unleashed` core (`native/rfmcore/`).
- Kotlin handles ONLY: UI presentation, touch ergonomics, system Android audio/USB/MIDI routing, SAF Data Pack import, update prompts, and the JNI bridge.
- **Never** implement synthesis DSP, filters, envelopes, LFOs, or step/generative sequencing logic in Kotlin. Add new synth capabilities in `Felucca Unleashed` (`firmware/src/`) first.
- **Plan Completeness Gate:** Always audit and verify that every item in an approved plan is implemented completely end-to-end (Core C + JNI + UI + QA + docs) before concluding; never leave silent stubs or unwired plumbing, and explicitly report any real technical blocker.
- **End-to-End DSP & UX Wiring Verification Gate:** Always verify that every new DSP and UX change is genuinely implemented end-to-end and properly connected to existing components (real audio/DSP path, live `ED_CRV` dispatch through `ed_crv_handle()`, Core `800×600` LCD, `.f12` persistence, Android Studio UI, DAW/Wasm parity, and automated QA tests — zero silent opcode drops, zero placebo UI toggles, zero hardcoded dummy inputs, and zero orphaned structs).
- **Documentation & Tutorials Gate (Ask on Significant Changes):** Whenever significant changes are implemented in the project (new engines, FX, sequencers, workflows, UI surfaces, storage/MIDI architecture, or major refactors), **always explicitly ask the user**: (1) whether to perform a deep documentation update (`MANUAL.md`, `WORKSTATION-MANUAL.md`, `README.md`, `site/index.html`, references), and (2) whether to create new tutorials and/or structured zero-to-expert guides as needed.
- **Academic Mathematical Verification Rule (Core Engines):** Whenever a task adds a new synthesis engine or revises an existing core model in `Felucca Unleashed`, verify upfront against authoritative peer-reviewed academic sources (IEEE, DAFx, JASA, CMJ, AES) the mathematical model, governing equations, exact equation-to-code correspondence, and published improvements/critiques before coding (preventing erroneous AI-generated equations from persisting across iterations). Record primary references, critiques, and deliberate deviations in `docs/ENGINE_ACADEMIC_REFERENCES.md`.

## Target Hardware & NPU Policy
- **Recommended Target Tier:** Mid-to-high-end Android tablets (**Snapdragon / MediaTek**) equipped with an **NPU coprocessor** (Qualcomm Hexagon HTP / MediaTek NeuroPilot APU).
- **Graceful Degradation Contract:** On devices lacking an NPU (or lacking CPU headroom for NPU-backed features), **auto-disable NPU-dependent features cleanly** with an explicit UI status badge (`"NPU REQUIRED — OFF"`), never causing xruns or crashes.
- **Hybrid NPU + NEON Architecture:** Run frame-rate inference on NPU (`LiteRT QNN / MediaTek APU`, `< 2 ms`) and feed lock-free seqlock tensors into the portable C11 + ARM64 NEON audio-rate DSP core.

## Flagship Hardware UI Standard
- Design every screen inspired by hardware flagships (**Waldorf Iridium MK2**, **ASM Leviasynth**, **Arturia MiniFreak**):
  - Sole `WS` workstation (`1.50×` default display scale, `DECK` button, auto-enabling `T1..T8`).
  - Unobstructed **4:3** core framebuffer area (no overlapping overlays inside the rendered core screen).
  - Floating deep-edit drawers in `DECK` mode (never flattened into cramped bottom strips).
  - Strict light & dark theme synchronization between `WS` and `DECK` with high-contrast readable typography (e.g. legible emerald/green accents on light themes).
- **Mod Wheel Non-Return Contract:** The Mod Wheel must **never** auto-return on finger release. It resets strictly on `RST`, engine change, or preset change.
- **MIDI Routing:** External MIDI notes `0..127` route uniformly through `toFirmware()` in `RFMEngine.cpp` with consistent transpose and Note-Off/CC 120/123 tracking.

## Zero-Token Bug-Hunting Protocol (`--profile audit` First)
Before spending tokens diagnosing bugs or building APKs, run deterministic local verification in order:
1. From `Felucca Unleashed/`: `python tools/audit_static_invariants.py` (`<0.3 s`, checks `packs/factory_catalog.json` mirror parity, zero stray `assets/factory_catalog.json`, `P_*` Kotlin↔C parity, `UL_TRIM_OFF/CNT`, and QA counts) and `python tools/run_qa.py --profile audit`.
2. For core DSP/preset changes: enforce **ITU-R BS.1770-4 Dual-Regime Loudness Gate** (`master_qc --strict`: sustained `[-17.5..-14.0]`, transient 400 ms `M_max` `[-17.0..-13.0]`, engine mean `±1.5 dB` of `-15.8 LUFS`, `sat%=0%`), **Objective Diversity Gate** (`--profile diversity`, 20-dim MFCC+spectral matrix → `build/preset_diversity_latest.csv`), **Before/After Polish Diff** (`tools/diff_engine_audio_qa.py`), and keep `docs/ENGINE_ACADEMIC_REFERENCES.md` updated.
3. From `RemoteFM1Android/`: `.\gradlew.bat testDebugUnitTest --no-daemon` (catches stale asset/count/SysEx mismatches before device tests).
4. On `OPD2514` (`1b0f0788`): `run_tablet_qa.ps1 -Serial 1b0f0788 -Tier smoke` (auto-restores signed Release APK with zero `.test` packages and no `DEBUGGABLE` flag).

## Verification & Tablet Deployment
- Iterate visually with `compose-preview` and inspect live screens with `android-device-hub` before full APK builds.
- Whenever Studio UI or host controls change, run unit tests (`.\gradlew.bat testDebugUnitTest`) and maintain/run `UiControlsExhaustiveTest` (including Mod Wheel non-return).
- **Release-only tablet policy:** Before building a Release APK to manually test a new milestone on `OPD2514`, always bump local version labels (`versions.lock.json`, core `FELUCCA_VERSION`/`about_meta.h`, and `app/build.gradle.kts` `versionName`/`versionCode`) so the running app clearly reflects the new milestone. After any `connectedDebugAndroidTest` run on `OPD2514` (`1b0f0788`), uninstall `org.frankenlucca.studio.test` and any debug APK, install the signed Release APK (`.\gradlew.bat releaseApk`), verify `dumpsys package org.frankenlucca.studio` has **no** `DEBUGGABLE` flag, and keep `States/` and `RemoteFM1/` intact.
