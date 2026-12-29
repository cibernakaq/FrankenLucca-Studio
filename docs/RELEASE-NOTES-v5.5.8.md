# FrankenLucca Studio `5.5.8` (`versionCode = 79`) — Release Notes

**Paired Core:** FrankenLucca Unleashed `v5.54`

## Highlights

- **Paired Stabilization & Polish Core (`v5.54`):**
  - Embeds the updated `v5.54` native `arm64-v8a` core with Wave 1 UB/warning cleanup, Wave 2 clarity & near-duplicate preset polish, Wave 3 & 4 exhaustive FX/`SSS`/`.f12`/SEQ QA coverage, and Wave 5 CPU optimizations in `TAPE-TRON`, `CHEBYSHEV`, `PULSAR`, and `ITER-MOD`.
- **CI & Code Hygiene:**
  - Fixes `.github/workflows/sync-about.yml` (removes stale `85 engines`/`.rfm1 Wasm` template text, switches to `factory_catalog.json`, and guards `gh repo edit` behind `secrets.REPO_ADMIN_TOKEN` so pushes no longer fail with `HTTP 403`).
  - Resolves Kotlin compiler warnings in `AppUi.kt` (`@Suppress("DEPRECATION")` on legacy `s(k)`) and `Fm1Pages.kt` (removed redundant `else` branch).
  - Removes 4 obsolete `TODO(wire)` comments in `ui/sheet/SheetModels.kt`.

## Verification

- Desktop-only verification (`OPD2514` untouched): `check_versions.py --target all`, `audit_static_invariants.py`, Android `testDebugUnitTest`, and signed Release APK (`FrankenLuccaStudio-5.5.8.apk`).
