# FrankenLucca Studio `5.5.10` (`versionCode = 81`) — Sequencer Deck Wiring & Parity Polish

**Release Date:** December 29, 2026  
**Embedded Core:** **FrankenLucca Unleashed `v5.56`** (`libfm1core_frankenlucca.so`, `arm64-v8a`, `NATIVE MC`, `float32`)

## Highlights
- **True 1024-Step Motion Lanes (`PG 1..64`):** `MotionLanesDeckCard` now passes `baseStep = pageIdx * 16` into `encodeV527MotionLaneWrite` / `encodeV527MotionLaneClear` so drawing or clearing on pages `2..64` edits only the visible 16-step slice instead of overwriting page `1`.
- **Non-Clobbering `op 94 sub 55` Controls:** Added `WorkstationSysEx.seqProV555CfgRaw` using `0x7F` sentinels and full 8-track `midiOutMask` bit 7 so toggling `SLEW ON` in `MotionLanesDeckCard` never resets Aksak/FS2002/MIDI Out in `SeqStudioWorkspace` (and vice versa).
- **New `V555SequencerUiParityTest` JVM Suite:** Verifies `TesseraDeckCard` (`op 94 sub 56`), `StepPLockOverlay` (`17` Elektron conditions + `Gate Ovr`), `SeqStudioWorkspace` (`Aksak`, `FS2002`, `Canon Drift`, `Metric Mod`, `0x7F` non-clobbering, 8-track `midiOutMask`), and `MotionLanesDeckCard` (`PG 1..64` pagination).
- **Paired Core `v5.56`:** Includes green strict BS.1770-4 loudness (`POLY-600 #158` trimmed), `0` near-duplicate presets across all `73/73` engines (`#10 DRUM` re-kitted), and `SGEN_SIEVES` ordered $\mathbb{Z}$ traversal.

## Verification (Desktop-Only)
- All Android JVM unit tests (`testDebugUnitTest`) passed with zero Kotlin warnings.
- Signed Release APK built cleanly (`build/release/FrankenLuccaStudio-5.5.10.apk`).
