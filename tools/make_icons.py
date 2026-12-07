# -*- coding: utf-8 -*-
"""Uyg'ot ilovasi uchun launcher PNG belgilarini yaratadi.

Tashqi kutubxonalarsiz: faqat zlib + struct. 3x supersampling bilan.
Chizma: to'q fon + sariq uyg'otuvchi soat gardishi + oq diafragma.

Ishlatish:  python make_icons.py [res]
"""
import math
import os
import struct
import sys
import zlib

SS = 3

BG = (0x0E, 0x11, 0x16)
AMBER = (0xFF, 0xB0, 0x20)
INK = (0xE8, 0xEC, 0xF2)

# birlik koordinatalar (0..1)
C = (0.500, 0.648)
R_OUT = 0.325
R_IN = 0.270
AP_R = 0.088
BELL_R = 0.072
BELL_C = [(0.287, 0.272), (0.713, 0.272)]
LEAF_W = 0.020
LEAF_LEN = 0.168


def rounded_square(x, y, r):
    if r <= x <= 1 - r:
        return 0.0 <= y <= 1.0
    if r <= y <= 1 - r:
        return 0.0 <= x <= 1.0
    cx = r if x < r else 1 - r
    cy = r if y < r else 1 - r
    return (x - cx) ** 2 + (y - cy) ** 2 <= r * r


def seg_dist(px, py, ax, ay, bx, by):
    """Nuqtadan kesmagacha masofa."""
    dx, dy = bx - ax, by - ay
    d2 = dx * dx + dy * dy
    if d2 <= 1e-12:
        return math.hypot(px - ax, py - ay)
    t = ((px - ax) * dx + (py - ay) * dy) / d2
    if t < 0.0:
        t = 0.0
    elif t > 1.0:
        t = 1.0
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def leaves():
    """Diafragma barglarining uchlari: 3 ta yo'nalish."""
    out = []
    for k in range(3):
        a = -math.pi / 2 + k * (2 * math.pi / 3)
        out.append((C[0] + LEAF_LEN * math.cos(a),
                    C[1] + LEAF_LEN * math.sin(a)))
    return out


LEAF_TIPS = leaves()


def shade(ux, uy):
    """Pikselning rangini qaytaradi yoki None (shaffof)."""
    if not rounded_square(ux, uy, 0.215):
        return None

    col = BG

    # qo'ng'iroqchalar (fon ustida, gardishdan oldin)
    for bx, by in BELL_C:
        if (ux - bx) ** 2 + (uy - by) ** 2 <= BELL_R ** 2:
            col = AMBER

    # soat gardishi (halqa)
    d = math.hypot(ux - C[0], uy - C[1])
    if R_IN <= d <= R_OUT:
        col = AMBER

    # diafragma barglari
    for tx, ty in LEAF_TIPS:
        if seg_dist(ux, uy, C[0], C[1], tx, ty) <= LEAF_W:
            col = INK

    # markaziy aylana
    if d <= AP_R:
        col = INK

    return col


def render(size):
    big = size * SS
    rows = []
    for py in range(size):
        row = bytearray()
        for px in range(size):
            rs = gs = bs = 0
            cov = 0
            for sy in range(SS):
                for sx in range(SS):
                    ux = (px * SS + sx + 0.5) / big
                    uy = (py * SS + sy + 0.5) / big
                    col = shade(ux, uy)
                    if col is None:
                        continue
                    rs += col[0]
                    gs += col[1]
                    bs += col[2]
                    cov += 1
            n = SS * SS
            if cov == 0:
                row += b'\x00\x00\x00\x00'
            else:
                a = (cov * 255) // n
                row += bytes((rs // cov, gs // cov, bs // cov, a))
        rows.append(bytes(row))
    return rows


def write_png(path, size, rows):
    raw = b''.join(b'\x00' + r for r in rows)

    def chunk(tag, data):
        c = tag + data
        return (struct.pack('>I', len(data)) + c
                + struct.pack('>I', zlib.crc32(c) & 0xFFFFFFFF))

    ihdr = struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0)
    png = (b'\x89PNG\r\n\x1a\n'
           + chunk(b'IHDR', ihdr)
           + chunk(b'IDAT', zlib.compress(raw, 9))
           + chunk(b'IEND', b''))
    f = open(path, 'wb')
    try:
        f.write(png)
    finally:
        f.close()


def main():
    res = sys.argv[1] if len(sys.argv) > 1 else 'res'
    targets = [('mipmap-mdpi', 48), ('mipmap-hdpi', 72), ('mipmap-xhdpi', 96),
               ('mipmap-xxhdpi', 144), ('mipmap-xxxhdpi', 192)]
    for folder, size in targets:
        d = os.path.join(res, folder)
        if not os.path.isdir(d):
            os.makedirs(d)
        rows = render(size)
        write_png(os.path.join(d, 'ic_launcher.png'), size, rows)
        print('yozildi: %s/ic_launcher.png (%dx%d)' % (folder, size, size))


if __name__ == '__main__':
    main()
