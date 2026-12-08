#!/usr/bin/env python3
"""Generate radar lattice PNGs and a looping tornado siren OGG."""
import math
import struct
import subprocess
import tempfile
import wave
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BLOCK = ROOT / "src/main/resources/assets/gustline/textures/block"
SOUNDS = ROOT / "src/main/resources/assets/gustline/sounds/block"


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


def save_png(path, grid):
    rows = [bytearray([c for px in row for c in px]) for row in grid]
    path.write_bytes(png(len(grid[0]), len(grid), rows))
    print("wrote", path, path.stat().st_size)


def lattice(size=32):
    g = [[(0, 0, 0, 0) for _ in range(size)] for _ in range(size)]
    frame = (22, 22, 26, 255)
    bar = (38, 38, 44, 255)
    hi = (70, 70, 78, 255)
    cell = 4
    for y in range(size):
        for x in range(size):
            edge = x < 2 or y < 2 or x >= size - 2 or y >= size - 2
            grid_line = (x % cell == 0) or (y % cell == 0)
            if edge:
                g[y][x] = frame
            elif grid_line:
                g[y][x] = bar
    for i in range(size):
        g[0][i] = hi
        g[i][0] = hi
        g[size // 2 - 1][i] = frame
        g[size // 2][i] = frame
        g[i][size // 2 - 1] = frame
        g[i][size // 2] = frame
    return g


def edge_tex():
    g = [[(0, 0, 0, 0) for _ in range(16)] for _ in range(16)]
    for y in range(16):
        for x in range(6, 10):
            g[y][x] = (28, 28, 32, 255) if x in (6, 9) else (48, 48, 54, 255)
    return g


def write_siren_wav(path: Path, seconds=4.0, sr=22050):
    """Rising/falling outdoor-siren style tone, normalized loud but not clipped."""
    n = int(seconds * sr)
    samples = []
    for i in range(n):
        t = i / sr
        # 4s cycle: rise then fall between ~550-900 Hz
        phase01 = (t % 4.0) / 4.0
        sweep = 0.5 - 0.5 * math.cos(phase01 * math.tau)
        freq = 560.0 + 340.0 * sweep
        # slight overtone for "air raid" character
        amp = 0.55 * math.sin(2 * math.pi * freq * t)
        amp += 0.22 * math.sin(2 * math.pi * freq * 2.0 * t)
        amp += 0.08 * math.sin(2 * math.pi * freq * 3.0 * t)
        # soft attack/release within loop
        env = 0.85 + 0.15 * math.sin(phase01 * math.pi)
        samples.append(max(-1.0, min(1.0, amp * env)))
    # normalize peak to ~0.92
    peak = max(abs(s) for s in samples) or 1.0
    gain = 0.92 / peak
    with wave.open(str(path), "w") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sr)
        frames = b"".join(struct.pack("<h", int(s * gain * 32767)) for s in samples)
        wf.writeframes(frames)


def wav_to_ogg(wav: Path, ogg: Path):
    import imageio_ffmpeg

    ffmpeg = imageio_ffmpeg.get_ffmpeg_exe()
    cmd = [
        ffmpeg,
        "-y",
        "-i",
        str(wav),
        "-c:a",
        "libvorbis",
        "-q:a",
        "6",
        str(ogg),
    ]
    subprocess.check_call(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    print("wrote", ogg, ogg.stat().st_size)


def main():
    BLOCK.mkdir(parents=True, exist_ok=True)
    SOUNDS.mkdir(parents=True, exist_ok=True)
    save_png(BLOCK / "radar_antenna.png", lattice(32))
    save_png(BLOCK / "radar_antenna_edge.png", edge_tex())
    with tempfile.TemporaryDirectory() as td:
        wav = Path(td) / "siren.wav"
        write_siren_wav(wav)
        wav_to_ogg(wav, SOUNDS / "tornado_siren.ogg")
    readme = SOUNDS / "README_SIREN.txt"
    if readme.exists():
        readme.unlink()


if __name__ == "__main__":
    main()
