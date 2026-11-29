"""Generates the greyscale+alpha plume textures (stdlib only).

Usage: python tools/gen_textures.py <output dir>

Writes streaks.png (64x128, tileable in u and v), cloud.png (64x64, tileable)
and glow.png (32x32, radial). Colour comes from vertex colour in game, so the
textures are near-white luminance with the pattern carried in alpha.
The output is deterministic: the noise uses a fixed integer hash, not a RNG.
"""

import math
import os
import struct
import sys
import zlib


def png_grey_alpha(path, width, height, pixels):
    """Writes an 8-bit greyscale+alpha PNG. pixels[y][x] = (grey, alpha)."""
    raw = bytearray()
    for row in pixels:
        raw.append(0)  # filter type: none
        for grey, alpha in row:
            raw.append(grey)
            raw.append(alpha)

    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 4, 0, 0, 0)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", header))
        f.write(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
        f.write(chunk(b"IEND", b""))


def hash01(*ints):
    """Deterministic integer hash mapped to [0, 1)."""
    h = 0x811C9DC5
    for i in ints:
        h ^= i & 0xFFFFFFFF
        h = (h * 0x01000193) & 0xFFFFFFFF
        h ^= h >> 15
        h = (h * 0x2C1B3C6D) & 0xFFFFFFFF
        h ^= h >> 12
    return (h & 0xFFFFFF) / float(1 << 24)


def smooth(t):
    return t * t * (3 - 2 * t)


def noise1(x, period, seed):
    """Periodic 1D value noise; x in lattice units, repeats every `period`."""
    i = math.floor(x)
    f = smooth(x - i)
    a = hash01(seed, i % period)
    b = hash01(seed, (i + 1) % period)
    return a + (b - a) * f


def noise2(x, y, px, py, seed):
    """Periodic 2D value noise; repeats every px in x and py in y."""
    ix = math.floor(x)
    iy = math.floor(y)
    fx = smooth(x - ix)
    fy = smooth(y - iy)
    x0, x1 = ix % px, (ix + 1) % px
    y0, y1 = iy % py, (iy + 1) % py
    a = hash01(seed, x0, y0)
    b = hash01(seed, x1, y0)
    c = hash01(seed, x0, y1)
    d = hash01(seed, x1, y1)
    top = a + (b - a) * fx
    bottom = c + (d - c) * fx
    return top + (bottom - top) * fy


def clamp01(v):
    return 0.0 if v < 0 else 1.0 if v > 1 else v


def to_byte(v):
    return int(round(clamp01(v) * 255))


def streaks(width=64, height=128):
    """Vertical streaks: fine variation across u, long smooth variation along v."""
    pixels = []
    for y in range(height):
        v = y / height
        row = []
        for x in range(width):
            u = x / width
            # Across the streaks: several octaves of periodic noise in u, warped slightly by v.
            warp = 0.6 * (noise1(v * 4, 4, 11) - 0.5)
            across = (0.50 * noise1(u * 8 + warp, 8, 1)
                      + 0.30 * noise1(u * 16 + warp * 2, 16, 2)
                      + 0.20 * noise1(u * 32, 32, 3))
            # Along the streaks: slow modulation so each streak brightens and fades along its length.
            along = 0.55 + 0.45 * noise2(u * 8, v * 3, 8, 3, 4)
            pattern = clamp01((across - 0.25) / 0.6) ** 1.5 * along
            alpha = 0.25 + 0.75 * pattern
            grey = 0.8 + 0.2 * pattern
            row.append((to_byte(grey), to_byte(alpha)))
        pixels.append(row)
    return width, height, pixels


def cloud(size=64):
    """Soft blobs: fractal periodic value noise with a soft threshold."""
    pixels = []
    for y in range(size):
        v = y / size
        row = []
        for x in range(size):
            u = x / size
            n = (0.55 * noise2(u * 4, v * 4, 4, 4, 21)
                 + 0.30 * noise2(u * 8, v * 8, 8, 8, 22)
                 + 0.15 * noise2(u * 16, v * 16, 16, 16, 23))
            blob = smooth(clamp01((n - 0.3) / 0.45))
            alpha = 0.2 + 0.8 * blob
            grey = 0.85 + 0.15 * blob
            row.append((to_byte(grey), to_byte(alpha)))
        pixels.append(row)
    return size, size, pixels


def glow(size=32):
    """Radial falloff: opaque white at the centre, transparent at the edge."""
    pixels = []
    centre = (size - 1) / 2.0
    for y in range(size):
        row = []
        for x in range(size):
            r = math.hypot(x - centre, y - centre) / (size / 2.0)
            falloff = clamp01(1 - r) ** 2
            row.append((255, to_byte(falloff)))
        pixels.append(row)
    return size, size, pixels


def main():
    if len(sys.argv) != 2:
        print("usage: python tools/gen_textures.py <output dir>")
        sys.exit(2)
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    for name, gen in (("streaks", streaks), ("cloud", cloud), ("glow", glow)):
        width, height, pixels = gen()
        path = os.path.join(out, name + ".png")
        png_grey_alpha(path, width, height, pixels)
        print("wrote %s (%dx%d)" % (path, width, height))


if __name__ == "__main__":
    main()
