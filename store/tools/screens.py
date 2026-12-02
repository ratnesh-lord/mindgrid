"""Composes Play Store phone screenshots (1080x1920, within Play's 2:1 limit) from device screenshots:
brand gradient, a caption, and the screenshot with rounded corners and a soft shadow.
Usage: screens.py <font dir> <shots dir> <out dir>"""
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

FONT_DIR, SHOTS, OUT = sys.argv[1:4]
W, H = 1080, 1920
BG_A, BG_B = (0x1B, 0x18, 0x40), (0x0E, 0x0C, 0x22)

SLIDES = [
    ("01-home.png", "Train your brain,", "a few minutes a day"),
    ("02-library.png", "16 logic puzzle games", "in one calm app"),
    ("color_sort-insane.png", "Endless levels", "from Beginner to Insane"),
    ("patches-career.png", "Every puzzle is checked", "by a solver: never impossible"),
    ("screen-daily.png", "Daily puzzles and", "weekly challenges"),
    ("03-home-dark.png", "Dark mode and themes.", "Offline, no ads."),
]


def background():
    img = Image.new("RGB", (W, H))
    px = img.load()
    for y in range(H):
        t = y / H
        row = tuple(round(a + (b - a) * t) for a, b in zip(BG_A, BG_B))
        for x in range(W):
            px[x, y] = row
    return img


def rounded(img, radius):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.width - 1, img.height - 1], radius=radius, fill=255)
    out = Image.new("RGBA", img.size)
    out.paste(img, (0, 0), mask)
    return out, mask


bold = ImageFont.truetype(f"{FONT_DIR}/poppins_semibold.ttf", 66)
light = ImageFont.truetype(f"{FONT_DIR}/poppins_regular.ttf", 50)
base = background()
for i, (name, line1, line2) in enumerate(SLIDES, 1):
    shot = Image.open(f"{SHOTS}/{name}").convert("RGB")
    # Drop the status bar and the gesture bar: they say nothing about the game.
    top, bottom = round(shot.height * 0.027), round(shot.height * 0.053)
    shot = shot.crop((0, top, shot.width, shot.height - bottom))
    target_h = 1450
    shot = shot.resize((round(shot.width * target_h / shot.height), target_h), Image.LANCZOS)
    card, mask = rounded(shot, 44)
    canvas = base.copy()
    d = ImageDraw.Draw(canvas)
    for text, font, y, fill in [(line1, bold, 130, (255, 255, 255)), (line2, light, 222, (0xC9, 0xC3, 0xF5))]:
        w = d.textlength(text, font=font)
        d.text(((W - w) / 2, y), text, font=font, fill=fill)
    x, y = (W - card.width) // 2, 380
    shadow = Image.new("RGBA", (card.width + 120, card.height + 120), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([60, 70, card.width + 60, card.height + 70], radius=44, fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    canvas.paste(shadow, (x - 60, y - 60), shadow)
    canvas.paste(card, (x, y), mask)
    canvas.save(f"{OUT}/screenshot-{i}.png")
    print(f"screenshot-{i}.png <- {name}")
