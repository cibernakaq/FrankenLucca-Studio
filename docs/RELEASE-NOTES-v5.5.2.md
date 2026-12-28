# FrankenLucca Studio `5.5.2` (`versionCode = 73`) — Release Notes

**Release Date:** 2026-12-28
**Paired Core:** [FrankenLucca Unleashed `v5.51`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.51)

## Highlights
- **Full `62`-Insert FX Support (`#60 DISPR` & `#61 DYNEQ`):**
  - Widened `WorkstationSysEx.fxRackSetIns()` (`FaceplateState.kt`) from `0..59` to `0..61` so `#60 IT_DISPR` (Cascaded Allpass Phase Disperser) and `#61 IT_DYNEQ` (Zero-Latency 8-Band SIMD Dynamic EQ / Resonance Suppressor) route cleanly across all 3 insert slots.
  - Updated `DeckFxBusTab.kt` (`FxV530RackCard` & `FxRoutingV536Card`) with dedicated `#60 DISPR` (`FREQ / PNCH / STAG`) and `#61 DYNEQ` (`DPTH / FREQ / SHRP`) buttons, parameter labels, and `INS #` selector range `0..61`.
- **Upgraded Paired Core (`v5.51`):** Embeds the ITU-R BS.1770-4 Annex 2 49-tap 4× polyphase FIR True-Peak Master Limiter (`ul_ebur128.h`), `#60 IT_DISPR`, `#61 IT_DYNEQ`, and surgical `BEADS`/`QUANTUM`/`TEXTURA`/`PIANO-PM` headroom trims (`master_qc --strict` `hot_pre=0` across Linux & Windows).
- **Updated Official AI Pack Pin:** Updated `ForgeOfficialPackDownloader.kt` pinned release fallback URL to `v5.51`.
- **Unit Test Coverage:** Added assertions in `FxEnvLfoArpProtocolParityTest.kt` verifying exact SysEx IDs `60` and `61`.

## Direct Download
- **`FrankenLuccaStudio-5.5.2.apk`** (`org.frankenlucca.studio`, `arm64-v8a`, signed Release build).
- **Verification Status:** Built and verified 100% on desktop (`testDebugUnitTest` + `releaseApk`); physical `OPD2514` tablet testing remains temporarily paused while in Remote Desktop-Only Mode.
