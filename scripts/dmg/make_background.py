"""Render the Finder background for the Enzone installer DMG.

Writes background.png (1x), background@2x.png and a combined HiDPI
background.tiff into branding/dmg/. Coordinates are in Finder points and
must match icon_locations and window_rect in settings.py.

The image contains no text: SF fonts are licensed for UI mock-ups only,
and an arrow needs no localisation.
"""

import subprocess
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

WIDTH, HEIGHT = 660, 400
APP_X, LINK_X, ICON_Y = 180, 480, 190
ICON_SIZE = 128

BG_TOP = (20, 20, 28)
BG_BOTTOM = (9, 9, 12)
ACCENT = (61, 80, 250)
ACCENT_LIGHT = (59, 101, 245)

# Finder draws labels black in Light Mode and white in Dark Mode. This grey
# keeps both above 4:1 contrast.
LABEL_CHIP = (118, 118, 128)
LABEL_Y = ICON_Y + ICON_SIZE // 2 + 20
LABEL_CHIPS = ((APP_X, 92), (LINK_X, 116))

OUT_DIR = Path(__file__).resolve().parents[2] / "branding" / "dmg"


def render(scale: int) -> Image.Image:
    w, h = WIDTH * scale, HEIGHT * scale
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        t = y / (h - 1)
        row = tuple(round(BG_TOP[i] + (BG_BOTTOM[i] - BG_TOP[i]) * t) for i in range(3))
        for x in range(w):
            px[x, y] = row

    glow = Image.new("L", (w, h), 0)
    ImageDraw.Draw(glow).ellipse(
        (w * 0.18, h * 0.16, w * 0.82, h * 0.80), fill=70
    )
    glow = glow.filter(ImageFilter.GaussianBlur(70 * scale))
    img = Image.composite(Image.new("RGB", (w, h), ACCENT), img, glow)

    draw = ImageDraw.Draw(img)
    s = scale
    y = ICON_Y * s
    x0 = (APP_X + ICON_SIZE // 2 + 30) * s
    x1 = (LINK_X - ICON_SIZE // 2 - 30) * s
    stroke = 6 * s
    steps = 64
    for i in range(steps):
        t0, t1 = i / steps, (i + 1) / steps
        c = tuple(round(ACCENT[k] + (ACCENT_LIGHT[k] - ACCENT[k]) * t0) for k in range(3))
        draw.line(
            (x0 + (x1 - x0 - 4 * s) * t0, y, x0 + (x1 - x0 - 4 * s) * t1, y),
            fill=c,
            width=stroke,
        )
    r = stroke // 2
    draw.ellipse((x0 - r, y - r, x0 + r, y + r), fill=ACCENT)
    head = 16 * s
    draw.line((x1 - head, y - head, x1, y), fill=ACCENT_LIGHT, width=stroke, joint="curve")
    draw.line((x1 - head, y + head, x1, y), fill=ACCENT_LIGHT, width=stroke, joint="curve")
    for cx, cy in ((x1 - head, y - head), (x1 - head, y + head), (x1, y)):
        draw.ellipse((cx - r, cy - r, cx + r, cy + r), fill=ACCENT_LIGHT)

    for cx, chip_w in LABEL_CHIPS:
        draw.rounded_rectangle(
            (
                (cx - chip_w / 2) * s,
                (LABEL_Y - 11) * s,
                (cx + chip_w / 2) * s,
                (LABEL_Y + 11) * s,
            ),
            radius=11 * s,
            fill=LABEL_CHIP,
        )
    return img


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    hi = render(2)
    lo = hi.resize((WIDTH, HEIGHT), Image.LANCZOS)
    png1, png2 = OUT_DIR / "background.png", OUT_DIR / "background@2x.png"
    lo.save(png1, dpi=(72, 72))
    hi.save(png2, dpi=(144, 144))
    tiff = OUT_DIR / "background.tiff"
    subprocess.run(
        ["tiffutil", "-cathidpicheck", str(png1), str(png2), "-out", str(tiff)],
        check=True,
        capture_output=True,
    )
    print(f"wrote {png1.name}, {png2.name}, {tiff.name} in {OUT_DIR}")


if __name__ == "__main__":
    main()
