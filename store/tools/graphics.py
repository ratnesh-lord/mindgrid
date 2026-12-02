"""Renders Play Store graphics for Grid Gym: 512px icon and 1024x500 feature graphic.
Draws at 4x and downsamples for smooth anti-aliased edges."""
import sys
from PIL import Image, ImageDraw, ImageFont

FONT_DIR = sys.argv[1]
OUT = sys.argv[2]
BG_A, BG_B = (0x1B, 0x18, 0x40), (0x0E, 0x0C, 0x22)
STROKE = (0xF2, 0xF0, 0xFF)
TEAL, AMBER, PURPLE = (0x5E, 0xE6, 0xC8), (0xFF, 0xB5, 0x47), (0xB1, 0x8C, 0xFF)


def gradient(w, h):
    """Diagonal linear gradient from top-left to bottom-right (like the adaptive icon background)."""
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = (x / w + y / h) / 2
            px[x, y] = tuple(round(a + (b - a) * t) for a, b in zip(BG_A, BG_B))
    return img


def draw_logo(d, ox, oy, scale):
    """The adaptive-icon foreground (108-unit viewport) at origin (ox, oy), units * scale pixels."""
    P = lambda x, y: (ox + x * scale, oy + y * scale)
    pts = [P(72, 36), P(36, 36), P(36, 72), P(72, 72), P(72, 54), P(54, 54)]
    w = round(7 * scale)
    d.line(pts, fill=STROKE, width=w, joint="curve")
    for p in pts:  # round caps and joins
        d.ellipse([p[0] - w / 2, p[1] - w / 2, p[0] + w / 2, p[1] + w / 2], fill=STROKE)
    for (x, y), r, c in [((72, 36), 6, TEAL), ((36, 72), 5, AMBER), ((54, 54), 6, PURPLE)]:
        cx, cy = P(x, y)
        d.ellipse([cx - r * scale, cy - r * scale, cx + r * scale, cy + r * scale], fill=c)


# --- 512 x 512 icon: full-bleed square; Google Play applies the rounded mask itself.
S = 4
icon = gradient(512 * S // 4, 512 * S // 4).resize((512 * S, 512 * S), Image.BICUBIC)
d = ImageDraw.Draw(icon)
# Larger than on the launcher (where the adaptive-icon mask needs a safe zone): the G spans ~55%.
k = 1.55 * 512 * S / 108
draw_logo(d, 256 * S - 54 * k, 256 * S - 54 * k, k)
icon.resize((512, 512), Image.LANCZOS).save(f"{OUT}/icon-512.png")

# --- 1024 x 500 feature graphic.
W, H = 1024 * S, 500 * S
fg = gradient(W // 8, H // 8).resize((W, H), Image.BICUBIC)
d = ImageDraw.Draw(fg)
# Faint dot grid texture on the right.
for gy in range(0, H, 28 * S):
    for gx in range(W // 2, W, 28 * S):
        d.ellipse([gx - 2 * S, gy - 2 * S, gx + 2 * S, gy + 2 * S], fill=(0x2A, 0x26, 0x5A))
# Logo tile on the left.
tile = 300 * S
tx, ty = 70 * S, (H - tile) // 2
d.rounded_rectangle([tx, ty, tx + tile, ty + tile], radius=70 * S, fill=(0x24, 0x20, 0x55))
draw_logo(d, tx, ty, tile / 108)
title = ImageFont.truetype(f"{FONT_DIR}/poppins_bold.ttf", 92 * S)
sub = ImageFont.truetype(f"{FONT_DIR}/poppins_medium.ttf", 34 * S)
small = ImageFont.truetype(f"{FONT_DIR}/poppins_regular.ttf", 26 * S)
x0 = tx + tile + 60 * S
d.text((x0, 120 * S), "Grid Gym", font=title, fill=(255, 255, 255))
d.text((x0, 245 * S), "16 logic puzzles. Endless levels.", font=sub, fill=(0xD9, 0xD4, 0xFF))
d.text((x0, 300 * S), "Daily challenges · Offline · No ads", font=small, fill=(0x9F, 0x98, 0xD8))
fg.resize((1024, 500), Image.LANCZOS).convert("RGB").save(f"{OUT}/feature-graphic-1024x500.png")
print("ok")
