#!/usr/bin/env python3
"""Положить classes.dex внутрь APK (замена утилиты zip -j, которой может не быть в системе).

Использование: add_dex.py <apk> <classes.dex>
Файл переписывается на месте: все прежние записи сохраняются, classes.dex заменяется/добавляется.
"""
import shutil
import sys
import zipfile


def main():
    if len(sys.argv) != 3:
        print("usage: add_dex.py <apk> <classes.dex>", file=sys.stderr)
        return 2
    apk, dex = sys.argv[1], sys.argv[2]
    tmp = apk + ".dex.zip"
    with zipfile.ZipFile(apk, "r") as zin:
        items = [(i, zin.read(i.filename)) for i in zin.infolist()]
    with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as zout:
        for info, data in items:
            if info.filename == "classes.dex":
                continue
            zi = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zout.writestr(zi, data)
        with open(dex, "rb") as f:
            zi = zipfile.ZipInfo("classes.dex", date_time=(2026, 1, 1, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zi.external_attr = 0o644 << 16
            zout.writestr(zi, f.read())
    shutil.move(tmp, apk)
    return 0


if __name__ == "__main__":
    sys.exit(main())
