---
description: Thin Kotlin/Jetpack Compose Android host rules and flagship hardware UI standards for FrankenLucca Studio.
---

# FrankenLucca Studio (`RemoteFM1Android`) — Android Host Rules

## Thin Host Contract (Zero Core Duplication)
- **Kotlin/Jetpack Compose is strictly the UI & OS host** for the portable C/C++ `FrankenLucca Unleashed` core (`native/rfmcore/`).
- Kotlin handles ONLY: UI presentation, touch ergonomics, system Android audio/USB/MIDI routing, SAF Data Pack import, update prompts, and the JNI bridge.
- **Never** implement synthesis DSP, filters, envelopes, LFOs, or step/generative sequencing logic in Kotlin. Add new synth capabilities in `Felucca Unleashed` (`firmware/src/`) first.

## Flagship Hardware UI Standard
- Design every screen inspired by hardware flagships (**Waldorf Iridium MK2**, **ASM Leviasynth**, **Arturia MiniFreak**):
  - Sole `WS` workstation (`1.50×` default display scale, `DECK` button, auto-enabling `T1..T8`).
  - Unobstructed **4:3** core framebuffer area (no overlapping overlays inside the rendered core screen).
  - Floating deep-edit drawers in `DECK` mode (never flattened into cramped bottom strips).
  - Strict light & dark theme synchronization between `WS` and `DECK` with high-contrast readable typography (e.g. legible emerald/green accents on light themes).
- **Mod Wheel Non-Return Contract:** The Mod Wheel must **never** auto-return on finger release. It resets strictly on `RST`, engine change, or preset change.
- **MIDI Routing:** External MIDI notes `0..127` route uniformly through `toFirmware()` in `RFMEngine.cpp` with consistent transpose and Note-Off/CC 120/123 tracking.

## Verification & Tablet Deployment
- Iterate visually with `compose-preview` and inspect live screens with `android-device-hub` before full APK builds.
- Whenever Studio UI or host controls change, run unit tests (`.\gradlew.bat testDebugUnitTest`) and maintain/run `UiControlsExhaustiveTest` (including Mod Wheel non-return).
- **Release-only tablet policy:** Before building a Release APK to manually test a new milestone on `OPD2514`, always bump local version labels (`versions.lock.json`, core `FELUCCA_VERSION`/`about_meta.h`, and `app/build.gradle.kts` `versionName`/`versionCode`) so the running app clearly reflects the new milestone. After any `connectedDebugAndroidTest` run on `OPD2514` (`1b0f0788`), uninstall `org.frankenlucca.studio.test` and any debug APK, install the signed Release APK (`.\gradlew.bat releaseApk`), verify `dumpsys package org.frankenlucca.studio` has **no** `DEBUGGABLE` flag, and keep `States/` and `RemoteFM1/` intact.
