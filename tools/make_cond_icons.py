#!/usr/bin/env python3
"""1.0.19: набор значков погоды владельца (tools/icons-manila2) -> cond_*.png в 5 плотностях.

Источник: tools/icons-manila2/*.png — 20 готовых PNG 256x256 с прозрачностью, вырезанных
из листа владельца (цветные, в приложении НЕ тонируются). Используются 12 из 20.

Маппинг «слот приложения -> файл набора»:
    cond_sun          <- sunny           (WMO 0, ясно)
    cond_sun_cloud    <- partly_cloudy   (WMO 1-2, малооблачно)
    cond_cloud        <- cloudy          (WMO 3 и всё неизвестное)
    cond_fog          <- fog             (WMO 45, 48)
    cond_drizzle      <- light_rain      (WMO 51-55, морось)
    cond_drizzle_ice  <- sleet           (WMO 56, 57, ледяная морось)
    cond_rain         <- rain            (WMO 61-65, 80-82)
    cond_rain_ice     <- hail            (WMO 66, 67, ледяной дождь)
    cond_snow         <- snow            (WMO 71-77, 85, 86)
    cond_storm        <- thunderstorm    (WMO 95-99)
    cond_clear_night  <- clear_night     (ночью, is_day=0, ясно)
    cond_cloudy_night <- cloudy_night    (ночью, is_day=0, малооблачно)

Плотности (база 64 dp, как в 1.0.19): xxxhdpi 440 px (1.0.20; было 256), xxhdpi 330
(было 192), xhdpi 128, hdpi 96, mdpi 64.

Нормализация (1.0.14, сохранена): прозрачные поля обрезаются по боксу alpha >= 8, затем
значок вписывается в квадратную канву так, чтобы max-сторона непрозрачного бокса была
равна FILL = 68/72 канвы и бокс стоял по центру. Без этого облако оказывалось вдвое
мельче солнца при одинаковом слоте.

Запуск: python3 tools/make_cond_icons.py   (из корня проекта)
"""
import os
import sys

from PIL import Image
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "tools", "icons-manila2")
RES = os.path.join(ROOT, "app", "res")

# 1.0.19: база значка — 64 dp (раньше 24 dp), xxxhdpi = 256 px
# 1.0.20: иконка виджета масштабируется до 250 %: слот 44dp × 2.5 = 110dp, на xxxhdpi
# (density 3.5) это 385 px, на density 4.0 — 440 px. Поэтому xxxhdpi = 440 px,
# xxhdpi = 330 px (было 256/192). Мастер набора — 256 px, старшие плотности
# получаются тем же нормализованным Ланцошем (resize_rgba), без апскейла «в лоб».
DENS = {"mdpi": 64, "hdpi": 96, "xhdpi": 128, "xxhdpi": 330, "xxxhdpi": 440}

# 1.0.14: непрозрачный бокс любого значка занимает 68 из 72 единиц канвы (0.944)
FILL = 68.0 / 72.0

# alpha-порог «непрозрачного» бокса — тот же, что в SelfTest (S14)
ALPHA_MIN = 8

ICONS = [
    ("cond_sun", "sunny"),
    ("cond_sun_cloud", "partly_cloudy"),
    ("cond_cloud", "cloudy"),
    ("cond_fog", "fog"),
    ("cond_drizzle", "light_rain"),
    ("cond_drizzle_ice", "sleet"),
    ("cond_rain", "rain"),
    ("cond_rain_ice", "hail"),
    ("cond_snow", "snow"),
    ("cond_storm", "thunderstorm"),
    ("cond_clear_night", "clear_night"),
    ("cond_cloudy_night", "cloudy_night"),
]


def bbox_of(img, alpha_min=ALPHA_MIN):
    """Бокс пикселей с alpha >= alpha_min (левый, верхний, правый+1, нижний+1)."""
    a = img.split()[3].point(lambda v: 255 if v >= alpha_min else 0)
    return a.getbbox()


def resize_rgba(img, nw, nh):
    """Ресайз RGBA с предумножением альфы (без тёмной каймы на прозрачных краях)."""
    arr = np.asarray(img, dtype=np.float32) / 255.0
    al = arr[:, :, 3:4]
    pm = np.concatenate([arr[:, :, :3] * al, al], axis=2)
    chans = []
    for i in range(4):
        c = Image.fromarray((pm[:, :, i] * 255.0 + 0.5).astype("uint8"), "L")
        chans.append(c.resize((nw, nh), Image.LANCZOS))
    out = [np.asarray(c, dtype=np.float32) for c in chans]
    a2 = out[3][..., None]
    rgb = []
    for i in range(3):
        v = np.where(a2 > 0.5, out[i][..., None] * 255.0 / np.maximum(a2, 1.0), 0.0)
        rgb.append(np.clip(v, 0, 255).astype("uint8")[:, :, 0])
    alpha = np.clip(out[3], 0, 255).astype("uint8")
    return Image.fromarray(np.dstack([rgb[0], rgb[1], rgb[2], alpha]), "RGBA")


def normalize(img, size):
    """Обрезать прозрачные поля и вписать непрозрачный бокс в канву size x size:
    max-сторона бокса = round(size * FILL), бокс по центру. Возвращает готовый квадрат."""
    bb = bbox_of(img)
    if bb is None:
        raise SystemExit("пустой значок")
    cut = img.crop(bb)
    w, h = cut.size
    tgt = max(1, int(round(size * FILL)))
    nw = nh = tgt
    out = None
    for _ in range(6):
        k = tgt / float(max(w, h))
        nw = max(1, int(round(w * k)))
        nh = max(1, int(round(h * k)))
        if max(nw, nh) != tgt:
            if w >= h:
                nw = tgt
                nh = max(1, int(round(h * tgt / float(w))))
            else:
                nh = tgt
                nw = max(1, int(round(w * tgt / float(h))))
        out = resize_rgba(cut, nw, nh)
        # Ланцош может «съесть» крайние полупрозрачные пиксели: бокс alpha>=8 стал меньше
        # цели — подтягиваем размер, пока max-сторона бокса не станет ровно tgt
        bb2 = bbox_of(out)
        if bb2 is None:
            raise SystemExit("значок исчез после ресайза")
        bw, bh = bb2[2] - bb2[0], bb2[3] - bb2[1]
        if max(bw, bh) == tgt:
            break
        cut = out.crop(bb2)
        w, h = cut.size
    bb3 = bbox_of(out) or (0, 0, out.size[0], out.size[1])
    out = out.crop(bb3)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ox = (size - out.size[0]) // 2
    oy = (size - out.size[1]) // 2
    canvas.paste(out, (ox, oy))
    return canvas


def main():
    if not os.path.isdir(SRC):
        raise SystemExit("нет каталога с набором: " + SRC)
    total = 0
    for slot, src_name in ICONS:
        src = os.path.join(SRC, src_name + ".png")
        if not os.path.isfile(src):
            raise SystemExit("нет исходника: " + src)
        master = Image.open(src).convert("RGBA")
        for dens, size in DENS.items():
            img = normalize(master, size)
            d = os.path.join(RES, "drawable-" + dens)
            if not os.path.isdir(d):
                os.makedirs(d)
            img.save(os.path.join(d, slot + ".png"), optimize=True)
            total += 1
    print("готово: %d PNG (%d значков x %d плотностей)" % (total, len(ICONS), len(DENS)))


if __name__ == "__main__":
    sys.exit(main())
