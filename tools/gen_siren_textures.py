#!/usr/bin/env python3
"""Generate 32x32 industrial metal siren textures (valid RGBA PNG)."""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/gustline/textures/block"
SIZE = 32


def png(w, h, rows):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + bytes(row) for row in rows)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 6))
        + chunk(b"IEND", b"")
    )


def px(r, g, b, a=255):
    return (r, g, b, a)


def fill(g, x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1):
            if 0 <= x < SIZE and 0 <= y < SIZE:
                g[y][x] = c


def put(g, x, y, c):
    if 0 <= x < SIZE and 0 <= y < SIZE:
        g[y][x] = c


def bolt(g, x, y):
    put(g, x, y, METAL_HI)
    put(g, x + 1, y, METAL_LT)
    put(g, x, y + 1, METAL_LT)
    put(g, x + 1, y + 1, METAL_DK)


def seam_h(g, y, x0, x1, c=None):
    c = c or METAL_DK
    fill(g, x0, y, x1, y + 1, c)


def seam_v(g, x, y0, y1, c=None):
    c = c or METAL_DK
    fill(g, x, y0, x + 1, y1, c)


def save(name, grid):
    rows = [bytearray([v for p in row for v in p]) for row in grid]
    path = OUT / name
    data = png(SIZE, SIZE, rows)
    assert data[:8] == bytes([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A])
    path.write_bytes(data)
    print("wrote", path.name, path.stat().st_size)


def grid(c):
    return [[c for _ in range(SIZE)] for _ in range(SIZE)]


METAL = px(52, 54, 58)
METAL_MD = px(40, 42, 46)
METAL_DK = px(24, 25, 28)
METAL_LT = px(78, 80, 86)
METAL_HI = px(110, 112, 120)
SHADOW = px(16, 16, 18)
REC = px(10, 10, 12)
RED = px(150, 28, 24)
RED_HI = px(220, 48, 36)
RED_ON = px(255, 70, 42)
RED_GLOW = px(255, 140, 90)


def side(on=False):
    g = grid(METAL_DK)
    fill(g, 1, 1, 31, 31, METAL)
    fill(g, 2, 2, 30, 30, METAL_MD)
    # panel plate
    fill(g, 5, 6, 27, 26, METAL)
    seam_h(g, 6, 5, 27)
    seam_h(g, 25, 5, 27)
    seam_v(g, 5, 6, 26)
    seam_v(g, 26, 6, 26)
    seam_h(g, 15, 6, 26, METAL_DK)
    # recessed bay
    fill(g, 10, 10, 22, 22, SHADOW)
    fill(g, 11, 11, 21, 21, REC)
    fill(g, 12, 12, 20, 20, RED_ON if on else RED)
    if on:
        fill(g, 13, 13, 19, 19, RED_HI)
        fill(g, 14, 14, 18, 17, RED_GLOW)
    else:
        fill(g, 13, 13, 19, 15, RED_HI)
    for x, y in ((6, 7), (24, 7), (6, 23), (24, 23), (15, 7), (15, 23)):
        bolt(g, x, y)
    # top highlight
    fill(g, 1, 1, 31, 2, METAL_LT)
    return g


def top():
    g = grid(METAL_DK)
    fill(g, 2, 2, 30, 30, METAL)
    fill(g, 4, 4, 28, 28, METAL_MD)
    fill(g, 12, 12, 20, 20, METAL_LT)
    fill(g, 14, 14, 18, 18, METAL_HI)
    for x in range(4, 28, 6):
        for y in (4, 26):
            bolt(g, x, y)
        bolt(g, 4, x)
        bolt(g, 26, x)
    seam_h(g, 10, 4, 28)
    seam_h(g, 21, 4, 28)
    seam_v(g, 10, 4, 28)
    seam_v(g, 21, 4, 28)
    return g


def bottom():
    g = grid(SHADOW)
    fill(g, 3, 3, 29, 29, METAL_DK)
    fill(g, 8, 8, 24, 24, REC)
    return g


def pole():
    g = grid(METAL_DK)
    fill(g, 10, 0, 22, 32, METAL_MD)
    fill(g, 12, 0, 20, 32, METAL)
    fill(g, 14, 0, 18, 32, METAL_LT)
    for y in (4, 12, 20, 28):
        fill(g, 10, y, 22, y + 1, METAL_DK)
        bolt(g, 11, y - 1)
        bolt(g, 19, y - 1)
    fill(g, 12, 0, 13, 32, SHADOW)
    return g


def head():
    """Atlas for BER: metal plates + horn metal + dark recess + lamp."""
    g = grid(px(0, 0, 0, 0))
    # 0,0-16,16 metal housing
    fill(g, 0, 0, 16, 16, METAL_DK)
    fill(g, 1, 1, 15, 15, METAL)
    fill(g, 2, 2, 14, 14, METAL_MD)
    seam_h(g, 4, 2, 14)
    seam_h(g, 11, 2, 14)
    seam_v(g, 4, 2, 14)
    seam_v(g, 11, 2, 14)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        bolt(g, x, y)
    fill(g, 1, 1, 15, 2, METAL_LT)
    # 16,0-32,16 horn shell
    fill(g, 16, 0, 32, 16, METAL_MD)
    fill(g, 17, 1, 31, 15, METAL)
    fill(g, 18, 2, 30, 8, METAL_LT)
    fill(g, 19, 9, 29, 14, METAL_DK)
    for x in (18, 28):
        for y in (2, 12):
            bolt(g, x, y)
    # 0,16-16,32 dark recess / speaker
    fill(g, 0, 16, 16, 32, SHADOW)
    fill(g, 2, 18, 14, 30, REC)
    fill(g, 4, 20, 12, 28, px(6, 6, 8))
    fill(g, 6, 22, 10, 26, px(3, 3, 4))
    # concentric ring hint
    for i in range(2, 14):
        put(g, i, 18, METAL_DK)
        put(g, i, 29, METAL_DK)
        put(g, 2, 16 + i, METAL_DK)
        put(g, 13, 16 + i, METAL_DK)
    # 16,16-32,32 lamp
    fill(g, 16, 16, 32, 32, RED)
    fill(g, 18, 18, 30, 24, RED_HI)
    fill(g, 20, 20, 28, 23, RED_GLOW)
    fill(g, 18, 25, 30, 30, px(90, 16, 14))
    return g


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    save("tornado_siren_side.png", side(False))
    save("tornado_siren_side_on.png", side(True))
    save("tornado_siren_top.png", top())
    save("tornado_siren_bottom.png", bottom())
    save("tornado_siren_pole.png", pole())
    save("tornado_siren_head.png", head())


if __name__ == "__main__":
    main()
