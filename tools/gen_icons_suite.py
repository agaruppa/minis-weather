#!/usr/bin/env python3
"""Иконки Minis Weather из набора владельца icons-v2 (2026-12-25).

Обёртка над общим генератором набора:
    /var/minis/shared/icon-suite/tools/gen_app_icons.py minis-weather app/res --header

Источники (копии лежат рядом, tools/icon/owner-suite/, и в наборе):
  minis-weather-512.png         цветная иконка 512x512, скруглённый квадрат, прозрачные углы
  minis-weather-bg.txt          цвет фона (#DDBD91) для adaptive background
  minis-weather-glyph-512.png   монохромный глиф (белый, альфа = знак)

Пишет:
  app/res/mipmap-{mdpi..xxxhdpi}/ic_launcher.png            legacy 48dp (скруглённые углы)
  app/res/mipmap-{...}/ic_launcher_round.png                legacy 48dp, круглая маска
  app/res/mipmap-{...}/ic_launcher_foreground.png           adaptive foreground 108dp (432px @xxxhdpi)
  app/res/mipmap-{...}/ic_launcher_mono.png                 monochrome (белый глиф, safe zone 66/108)
  app/res/drawable-{...}/ic_header.png                      иконка в шапке 32dp (скруглённые углы)

Фон adaptive — сплошной цвет @color/ic_launcher_background (drawable/ic_launcher_background.xml);
per-density ic_launcher_bg.png больше не нужны и удаляются генератором.
XML-ресурсы (colors, mipmap-anydpi-v26) пишет tools/gen_res.py.

НЕ трогает: res/drawable-*/ic_stat_notify.png (smallIcon уведомления) и значки погоды cond_*.
"""
import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GEN = "/var/minis/shared/icon-suite/tools/gen_app_icons.py"


def main():
    res = os.path.join(ROOT, "app", "res")
    rc = subprocess.call([sys.executable, GEN, "minis-weather", res, "--header"])
    raise SystemExit(rc)


if __name__ == "__main__":
    main()
