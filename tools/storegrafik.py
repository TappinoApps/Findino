#!/usr/bin/env python3
"""Macht das Symbol (512 x 512) und die Vorstellungsgrafik (1024 x 500) für Google Play aus Fips und einem Bildpaar.

Aufruf im Projektordner: python3 tools/storegrafik.py   (braucht Pillow)
"""
import json
from PIL import Image, ImageChops, ImageDraw, ImageFont

ASSETS = "app/src/main/assets/"
BG, INK, MARK, WHITE = "#FFD23F", "#1E140A", "#FF3B6B", "#FFFFFF"
S = 3  # drawn larger and then made smaller, for smooth edges


def fips(size):
    img = Image.open(ASSETS + "art/fips.png").convert("RGBA")
    # Between the fur and the magnifying glass a bit of white paper was left over.
    solid = Image.new("RGB", img.size, "#00FF00")
    solid.paste(img, (0, 0), img)
    before = solid.copy()
    ImageDraw.floodfill(solid, (366, 392), (0, 255, 0), thresh=40)
    gone = ImageChops.difference(before, solid).convert("L").point(lambda v: 255 if v else 0)
    img.putalpha(ImageChops.subtract(img.getchannel("A"), gone))
    img = img.crop(img.getbbox())
    return img.resize((round(img.width * size / img.height), size), Image.LANCZOS)


def icon():
    out = Image.new("RGB", (512, 512), BG)
    f = fips(436)
    out.paste(f, ((512 - f.width) // 2, 40), f)
    out.save("docs/store/icon-512.png")


def card(path, diffs, level, width, angle):
    """A picture of the pair as a tilted comic card, with the circles of found differences."""
    border, radius, shadow = 5 * S, 24 * S, 9 * S
    img = Image.open(ASSETS + path).convert("RGB")
    k = width / img.width
    img = img.resize((width, round(img.height * k)), Image.LANCZOS)
    d = ImageDraw.Draw(img)
    f = width / level["w"]
    for i in diffs:
        x, y, r = (level["diffs"][i][c] * f for c in "xyr")
        d.ellipse((x - r - 3 * S, y - r - 3 * S, x + r + 3 * S, y + r + 3 * S), outline=WHITE, width=8 * S)
        d.ellipse((x - r - S, y - r - S, x + r + S, y + r + S), outline=MARK, width=5 * S)
    w, h = img.width + 2 * border, img.height + 2 * border
    out = Image.new("RGBA", (w + shadow, h + shadow))
    d = ImageDraw.Draw(out)
    d.rounded_rectangle((shadow, shadow, w + shadow - 1, h + shadow - 1), radius, fill=INK)
    d.rounded_rectangle((0, 0, w - 1, h - 1), radius, fill=INK)
    mask = Image.new("L", img.size)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, img.width - 1, img.height - 1), radius - border, fill=255)
    out.paste(img, (border, border), mask)
    return out.rotate(angle, Image.BICUBIC, expand=True)


def feature():
    out = Image.new("RGB", (1024 * S, 500 * S), BG)
    d = ImageDraw.Draw(out)
    for y in range(10, 500, 20):
        for x in range(10, 1024, 20):
            d.ellipse(((x - 2.1) * S, (y - 2.1) * S, (x + 2.1) * S, (y + 2.1) * S), fill="#E3BA38")

    level = next(p for p in json.load(open(ASSETS + "levels/levels.json")) if p["id"] == "hof1")
    found = [0, 5]  # the goat and the pig
    a = card(level["a"], found, level, 330 * S, 5)
    b = card(level["b"], found, level, 330 * S, -4)
    out.paste(a, (468 * S, 18 * S), a)
    out.paste(b, (640 * S, 196 * S), b)

    font = ImageFont.truetype(ASSETS + "fonts/Bangers-Regular.ttf", 142 * S)
    x, y = 46 * S, 30 * S
    for off, color, stroke in ((9, INK, 7), (0, INK, 7), (0, MARK, 0)):
        d.text((x + off * S, y + off * S), "FINDINO", font=font, fill=color, stroke_width=stroke * S, stroke_fill=color)

    f = fips(262 * S)
    out.paste(f, (24 * S, 228 * S), f)

    text = ImageFont.truetype(ASSETS + "fonts/Baloo2-Variable.ttf", 29 * S)
    text.set_variation_by_axes([700])
    box = [272 * S, 246 * S, 482 * S, 352 * S]
    tail = [(box[0] + 4 * S, 280 * S), (box[0] - 24 * S, 306 * S), (box[0] + 4 * S, 316 * S)]
    d.rounded_rectangle([v + 7 * S for v in box], 26 * S, fill=INK)
    d.rounded_rectangle(box, 26 * S, fill=WHITE, outline=INK, width=4 * S)
    d.polygon(tail, fill=WHITE)
    d.line([tail[0], tail[1], tail[2]], fill=INK, width=4 * S, joint="curve")
    d.multiline_text(((box[0] + box[2]) / 2, (box[1] + box[3]) / 2), "Findest du die\nUnterschiede?", font=text, fill=INK, anchor="mm", align="center", spacing=-6 * S)
    out.resize((1024, 500), Image.LANCZOS).save("docs/store/feature-graphic.png")


icon()
feature()
