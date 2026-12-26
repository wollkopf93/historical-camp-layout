"""Checks the Play Store texts and pictures in docs/play/metadata against Google's limits."""

import struct
import sys
from pathlib import Path

METADATA = Path(__file__).resolve().parents[2] / "docs/play/metadata"
TEXT_LIMITS = {"title": 30, "short_description": 80, "full_description": 4000}


def png_size(path):
    header = path.read_bytes()[:24]
    return struct.unpack(">II", header[16:24]) if header[:8] == b"\x89PNG\r\n\x1a\n" else None


def problems(language):
    for name, limit in TEXT_LIMITS.items():
        path = language / f"{name}.txt"
        length = len(path.read_text(encoding="utf-8").strip()) if path.exists() else 0
        if not 0 < length <= limit:
            yield f"{path}: {length} characters, allowed are 1 to {limit}"
    screenshots = sorted((language / "images/phoneScreenshots").glob("*.png"))
    if not 2 <= len(screenshots) <= 8:
        yield f"{language}: {len(screenshots)} phone screenshots, allowed are 2 to 8"
    for path in screenshots:
        if png_size(path) != (1080, 1920):
            yield f"{path}: not a PNG of 1080x1920"
    graphic = language / "images/featureGraphic.png"
    if not graphic.exists() or png_size(graphic) != (1024, 500):
        yield f"{graphic}: not a PNG of 1024x500"


languages = [path for path in sorted(METADATA.iterdir()) if path.is_dir()]
found = [problem for language in languages for problem in problems(language)]
print("\n".join(found) or f"Listing fits: {', '.join(path.name for path in languages)}")
sys.exit(1 if found or not languages else 0)
