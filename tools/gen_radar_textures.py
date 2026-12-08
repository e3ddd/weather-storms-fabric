#!/usr/bin/env python3
"""Generate Minecraft-style 16x16 radar block textures (PNG RGBA)."""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/gustline/textures/block"


def png(w, h, rgba_rows):
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = b"".join(b"\x00" + bytes(row) for row in rgba_rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")


def px(r, g, b, a=255):
    return (r, g, b, a)


def fill(grid, x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1):
            if 0 <= x < len(grid[0]) and 0 <= y < len(grid):
                grid[y][x] = c


def rect(grid, x0, y0, x1, y1, c):
    fill(grid, x0, y0, x1, y0 + 1, c)
    fill(grid, x0, y1 - 1, x1, y1, c)
    fill(grid, x0, y0, x0 + 1, y1, c)
    fill(grid, x1 - 1, y0, x1, y1, c)


def save(name, grid):
    rows = [bytearray([v for p in row for v in p]) for row in grid]
    path = OUT / name
    path.write_bytes(png(len(grid[0]), len(grid), rows))
    print("wrote", path)


def new_grid(w=16, h=16, c=px(0, 0, 0, 0)):
    return [[c for _ in range(w)] for _ in range(h)]


# Palette
METAL_DK = px(28, 28, 30)
METAL = px(42, 42, 46)
METAL_MD = px(58, 58, 62)
METAL_LT = px(78, 78, 84)
METAL_HI = px(98, 98, 104)
BLACK = px(12, 12, 14)
ORANGE = px(232, 118, 28)
ORANGE_HI = px(255, 168, 54)
ORANGE_DK = px(160, 70, 16)
PANEL = px(22, 22, 24)
SCREEN_BG = px(8, 18, 10)
SCREEN = px(34, 140, 48)
SCREEN_HI = px(90, 220, 80)
TWISTER_ACCENT = px(48, 160, 72)
STORM_ACCENT = px(40, 96, 180)


def side_texture(accent_name):
    g = new_grid(16, 16, METAL)
    # bottom platform stripe
    fill(g, 0, 14, 16, 16, METAL_DK)
    fill(g, 0, 14, 16, 15, METAL_MD)
    # layered panel bands
    fill(g, 1, 2, 15, 13, METAL_DK)
    fill(g, 2, 3, 14, 12, PANEL)
    # recessed orange square
    fill(g, 5, 5, 11, 11, BLACK)
    fill(g, 6, 6, 10, 10, ORANGE_DK)
    fill(g, 6, 6, 10, 7, ORANGE_HI)
    fill(g, 6, 7, 9, 9, ORANGE)
    fill(g, 7, 8, 8, 9, ORANGE_HI)
    # rivets / bolts
    for x, y in ((2, 3), (13, 3), (2, 11), (13, 11)):
        g[y][x] = METAL_LT
    # top lip
    fill(g, 0, 0, 16, 2, METAL_MD)
    fill(g, 0, 0, 16, 1, METAL_LT)
    # side edge shading
    fill(g, 0, 0, 1, 16, METAL_DK)
    fill(g, 15, 0, 16, 16, METAL_HI)
    if accent_name == "storm":
        fill(g, 3, 1, 5, 2, STORM_ACCENT)
    else:
        fill(g, 3, 1, 5, 2, TWISTER_ACCENT)
    return g


def top_texture(kind):
    g = new_grid(16, 16, METAL_MD)
    fill(g, 0, 0, 16, 16, METAL_DK)
    fill(g, 1, 1, 15, 15, METAL)
    fill(g, 2, 2, 14, 14, METAL_MD)
    # mount plate
    fill(g, 5, 5, 11, 11, METAL_DK)
    fill(g, 6, 6, 10, 10, METAL_LT)
    fill(g, 7, 7, 9, 9, BLACK)
    # corner bolts
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        g[y][x] = METAL_HI
    # small status screen
    if kind == "storm":
        fill(g, 3, 3, 6, 6, SCREEN_BG)
        g[4][4] = SCREEN
        g[4][5] = SCREEN_HI
    else:
        fill(g, 3, 3, 6, 6, SCREEN_BG)
        g[4][4] = TWISTER_ACCENT
        g[4][5] = SCREEN_HI
    return g


def bottom_texture():
    g = new_grid(16, 16, METAL_DK)
    fill(g, 1, 1, 15, 15, BLACK)
    fill(g, 2, 2, 14, 14, METAL_DK)
    for x in range(3, 13, 3):
        for y in range(3, 13, 3):
            g[y][x] = METAL
    return g


def mount_texture():
    g = new_grid(16, 16, METAL_MD)
    fill(g, 0, 0, 16, 16, METAL_DK)
    fill(g, 4, 0, 12, 16, METAL)
    fill(g, 6, 0, 10, 16, METAL_LT)
    fill(g, 7, 0, 9, 16, METAL_HI)
    # ring marks
    for y in (2, 8, 14):
        fill(g, 4, y, 12, y + 1, METAL_DK)
    return g


def antenna_texture():
    """32x32 lattice with transparent square holes."""
    w = h = 32
    g = new_grid(w, h, px(0, 0, 0, 0))
    frame = px(18, 18, 20, 255)
    bar = px(30, 30, 34, 255)
    hi = px(55, 55, 60, 255)
    # outer frame
    fill(g, 0, 0, w, 2, frame)
    fill(g, 0, h - 2, w, h, frame)
    fill(g, 0, 0, 2, h, frame)
    fill(g, w - 2, 0, w, h, frame)
    # grid bars every 4 px, leaving 2x2 transparent cells
    for i in range(0, w, 4):
        fill(g, i, 0, i + 1, h, bar)
        fill(g, 0, i, w, i + 1, bar)
    # highlight top/left of frame
    fill(g, 0, 0, w, 1, hi)
    fill(g, 0, 0, 1, h, hi)
    # thicker mid cross for strength
    fill(g, 15, 0, 17, h, frame)
    fill(g, 0, 15, w, 17, frame)
    return g


def antenna_side_texture():
    g = new_grid(16, 16, px(0, 0, 0, 0))
    fill(g, 6, 0, 10, 16, px(22, 22, 24, 255))
    fill(g, 7, 0, 9, 16, px(40, 40, 44, 255))
    return g


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    save("storm_radar_side.png", side_texture("storm"))
    save("twister_radar_side.png", side_texture("twister"))
    save("storm_radar_top.png", top_texture("storm"))
    save("twister_radar_top.png", top_texture("twister"))
    save("radar_bottom.png", bottom_texture())
    save("radar_mount.png", mount_texture())
    save("radar_antenna.png", antenna_texture())
    save("radar_antenna_edge.png", antenna_side_texture())
    # keep legacy particle-friendly copies
    save("storm_radar.png", side_texture("storm"))
    save("twister_radar.png", side_texture("twister"))


if __name__ == "__main__":
    main()
