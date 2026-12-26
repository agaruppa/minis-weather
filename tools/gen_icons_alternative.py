#!/usr/bin/env python3
"""Minis Weather — генератор иконок.

Рисует:
  * иконку приложения: погодный мотив (солнце + облако) и красный канадский
    кленовый лист (11 концов) — legacy PNG всех плотностей, adaptive
    foreground (108dp) и monochrome (API 33);
  * три предрендеренных значка предупреждений ECCC (warning / watch / statement);
  * tools/icon/icon.svg — векторный исходник иконки.

Запуск:  python3 tools/gen_icons.py
"""
import math
import os
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "app", "res")
ICON_DIR = os.path.join(HERE, "icon")

DENSITIES = [("mdpi", 1.0), ("hdpi", 1.5), ("xhdpi", 2.0), ("xxhdpi", 3.0), ("xxxhdpi", 4.0)]

# ---------------------------------------------------------------- maple leaf

# Правая половина канадского листа (11 концов: 5 справа, верхний, 5 слева).
LEAF_RIGHT = [
    (0.500, 0.040),
    (0.560, 0.175),
    (0.680, 0.075),
    (0.630, 0.225),
    (0.830, 0.185),
    (0.715, 0.345),
    (0.905, 0.415),
    (0.720, 0.500),
    (0.845, 0.690),
    (0.600, 0.615),
    (0.575, 0.800),
    (0.545, 0.800),
    (0.545, 0.930),
    (0.500, 0.930),
]


def leaf_points(scale=1.0, dx=0.0, dy=0.0):
    """Все точки листа (правая половина + зеркальная левая)."""
    pts = list(LEAF_RIGHT)
    for x, y in reversed(LEAF_RIGHT[1:-1]):
        pts.append((1.0 - x, y))
    return [((x - 0.5) * scale + 0.5 + dx, (y - 0.5) * scale + 0.5 + dy) for x, y in pts]


# ---------------------------------------------------------------- drawing

def draw_sun(d, cx, cy, r, col):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=col)
    for i in range(8):
        a = math.radians(i * 45)
        x1 = cx + math.cos(a) * r * 1.35
        y1 = cy + math.sin(a) * r * 1.35
        x2 = cx + math.cos(a) * r * 1.75
        y2 = cy + math.sin(a) * r * 1.75
        w = max(2, int(r * 0.30))
        d.line([x1, y1, x2, y2], fill=col, width=w)


def draw_cloud(d, cx, cy, w, col):
    h = w * 0.62
    # три круга + база
    d.ellipse([cx - w * 0.50, cy - h * 0.20, cx + w * 0.10, cy + h * 0.60], fill=col)
    d.ellipse([cx - w * 0.28, cy - h * 0.72, cx + w * 0.34, cy + h * 0.18], fill=col)
    d.ellipse([cx + w * 0.02, cy - h * 0.30, cx + w * 0.52, cy + h * 0.60], fill=col)
    d.rounded_rectangle([cx - w * 0.50, cy + h * 0.05, cx + w * 0.52, cy + h * 0.60],
                        radius=int(h * 0.30), fill=col)


SUN = (255, 213, 79, 255)
CLOUD = (245, 248, 252, 255)
LEAF_RED = (214, 40, 40, 255)
BG_TOP = (18, 32, 58)
BG_BOTTOM = (10, 16, 28)


def render(size, mode):
    """mode: 'legacy' | 'foreground' | 'mono'."""
    ss = 4
    s = size * ss
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    if mode == "legacy":
        # фон: вертикальный градиент в скруглённом квадрате
        grad = Image.new("RGBA", (s, s))
        gd = ImageDraw.Draw(grad)
        for y in range(s):
            t = y / max(1, s - 1)
            col = tuple(int(BG_TOP[i] + (BG_BOTTOM[i] - BG_TOP[i]) * t) for i in range(3)) + (255,)
            gd.line([0, y, s, y], fill=col)
        mask = Image.new("L", (s, s), 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, s - 1, s - 1], radius=int(s * 0.22), fill=255)
        img.paste(grad, (0, 0), mask)
        d = ImageDraw.Draw(img)
        content = 0.78
    elif mode == "foreground":
        content = 0.60
    else:
        content = 0.60

    # содержимое: солнце + облако + лист
    c = s * content
    ox = (s - c) / 2.0
    oy = (s - c) / 2.0

    if mode == "mono":
        ink = (255, 255, 255, 255)
        sun_col = ink
        cloud_col = ink
        leaf_col = ink
    else:
        sun_col = SUN
        cloud_col = CLOUD
        leaf_col = LEAF_RED

    draw_sun(d, ox + c * 0.34, oy + c * 0.30, c * 0.135, sun_col)
    draw_cloud(d, ox + c * 0.46, oy + c * 0.38, c * 0.58, cloud_col)
    ls = c * 0.56
    lx = ox + c * 0.60
    ly = oy + c * 0.66
    pts = [(lx + (x - 0.5) * ls, ly + (y - 0.5) * ls) for x, y in leaf_points()]
    d.polygon(pts, fill=leaf_col)

    return img.resize((size, size), Image.LANCZOS)


def render_alert(size, rgb):
    ss = 4
    s = size * ss
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pad = s * 0.10
    top = (s / 2.0, pad)
    left = (pad, s - pad)
    right = (s - pad, s - pad)
    d.polygon([top, right, left], fill=rgb + (255,))
    # восклицательный знак
    w = max(2, int(s * 0.085))
    d.rounded_rectangle([s / 2 - w / 2, s * 0.36, s / 2 + w / 2, s * 0.66], radius=w // 2, fill=(255, 255, 255, 255))
    r = s * 0.055
    d.ellipse([s / 2 - r, s * 0.74 - r, s / 2 + r, s * 0.74 + r], fill=(255, 255, 255, 255))
    return img.resize((size, size), Image.LANCZOS)


def write_svg():
    os.makedirs(ICON_DIR, exist_ok=True)
    pts = " ".join("%.4f,%.4f" % (x * 100, y * 100) for x, y in leaf_points())
    svg = """<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 100 100">
  <title>Minis Weather icon</title>
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stop-color="#12203a"/><stop offset="1" stop-color="#0a101c"/>
    </linearGradient>
  </defs>
  <rect x="4" y="4" width="92" height="92" rx="20" fill="url(#bg)"/>
  <!-- sun -->
  <g fill="#ffd54f">
    <circle cx="36" cy="30" r="9"/>
    <g stroke="#ffd54f" stroke-width="3" stroke-linecap="round">
      <line x1="36" y1="15" x2="36" y2="9"/><line x1="36" y1="51" x2="36" y2="45"/>
      <line x1="21" y1="30" x2="15" y2="30"/><line x1="57" y1="30" x2="51" y2="30"/>
      <line x1="25" y1="19" x2="21" y2="15"/><line x1="51" y1="45" x2="47" y2="41"/>
      <line x1="47" y1="19" x2="51" y2="15"/><line x1="21" y1="41" x2="25" y2="45"/>
    </g>
  </g>
  <!-- cloud -->
  <g fill="#f5f8fc">
    <circle cx="44" cy="40" r="11"/><circle cx="57" cy="36" r="13"/><circle cx="68" cy="42" r="10"/>
    <rect x="33" y="42" width="45" height="14" rx="7"/>
  </g>
  <!-- maple leaf (11 points) -->
  <polygon points="%s" fill="#d62828" transform="translate(0,20) scale(1.0)"/>
</svg>
""" % pts
    with open(os.path.join(ICON_DIR, "icon.svg"), "w") as f:
        f.write(svg)


def main():
    os.makedirs(ICON_DIR, exist_ok=True)
    # сохраняем PNG-мастер 432px как исходник для сравнения вариантов
    render(432, "legacy").save(os.path.join(ICON_DIR, "icon-432.png"))
    render(432, "foreground").save(os.path.join(ICON_DIR, "icon-foreground-432.png"))
    render(432, "mono").save(os.path.join(ICON_DIR, "icon-mono-432.png"))
    write_svg()

    made = 0
    for name, k in DENSITIES:
        d = os.path.join(RES, "mipmap-" + name)
        os.makedirs(d, exist_ok=True)
        legacy = int(round(48 * k))
        fg = int(round(108 * k))
        render(legacy, "legacy").save(os.path.join(d, "ic_launcher.png"))
        render(fg, "foreground").save(os.path.join(d, "ic_launcher_foreground.png"))
        render(fg, "mono").save(os.path.join(d, "ic_launcher_mono.png"))
        made += 3

        da = os.path.join(RES, "drawable-" + name)
        os.makedirs(da, exist_ok=True)
        sz = int(round(24 * k))
        for fn, rgb in (("ic_alert_warning.png", (229, 57, 53)),
                        ("ic_alert_watch.png", (251, 140, 0)),
                        ("ic_alert_statement.png", (253, 216, 53))):
            render_alert(sz, rgb).save(os.path.join(da, fn))
            made += 1

    print("icons written:", made)
    return 0


if __name__ == "__main__":
    sys.exit(main())
