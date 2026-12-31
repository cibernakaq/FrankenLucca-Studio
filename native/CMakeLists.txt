# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 RemoteFM1 contributors
# The app's native library, librfmcore.so (built by the app's Gradle build through externalNativeBuild):
#   - libremotefm1 (vendor/RemoteFM1 host/src, portable C99, compiled in place) and fm1remote's test pattern
#   - the engine and the FM-1 link copied from RemoteFM1IOS (rfmcore/: RFMEngine, the device clock, the core loader,
#     the MIDI map, RemoteLink, RFMCore) and the link's Android MIDI back end (rfmcore/android: AMidi)
#   - FM1VST's engine/resampler.h and core-api/fm1core.h, in place
#   - the Oboe output (rfmcore/RFMOboe.cpp; Oboe from its prefab package) and the JNI faces (rfmcore/rfm_jni.cpp: the
#     engine; rfmcore/rfm_link_jni.cpp: the link, the MIDI device list, a standalone fake unit)
# The cores are not built here: scripts/build_cores_android.sh makes them (libfm1core_<id>.so, jniLibs).
cmake_minimum_required(VERSION 3.22)
project(rfmcore LANGUAGES C CXX)

set(CMAKE_C_STANDARD 99)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

get_filename_component(RFM_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/.. ABSOLUTE)
set(RFM ${RFM_ROOT}/vendor/RemoteFM1)
set(FM1VST ${RFM_ROOT}/vendor/FM1VST)

add_library(remotefm1 STATIC
    ${RFM}/host/src/codec.c ${RFM}/host/src/screen.c ${RFM}/host/src/tiles_ref.c ${RFM}/host/src/panel.c
    ${RFM}/host/src/session.c ${RFM}/host/src/fake.c ${RFM}/host/src/audio.c)
target_include_directories(remotefm1 PUBLIC ${RFM}/host/include ${RFM}/proto PRIVATE ${RFM}/firmware/src)
target_compile_options(remotefm1 PRIVATE -Wall -Wextra -Wno-unused-parameter)

find_package(oboe REQUIRED CONFIG)

set(R ${CMAKE_CURRENT_SOURCE_DIR}/rfmcore)
add_library(rfmcore SHARED
    ${R}/RFMEngine.cpp ${R}/RFMDevice.cpp ${R}/RFMNativeCore.cpp ${R}/RFMSlots.cpp ${R}/RFMRealtime.cpp
    ${R}/RFMMidiMap.cpp ${R}/RFMEchoCore.cpp ${R}/RemoteLink.cpp ${R}/RFMCore.cpp ${R}/android/rfm_android.cpp
    ${RFM}/host/tools/fm1remote/patterns.cpp ${R}/RFMOboe.cpp ${R}/rfm_jni.cpp ${R}/rfm_link_jni.cpp)
target_include_directories(rfmcore PRIVATE ${R} ${R}/include ${FM1VST}/engine ${FM1VST}/core-api ${FM1VST}/plugin
    ${RFM}/host/tools/fm1remote)
target_compile_options(rfmcore PRIVATE -O2 -Wall -Wextra -Wno-unused-parameter)
target_link_libraries(rfmcore PRIVATE remotefm1 oboe::oboe amidi log dl)
target_link_options(rfmcore PRIVATE -Wl,-z,max-page-size=16384)

# (A5) librfmlzfse.so: Apple's lzfse (native/lzfse/src, BSD-3) and its JNI, for the states' LZFSE (data/Lzfse.kt)
file(GLOB RFM_LZFSE_SRC ${CMAKE_CURRENT_SOURCE_DIR}/lzfse/src/*.c)
add_library(rfmlzfse SHARED ${RFM_LZFSE_SRC} ${CMAKE_CURRENT_SOURCE_DIR}/lzfse/lzfse_jni.c)
target_compile_options(rfmlzfse PRIVATE -O2 -Wno-unused-parameter)
target_link_options(rfmlzfse PRIVATE -Wl,-z,max-page-size=16384)

# Auto-detect FrankenLucca Unleashed Core repo root BEFORE fl_wasm3 and rfmcore
# so wasm3, UserDspWasm, and fl_orig kernels are compiled from ONE single source of truth.
if(NOT DEFINED FL_ROOT OR NOT EXISTS "${FL_ROOT}/daw/src/fl_android_native.c")
    get_filename_component(_FL_CAND_NEW "${RFM_ROOT}/../FrankenLucca" ABSOLUTE)
    get_filename_component(_FL_CAND_OLD "${RFM_ROOT}/../Felucca Unleashed" ABSOLUTE)
    if(EXISTS "${_FL_CAND_NEW}/daw/src/fl_android_native.c")
        set(FL_ROOT "${_FL_CAND_NEW}")
    else()
        set(FL_ROOT "${_FL_CAND_OLD}")
    endif()
endif()
set(FL_HAS_CORE_REPO OFF)
if(EXISTS "${FL_ROOT}/firmware/src/unleashed/userdsp_wasm.cpp")
    set(FL_HAS_CORE_REPO ON)
endif()

# wasm3 v0.5.0 (MIT; release flags in every build: the interpreter needs the optimiser's
# tail calls), built ONCE as libfl_wasm3.so and linked into BOTH rfmcore and fm1core_frankenlucca.
# When Core is present, compile third_party/wasm3 + userdsp_wasm.cpp once here (zero duplication).
if(EXISTS "${FL_ROOT}/third_party/wasm3/source/m3_core.c")
    set(W3 "${FL_ROOT}/third_party/wasm3/source")
else()
    set(W3 "${CMAKE_CURRENT_SOURCE_DIR}/wasm3/source")
endif()
set(FL_WASM3_C_SRCS
    ${W3}/m3_bind.c ${W3}/m3_code.c ${W3}/m3_compile.c ${W3}/m3_core.c ${W3}/m3_emit.c
    ${W3}/m3_env.c ${W3}/m3_exec.c ${W3}/m3_function.c ${W3}/m3_info.c ${W3}/m3_module.c
    ${W3}/m3_optimize.c ${W3}/m3_parse.c)
add_library(fl_wasm3 SHARED ${FL_WASM3_C_SRCS})
target_include_directories(fl_wasm3 PUBLIC ${W3})
target_compile_definitions(fl_wasm3 PRIVATE NASSERTS)
set_source_files_properties(${FL_WASM3_C_SRCS} PROPERTIES
    COMPILE_OPTIONS "-std=gnu11;-O3;-ffast-math;-fno-math-errno;-UDEBUG;-fomit-frame-pointer;-fno-stack-check;-fno-stack-protector;-w")
if(FL_HAS_CORE_REPO)
    target_sources(fl_wasm3 PRIVATE "${FL_ROOT}/firmware/src/unleashed/userdsp_wasm.cpp")
    set_target_properties(fl_wasm3 PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
    target_include_directories(fl_wasm3 PRIVATE "${FL_ROOT}/firmware/src/unleashed" "${FL_ROOT}/firmware/src")
    target_compile_definitions(fl_wasm3 PRIVATE FL_USERDSP_WASM=1 FL_USERDSP_EXPORT=1)
    set_source_files_properties("${FL_ROOT}/firmware/src/unleashed/userdsp_wasm.cpp" PROPERTIES
        COMPILE_OPTIONS "-O3;-Wall;-Wextra;-Wno-unused-parameter;-Wno-unused-function")
endif()
target_link_options(fl_wasm3 PRIVATE -Wl,-z,max-page-size=16384)
target_link_libraries(rfmcore PRIVATE fl_wasm3)

# Native core host file API (RFMFileApi.cpp) and the RemoteFM1 folder over JNI (android/rfm_folder_jni.cpp)
target_sources(rfmcore PRIVATE ${R}/RFMFileApi.cpp ${R}/android/rfm_folder_jni.cpp)

# (ain1, RemoteFM1IOS c47ac4f) the audio input: an Oboe input stream into the engine's input ring
target_sources(rfmcore PRIVATE ${R}/RFMOboeInput.cpp)

# (T3-A) Audio-to-MIDI pYIN monophonic tracker + separate JNI bridge
target_sources(rfmcore PRIVATE ${R}/AudioToMidiPyin.cpp ${R}/rfm_audio_midi_jni.cpp)

# (T5-B) Symbolic Groove & Scale-Aware Masked Inpainter (Sound Lab > AI SEQ) + dedicated JNI bridge
target_sources(rfmcore PRIVATE ${R}/SymbolicGrooveEngine.cpp ${R}/rfm_ai_seq_jni.cpp)
if(EXISTS "${FL_ROOT}/firmware/src/fl_orig/seq/symbolic_groove_kernel.h")
    target_include_directories(rfmcore PRIVATE "${FL_ROOT}/firmware/src")
    target_compile_definitions(rfmcore PRIVATE FL_HAS_ORIG_SYMGROOVE=1)
endif()

# (Wave 2B / v5.69 unified) User DSP .wasm uses single-source Core userdsp_wasm.cpp via libfl_wasm3.so
if(FL_HAS_CORE_REPO)
    target_include_directories(rfmcore PRIVATE "${FL_ROOT}/firmware/src")
    target_compile_definitions(rfmcore PRIVATE FL_USERDSP_WASM=1 FL_HAS_CORE_USERDSP=1)
endif()
target_sources(rfmcore PRIVATE ${R}/RtNeuralInsert.cpp ${R}/rfm_v100_jni.cpp)

# (Track G / Lote 3B) FrankenLucca Unleashed native ARM64 ABI 6 core (libfm1core_frankenlucca.so)
if(EXISTS "${FL_ROOT}/daw/src/fl_android_native.c")
    set(FL_MI_DIR "${FL_ROOT}/firmware/src/unleashed/mi")
    add_library(fl_mi_dsp STATIC
        "${FL_MI_DIR}/mi_synth.cc"
        "${FL_MI_DIR}/mi_fx.cc"
        "${FL_MI_DIR}/ul_neural_ddsp.cc"
        "${FL_MI_DIR}/stmlib/dsp/atan.cc"
        "${FL_MI_DIR}/stmlib/dsp/units.cc"
        "${FL_MI_DIR}/stmlib/utils/random.cc"
        "${FL_MI_DIR}/plaits/resources.cc"
        "${FL_MI_DIR}/plaits/dsp/chords/chord_bank.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/bass_drum_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/fm_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/grain_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/hi_hat_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/modal_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/noise_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/particle_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/snare_drum_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/speech_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/string_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine/virtual_analog_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine2/chiptune_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine2/phase_distortion_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine2/six_op_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine2/string_machine_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine2/virtual_analog_vcf_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/engine2/wave_terrain_engine.cc"
        "${FL_MI_DIR}/plaits/dsp/fm/algorithms.cc"
        "${FL_MI_DIR}/plaits/dsp/fm/dx_units.cc"
        "${FL_MI_DIR}/plaits/dsp/physical_modelling/modal_voice.cc"
        "${FL_MI_DIR}/plaits/dsp/physical_modelling/resonator.cc"
        "${FL_MI_DIR}/plaits/dsp/physical_modelling/string.cc"
        "${FL_MI_DIR}/plaits/dsp/physical_modelling/string_voice.cc"
        "${FL_MI_DIR}/plaits/dsp/speech/lpc_speech_synth.cc"
        "${FL_MI_DIR}/plaits/dsp/speech/lpc_speech_synth_controller.cc"
        "${FL_MI_DIR}/plaits/dsp/speech/lpc_speech_synth_phonemes.cc"
        "${FL_MI_DIR}/plaits/dsp/speech/lpc_speech_synth_words.cc"
        "${FL_MI_DIR}/plaits/dsp/speech/naive_speech_synth.cc"
        "${FL_MI_DIR}/plaits/dsp/speech/sam_speech_synth.cc"
        "${FL_MI_DIR}/elements/resources.cc"
        "${FL_MI_DIR}/elements/dsp/multistage_envelope.cc"
        "${FL_MI_DIR}/elements/dsp/ominous_voice.cc"
        "${FL_MI_DIR}/rings/resources.cc"
        "${FL_MI_DIR}/rings/dsp/fm_voice.cc"
        "${FL_MI_DIR}/rings/dsp/part.cc"
        "${FL_MI_DIR}/rings/dsp/resonator.cc"
        "${FL_MI_DIR}/rings/dsp/string.cc"
        "${FL_MI_DIR}/braids/analog_oscillator.cc"
        "${FL_MI_DIR}/braids/digital_oscillator.cc"
        "${FL_MI_DIR}/braids/macro_oscillator.cc"
        "${FL_MI_DIR}/braids/resources.cc"
        "${FL_MI_DIR}/beads/resources.cc"
        "${FL_MI_DIR}/beads/dsp/delay_clock.cc"
        "${FL_MI_DIR}/beads/dsp/delay_controller.cc"
        "${FL_MI_DIR}/beads/dsp/mu_law.cc"
        "${FL_MI_DIR}/beads/dsp/processor.cc"
        "${FL_MI_DIR}/beads/dsp/synth.cc"
        "${FL_MI_DIR}/beads/dsp/trigger_generator.cc"
        "${FL_MI_DIR}/clouds/resources.cc"
        "${FL_MI_DIR}/clouds/dsp/correlator.cc"
        "${FL_MI_DIR}/clouds/dsp/granular_processor.cc"
        "${FL_MI_DIR}/clouds/dsp/mu_law.cc"
        "${FL_MI_DIR}/clouds/dsp/pvoc/frame_transformation.cc"
        "${FL_MI_DIR}/clouds/dsp/pvoc/phase_vocoder.cc"
        "${FL_MI_DIR}/clouds/dsp/pvoc/stft.cc"
        "${FL_MI_DIR}/warps/resources.cc"
        "${FL_MI_DIR}/warps/dsp/filter_bank.cc"
        "${FL_MI_DIR}/warps/dsp/modulator.cc"
        "${FL_MI_DIR}/warps/dsp/oscillator.cc"
        "${FL_MI_DIR}/warps/dsp/vocoder.cc"
    )
    set_target_properties(fl_mi_dsp PROPERTIES
        CXX_STANDARD 17
        CXX_STANDARD_REQUIRED ON
        POSITION_INDEPENDENT_CODE ON
    )
    target_include_directories(fl_mi_dsp PRIVATE
        "${FL_MI_DIR}"
        "${FL_ROOT}/third_party"
        "${FL_ROOT}/third_party/signalsmith-dsp"
        "${FL_ROOT}/third_party/signalsmith-stretch"
        "${FL_ROOT}/third_party/chowdsp_wdf/single_include"
        "${FL_ROOT}/third_party/RTNeural"
    )
    target_compile_definitions(fl_mi_dsp PRIVATE TEST=1 _USE_MATH_DEFINES RTNEURAL_STL=1)
    target_compile_options(fl_mi_dsp PRIVATE -O3 -DNDEBUG -fno-exceptions -fno-rtti -w)

    add_library(fm1core_frankenlucca SHARED
        "${FL_ROOT}/daw/src/fl_android_native.c"
        "${FM1VST}/core-glue/common/nor.c"
    )
    set_target_properties(fm1core_frankenlucca PROPERTIES
        C_STANDARD 11
        C_STANDARD_REQUIRED ON
        CXX_STANDARD 17
        CXX_STANDARD_REQUIRED ON
    )
    target_include_directories(fm1core_frankenlucca PRIVATE
        "${FM1VST}/core-api"
        "${FM1VST}/core-glue/common"
        "${FM1VST}/core-glue/felucca_web"
        "${FL_ROOT}"
        "${FL_ROOT}/build/gen"
        "${FL_ROOT}/firmware/src"
        "${FL_ROOT}/firmware/hal"
        "${FL_ROOT}/firmware/bsp/chip"
        "${FL_ROOT}/firmware/bsp/boards/fm1"
        "${FL_ROOT}/third_party"
        "${FL_ROOT}/third_party/audio_decoders"
        "${CMAKE_CURRENT_SOURCE_DIR}/wasm3/source"
    )
    target_compile_definitions(fm1core_frankenlucca PRIVATE FL_USERDSP_WASM=1)
    target_compile_options(fm1core_frankenlucca PRIVATE
        -O3 -DNDEBUG -DFELUCCA_CPU2=1 -DFM1CORE_NATIVE_FS1=1 -Wall -Wno-unused-parameter
    )
    target_link_options(fm1core_frankenlucca PRIVATE -Wl,-z,max-page-size=16384)
    target_link_libraries(fm1core_frankenlucca PRIVATE fl_mi_dsp fl_wasm3 m log)
endif()
