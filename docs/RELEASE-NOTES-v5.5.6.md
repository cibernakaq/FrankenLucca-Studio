# FrankenLucca Studio `5.5.6` (`versionCode = 77`) — Release Notes

**Paired Core:** FrankenLucca Unleashed `v5.53` (unchanged)

## Highlights

- **Pure-INT8 NPU Probe (`probe_int8.tflite`, `1,248` bytes):**
  - Extends `tools/forge_packs/tflite_fb_builder.py` with official TFLite `schema_v3.fbs` `INT8`/`INT32` quantization support (`QuantizationParameters`, `FULLY_CONNECTED` v4, 8-byte aligned `int64` `zero_point`, and 16-byte aligned constant weight/bias buffers) while keeping float32 `P4`/`P5`/`P6` packs untouched.
  - Embeds a strictly static, symmetric pure-INT8 identity graph (`app/src/main/assets/forge/probe_int8.tflite`, `scale = 1/64`, `bias_scale = 1/4096`, `zero_point = 0`, diagonal weights `64`) to cleanly separate FP32 rejection from QNN/HTP compiler or skel version mismatches on Qualcomm Snapdragon / MediaTek NPU devices.
- **Dual `INT8` + `FP32` `PROBE SILICON` & Native Logcat Capture (`NpuForgeRunner.kt`, `NpuForgeDeckCard.kt`):**
  - Adds INT8 buffer fallback (`writeInt8` / `readInt8`) inside `LiteRtModelHandle.runMultiTensor()`.
  - Adds `captureOwnLiteRtLogcat(8)` capturing the app's own recent LiteRT/QNN/HTP/Hexagon/CDSP logcat lines (safe timeout, zero extra permissions).
  - Updates `PROBE SILICON` to run **`probe_int8.tflite`** first, append a compact **`FP32:`** comparison summary (`microflow_oneshot_v2.tflite` or `probe_identity.tflite`), and display/copy **`NativeLog:`** lines in **`COPY REPORT`**.

## Verification

- FlatBuffer layout & alignment check passed on `probe_int8.tflite` (`1,248 B`, `TFL3`, `OC[0] ver=4`, `weights @ 976`, `bias @ 880`, all `int64` zero points 8-byte aligned).
- Desktop-only verification (`OPD2514` untouched): `check_versions.py --target all`, `audit_static_invariants.py`, Android `testDebugUnitTest` (incl. `embeddedInt8ProbeAssetHasValidTfl3Header` & `clipboardReportIncludesFp32SummaryAndNativeLogLines`), and signed Release APK (`FrankenLuccaStudio-5.5.6.apk`).
