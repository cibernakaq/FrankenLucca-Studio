#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 RemoteFM1 contributors
"""
Pure-Python TFLite v3 ("TFL3") FlatBuffer builder for `symbolic_groove_int8.tflite`.
Uses Python stdlib (`struct`, `math`, `hashlib`, `pathlib`) ONLY — zero external dependencies.

Builds a 4-layer INT8 quantized MLP (`64 -> 512 -> 384 -> 128 -> 64`) with explicit
`FULLY_CONNECTED` (opcode 9) + `RELU` (opcode 19) operators, `INT8` weights, `INT32` biases,
and per-tensor `QuantizationParameters` (`scale`, `zero_point`), targeting ~292 KB (< 1.5 MB).
"""

import hashlib
import math
import pathlib
import struct
import sys

# TFLite schema enum constants (schema.fbs v3)
TENSOR_TYPE_FLOAT32 = 0
TENSOR_TYPE_INT32 = 2
TENSOR_TYPE_INT8 = 9

BUILTIN_OP_FULLY_CONNECTED = 9
BUILTIN_OP_RELU = 19

BUILTIN_OPTIONS_NONE = 0
BUILTIN_OPTIONS_FULLY_CONNECTED = 8

ACT_NONE = 0
FC_WEIGHTS_DEFAULT = 0


class FlatBufferBuilder:
    """Minimal canonical backward-growing FlatBuffer serializer using Python `struct`."""

    def __init__(self, initial_size: int = 512 * 1024) -> None:
        self._buf = bytearray(initial_size)
        self._space = initial_size
        self._minalign = 1
        self._vtables: list[int] = []
        self._current_vtable: list[int] | None = None
        self._object_start = 0

    def offset(self) -> int:
        return len(self._buf) - self._space

    def _grow(self) -> None:
        old_len = len(self._buf)
        new_buf = bytearray(old_len * 2)
        used = old_len - self._space
        new_buf[len(new_buf) - used :] = self._buf[self._space :]
        self._space = len(new_buf) - used
        self._buf = new_buf

    def prep(self, size: int, additional_bytes: int) -> None:
        if size > self._minalign:
            self._minalign = size
        align_size = (~(len(self._buf) - self._space + additional_bytes) + 1) & (size - 1)
        while self._space < align_size + size + additional_bytes:
            self._grow()
        self._space -= align_size
        for i in range(align_size):
            self._buf[self._space + i] = 0

    def place_bytes(self, data: bytes) -> None:
        n = len(data)
        while self._space < n:
            self._grow()
        self._space -= n
        self._buf[self._space : self._space + n] = data

    def add_u8(self, x: int) -> None:
        self.prep(1, 0)
        self._space -= 1
        struct.pack_into("<B", self._buf, self._space, x & 0xFF)

    def add_i8(self, x: int) -> None:
        self.prep(1, 0)
        self._space -= 1
        struct.pack_into("<b", self._buf, self._space, x)

    def add_bool(self, x: bool) -> None:
        self.add_u8(1 if x else 0)

    def add_u16(self, x: int) -> None:
        self.prep(2, 0)
        self._space -= 2
        struct.pack_into("<H", self._buf, self._space, x & 0xFFFF)

    def add_u32(self, x: int) -> None:
        self.prep(4, 0)
        self._space -= 4
        struct.pack_into("<I", self._buf, self._space, x & 0xFFFFFFFF)

    def add_i32(self, x: int) -> None:
        self.prep(4, 0)
        self._space -= 4
        struct.pack_into("<i", self._buf, self._space, x)

    def add_i64(self, x: int) -> None:
        self.prep(8, 0)
        self._space -= 8
        struct.pack_into("<q", self._buf, self._space, x)

    def add_f32(self, x: float) -> None:
        self.prep(4, 0)
        self._space -= 4
        struct.pack_into("<f", self._buf, self._space, x)

    def add_offset(self, off: int) -> None:
        self.prep(4, 0)
        rel = self.offset() - off + 4
        self.add_i32(rel)

    def create_byte_vector(self, data: bytes, align: int = 16) -> int:
        n = len(data)
        self.prep(align, 4 + n)
        self.place_bytes(data)
        self.add_u32(n)
        return self.offset()

    def create_i32_vector(self, vals: list[int]) -> int:
        self.prep(4, 4 + 4 * len(vals))
        for v in reversed(vals):
            self.add_i32(v)
        self.add_u32(len(vals))
        return self.offset()

    def create_i64_vector(self, vals: list[int]) -> int:
        self.prep(8, 4 + 8 * len(vals))
        for v in reversed(vals):
            self.add_i64(v)
        self.add_u32(len(vals))
        return self.offset()

    def create_f32_vector(self, vals: list[float]) -> int:
        self.prep(4, 4 + 4 * len(vals))
        for v in reversed(vals):
            self.add_f32(v)
        self.add_u32(len(vals))
        return self.offset()

    def create_offset_vector(self, offs: list[int]) -> int:
        self.prep(4, 4 + 4 * len(offs))
        for o in reversed(offs):
            self.add_offset(o)
        self.add_u32(len(offs))
        return self.offset()

    def create_string(self, s: str) -> int:
        raw = s.encode("utf-8")
        self.prep(4, 4 + len(raw) + 1)
        self.add_u8(0)
        self.place_bytes(raw)
        self.add_u32(len(raw))
        return self.offset()

    def start_table(self, num_fields: int) -> None:
        self._current_vtable = [0] * num_fields
        self._object_start = self.offset()

    def slot(self, field_idx: int) -> None:
        assert self._current_vtable is not None
        self._current_vtable[field_idx] = self.offset()

    def add_field_i8(self, idx: int, val: int, default: int = 0) -> None:
        if val != default:
            self.add_i8(val)
            self.slot(idx)

    def add_field_u8(self, idx: int, val: int, default: int = 0) -> None:
        if val != default:
            self.add_u8(val)
            self.slot(idx)

    def add_field_bool(self, idx: int, val: bool, default: bool = False) -> None:
        if val != default:
            self.add_bool(val)
            self.slot(idx)

    def add_field_u32(self, idx: int, val: int, default: int = 0) -> None:
        if val != default:
            self.add_u32(val)
            self.slot(idx)

    def add_field_i32(self, idx: int, val: int, default: int = 0) -> None:
        if val != default:
            self.add_i32(val)
            self.slot(idx)

    def add_field_offset(self, idx: int, off: int) -> None:
        if off != 0:
            self.add_offset(off)
            self.slot(idx)

    def end_table(self) -> int:
        assert self._current_vtable is not None
        self.add_i32(0)  # placeholder for vtable soffset
        obj_end = self.offset()

        vt = self._current_vtable
        while vt and vt[-1] == 0:
            vt.pop()

        vtable_size = 4 + 2 * len(vt)
        obj_size = obj_end - self._object_start

        # Write vtable slots
        for field_off in reversed(vt):
            rel = (obj_end - field_off) if field_off != 0 else 0
            self.add_u16(rel)
        self.add_u16(obj_size)
        self.add_u16(vtable_size)
        vtable_pos = self.offset()

        # Patch soffset at object end (positive distance from object to vtable)
        soffset = vtable_pos - obj_end
        struct.pack_into("<i", self._buf, len(self._buf) - obj_end, soffset)
        self._current_vtable = None
        return obj_end

    def finish(self, root_table: int, file_identifier: bytes) -> bytes:
        assert len(file_identifier) == 4
        self.prep(self._minalign, 8)
        self.place_bytes(file_identifier)
        self.add_offset(root_table)
        return bytes(self._buf[self._space :])


def _mix32(x: int) -> int:
    x &= 0xFFFFFFFF
    x ^= x >> 16
    x = (x * 0x7FEB352D) & 0xFFFFFFFF
    x ^= x >> 15
    x = (x * 0x846CA68B) & 0xFFFFFFFF
    x ^= x >> 16
    return x


def synthesize_int8_weights(out_dim: int, in_dim: int, layer_seed: int) -> bytes:
    """Deterministic musical-prior INT8 weights [out_dim, in_dim] in [-127, 127]."""
    buf = bytearray(out_dim * in_dim)
    for r in range(out_dim):
        for c in range(in_dim):
            h = _mix32(layer_seed ^ (r * 0x9E3779B9) ^ (c * 0x85EBCA6B))
            wave = 42.0 * math.sin((r + 1) * (c + 1) * 0.27 + layer_seed * 0.01)
            jitter = float((h % 141) - 70)
            q = int(round(max(-127.0, min(127.0, wave + jitter))))
            if q == 0:
                q = 1 if (h & 1) == 0 else -1
            struct.pack_into("<b", buf, r * in_dim + c, q)
    return bytes(buf)


def synthesize_int32_bias(out_dim: int, layer_seed: int) -> bytes:
    """Deterministic INT32 bias vector [out_dim]."""
    buf = bytearray(out_dim * 4)
    for r in range(out_dim):
        h = _mix32(layer_seed ^ (r * 0xC2B2AE35))
        b = int((h % 513) - 256)
        struct.pack_into("<i", buf, r * 4, b)
    return bytes(buf)


def build_quant_params(
    fbb: FlatBufferBuilder,
    scale: float,
    zero_point: int = 0,
) -> int:
    scale_vec = fbb.create_f32_vector([scale])
    zp_vec = fbb.create_i64_vector([zero_point])
    fbb.start_table(7)
    fbb.add_field_offset(2, scale_vec)
    fbb.add_field_offset(3, zp_vec)
    return fbb.end_table()


def build_tensor(
    fbb: FlatBufferBuilder,
    shape: list[int],
    tensor_type: int,
    buffer_idx: int,
    name: str,
    scale: float,
    zero_point: int = 0,
) -> int:
    shape_vec = fbb.create_i32_vector(shape)
    name_str = fbb.create_string(name)
    qp_off = build_quant_params(fbb, scale, zero_point)
    fbb.start_table(6)
    fbb.add_field_offset(0, shape_vec)
    fbb.add_field_i8(1, tensor_type, default=0)
    fbb.add_field_u32(2, buffer_idx, default=0)
    fbb.add_field_offset(3, name_str)
    fbb.add_field_offset(4, qp_off)
    return fbb.end_table()


def build_fc_options(fbb: FlatBufferBuilder) -> int:
    fbb.start_table(4)
    fbb.add_field_i8(0, ACT_NONE, default=0)
    fbb.add_field_i8(1, FC_WEIGHTS_DEFAULT, default=0)
    fbb.add_field_bool(2, False, default=False)
    fbb.add_field_bool(3, False, default=False)
    return fbb.end_table()


def build_operator(
    fbb: FlatBufferBuilder,
    opcode_idx: int,
    inputs: list[int],
    outputs: list[int],
    builtin_options_type: int = BUILTIN_OPTIONS_NONE,
    builtin_options_off: int = 0,
) -> int:
    in_vec = fbb.create_i32_vector(inputs)
    out_vec = fbb.create_i32_vector(outputs)
    fbb.start_table(5)
    fbb.add_field_u32(0, opcode_idx, default=0)
    fbb.add_field_offset(1, in_vec)
    fbb.add_field_offset(2, out_vec)
    fbb.add_field_u8(3, builtin_options_type, default=0)
    fbb.add_field_offset(4, builtin_options_off)
    return fbb.end_table()


def build_opcode(fbb: FlatBufferBuilder, builtin_code: int) -> int:
    fbb.start_table(4)
    fbb.add_field_i8(0, builtin_code if -128 <= builtin_code <= 127 else 127, default=0)
    fbb.add_field_i32(2, 1, default=1)
    fbb.add_field_i32(3, builtin_code, default=0)
    return fbb.end_table()


def build_buffer(fbb: FlatBufferBuilder, data: bytes | None) -> int:
    data_vec = fbb.create_byte_vector(data, align=16) if data else 0
    fbb.start_table(1)
    fbb.add_field_offset(0, data_vec)
    return fbb.end_table()


def build_symbolic_groove_tflite() -> bytes:
    fbb = FlatBufferBuilder(initial_size=512 * 1024)

    # Layer dimensions: 64 -> 512 -> 384 -> 128 -> 64 (~291 KB INT8 + INT32 buffers)
    layers = [
        (64, 512, 0x101A5501, "fc1"),
        (512, 384, 0x202B6602, "fc2"),
        (384, 128, 0x303C7703, "fc3"),
        (128, 64, 0x404D8804, "fc4"),
    ]

    # 1. Buffers: buffer[0] is empty sentinel; each layer has weight buffer + bias buffer
    buffer_data: list[bytes | None] = [None]
    layer_buf_indices: list[tuple[int, int]] = []
    for in_d, out_d, seed, _ in layers:
        w_bytes = synthesize_int8_weights(out_d, in_d, seed)
        b_bytes = synthesize_int32_bias(out_d, seed ^ 0x7777)
        w_idx = len(buffer_data)
        buffer_data.append(w_bytes)
        b_idx = len(buffer_data)
        buffer_data.append(b_bytes)
        layer_buf_indices.append((w_idx, b_idx))

    buffer_offs = [build_buffer(fbb, d) for d in buffer_data]
    buffers_vec = fbb.create_offset_vector(buffer_offs)

    # 2. OperatorCodes: [0] = FULLY_CONNECTED (9), [1] = RELU (19)
    op_fc = build_opcode(fbb, BUILTIN_OP_FULLY_CONNECTED)
    op_relu = build_opcode(fbb, BUILTIN_OP_RELU)
    opcodes_vec = fbb.create_offset_vector([op_fc, op_relu])

    # 3. Tensors & Operators inside SubGraph 0
    tensor_offs: list[int] = []
    operator_offs: list[int] = []

    act_scale = 1.0 / 127.0
    w_scale = 1.0 / 64.0
    b_scale = act_scale * w_scale

    # Tensor 0: input [1, 64] INT8
    in_tid = len(tensor_offs)
    tensor_offs.append(
        build_tensor(fbb, [1, 64], TENSOR_TYPE_INT8, 0, "step_context_q8", act_scale, 0)
    )
    cur_act_tid = in_tid

    for idx, ((in_d, out_d, _, lname), (w_buf_idx, b_buf_idx)) in enumerate(
        zip(layers, layer_buf_indices)
    ):
        w_tid = len(tensor_offs)
        tensor_offs.append(
            build_tensor(fbb, [out_d, in_d], TENSOR_TYPE_INT8, w_buf_idx, f"{lname}_weights_q8", w_scale, 0)
        )
        b_tid = len(tensor_offs)
        tensor_offs.append(
            build_tensor(fbb, [out_d], TENSOR_TYPE_INT32, b_buf_idx, f"{lname}_bias_q32", b_scale, 0)
        )
        fc_out_tid = len(tensor_offs)
        tensor_offs.append(
            build_tensor(fbb, [1, out_d], TENSOR_TYPE_INT8, 0, f"{lname}_out_q8", act_scale, 0)
        )

        fc_opts = build_fc_options(fbb)
        operator_offs.append(
            build_operator(
                fbb,
                opcode_idx=0,  # FULLY_CONNECTED
                inputs=[cur_act_tid, w_tid, b_tid],
                outputs=[fc_out_tid],
                builtin_options_type=BUILTIN_OPTIONS_FULLY_CONNECTED,
                builtin_options_off=fc_opts,
            )
        )

        # Add explicit RELU operator on hidden layers 0, 1, 2
        if idx < len(layers) - 1:
            relu_out_tid = len(tensor_offs)
            tensor_offs.append(
                build_tensor(fbb, [1, out_d], TENSOR_TYPE_INT8, 0, f"{lname}_relu_q8", act_scale, 0)
            )
            operator_offs.append(
                build_operator(
                    fbb,
                    opcode_idx=1,  # RELU
                    inputs=[fc_out_tid],
                    outputs=[relu_out_tid],
                    builtin_options_type=BUILTIN_OPTIONS_NONE,
                    builtin_options_off=0,
                )
            )
            cur_act_tid = relu_out_tid
        else:
            cur_act_tid = fc_out_tid

    tensors_vec = fbb.create_offset_vector(tensor_offs)
    sg_in_vec = fbb.create_i32_vector([in_tid])
    sg_out_vec = fbb.create_i32_vector([cur_act_tid])
    sg_ops_vec = fbb.create_offset_vector(operator_offs)
    sg_name = fbb.create_string("symbolic_groove_main")

    fbb.start_table(5)
    fbb.add_field_offset(0, tensors_vec)
    fbb.add_field_offset(1, sg_in_vec)
    fbb.add_field_offset(2, sg_out_vec)
    fbb.add_field_offset(3, sg_ops_vec)
    fbb.add_field_offset(4, sg_name)
    sg0 = fbb.end_table()

    subgraphs_vec = fbb.create_offset_vector([sg0])
    desc_str = fbb.create_string("FrankenLucca SymbolicGrooveEngine INT8 Q8 MLP (GROOVE2G + INPAINT)")

    fbb.start_table(5)
    fbb.add_field_u32(0, 3, default=0)  # TFLite schema version 3
    fbb.add_field_offset(1, opcodes_vec)
    fbb.add_field_offset(2, subgraphs_vec)
    fbb.add_field_offset(3, desc_str)
    fbb.add_field_offset(4, buffers_vec)
    model_root = fbb.end_table()

    return fbb.finish(model_root, b"TFL3")


def validate_tflite_flatbuffer(blob: bytes) -> dict[str, object]:
    """Self-validates the generated FlatBuffer bytes for TFL3 magic, bounds, ops, and non-zero buffers."""
    if len(blob) < 64:
        raise ValueError(f"Model too small: {len(blob)} bytes")
    if len(blob) >= 1_500_000:
        raise ValueError(f"Model exceeds 1.5 MB limit: {len(blob)} bytes")
    if blob[4:8] != b"TFL3":
        raise ValueError(f"Invalid magic at offset 4: {blob[4:8]!r}")

    def u32(off: int) -> int:
        return struct.unpack_from("<I", blob, off)[0]

    def i32(off: int) -> int:
        return struct.unpack_from("<i", blob, off)[0]

    def u16(off: int) -> int:
        return struct.unpack_from("<H", blob, off)[0]

    def vt_field(tbl: int, idx: int) -> int | None:
        vt = tbl - i32(tbl)
        if vt < 8 or vt >= len(blob) - 4:
            raise ValueError(f"Out-of-bounds vtable {vt}")
        vsz = u16(vt)
        if 4 + idx * 2 >= vsz:
            return None
        foff = u16(vt + 4 + idx * 2)
        return None if foff == 0 else tbl + foff

    def vec_ptr(tbl: int, idx: int) -> tuple[int, int]:
        p = vt_field(tbl, idx)
        if p is None:
            raise ValueError(f"Missing required vector field {idx}")
        v = p + u32(p)
        return v + 4, u32(v)

    root = u32(0)
    if root < 8 or root >= len(blob) - 4:
        raise ValueError(f"Invalid root offset {root}")

    ver_ptr = vt_field(root, 0)
    version = u32(ver_ptr) if ver_ptr is not None else 0
    if version != 3:
        raise ValueError(f"Unexpected TFLite schema version {version}")

    op_arr, n_ops = vec_ptr(root, 1)
    if n_ops != 2:
        raise ValueError(f"Expected 2 OperatorCodes, got {n_ops}")
    builtins = []
    for i in range(n_ops):
        op_tbl = op_arr + i * 4 + u32(op_arr + i * 4)
        bc_ptr = vt_field(op_tbl, 3)
        builtins.append(i32(bc_ptr) if bc_ptr is not None else 0)
    if builtins != [BUILTIN_OP_FULLY_CONNECTED, BUILTIN_OP_RELU]:
        raise ValueError(f"Unexpected OperatorCodes: {builtins}")

    sg_arr, n_sg = vec_ptr(root, 2)
    if n_sg != 1:
        raise ValueError(f"Expected 1 SubGraph, got {n_sg}")
    sg0 = sg_arr + u32(sg_arr)
    t_arr, n_tensors = vec_ptr(sg0, 0)
    ops_arr, n_graph_ops = vec_ptr(sg0, 3)
    if n_tensors != 16 or n_graph_ops != 7:
        raise ValueError(f"Unexpected tensor/op counts: tensors={n_tensors}, ops={n_graph_ops}")

    # Verify every tensor has QuantizationParameters and expected INT8/INT32 type
    for i in range(n_tensors):
        t_tbl = t_arr + i * 4 + u32(t_arr + i * 4)
        t_type = blob[vt_field(t_tbl, 1)]
        if t_type not in (TENSOR_TYPE_INT8, TENSOR_TYPE_INT32):
            raise ValueError(f"Unexpected tensor {i} type {t_type}")
        if vt_field(t_tbl, 4) is None:
            raise ValueError(f"Tensor {i} missing QuantizationParameters")

    buf_arr, n_bufs = vec_ptr(root, 4)
    non_empty_bufs = 0
    total_weight_bytes = 0
    for i in range(n_bufs):
        b_tbl = buf_arr + i * 4 + u32(buf_arr + i * 4)
        data_ptr = vt_field(b_tbl, 0)
        if data_ptr is not None:
            d_vec = data_ptr + u32(data_ptr)
            d_len = u32(d_vec)
            raw = blob[d_vec + 4 : d_vec + 4 + d_len]
            if d_len == 0 or not any(raw):
                raise ValueError(f"Buffer {i} is empty or all zeros")
            non_empty_bufs += 1
            total_weight_bytes += d_len

    if non_empty_bufs != 8:
        raise ValueError(f"Expected 8 non-zero weight/bias buffers, got {non_empty_bufs}")

    return {
        "bytes": len(blob),
        "sha256": hashlib.sha256(blob).hexdigest(),
        "tensors": n_tensors,
        "operators": n_graph_ops,
        "non_empty_buffers": non_empty_bufs,
        "weight_bias_bytes": total_weight_bytes,
    }


def main() -> int:
    repo_root = pathlib.Path(__file__).resolve().parent.parent
    out_path = repo_root / "app" / "src" / "main" / "assets" / "models" / "symbolic_groove_int8.tflite"
    out_path.parent.mkdir(parents=True, exist_ok=True)

    blob = build_symbolic_groove_tflite()
    stats = validate_tflite_flatbuffer(blob)
    out_path.write_bytes(blob)

    print(
        f"Generated {out_path} -> {stats['bytes']} bytes ({stats['bytes'] / 1024.0:.1f} KB), "
        f"tensors={stats['tensors']}, ops={stats['operators']}, "
        f"weight_bias_bytes={stats['weight_bias_bytes']}, sha256={stats['sha256'][:16]}..."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
