"""Make the website's WebP copies from the README PNGs: 1600 px wide for desktop, 560 px for Android, quality 80."""
import sys
from pathlib import Path
from PIL import Image

src = Path(sys.argv[1])
out = src / "web"
out.mkdir(exist_ok=True)
for png in src.glob("*.png"):
    width = 1600 if png.name.startswith("desktop") else 560
    im = Image.open(png)
    im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    im.save(out / (png.stem + ".webp"), quality=80)
