# FrankenLucca Studio `5.5.9` (`versionCode = 80`) — Release Notes

**Paired Core:** [FrankenLucca Unleashed `v5.55`](https://github.com/cibernakaq/FrankenLucca/releases/tag/v5.55)  
**APK:** `FrankenLuccaStudio-5.5.9.apk` (signed Release, `arm64-v8a`)

---

## Highlights

- **Unified `SEQ STUDIO` Upgrades:** Non-destructive melodic step toggling (preserves pitch) & non-destructive 8-lane drum bit toggling (preserves the other 7 lanes), 4 Canon heads with all `10` speeds (`1/4×..φ`) + Reich drift knob, free `M:N` polyrhythm (`1..16`), **Friberg–Sundström (2002)** adaptive swing toggle, **Aksak** additive meter picker (`2+2+3`, `3+2+2`, `2+3+2`, `2223`, `3222`, `3+3+2`, `22322`), **MIDI Clock Out** & **Track MIDI Note Out** toggles, and **Metric Modulation** (`3:2`, `2:3`, `4:3`, `3:4`).
- **`StepPLockOverlay` `1024`-Step & `17` Elektron Conditions:** Full `0..1023` step indexing (routing `>= 64` via `STEP10_SET`), all `17` conditions (`1:2..4:4`, `FILL`, `!FL`, `PRE`, `!PRE`, `1ST`, `!1ST`, `NEI`, `!NEI`), and per-step **Gate Override** (`TRK`, `1..126%`, `TIE`).
- **`MotionLanesDeckCard` `64` Pages + `SLEW`:** Added `PG 1..64` pager (`0..1023` steps) and live `SLEW ON`/`STEP` toggle wired to `ul_mlane_cfg.smooth`.
- **`GenLabInteractiveCard` (`31` Engines):** Expanded from `18` to **`31` engines (`0..30`)** with family filter pills (`ALL 31`, `CLASSIC`, `THEORY`, `ACADEMIC`, `FRONTIER`) and an interactive **`6×6` `MAP-Elites` `(Density × Syncopation)` touch grid**. Removed duplicated Kotlin Conway/fitness simulation in favor of pure Core C11 SysEx triggers.
- **New `TesseraDeckCard` (`DECK → TESSERA`):** Flagship card for all `13` Tessera live generators + `15`-style Long-Form Piece generator + `COMMIT → STEPS` (`ED_CRV op 94 sub 56`).
- **`AI SEQ` & `P7` Symbolic Groove Downloader:** Fixed `PREVIEW` to audition the actual previewed buffer instead of overwriting with `aiSeqGenerateC11`, added 1-tap **`DL P7`** GitHub downloader (`frankenlucca-ai_pack-p7_symbolic_groove.zip`) in both `AI SEQ` and `Studio Forge`, added **`PUSH CORE`** seqlock push (`op 94 sub 35`), and removed Hexagon NPU from `SymbolicGrooveBridge` candidates (strictly **LiteRT 2.4.1 GPU Adreno/Mali + XNNPACK CPU**; Hexagon NPU deferred pending licensing).
- **`FlAutoDeckCard`:** Default `paramId` updated to dynamic `CUT (250)` with inline `CUT (250) / RES (251) / DRV (252)` picker.
