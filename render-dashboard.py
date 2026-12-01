#!/usr/bin/env python3
"""SPEC RENDER of the Orien Miner dashboard — a drawing of what
MainActivity.kt paints (same layout, same UNGU palette, same copy),
made off-device because the build VM has no emulator. It is NOT a
screenshot of the app running. State shown: mid-session, mining —
figures are the harness run's real shape (epoch 409, balance
118.378017249, 1 share found/taken), hashrate drawn at a plausible
phone-class value, not a measured phone figure."""
from PIL import Image, ImageDraw, ImageFont
import os

W, H = 1080, 2160
S = 2  # supersample
img = Image.new("RGB", (W * S, H * S), (12, 12, 19))
d = ImageDraw.Draw(img)

# Palette (UNGU, value for value from the app).
BG_TOP = (25, 25, 36); BG_MID = (18, 18, 28); BG_BOT = (12, 12, 19)
ACCENT = (184, 199, 255); ACCENT_INK = (43, 44, 49)
PRIMARY = (237, 243, 247); SECONDARY = (157, 178, 195); MUTED = (110, 130, 150)
CARD = (26, 36, 51); STROKE = (38, 50, 66); INSET = (18, 26, 38)
AMBER = (224, 168, 62); TEAL = (87, 191, 166); DANGER_TXT = (255, 122, 114)

# Vertical gradient background.
for y in range(H * S):
    t = y / (H * S)
    if t < 0.5:
        c = tuple(int(BG_TOP[i] + (BG_MID[i] - BG_TOP[i]) * t * 2) for i in range(3))
    else:
        c = tuple(int(BG_MID[i] + (BG_BOT[i] - BG_MID[i]) * (t - 0.5) * 2) for i in range(3))
    d.line([(0, y), (W * S, y)], fill=c)

FONT_DIR = "/usr/share/fonts/truetype/dejavu"
def font(name, px):
    return ImageFont.truetype(os.path.join(FONT_DIR, name), px * S)

SERIF_B = lambda px: font("DejaVuSerif-Bold.ttf", px)
SERIF_I = lambda px: font("DejaVuSerif.ttf", px)  # no italic file; sheared at draw time
SERIF = lambda px: font("DejaVuSerif.ttf", px)
SANS = lambda px: font("DejaVuSans.ttf", px)
SANS_B = lambda px: font("DejaVuSans-Bold.ttf", px)
MONO = lambda px: font("DejaVuSansMono.ttf", px)

def text(x, y, s, fnt, fill, anchor="la"):
    d.text((x * S, y * S), s, font=fnt, fill=fill, anchor=anchor)

def centered(y, s, fnt, fill):
    text(W // 2, y, s, fnt, fill, anchor="ma")

def itext_centered(y, s, px, fill):
    """Serif-italic look via a sheared text layer (no italic font on this VM)."""
    fnt = SERIF(px)
    tmp = Image.new("RGBA", (W * S, 90 * S), (0, 0, 0, 0))
    td = ImageDraw.Draw(tmp)
    td.text(((W // 2) * S, 6 * S), s, font=fnt, fill=fill + (255,), anchor="ma")
    tmp = tmp.transform(tmp.size, Image.AFFINE, (1, 0.22, -0.22 * 45 * S, 0, 1, 0), resample=Image.BICUBIC)
    img.paste(tmp, (0, y * S), tmp)

def card(x, y, w, h, fill=CARD):
    d.rounded_rectangle([x * S, y * S, (x + w) * S, (y + h) * S], radius=18 * S,
                        fill=fill, outline=STROKE, width=S)

MX = 60  # side margin
CW = W - 2 * MX  # content width

# Header.
text(MX, 64, "O R I E N   M I N E R", SERIF_B(30), PRIMARY)
text(W - MX - 150, 66, "●", SANS(26), TEAL)
text(W - MX, 70, "Mining", SERIF_I(24), SECONDARY, anchor="ra")
itext_centered(124, "Built for the Quantum Age", 25, MUTED)

# Big hashrate.
centered(168, "486", SERIF_B(96), PRIMARY)
centered(292, "T R I E S  /  S E C O N D", SANS(19), MUTED)

# Stats card.
card(MX, 356, CW, 218)
def stat(x, y, label, value):
    text(x, y, label, SANS(17), MUTED)
    text(x, y + 30, value, SERIF_B(31), PRIMARY)
stat(MX + 40, 386, "S H A R E S  F O U N D", "1")
stat(MX + CW // 2 + 10, 386, "T A K E N  B Y  V A L I D A T O R S", "1")
stat(MX + 40, 478, "E P O C H", "409")
stat(MX + CW // 2 + 10, 478, "B A L A N C E", "118.378017249 ORN")
itext_centered(592, "about 1 in 103.768 tries makes a share · 5 validators", 21, MUTED)

# Stop button (running state).
d.rounded_rectangle([MX * S, 648 * S, (W - MX) * S, 736 * S], radius=16 * S,
                    fill=INSET, outline=(196, 85, 77), width=2 * S)
centered(672, "Stop mining", SERIF_B(29), DANGER_TXT)
centered(752, "session 00:07:32", SANS(21), MUTED)
centered(786, "mining for 6fb0c1d4…f42b", MONO(21), SECONDARY)

# Address card.
card(MX, 838, CW, 226)
text(MX + 40, 866, "M I N I N G   A D D R E S S", SANS(19), MUTED)
d.rounded_rectangle([(MX + 40) * S, 910 * S, (W - MX - 190) * S, 982 * S], radius=12 * S,
                    fill=INSET, outline=STROKE, width=S)
text(MX + 62, 930, "6fb0c1d4e5e3…", MONO(23), PRIMARY)
d.rounded_rectangle([(W - MX - 168) * S, 910 * S, (W - MX - 40) * S, 982 * S], radius=12 * S, fill=ACCENT)
text(W - MX - 104, 930, "Paste", SANS(23), ACCENT_INK, anchor="ma")
text(MX + 40, 1000, "Mining pays this address. No password, no seed phrase — an address is public.",
     SANS(20), MUTED)

# Threads card.
card(MX, 1092, CW, 240)
text(MX + 40, 1120, "T H R E A D S", SANS(19), MUTED)
text(W - MX - 40, 1120, "more threads, more heat", SERIF_I(20), MUTED, anchor="ra")
chip_w = (CW - 80 - 7 * 12) // 8
for i in range(8):
    x = MX + 40 + i * (chip_w + 12)
    if i == 1:
        d.rounded_rectangle([x * S, 1164 * S, (x + chip_w) * S, 1232 * S], radius=10 * S, fill=ACCENT)
        text(x + chip_w // 2, 1182, str(i + 1), SANS(24), ACCENT_INK, anchor="ma")
    else:
        d.rounded_rectangle([x * S, 1164 * S, (x + chip_w) * S, 1232 * S], radius=10 * S,
                            fill=INSET, outline=STROKE, width=S)
        text(x + chip_w // 2, 1182, str(i + 1), SANS(24), SECONDARY, anchor="ma")
text(MX + 40, 1268, "Keep screen on while the app is open", SANS(22), SECONDARY)
# Switch (off).
d.rounded_rectangle([(W - MX - 130) * S, 1258 * S, (W - MX - 40) * S, 1310 * S], radius=26 * S,
                    fill=INSET, outline=STROKE, width=S)
d.ellipse([(W - MX - 122) * S, 1264 * S, (W - MX - 84) * S, 1302 * S], fill=SECONDARY)

# Log card.
card(MX, 1360, CW, 300)
text(MX + 40, 1388, "S E S S I O N   L O G", SANS(19), MUTED)
lines = [
    "epoch 409: getting RandomX ready (up to a",
    "  minute, with 2 GB of memory)...",
    "  ready",
    "  58 tries a second; 0 share(s) found, 0 taken",
    "  88 tries a second; 0 share(s) found, 0 taken",
    "  93 tries a second; 1 share(s) found, 1 taken",
    "    by validators",
    "  94 tries a second; 1 share(s) found, 1 taken",
]
for i, line in enumerate(lines):
    text(MX + 40, 1432 + i * 27, line, MONO(19), SECONDARY)

centered(1700, "Orien Miner v1.0.0 · UNOFFICIAL — a community app, not a Gnosys Labs app.",
         SANS(19), MUTED)
centered(1732, "Mining runs in a foreground service and continues with the screen off.",
         SANS(19), MUTED)

img = img.resize((W, H), Image.LANCZOS)
out = os.path.expanduser("~/workspace/orien-miner-apk/dashboard-render.png")
img.save(out)
print(out)
