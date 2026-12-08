#!/usr/bin/env python3
"""Generate 32x32 rocky meteorite texture with lava cracks."""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/gustline/textures/entity"


def png(w, h, rows):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + bytes(row) for row in rows)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 9))
        + chunk(b"IEND", b"")
    )


def px(r, g, b, a=255):
    return (r, g, b, a)


def hash2(x, y):
    n = (x * 374761393 + y * 668265263) & 0x7FFFFFFF
    n = (n ^ (n >> 13)) * 1274126177
    return (n ^ (n >> 16)) & 0xFF


STONE = [
    px(28, 26, 24),
    px(36, 32, 30),
    px(44, 40, 36),
    px(22, 20, 18),
    px(52, 46, 40),
    px(18, 16, 15),
]
CRACK_DK = px(90, 28, 8)
CRACK = px(180, 54, 12)
CRACK_HI = px(255, 140, 32)
CRACK_CORE = px(255, 220, 120)


def main():
    w = h = 32
    grid = [[STONE[hash2(x, y) % len(STONE)] for x in range(w)] for y in range(h)]

    # uneven rocky blotches
    for y in range(h):
        for x in range(w):
            n = hash2(x * 3, y * 5)
            if n > 210:
                grid[y][x] = STONE[n % 3]
            elif n < 40:
                r, g, b, a = grid[y][x]
                grid[y][x] = px(max(0, r - 10), max(0, g - 10), max(0, b - 8), a)

    cracks = [
        [(4, 2), (6, 5), (7, 9), (9, 12), (10, 16), (12, 20), (14, 24), (15, 28)],
        [(28, 3), (25, 6), (22, 10), (20, 14), (18, 18), (17, 22), (16, 26)],
        [(2, 20), (5, 22), (9, 23), (13, 22), (17, 21), (21, 22), (25, 24), (29, 27)],
        [(14, 4), (15, 8), (16, 12), (18, 15), (21, 17), (24, 19)],
        [(8, 28), (10, 25), (12, 22), (13, 18)],
    ]
    for path in cracks:
        for i in range(len(path) - 1):
            x0, y0 = path[i]
            x1, y1 = path[i + 1]
            steps = max(abs(x1 - x0), abs(y1 - y0), 1)
            for s in range(steps + 1):
                t = s / steps
                x = int(round(x0 + (x1 - x0) * t))
                y = int(round(y0 + (y1 - y0) * t))
                for dy in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        xx, yy = x + dx, y + dy
                        if 0 <= xx < w and 0 <= yy < h:
                            dist = abs(dx) + abs(dy)
                            if dist == 0:
                                grid[yy][xx] = CRACK_CORE
                            elif dist == 1:
                                grid[yy][xx] = CRACK_HI if hash2(xx, yy) > 120 else CRACK
                            else:
                                if hash2(xx + 3, yy + 7) > 160:
                                    grid[yy][xx] = CRACK_DK

    # hot spots
    for cx, cy in ((7, 9), (20, 14), (13, 22), (24, 19)):
        if 0 <= cx < w and 0 <= cy < h:
            grid[cy][cx] = CRACK_CORE
            for dy in (-1, 0, 1):
                for dx in (-1, 0, 1):
                    xx, yy = cx + dx, cy + dy
                    if 0 <= xx < w and 0 <= yy < h and (dx or dy):
                        grid[yy][xx] = CRACK_HI

    rows = [bytearray([v for p in row for v in p]) for row in grid]
    OUT.mkdir(parents=True, exist_ok=True)
    path = OUT / "meteorite.png"
    path.write_bytes(png(w, h, rows))
    print("wrote", path)


if __name__ == "__main__":
    main()
