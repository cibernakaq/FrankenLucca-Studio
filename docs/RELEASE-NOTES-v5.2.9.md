# FrankenLucca Studio `5.2.9` (`versionCode = 50`) — Patch Release Notes

**Paired Core:** [`FrankenLucca-Unleashed v5.29`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.29) (`cibernakaq/FrankenLucca`)

## Patch Fixes (`5.2.9`)

- **`DualKeybed` Scale-Guide Pips Visibility Fix & High-Contrast Polish (`DualKeybed.kt`):**
  - Fixed a real bug where idle `LedLevel.DIM` backlight caused `activeStrength > 0f` on every white key in `COMPACT_TEST`, completely skipping the `else` branch containing the scale-guide pips on `TEST · F3–G5`.
  - Moved scale-guide pip rendering outside the `if/else` branch (`!down && inMajorScale`), positioned them cleanly in the open lower ivory band between sharp keys and `F3/C4/F4/C5/F5` labels, added a larger haloed emerald root dot on `C` plus a subtle dark backing ring for crisp contrast in both **dark (`Stellar Freak`)** and **light (`Cream`)** themes, and removed the dead overpainted circle in `drawSharpSynthKey`.
- **Paired `v5.29` Core (`libfm1core_frankenlucca.so`):**
  - Bundles the `IT_OTT3B` (FX #53) headroom normalization (`ott_ref = 2.2f`) and dynamic square-root auto-makeup gain (`rms 0.2503 → 0.2176`, `pk = 0.6552`, `0` NaN/clip).

## Verification

- **Android JVM Suite (`.\gradlew.bat testDebugUnitTest`):** Passed (`476/476`, `0` failures, `5.2.9 / code 50`; updated `WorkstationSysExTest` version assertion).
- **Signed Release APK (`.\gradlew.bat releaseApk`):** `FrankenLuccaStudio-5.2.9.apk` verified Release-only on physical tablet `OPD2514` (`1b0f0788`) with **no** `DEBUGGABLE` flag, **no** `.test` package, and `States/` + `RemoteFM1/` intact.
- **Visual Confirmation on `OPD2514`:** Verified crisp, unclipped scale pips and haloed root `C4`/`C5` dots in both dark (`Stellar Freak`) and light (`Cream`) themes.
