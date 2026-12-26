#!/usr/bin/env python3
"""zipalign-замена: выравнивает STORED-записи APK по границе 4 байта (для aarch64-песочницы,
где x86-бинарник zipalign не запускается).

Использование: zipalign.py <in.apk> <out.apk> [alignment]
"""
import sys
import zipfile
import zlib

ALIGN = 4


def main():
    src, dst = sys.argv[1], sys.argv[2]
    align = int(sys.argv[3]) if len(sys.argv) > 3 else ALIGN
    zin = zipfile.ZipFile(src)
    out = open(dst, 'wb')
    central = []
    offset = 0

    for info in zin.infolist():
        data = zin.read(info.filename)
        method = info.compress_type
        if info.filename.endswith('.so') or method == zipfile.ZIP_STORED:
            method = zipfile.ZIP_STORED
            comp = data
        else:
            co = zlib.compressobj(9, zlib.DEFLATED, -15)
            comp = co.compress(data) + co.flush()
        crc = zlib.crc32(data) & 0xFFFFFFFF
        name = info.filename.encode('utf-8')
        extra = b''
        header_len = 30 + len(name)
        if method == zipfile.ZIP_STORED:
            pad = (align - ((offset + header_len) % align)) % align
            extra = b'\x00' * pad
        flags = 0x800 if any(ord(ch) > 127 for ch in info.filename) else 0
        local = bytearray()
        local += b'PK\x03\x04'
        local += (20).to_bytes(2, 'little')          # version needed
        local += flags.to_bytes(2, 'little')
        local += method.to_bytes(2, 'little')
        local += (0).to_bytes(2, 'little')           # time
        local += (0x0021).to_bytes(2, 'little')      # date 1980-01-01
        local += crc.to_bytes(4, 'little')
        local += len(comp).to_bytes(4, 'little')
        local += len(data).to_bytes(4, 'little')
        local += len(name).to_bytes(2, 'little')
        local += len(extra).to_bytes(2, 'little')
        local += name + extra
        out.write(bytes(local))
        out.write(comp)
        central.append((name, flags, method, crc, len(comp), len(data), offset, info))
        offset += len(local) + len(comp)

    cd_start = offset
    for (name, flags, method, crc, csize, usize, off, info) in central:
        rec = bytearray()
        rec += b'PK\x01\x02'
        rec += (20).to_bytes(2, 'little')
        rec += (20).to_bytes(2, 'little')
        rec += flags.to_bytes(2, 'little')
        rec += method.to_bytes(2, 'little')
        rec += (0).to_bytes(2, 'little')
        rec += (0x0021).to_bytes(2, 'little')
        rec += crc.to_bytes(4, 'little')
        rec += csize.to_bytes(4, 'little')
        rec += usize.to_bytes(4, 'little')
        rec += len(name).to_bytes(2, 'little')
        rec += (0).to_bytes(2, 'little')             # extra len
        rec += (0).to_bytes(2, 'little')             # comment len
        rec += (0).to_bytes(2, 'little')             # disk
        rec += (0).to_bytes(2, 'little')             # internal attrs
        rec += (0o100644 << 16).to_bytes(4, 'little')
        rec += off.to_bytes(4, 'little')
        rec += name
        out.write(bytes(rec))
        offset += len(rec)

    eocd = bytearray()
    eocd += b'PK\x05\x06'
    eocd += (0).to_bytes(2, 'little')
    eocd += (0).to_bytes(2, 'little')
    eocd += len(central).to_bytes(2, 'little')
    eocd += len(central).to_bytes(2, 'little')
    eocd += (offset - cd_start).to_bytes(4, 'little')
    eocd += cd_start.to_bytes(4, 'little')
    eocd += (0).to_bytes(2, 'little')
    out.write(bytes(eocd))
    out.close()
    print('aligned %s -> %s (%d entries)' % (src, dst, len(central)))


if __name__ == '__main__':
    main()
