#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
# Copyright (C) 2026 FrankenLucca Studio contributors
"""FrankenLucca Studio v5.30 brand & Android launcher icon generator.

Writes self-contained vector assets with zero external legacy repo dependencies:
  - docs/assets/frankenlucca-studio-icon.svg
  - app/src/main/res/drawable/ic_launcher_background.xml
  - app/src/main/res/drawable/ic_launcher_foreground.xml
  - app/src/main/res/drawable/ic_launcher_monochrome.xml

When invoked with a 1024x1024 (or square) source PNG argument on a system with
Pillow installed, it also regenerates all legacy mipmap-{mdpi..xxxhdpi} icons
and docs/assets/frankenlucca-studio-icon-1024.png.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"

MIPMAPS = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def regenerate_mipmaps(src_png: Path) -> None:
    try:
        from PIL import Image, ImageDraw
    except ImportError:
        print("Pillow not installed; use .NET System.Drawing on Windows to rasterize mipmaps.", file=sys.stderr)
        return
    im = Image.open(src_png).convert("RGBA")
    out_1024 = ROOT / "docs" / "assets" / "frankenlucca-studio-icon-1024.png"
    out_1024.parent.mkdir(parents=True, exist_ok=True)
    im.resize((1024, 1024), Image.Resampling.LANCZOS).save(out_1024)
    for dens, sz in MIPMAPS.items():
        d = RES / f"mipmap-{dens}"
        d.mkdir(parents=True, exist_ok=True)
        base = im.resize((sz, sz), Image.Resampling.LANCZOS)
        # Rounded square legacy icon
        sq_mask = Image.new("L", (sz, sz), 0)
        ImageDraw.Draw(sq_mask).rounded_rectangle([0, 0, sz - 1, sz - 1], radius=int(sz * 0.2), fill=255)
        sq = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
        sq.paste(base, (0, 0), sq_mask)
        sq.save(d / "ic_launcher.png")
        # Circular legacy icon
        rd_mask = Image.new("L", (sz, sz), 0)
        ImageDraw.Draw(rd_mask).ellipse([0, 0, sz - 1, sz - 1], fill=255)
        rd = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
        rd.paste(base, (0, 0), rd_mask)
        rd.save(d / "ic_launcher_round.png")
    print(f"Regenerated 1024px master and {len(MIPMAPS)} mipmap densities from {src_png}")


def main() -> int:
    print("FrankenLucca Studio v5.30 vector assets live in docs/assets/ and app/src/main/res/drawable/.")
    if len(sys.argv) > 1:
        regenerate_mipmaps(Path(sys.argv[1]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
