#!/usr/bin/env python3
"""Launcher icon for Orien Miner: the Orien horizon sun (gold semicircle
over a teal horizon line, the brand mark the wallet's coin icon uses)
with a white pick laid across it, on the desktop's deep pearl-violet.
Drawn big and downscaled for smoothness."""
from PIL import Image, ImageDraw
import os

S = 1024
# Vertical gradient background (deep pearl-violet, UNGU bg stops).
strip = Image.new("RGB", (1, 256))
top, mid, bottom = (25, 25, 36), (18, 18, 28), (12, 12, 19)
for y in range(256):
    if y < 128:
        t = y / 128
        c = tuple(int(top[i] + (mid[i] - top[i]) * t) for i in range(3))
    else:
        t = (y - 128) / 128
        c = tuple(int(mid[i] + (bottom[i] - mid[i]) * t) for i in range(3))
    strip.putpixel((0, y), c)
img = strip.resize((S, S)).convert("RGBA")
d = ImageDraw.Draw(img)

cx, cy = S // 2, int(S * 0.60)
r = int(S * 0.26)
# Gold sun: semicircle above the horizon.
d.pieslice([cx - r, cy - r, cx + r, cy + r], start=180, end=360, fill=(233, 185, 73, 255))
# Teal horizon line.
d.rounded_rectangle([cx - int(S * 0.36), cy - int(S * 0.017), cx + int(S * 0.36), cy + int(S * 0.017)],
                    radius=int(S * 0.017), fill=(87, 191, 166, 255))

# The pick, on its own layer: head = a thick arc hugging the sun,
# handle = a bold diagonal from the head's heart to the lower right.
pick = Image.new("RGBA", (S, S), (0, 0, 0, 0))
pd = ImageDraw.Draw(pick)
ink = (237, 243, 247, 255)
head_r = int(S * 0.335)
pd.arc([cx - head_r, cy - head_r, cx + head_r, cy + head_r], start=195, end=345,
       fill=ink, width=int(S * 0.052))
# Pointed tips: small triangles at the arc's ends.
import math
for ang in (195, 345):
    a = math.radians(ang)
    x, y = cx + head_r * math.cos(a), cy + head_r * math.sin(a)
    pd.ellipse([x - S * 0.026, y - S * 0.026, x + S * 0.026, y + S * 0.026], fill=ink)
hx0, hy0 = int(S * 0.545), int(S * 0.315)
hx1, hy1 = int(S * 0.815), int(S * 0.815)
pd.line([(hx0, hy0), (hx1, hy1)], fill=ink, width=int(S * 0.055))
pd.ellipse([hx1 - S * 0.038, hy1 - S * 0.038, hx1 + S * 0.038, hy1 + S * 0.038], fill=ink)
img.alpha_composite(pick)

# Rounded-corner alpha for the legacy square icon.
corner = Image.new("L", (S, S), 0)
cd = ImageDraw.Draw(corner)
cd.rounded_rectangle([0, 0, S, S], radius=int(S * 0.22), fill=255)
out = Image.new("RGBA", (S, S), (0, 0, 0, 0))
out.paste(img, (0, 0), corner)

base = os.path.expanduser("~/workspace/orien-miner-apk/app/app/src/main/res")
sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
for name, px in sizes.items():
    folder = os.path.join(base, f"mipmap-{name}")
    os.makedirs(folder, exist_ok=True)
    icon = out.resize((px, px), Image.LANCZOS)
    icon.save(os.path.join(folder, "ic_launcher.png"))
    mask = Image.new("L", (px, px), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, px, px], fill=255)
    round_icon = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    round_icon.paste(icon, (0, 0), mask)
    round_icon.save(os.path.join(folder, "ic_launcher_round.png"))

out.resize((384, 384), Image.LANCZOS).save(os.path.expanduser("~/workspace/orien-miner-apk/icon-preview.png"))
print("icons written")
