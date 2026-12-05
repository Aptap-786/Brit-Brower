#!/usr/bin/env python3
from pathlib import Path

import cairosvg
from PIL import Image

root = Path(__file__).resolve().parents[1]
assets = root / "app/src/main/assets/orbit"
assets.mkdir(parents=True, exist_ok=True)

for icon in sorted((root / "design/icons").glob("*.svg")):
    cairosvg.svg2png(url=str(icon), output_width=96, output_height=96,
                    write_to=str(assets / (icon.stem + ".png")))

with Image.open(root / "design/app-icon.png") as artwork:
    artwork.convert("RGB").resize((384, 384), Image.Resampling.LANCZOS).save(
        assets / "planet.png", optimize=True)
