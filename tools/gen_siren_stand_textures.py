#!/usr/bin/env python3
"""Dark industrial stand textures (32x32) — no block-panel / red face look."""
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
    for y in range(max(0, y0), min(SIZE, y1)):
        for x in range(max(0, x0), min(SIZE, x1)):
            g[y][x] = c


def put(g, x, y, c):
    if 0 <= x < SIZE and 0 <= y < SIZE:
        g[y][x] = c


def bolt(g, x, y):
    put(g, x, y, HI)
    put(g, x + 1, y, LT)
    put(g, x, y + 1, LT)
    put(g, x + 1, y + 1, DK)


def save(name, grid):
    rows = [bytearray([v for p in row for v in p]) for row in grid]
    path = OUT / name
    data = png(SIZE, SIZE, rows)
    assert data[:8] == bytes([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A])
    path.write_bytes(data)
    print("wrote", path.name, path.stat().st_size)


def grid(c):
    return [[c for _ in range(SIZE)] for _ in range(SIZE)]


DK = px(22, 23, 26)
MD = px(34, 36, 40)
BASE = px(42, 44, 48)
LT = px(68, 70, 76)
HI = px(96, 98, 104)
EDGE = px(14, 14, 16)


def side():
    g = grid(DK)
    fill(g, 0, 0, 32, 32, MD)
    fill(g, 1, 1, 31, 31, BASE)
    # horizontal panel seams only — no red window
    for y in (8, 16, 24):
        fill(g, 1, y, 31, y + 1, DK)
    for x in (8, 16, 24):
        fill(g, x, 1, x + 1, 31, DK)
    fill(g, 1, 1, 31, 2, LT)
    for x, y in ((3, 3), (27, 3), (3, 27), (27, 27), (15, 3), (15, 27)):
        bolt(g, x, y)
    return g


def side_on():
    # same metal; tiny amber status strip only (not a block face)
    g = side()
    fill(g, 12, 14, 20, 18, px(120, 36, 28))
    fill(g, 13, 15, 19, 17, px(200, 60, 40))
    return g


def top():
    g = grid(DK)
    fill(g, 0, 0, 32, 32, MD)
    fill(g, 2, 2, 30, 30, BASE)
    fill(g, 10, 10, 22, 22, LT)
    fill(g, 13, 13, 19, 19, HI)
    for i in range(4, 28, 8):
        bolt(g, i, 4)
        bolt(g, i, 26)
        bolt(g, 4, i)
        bolt(g, 26, i)
    fill(g, 2, 2, 30, 3, LT)
    return g


def bottom():
    g = grid(EDGE)
    fill(g, 2, 2, 30, 30, DK)
    fill(g, 8, 8, 24, 24, EDGE)
    return g


def pole():
    g = grid(DK)
    fill(g, 11, 0, 21, 32, MD)
    fill(g, 12, 0, 20, 32, BASE)
    fill(g, 14, 0, 18, 32, LT)
    fill(g, 12, 0, 13, 32, EDGE)
    for y in (5, 13, 21, 29):
        fill(g, 11, y, 21, y + 1, DK)
        bolt(g, 12, y - 1)
        bolt(g, 18, y - 1)
    return g


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    save("tornado_siren_side.png", side())
    save("tornado_siren_side_on.png", side_on())
    save("tornado_siren_top.png", top())
    save("tornado_siren_bottom.png", bottom())
    save("tornado_siren_pole.png", pole())


if __name__ == "__main__":
    main()
