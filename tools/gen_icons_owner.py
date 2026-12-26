#!/usr/bin/env python3
"""Иконка Minis Weather из исходника владельца (tools/icon/icon-source.jpg).

Генерирует:
  res/mipmap-{mdpi..xxxhdpi}/ic_launcher.png           legacy, скруглённые углы
  res/mipmap-{...}/ic_launcher_bg.png                  adaptive background (гладкий синий градиент)
  res/mipmap-{...}/ic_launcher_foreground.png          adaptive foreground (мотив на прозрачном, safe zone)
  res/mipmap-{...}/ic_launcher_mono.png                monochrome (белый силуэт)
  res/drawable-{...}/ic_stat_notify.png                иконка уведомления 24dp
  res/drawable-{...}/ic_header.png                     иконка для шапки приложения 32dp
  build/icon-preview.png                               превью: 48dp, adaptive в круге, adaptive в сквиркле
"""
import os
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "tools/icon/icon-source.jpg")
RES = os.path.join(ROOT, "app/res")
BUILD = os.path.join(ROOT, "build")

DENS = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
S = 1080  # рабочий размер квадрата


def crop_square(im):
    """Обрезает белые поля вокруг скруглённого квадрата."""
    g = im.convert("L")
    w, h = g.size
    px = g.load()
    xs, ys = [], []
    for y in range(0, h, 4):
        for x in range(0, w, 4):
            if px[x, y] < 246:
                xs.append(x)
                ys.append(y)
    x0, x1 = min(xs), max(xs)
    y0, y1 = min(ys), max(ys)
    side = min(x1 - x0, y1 - y0)
    cx, cy = (x0 + x1) // 2, (y0 + y1) // 2
    box = (cx - side // 2, cy - side // 2, cx + side // 2, cy + side // 2)
    return im.crop(box).convert("RGB")


def rounded_mask(size, radius_frac=0.225):
    m = Image.new("L", (size * 4, size * 4), 0)
    d = ImageDraw.Draw(m)
    r = int(size * 4 * radius_frac)
    d.rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=r, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def _solve3(a, b):
    """Решение системы 3x3 методом Гаусса."""
    m = [row[:] + [b[i]] for i, row in enumerate(a)]
    for i in range(3):
        p = max(range(i, 3), key=lambda r: abs(m[r][i]))
        m[i], m[p] = m[p], m[i]
        d = m[i][i]
        for j in range(i, 4):
            m[i][j] /= d
        for r in range(3):
            if r == i:
                continue
            f = m[r][i]
            for j in range(i, 4):
                m[r][j] -= f * m[i][j]
    return [m[i][3] for i in range(3)]


def _plane(pts, ci):
    """МНК-плоскость c = a + b*u + c*v по точкам (u, v, r, g, b)."""
    n = len(pts)
    su = sum(p[0] for p in pts)
    sv = sum(p[1] for p in pts)
    suu = sum(p[0] * p[0] for p in pts)
    svv = sum(p[1] * p[1] for p in pts)
    suv = sum(p[0] * p[1] for p in pts)
    sc = sum(p[2 + ci] for p in pts)
    suc = sum(p[0] * p[2 + ci] for p in pts)
    svc = sum(p[1] * p[2 + ci] for p in pts)
    a = [[n, su, sv], [su, suu, suv], [sv, suv, svv]]
    b = [sc, suc, svc]
    return _solve3(a, b)


def _solve(a, b):
    """Решение СЛАУ методом Гаусса с выбором главного элемента."""
    n = len(b)
    m = [row[:] + [b[i]] for i, row in enumerate(a)]
    for c in range(n):
        piv = max(range(c, n), key=lambda r: abs(m[r][c]))
        m[c], m[piv] = m[piv], m[c]
        pv = m[c][c]
        if abs(pv) < 1e-12:
            continue
        for r in range(n):
            if r == c:
                continue
            f = m[r][c] / pv
            if f:
                for k in range(c, n + 1):
                    m[r][k] -= f * m[c][k]
    return [m[i][n] / m[i][i] if abs(m[i][i]) > 1e-12 else 0.0 for i in range(n)]


def _basis(u, v):
    return [1.0, u, v, u * u, v * v, u * v]


def fit_gradient(square):
    """Гладкая модель фона: квадратичная поверхность по (u,v), робастная подгонка.

    Возвращает 3 вектора коэффициентов (r, g, b) по 6 членов базиса.
    """
    w, h = square.size
    px = square.load()
    pts = []
    step = 4
    x0, x1 = int(w * 0.02), int(w * 0.98)
    y0, y1 = int(h * 0.02), int(h * 0.98)
    for y in range(y0, y1, step):
        for x in range(x0, x1, step):
            r, g, b = px[x, y]
            if b > r + 45 and g > r + 20 and b > 90:
                pts.append((x / float(w - 1), y / float(h - 1), r, g, b))
    if len(pts) < 64:
        raise RuntimeError("мало точек фона")
    coef = None
    for it in range(4):
        n = 6
        ata = [[0.0] * n for _ in range(n)]
        atb = [[0.0] * n for _ in range(3)]
        for (u, v, r, g, b) in pts:
            f = _basis(u, v)
            for i in range(n):
                fi = f[i]
                for j in range(n):
                    ata[i][j] += fi * f[j]
                atb[0][i] += fi * r
                atb[1][i] += fi * g
                atb[2][i] += fi * b
        coef = [_solve([row[:] for row in ata], atb[c]) for c in range(3)]
        # отбросить выбросы (тень, блики мотива)
        kept = []
        for (u, v, r, g, b) in pts:
            f = _basis(u, v)
            pr = sum(f[i] * coef[0][i] for i in range(n))
            pg = sum(f[i] * coef[1][i] for i in range(n))
            pb = sum(f[i] * coef[2][i] for i in range(n))
            if max(abs(pr - r), abs(pg - g), abs(pb - b)) <= 14:
                kept.append((u, v, r, g, b))
        if len(kept) < 64:
            break
        pts = kept
    return coef


def render_gradient(coef, size):
    """Идеально гладкий градиент (без шума исходника), size — сторона квадрата."""
    small = 65
    im = Image.new("RGB", (small, small))
    p = im.load()
    n = 6
    for y in range(small):
        v = y / float(small - 1)
        for x in range(small):
            u = x / float(small - 1)
            f = _basis(u, v)
            col = []
            for c in range(3):
                val = sum(f[i] * coef[c][i] for i in range(n))
                col.append(max(0, min(255, int(round(val)))))
            p[x, y] = tuple(col)
    return im.resize((size, size), Image.BICUBIC)


def cut_motif(square, bg):
    """Чистая альфа-маска мотива: по отличию от гладкого фона + растушёвка + деконтаминация цвета."""
    w, h = square.size
    sp, bp = square.load(), bg.load()
    alpha = Image.new("L", (w, h), 0)
    ap = alpha.load()
    for y in range(h):
        for x in range(w):
            r, g, b = sp[x, y]
            br, bgc, bb = bp[x, y]
            d = max(abs(r - br), abs(g - bgc), abs(b - bb))
            if d <= 16:
                a = 0
            elif d >= 44:
                a = 255
            else:
                a = int(255 * (d - 16) / 28.0)
            ap[x, y] = a
    # чистим: медиана убирает одиночные точки фона, min/max — ровные края
    alpha = alpha.filter(ImageFilter.MedianFilter(5))
    alpha = alpha.filter(ImageFilter.MinFilter(3))
    alpha = alpha.filter(ImageFilter.MaxFilter(3))
    alpha = alpha.filter(ImageFilter.GaussianBlur(1.1))
    # за пределами скруглённого квадрата — прозрачно; край исходника (белый ореол
    # антиалиасинга) срезаем эрозией, иначе остаётся светлая рамка по периметру
    # MinFilter не эродирует у самой границы кадра (PIL зажимает края), поэтому
    # сжимаем маску с отступом: край исходника с белым ореолом уходит в ноль
    inset = 9
    rmask = rounded_mask(w, 0.232)
    inner = rmask.crop((inset, inset, w - inset, h - inset))
    rmask = Image.new("L", (w, h), 0)
    rmask.paste(inner, (inset, inset))
    alpha = Image.composite(alpha, Image.new("L", (w, h), 0), rmask)
    alpha = alpha.point(lambda v: 0 if v < 12 else v)

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    a2 = alpha.load()
    op = out.load()
    for y in range(h):
        for x in range(w):
            a = a2[x, y]
            if a == 0:
                continue
            r, g, b = sp[x, y]
            br, bgc, bb = bp[x, y]
            if a < 250:  # деконтаминация: снимаем синий фон с полупрозрачных краёв
                f = a / 255.0
                r = max(0, min(255, int(round(br + (r - br) / f))))
                g = max(0, min(255, int(round(bgc + (g - bgc) / f))))
                b = max(0, min(255, int(round(bb + (b - bb) / f))))
            op[x, y] = (r, g, b, a)
    return out


def bbox_crop(rgba, thresh=24, pad_frac=0.02):
    a = rgba.split()[3]
    box = a.point(lambda v: 255 if v > thresh else 0).getbbox()
    if not box:
        return rgba
    w, h = rgba.size
    pad = int(min(w, h) * pad_frac)
    box = (max(0, box[0] - pad), max(0, box[1] - pad), min(w, box[2] + pad), min(h, box[3] + pad))
    return rgba.crop(box)


def silhouette(rgba, color=(255, 255, 255)):
    w, h = rgba.size
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    rp, op = rgba.load(), out.load()
    for y in range(h):
        for x in range(w):
            a = rp[x, y][3]
            if a > 90:
                op[x, y] = (color[0], color[1], color[2], min(255, int(a * 1.35)))
    return out


def place_center(img, canvas_size, content_frac):
    """Кладёт img в центр канвы, вписав по большей стороне в content_frac от канвы."""
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    side = int(round(canvas_size * content_frac))
    w, h = img.size
    k = min(side / float(w), side / float(h))
    scaled = img.resize((max(1, int(round(w * k))), max(1, int(round(h * k)))), Image.LANCZOS)
    off = ((canvas_size - scaled.size[0]) // 2, (canvas_size - scaled.size[1]) // 2)
    canvas.paste(scaled, off, scaled)
    return canvas


def adaptive_composite(bg_small, fg_small, mask):
    """Собирает adaptive-иконку (bg + fg) и применяет маску формы."""
    ad = Image.new("RGBA", bg_small.size, (0, 0, 0, 0))
    ad.paste(bg_small.convert("RGBA"), (0, 0))
    ad.paste(fg_small, (0, 0), fg_small)
    ad.putalpha(mask)
    return ad


def squircle_mask(size, frac=0.30):
    m = Image.new("L", (size * 4, size * 4), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=int(size * 4 * frac), fill=255)
    return m.resize((size, size), Image.LANCZOS)


def main():
    square = crop_square(Image.open(SRC)).resize((S, S), Image.LANCZOS)
    planes = fit_gradient(square)
    bg_big = render_gradient(planes, S)
    motif = bbox_crop(cut_motif(square, bg_big))
    mono = silhouette(motif)

    SAFE = 0.54  # мотив по большей стороне ~58dp: целиком внутри круга 72dp и safe zone 66dp

    for name, k in DENS.items():
        d = os.path.join(RES, "mipmap-" + name)
        os.makedirs(d, exist_ok=True)
        # legacy 48dp
        px = int(48 * k)
        legacy = square.resize((px, px), Image.LANCZOS).convert("RGBA")
        legacy.putalpha(rounded_mask(px))
        legacy.save(os.path.join(d, "ic_launcher.png"))
        # adaptive layers
        cpx = int(108 * k)
        render_gradient(planes, cpx).save(os.path.join(d, "ic_launcher_bg.png"))
        place_center(motif, cpx, SAFE).save(os.path.join(d, "ic_launcher_foreground.png"))
        place_center(mono, cpx, SAFE).save(os.path.join(d, "ic_launcher_mono.png"))

    for name, k in DENS.items():
        d = os.path.join(RES, "drawable-" + name)
        os.makedirs(d, exist_ok=True)
        npx = int(24 * k)
        place_center(mono, npx, 0.96).save(os.path.join(d, "ic_stat_notify.png"))
        hpx = int(32 * k)
        hdr = square.resize((hpx, hpx), Image.LANCZOS).convert("RGBA")
        hdr.putalpha(rounded_mask(hpx))
        hdr.save(os.path.join(d, "ic_header.png"))

    # ---- превью: legacy 48dp, adaptive круг, adaptive сквиркл
    os.makedirs(BUILD, exist_ok=True)
    W, H = 900, 380
    prev = Image.new("RGB", (W, H), (24, 26, 32))
    dr = ImageDraw.Draw(prev)
    lab = ImageDraw.Draw(prev)

    leg = square.resize((192, 192), Image.LANCZOS).convert("RGBA")
    leg.putalpha(rounded_mask(192))
    prev.paste(leg, (40, 90), leg)
    lab.text((40, 300), "legacy 48dp", fill=(200, 205, 215))

    C = 432  # 108dp @ 4x, дальше показываем видимую область 72dp (как лончер)
    bg_small = render_gradient(planes, C)
    fg_small = place_center(motif, C, SAFE)
    vis = int(round(C * 72.0 / 108.0))
    o = (C - vis) // 2
    bgv = bg_small.crop((o, o, o + vis, o + vis))
    fgv = fg_small.crop((o, o, o + vis, o + vis))
    circ = Image.new("L", (vis, vis), 0)
    ImageDraw.Draw(circ).ellipse([0, 0, vis - 1, vis - 1], fill=255)
    ad_circle = adaptive_composite(bgv, fgv, circ).resize((288, 288), Image.LANCZOS)
    prev.paste(ad_circle, (300, 42), ad_circle)
    lab.text((330, 340), "adaptive (circle, 72dp visible)", fill=(200, 205, 215))

    ad_sq = adaptive_composite(bgv, fgv, squircle_mask(vis, 0.30)).resize((288, 288), Image.LANCZOS)
    prev.paste(ad_sq, (600, 42), ad_sq)
    lab.text((600, 340), "adaptive (squircle, 72dp visible)", fill=(200, 205, 215))

    prev.save(os.path.join(BUILD, "icon-preview.png"))

    # отдельные слои для осмотра
    fg_small.save(os.path.join(BUILD, "icon-fg-288.png"))
    bg_small.save(os.path.join(BUILD, "icon-bg-288.png"))
    motif.save(os.path.join(ROOT, "tools/icon/motif-cut.png"))
    print("owner icon written: motif %dx%d, planes=%s" % (motif.size[0], motif.size[1],
          [tuple(round(v, 1) for v in p) for p in planes]))


if __name__ == "__main__":
    main()
