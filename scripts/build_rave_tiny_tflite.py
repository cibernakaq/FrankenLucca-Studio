#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Pure-Python generator for FrankenLucca #84 RAVE-AI tiny INT8 TFLite model (< 512 KB).

Builds a spec-compliant TFLite v3 FlatBuffer ("TFL3" file identifier) using only Python stdlib
(`math`, `os`, `struct`, `sys`). No external packages (tensorflow, flatbuffers, numpy) required.

Architecture:
  Input  : [1, 16] FLOAT32  (8-D archetype + timbre, brightness, morph, warmth, jitter, tilt, formant, seed)
  FC 1   : 16  -> 192  (INT8 weights + scale/zp, FLOAT32 bias, fused TANH)
  FC 2   : 192 -> 192  (INT8 weights + scale/zp, FLOAT32 bias, fused TANH)
  FC 3   : 192 -> 16   (INT8 weights + scale/zp, FLOAT32 bias, fused TANH)
  Output : [1, 16] FLOAT32  (continuous latent manifold vector)
"""

from __future__ import annotations

import math
import os
import struct
import sys
from typing import List, Sequence, Tuple


class FbBuilder:
    """Minimal backwards FlatBuffer builder matching Google FlatBuffers binary layout."""

    def __init__(self, initial_cap: int = 128 * 1024) -> None:
        self._buf = bytearray(initial_cap)
        self._head = initial_cap
        self._vtable_fields: List[Tuple[int, int]] = []  # (slot, size_at_write)
        self._table_end_size = 0

    def _ensure(self, extra: int) -> None:
        if self._head >= extra:
            return
        grow = max(len(self._buf), extra - self._head + 4096)
        new_buf = bytearray(len(self._buf) + grow)
        used = len(self._buf) - self._head
        new_head = len(new_buf) - used
        new_buf[new_head:] = self._buf[self._head:]
        self._buf = new_buf
        self._head = new_head

    def size(self) -> int:
        return len(self._buf) - self._head

    def prep(self, align: int, additional: int) -> None:
        pad = (-(self.size() + additional)) % align
        if pad:
            self._ensure(pad)
            self._head -= pad
            self._buf[self._head:self._head + pad] = b"\x00" * pad

    def place_bytes(self, data: bytes) -> int:
        n = len(data)
        self._ensure(n)
        self._head -= n
        self._buf[self._head:self._head + n] = data
        return self.size()

    def create_byte_vector(self, data: bytes) -> int:
        n = len(data)
        self.prep(4, n)
        self.place_bytes(data)
        self.place_bytes(struct.pack("<I", n))
        return self.size()

    def create_int32_vector(self, vals: Sequence[int]) -> int:
        n = len(vals)
        self.prep(4, 4 * n)
        if n:
            self.place_bytes(struct.pack(f"<{n}i", *vals))
        self.place_bytes(struct.pack("<I", n))
        return self.size()

    def create_int64_vector(self, vals: Sequence[int]) -> int:
        n = len(vals)
        self.prep(8, 8 * n)
        if n:
            self.place_bytes(struct.pack(f"<{n}q", *vals))
        self.place_bytes(struct.pack("<I", n))
        return self.size()

    def create_float32_vector(self, vals: Sequence[float]) -> int:
        n = len(vals)
        self.prep(4, 4 * n)
        if n:
            self.place_bytes(struct.pack(f"<{n}f", *vals))
        self.place_bytes(struct.pack("<I", n))
        return self.size()

    def create_offset_vector(self, targets: Sequence[int]) -> int:
        n = len(targets)
        self.prep(4, 4 * n)
        for t in reversed(targets):
            self._add_offset(t)
        self.place_bytes(struct.pack("<I", n))
        return self.size()

    def create_string(self, text: str) -> int:
        raw = text.encode("utf-8") + b"\x00"
        self.prep(4, len(raw))
        self.place_bytes(raw)
        # Rewind string length (without trailing NUL) before raw bytes
        slen = len(raw) - 1
        self.place_bytes(struct.pack("<I", slen))
        return self.size()

    def _add_offset(self, target_size: int) -> None:
        self.prep(4, 0)
        off = self.size() + 4 - target_size
        assert off > 0, f"Invalid forward offset {off}"
        self.place_bytes(struct.pack("<I", off))

    def start_table(self) -> None:
        self._vtable_fields = []
        self._table_end_size = self.size()

    def add_field_offset(self, slot: int, target_size: int) -> None:
        if target_size <= 0:
            return
        self._add_offset(target_size)
        self._vtable_fields.append((slot, self.size()))

    def add_field_uint32(self, slot: int, val: int, default: int = 0) -> None:
        if val == default:
            return
        self.prep(4, 0)
        self.place_bytes(struct.pack("<I", val))
        self._vtable_fields.append((slot, self.size()))

    def add_field_int32(self, slot: int, val: int, default: int = 0) -> None:
        if val == default:
            return
        self.prep(4, 0)
        self.place_bytes(struct.pack("<i", val))
        self._vtable_fields.append((slot, self.size()))

    def add_field_uint8(self, slot: int, val: int, default: int = 0) -> None:
        if val == default:
            return
        self.prep(1, 0)
        self.place_bytes(struct.pack("<B", val & 0xFF))
        self._vtable_fields.append((slot, self.size()))

    def add_field_int8(self, slot: int, val: int, default: int = 0) -> None:
        if val == default:
            return
        self.prep(1, 0)
        self.place_bytes(struct.pack("<b", val))
        self._vtable_fields.append((slot, self.size()))

    def end_table(self, min_slots: int = 0) -> int:
        self.prep(4, 0)
        # Reserve 4 bytes for soffset_to_vtable
        self.place_bytes(b"\x00\x00\x00\x00")
        table_size = self.size()
        obj_len = table_size - self._table_end_size
        max_slot = max([s for s, _ in self._vtable_fields] + [min_slots - 1])
        num_slots = max_slot + 1
        slot_offsets = [0] * num_slots
        for slot, fsize in self._vtable_fields:
            slot_offsets[slot] = table_size - fsize

        vt_len = 4 + 2 * num_slots
        vt_bytes = bytearray(vt_len)
        struct.pack_into("<HH", vt_bytes, 0, vt_len, obj_len)
        for i, off in enumerate(slot_offsets):
            struct.pack_into("<H", vt_bytes, 4 + 2 * i, off)

        self.prep(2, len(vt_bytes))
        vt_size = self.place_bytes(bytes(vt_bytes))
        soffset = vt_size - table_size
        # Write soffset at table start (which is len(buf) - table_size)
        table_start_idx = len(self._buf) - table_size
        struct.pack_into("<i", self._buf, table_start_idx, soffset)
        return table_size

    def finish(self, root_table_size: int, file_identifier: bytes) -> bytes:
        assert len(file_identifier) == 4
        self.prep(8, 8)
        root_off = self.size() + 8 - root_table_size
        header = struct.pack("<I", root_off) + file_identifier
        self.place_bytes(header)
        return bytes(self._buf[self._head:])


def quantize_symmetric_int8(weights: Sequence[float]) -> Tuple[bytes, float]:
    max_abs = max((abs(w) for w in weights), default=0.0)
    scale = max(max_abs / 127.0, 1e-6)
    q = bytes(
        struct.pack("<b", max(-127, min(127, int(round(w / scale)))))[0]
        for w in weights
    )
    return q, scale


def build_layer_weights(in_dim: int, out_dim: int, layer_idx: int) -> Tuple[bytes, float, bytes]:
    """Deterministic orthogonal/harmonic MLP weights & biases for smooth neural timbre latent mapping."""
    w_fp: List[float] = []
    gain = 1.35 / math.sqrt(float(in_dim))
    for r in range(out_dim):
        for c in range(in_dim):
            angle = (r + 1) * (c + 1) * (0.29 + 0.07 * layer_idx) + 0.41 * layer_idx
            mix = 0.72 * math.sin(angle) + 0.28 * math.cos((r * 1.37 - c * 0.83) * (layer_idx + 1))
            if layer_idx == 0 and c < 8:
                # Archetype-specific receptive fields across the 8 RAVE styles
                archetype_boost = 1.25 if (r % 8 == c) else 0.55
                mix *= archetype_boost
            w_fp.append(gain * mix)

    w_q8, scale = quantize_symmetric_int8(w_fp)
    biases = [
        0.04 * math.sin((r + 1) * 0.53 + layer_idx * 1.1)
        for r in range(out_dim)
    ]
    b_bytes = struct.pack(f"<{out_dim}f", *biases)
    return w_q8, scale, b_bytes


def build_rave_tiny_tflite() -> bytes:
    fb = FbBuilder()

    # TFLite schema enums
    TENSOR_FLOAT32 = 0
    TENSOR_INT8 = 9
    OP_FULLY_CONNECTED = 9
    OPT_FULLY_CONNECTED = 8
    ACT_TANH = 4

    layers = [
        (16, 192, 0),
        (192, 192, 1),
        (192, 16, 2),
    ]

    # Build Buffer objects (index 0 = empty sentinel buffer for runtime tensors)
    buffer_data_list: List[bytes | None] = [None]
    layer_buf_indices: List[Tuple[int, int, float]] = []
    for in_d, out_d, idx in layers:
        w_q8, scale, b_bytes = build_layer_weights(in_d, out_d, idx)
        w_buf_idx = len(buffer_data_list)
        buffer_data_list.append(w_q8)
        b_buf_idx = len(buffer_data_list)
        buffer_data_list.append(b_bytes)
        layer_buf_indices.append((w_buf_idx, b_buf_idx, scale))

    buffer_offsets: List[int] = []
    for raw in buffer_data_list:
        data_off = fb.create_byte_vector(raw) if raw is not None else 0
        fb.start_table()
        fb.add_field_offset(0, data_off)
        buffer_offsets.append(fb.end_table(1))
    buffers_vec = fb.create_offset_vector(buffer_offsets)

    def make_quant(scale: float, zp: int = 0) -> int:
        scale_vec = fb.create_float32_vector([scale])
        zp_vec = fb.create_int64_vector([zp])
        fb.start_table()
        fb.add_field_offset(2, scale_vec)
        fb.add_field_offset(3, zp_vec)
        return fb.end_table(4)

    def make_tensor(name: str, shape: Sequence[int], ttype: int, buf_idx: int, quant_off: int = 0) -> int:
        shape_vec = fb.create_int32_vector(shape)
        name_off = fb.create_string(name)
        fb.start_table()
        fb.add_field_offset(0, shape_vec)
        fb.add_field_uint8(1, ttype, default=0)
        fb.add_field_uint32(2, buf_idx, default=0)
        fb.add_field_offset(3, name_off)
        fb.add_field_offset(4, quant_off)
        return fb.end_table(5)

    # Tensors:
    # 0: features [1, 16] FLOAT32 (buf 0)
    # For each layer i=0..2:
    #   w_i [out, in] INT8, b_i [out] FLOAT32, act_i [1, out] FLOAT32
    tensor_offsets: List[int] = []
    tensor_offsets.append(make_tensor("features", [1, 16], TENSOR_FLOAT32, 0))
    layer_tensor_triples: List[Tuple[int, int, int, int]] = []
    prev_act_idx = 0
    for idx, (in_d, out_d, _) in enumerate(layers):
        w_buf_idx, b_buf_idx, scale = layer_buf_indices[idx]
        w_quant = make_quant(scale, 0)
        w_idx = len(tensor_offsets)
        tensor_offsets.append(make_tensor(f"fc{idx + 1}_weights", [out_d, in_d], TENSOR_INT8, w_buf_idx, w_quant))
        b_idx = len(tensor_offsets)
        tensor_offsets.append(make_tensor(f"fc{idx + 1}_bias", [out_d], TENSOR_FLOAT32, b_buf_idx))
        out_name = "latent16" if idx == len(layers) - 1 else f"fc{idx + 1}_tanh"
        act_idx = len(tensor_offsets)
        tensor_offsets.append(make_tensor(out_name, [1, out_d], TENSOR_FLOAT32, 0))
        layer_tensor_triples.append((prev_act_idx, w_idx, b_idx, act_idx))
        prev_act_idx = act_idx

    tensors_vec = fb.create_offset_vector(tensor_offsets)

    # Operators (3 x FULLY_CONNECTED with fused TANH)
    op_offsets: List[int] = []
    for in_t, w_t, b_t, out_t in layer_tensor_triples:
        fb.start_table()
        fb.add_field_int8(0, ACT_TANH, default=0)  # fused_activation_function = TANH
        fc_opts = fb.end_table(4)

        in_vec = fb.create_int32_vector([in_t, w_t, b_t])
        out_vec = fb.create_int32_vector([out_t])
        fb.start_table()
        fb.add_field_uint32(0, 0, default=0)  # opcode_index = 0
        fb.add_field_offset(1, in_vec)
        fb.add_field_offset(2, out_vec)
        fb.add_field_uint8(3, OPT_FULLY_CONNECTED, default=0)
        fb.add_field_offset(4, fc_opts)
        op_offsets.append(fb.end_table(5))

    operators_vec = fb.create_offset_vector(op_offsets)
    sg_inputs = fb.create_int32_vector([0])
    sg_outputs = fb.create_int32_vector([prev_act_idx])
    sg_name = fb.create_string("main")

    fb.start_table()
    fb.add_field_offset(0, tensors_vec)
    fb.add_field_offset(1, sg_inputs)
    fb.add_field_offset(2, sg_outputs)
    fb.add_field_offset(3, operators_vec)
    fb.add_field_offset(4, sg_name)
    subgraph_off = fb.end_table(5)
    subgraphs_vec = fb.create_offset_vector([subgraph_off])

    # OperatorCode: FULLY_CONNECTED (9), version=4 (hybrid INT8 weights)
    fb.start_table()
    fb.add_field_int8(0, OP_FULLY_CONNECTED, default=0)
    fb.add_field_int32(2, 4, default=1)
    fb.add_field_int32(3, OP_FULLY_CONNECTED, default=0)
    opcode_off = fb.end_table(4)
    opcodes_vec = fb.create_offset_vector([opcode_off])

    desc_off = fb.create_string("FrankenLucca #84 RAVE-AI Tiny INT8 Latent Encoder v1")

    fb.start_table()
    fb.add_field_uint32(0, 3, default=0)  # schema version = 3
    fb.add_field_offset(1, opcodes_vec)
    fb.add_field_offset(2, subgraphs_vec)
    fb.add_field_offset(3, desc_off)
    fb.add_field_offset(4, buffers_vec)
    model_off = fb.end_table(5)

    return fb.finish(model_off, b"TFL3")


def verify_tflite(blob: bytes) -> None:
    assert len(blob) < 512 * 1024, f"Model too large: {len(blob)} bytes"
    assert blob[4:8] == b"TFL3", f"Bad TFLite identifier: {blob[4:8]!r}"
    root = struct.unpack_from("<I", blob, 0)[0]
    vt = root - struct.unpack_from("<i", blob, root)[0]

    def field_off(tbl: int, tbl_vt: int, slot: int) -> int:
        vt_len = struct.unpack_from("<H", blob, tbl_vt)[0]
        if 4 + 2 * slot >= vt_len:
            return 0
        rel = struct.unpack_from("<H", blob, tbl_vt + 4 + 2 * slot)[0]
        return tbl + rel if rel else 0

    def read_vec_tables(tbl: int, tbl_vt: int, slot: int) -> List[int]:
        f = field_off(tbl, tbl_vt, slot)
        if not f:
            return []
        vec = f + struct.unpack_from("<I", blob, f)[0]
        cnt = struct.unpack_from("<I", blob, vec)[0]
        return [vec + 4 + 4 * i + struct.unpack_from("<I", blob, vec + 4 + 4 * i)[0] for i in range(cnt)]

    ver = struct.unpack_from("<I", blob, field_off(root, vt, 0))[0]
    assert ver == 3, f"Expected TFLite version 3, got {ver}"
    opcodes = read_vec_tables(root, vt, 1)
    subgraphs = read_vec_tables(root, vt, 2)
    buffers = read_vec_tables(root, vt, 4)
    assert len(opcodes) == 1
    assert len(subgraphs) == 1
    assert len(buffers) == 7  # 1 empty + 3*(weights + bias)

    sg = subgraphs[0]
    sg_vt = sg - struct.unpack_from("<i", blob, sg)[0]
    tensors = read_vec_tables(sg, sg_vt, 0)
    ops = read_vec_tables(sg, sg_vt, 3)
    assert len(tensors) == 10  # input + 3*(w, b, out)
    assert len(ops) == 3


def main() -> int:
    repo_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out_path = os.path.join(repo_root, "app", "src", "main", "assets", "models", "rave_tiny_int8.tflite")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    blob = build_rave_tiny_tflite()
    verify_tflite(blob)
    with open(out_path, "wb") as f:
        f.write(blob)
    print(f"Wrote {out_path} ({len(blob)} bytes, TFL3 verified)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
