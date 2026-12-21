#!/usr/bin/env python3
"""Renders the Metron launcher-icon proposals: ../variante-N.png sheets and the comparison.
Needs rsvg-convert, numpy and PIL. Run: python3 render.py [OUTDIR_FOR_COMPARISON]
Adapted from the Fructus logo process (same owner, GPL-3.0-or-later)."""
import io, os, re, subprocess, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(HERE)
CMP = sys.argv[1] if len(sys.argv) > 1 else HERE
FONT = "/usr/share/fonts/TTF/DejaVuSans.ttf"
INK, BG = "#FF91AF", "#1C1B1F"          # Fructus launcher colours
LIGHT_WP, DARK_WP = "#EDE7DD", "#3A3B42"   # wallpaper tones (dark one lighter than the icon background so the mask edge shows)
THEMED = {"light": ("#F8D8E0", "#5B1A33"), "dark": ("#4A2433", "#FFD9E3")}  # tile, glyph

def font(n): return ImageFont.truetype(FONT, n)
def hexrgb(h): h = h.lstrip("#"); return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))

def svg(path, px, ink=None):
    data = open(path).read()
    if ink: data = data.replace(INK, ink)
    png = subprocess.run(["rsvg-convert", "-w", str(px), "-h", str(px), "-"], input=data.encode(), capture_output=True, check=True).stdout
    return Image.open(io.BytesIO(png)).convert("RGBA")

def mask(size, shape):
    k = 4; n = size * k
    if shape == "circle":
        m = Image.new("L", (n, n), 0); ImageDraw.Draw(m).ellipse((0, 0, n - 1, n - 1), fill=255)
    else:  # squircle, superellipse exponent 4
        t = (np.arange(n) + .5) / n * 2 - 1; X, Y = np.meshgrid(t, t)
        m = Image.fromarray(((np.abs(X) ** 4 + np.abs(Y) ** 4) <= 1).astype(np.uint8) * 255)
    return m.resize((size, size), Image.LANCZOS)

def icon(fg, size, shape="circle", bg=BG, ink=INK, guide=False):
    """Launcher view: central 72 of the 108 units, under the mask. Mono: alpha layer recoloured to ink."""
    px = round(size * 1.5); base = Image.new("RGBA", (px, px), hexrgb(bg) + (255,)); base.alpha_composite(svg(fg, px, ink))
    if guide:
        d = ImageDraw.Draw(base); c = px / 2; r = px * 33 / 108; d.ellipse((c - r, c - r, c + r, c + r), outline="#00FFFF", width=1)
    o = (px - size) // 2; base = base.crop((o, o, o + size, o + size)); base.putalpha(mask(size, shape)); return base

def themed(fg, size, tone):
    tile, glyph = THEMED[tone]; px = round(size * 1.5)
    layer = svg(fg, px, "#000000"); a = layer.getchannel("A")
    base = Image.new("RGBA", (px, px), hexrgb(tile) + (255,)); g = Image.new("RGBA", (px, px), hexrgb(glyph) + (255,)); g.putalpha(a); base.alpha_composite(g)
    o = (px - size) // 2; base = base.crop((o, o, o + size, o + size)); base.putalpha(mask(size, "circle")); return base

def tile(w, h, c): return Image.new("RGBA", (w, h), hexrgb(c) + (255,))
def paste_c(dst, im, cx, cy): dst.alpha_composite(im, (round(cx - im.width / 2), round(cy - im.height / 2)))
def text(dst, xy, s, size=15, fill="#333"): ImageDraw.Draw(dst).text(xy, s, font=font(size), fill=fill)
def save(im, path):
    im.convert("RGB").save(path, optimize=True); assert os.path.getsize(path) < 1 << 20, path

NAMES = {1: "Eye with lightning-bolt pupil", 2: "Eye above, looking at a battery", 3: "Battery with an eye inside"}
fgs = {n: os.path.join(HERE, f"symbol-{n}.svg") for n in (1, 2, 3)}

for n, fg in fgs.items():
    W, H = 1100, 1000
    s = tile(W, H, "#F4F4F4")
    text(s, (16, 10), f"Metron symbol {n}: {NAMES[n]}", 20)
    text(s, (16, 46), "Adaptive icon at 512 px, circle and squircle mask, dark launcher background", 14)
    s.alpha_composite(tile(512, 512, "#F4F4F4"), (16, 70))
    s.alpha_composite(icon(fg, 512, "circle"), (16, 70)); s.alpha_composite(icon(fg, 512, "squircle"), (560, 70))
    y = 70 + 512 + 24
    text(s, (16, y), "48 px real size, then 3x enlarged (circle, squircle)", 14)
    row = tile(520, 190, LIGHT_WP); 
    for k, sh in enumerate(("circle", "squircle")):
        im = icon(fg, 48, sh); paste_c(row, im, 50 + k * 70, 60); paste_c(row, im.resize((144, 144), Image.NEAREST), 280 + k * 170, 95)
    s.alpha_composite(row, (16, y + 24))
    text(s, (560, y), "Themed (monochrome layer): light and dark wallpaper", 14)
    for k, tone in enumerate(("light", "dark")):
        t = tile(250, 190, LIGHT_WP if tone == "light" else DARK_WP)
        paste_c(t, themed(fg, 144, tone), 125, 95); s.alpha_composite(t, (560 + k * 262, y + 24))
    # dark-bg row at 48 on dark wallpaper too
    text(s, (16, y + 224), "48 px on dark wallpaper", 14)
    row2 = tile(520, 70, DARK_WP)
    for k, sh in enumerate(("circle", "squircle")): paste_c(row2, icon(fg, 48, sh), 50 + k * 70, 35)
    paste_c(row2, themed(fg, 48, "light"), 220, 35); paste_c(row2, themed(fg, 48, "dark"), 290, 35)
    s.alpha_composite(row2, (16, y + 248))
    save(s, os.path.join(ROOT, f"variante-{n}.png"))

# comparison
W = 3 * 330 + 30; c = tile(W, 560, "#F4F4F4")
text(c, (14, 8), "Metron launcher symbol: 1 eye + bolt | 2 eye over battery | 3 battery with eye", 18)
for n, fg in fgs.items():
    x = 14 + (n - 1) * 336
    t = tile(320, 500, DARK_WP)
    paste_c(t, icon(fg, 192, "circle"), 160, 120); paste_c(t, icon(fg, 192, "squircle"), 160, 330)
    for k, sh in enumerate(("circle", "squircle")): paste_c(t, icon(fg, 48, sh), 90 + k * 140, 460)
    text(t, (10, 8), f"{n}", 18, "#FF91AF"); c.alpha_composite(t, (x, 40))
save(c, os.path.join(CMP, "vergleich-symbol.png"))
