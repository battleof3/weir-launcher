#!/usr/bin/env python3
"""Makes pictures to judge the media controls and Home over: five photo-like wallpapers (1080x2400) and four invented covers.

    tools/media_pictures.py OUT_DIR                 # everything
    tools/media_pictures.py OUT_DIR lake city ...   # only these (see PICTURES at the end)

Everything is drawn here from noise, gradients and shapes, from a fixed seed, so the same files come out again (with the same
numpy and PIL) and none needs to be committed. The names on the covers are made up. Needs numpy and PIL; no network. The
covers take their fonts from app/src/main/assets/fonts. To give one to the media helper see docs/BUILDING.md, "Media sessions".
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

SEED = 19
W, H = 1080, 2400
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONTS = os.path.join(ROOT, "app", "src", "main", "assets", "fonts")


# ---------------------------------------------------------------- numbers, noise, filters

def rgb(value):
    return np.array([(value >> 16) & 255, (value >> 8) & 255, value & 255], np.float32) / 255


def lerp(a, b, t):
    return a + (b - a) * t


def over(img, color, alpha):
    """Lays a color (or an image) over img with an alpha map."""
    a = np.clip(np.asarray(alpha, np.float32), 0, 1)
    if a.ndim == 2:
        a = a[..., None]
    return img * (1 - a) + np.asarray(color, np.float32) * a


def screen(img, color, alpha):
    a = np.clip(np.asarray(alpha, np.float32), 0, 1)
    if a.ndim == 2:
        a = a[..., None]
    return 1 - (1 - np.clip(img, 0, 1)) * (1 - np.asarray(color, np.float32) * a)


def smooth(lo, hi, x):
    t = np.clip((x - lo) / (hi - lo), 0, 1)
    return t * t * (3 - 2 * t)


def gradient(ys, stops):
    """Colors for the values ys from (position, 0xRRGGBB) stops."""
    pos = [p for p, _ in stops]
    cols = np.stack([rgb(c) for _, c in stops])
    return np.stack([np.interp(ys, pos, cols[:, i]) for i in range(3)], axis=-1).astype(np.float32)


class Noise:
    """Value noise on a wrapping lattice, sampled anywhere; values 0..1."""

    def __init__(self, rng, size=512):
        self.size = size
        self.table = rng.random((size, size)).astype(np.float32)

    def __call__(self, x, y):
        x, y = np.broadcast_arrays(np.asarray(x, np.float32), np.asarray(y, np.float32))
        xf, yf = np.floor(x), np.floor(y)
        tx, ty = x - xf, y - yf
        tx = tx * tx * (3 - 2 * tx)
        ty = ty * ty * (3 - 2 * ty)
        n = self.size
        x0 = xf.astype(np.int64) % n
        y0 = yf.astype(np.int64) % n
        x1, y1 = (x0 + 1) % n, (y0 + 1) % n
        t = self.table
        return lerp(lerp(t[y0, x0], t[y0, x1], tx), lerp(t[y1, x0], t[y1, x1], tx), ty)

    def fbm(self, x, y, octaves=5, gain=0.5):
        x = np.asarray(x, np.float32)
        y = np.asarray(y, np.float32)
        total, amp, norm = 0, 1.0, 0.0
        for i in range(octaves):
            total = total + amp * self(x + 17.3 * i, y + 41.7 * i)
            norm += amp
            amp *= gain
            x, y = x * 1.63 - y * 1.18, x * 1.18 + y * 1.63  # turned and about twice as fine, so no grid shows
        return total / norm

    def ridged(self, x, y, octaves=6):
        x = np.asarray(x, np.float32)
        y = np.asarray(y, np.float32)
        total, amp, weight, norm = 0, 1.0, 1.0, 0.0
        for i in range(octaves):
            r = 1 - np.abs(2 * self(x + 31.1 * i, y + 7.9 * i) - 1)
            r = r * r * weight
            weight = np.clip(r * 1.8, 0, 1)
            total = total + amp * r
            norm += amp
            amp *= 0.5
            x, y = x * 1.66 - y * 1.12, x * 1.12 + y * 1.66
        return total / norm


def grid(w=W, h=H):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    return x, y


def _box(a, r, axis):
    if r < 1:
        return a
    pad = [(0, 0)] * a.ndim
    pad[axis] = (r + 1, r)
    c = np.cumsum(np.pad(a, pad, mode="edge"), axis=axis, dtype=np.float64)
    n = a.shape[axis]
    hi = [slice(None)] * a.ndim
    lo = [slice(None)] * a.ndim
    hi[axis] = slice(2 * r + 1, 2 * r + 1 + n)
    lo[axis] = slice(0, n)
    return ((c[tuple(hi)] - c[tuple(lo)]) / (2 * r + 1)).astype(np.float32)


def blur(a, sx, sy=None):
    """About a Gaussian of the given sigmas (three box passes), on float arrays."""
    sy = sx if sy is None else sy
    for sigma, axis in ((sx, 1), (sy, 0)):
        r = int(round((math.sqrt(4 * sigma * sigma + 1) - 1) / 2))
        if sigma > 0.3:
            r = max(r, 1)
            for _ in range(3):
                a = _box(a, r, axis)
    return a


def to_image(a):
    return Image.fromarray((np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8))


def to_array(img):
    return np.asarray(img, np.float32) / 255


def resize(a, w, h):
    return to_array(to_image(a).resize((w, h), Image.LANCZOS))


def finish(a, rng, grain=0.018, vignette=0.22, contrast=0.12, saturation=1.08):
    """What a phone's camera does: a tone curve, a bit more color, darker corners, fine grain."""
    a = np.clip(a, 0, 1)
    a = lerp(a, a * a * (3 - 2 * a), contrast)
    lum = a @ np.array([0.299, 0.587, 0.114], np.float32)
    a = lum[..., None] + (a - lum[..., None]) * saturation
    h, w = a.shape[:2]
    x, y = grid(w, h)
    d = ((x / w - 0.5) ** 2 + (y / h - 0.5) ** 2) * 2
    a = a * (1 - vignette * d ** 1.6)[..., None]
    g = blur(rng.standard_normal((h, w)).astype(np.float32), 0.6)
    g /= g.std()
    a = a + (g * grain * (1.15 - 0.7 * lum))[..., None]
    return to_image(a)


class Layer:
    """Antialiased shapes: drawn at SS times the size, then brought down, as color and coverage."""

    def __init__(self, w=W, h=H, ss=2):
        self.w, self.h, self.ss = w, h, ss
        self.img = Image.new("RGBA", (w * ss, h * ss))
        self.draw = ImageDraw.Draw(self.img)

    def poly(self, pts, color, alpha=1.0):
        self.draw.polygon([(float(x) * self.ss, float(y) * self.ss) for x, y in pts], fill=ink(color, alpha))

    def line(self, pts, color, width, alpha=1.0):
        self.draw.line([(float(x) * self.ss, float(y) * self.ss) for x, y in pts], fill=ink(color, alpha),
                       width=max(1, int(round(width * self.ss))), joint="curve")

    def ellipse(self, cx, cy, rx, ry, color, alpha=1.0):
        s = self.ss
        self.draw.ellipse([(cx - rx) * s, (cy - ry) * s, (cx + rx) * s, (cy + ry) * s], fill=ink(color, alpha))

    def arrays(self):
        """(color, coverage) as floats at the layer's size; color is not premultiplied."""
        small = self.img.convert("RGBa").resize((self.w, self.h), Image.BOX)
        a = np.asarray(small, np.float32) / 255
        alpha = a[..., 3]
        return a[..., :3] / np.maximum(alpha, 1e-4)[..., None], alpha

    def onto(self, base, defocus=0.0, shade=None):
        color, alpha = self.arrays()
        if shade is not None:
            color = color * shade[..., None]
        pre = color * alpha[..., None]
        if defocus > 0:
            pre, alpha = blur(pre, defocus), blur(alpha, defocus)
        return base * (1 - alpha[..., None]) + pre


def ink(color, alpha=1.0):
    c = np.clip(color, 0, 1)
    return (int(c[0] * 255), int(c[1] * 255), int(c[2] * 255), int(max(0, min(1, alpha)) * 255))


def terrain(w, h, height, shade, horizon, focal, cam, near, far, steps=900):
    """Draws a height field front to back, column by column. height(x, z) -> heights; shade(x, z, h, nx, nz) -> colors.

    Returns (color, coverage, distance) images of the given size."""
    zs = near * (far / near) ** (np.arange(steps, dtype=np.float32) / (steps - 1))
    cols = (np.arange(w, dtype=np.float32) - w / 2) / focal
    z = np.repeat(zs[:, None], w, axis=1)
    x = cols[None, :] * z
    hs = height(x, z)
    e = z * 0.004 + 0.02
    nx = (height(x + e, z) - hs) / e
    nz = (height(x, z + e) - hs) / e
    color = shade(x, z, hs, nx, nz)
    ys = horizon - (hs - cam) / z * focal
    top = np.minimum.accumulate(ys, axis=0)
    out = np.zeros((h, w, 3), np.float32)
    cover = np.zeros((h, w), np.float32)
    dist = np.full((h, w), far, np.float32)
    rows = np.arange(h, dtype=np.float32)
    for c in range(w):
        step = np.searchsorted(-top[:, c], -rows, side="left")  # the first step that reaches up to each row
        hit = step < steps
        out[hit, c] = color[step[hit], c]
        dist[hit, c] = zs[step[hit]]
        cover[:, c] = np.clip(rows + 1 - top[-1, c], 0, 1)
    return out, cover, dist


def cloud_field(noise, w, h, sx, sy, warp=0.6, octaves=7):
    x, y = grid(w, h)
    u, v = x / sx, y / sy
    du = noise.fbm(u * 1.7 + 5, v * 1.7, 4) - 0.5
    dv = noise.fbm(u * 1.7, v * 1.7 + 9, 4) - 0.5
    return noise.fbm(u + du * warp * 2, v + dv * warp * 2, octaves, 0.55)


def bezier(p0, p1, p2, n=12):
    t = np.linspace(0, 1, n)[:, None]
    p0, p1, p2 = map(np.asarray, (p0, p1, p2))
    return (1 - t) ** 2 * p0 + 2 * (1 - t) * t * p1 + t * t * p2


def blade(layer, base, height, lean, width, color, rng):
    """A tapering grass blade."""
    bx, by = base
    tip = (bx + lean, by - height)
    mid = (bx + lean * 0.15, by - height * rng.uniform(0.55, 0.85))
    pts = bezier((bx, by), mid, tip, 9)
    widths = width * (1 - np.linspace(0, 1, 9)) / 2
    left = [(p[0] - s, p[1]) for p, s in zip(pts, widths)]
    right = [(p[0] + s, p[1]) for p, s in zip(pts, widths)]
    layer.poly(left + right[::-1], color)


def conifer(layer, x, base, height, color, lit, rng, side=1):
    """A fir: tiers of drooping, ragged branches, the side toward the light a little brighter."""
    half = height * rng.uniform(0.16, 0.24)
    layer.line([(x, base), (x, base - height * 0.92)], color * 0.7, max(1, height * 0.018))
    tiers = int(max(7, min(34, height / 9)))
    for i in range(tiers):
        t = i / tiers
        y = base - height * (0.08 + 0.92 * t)
        reach = half * (1 - t) ** 0.85 * rng.uniform(0.75, 1.15) + height * 0.012
        thick = height / tiers * 1.9
        for s in (-1, 1):
            r = reach * rng.uniform(0.8, 1.15)
            c = lerp(color, lit, (0.8 if s == side else 0.0) * rng.uniform(0.3, 1))
            layer.poly([(x, y - thick), (x + s * r * 0.45, y - thick * 0.25), (x + s * r, y + thick * 0.35),
                        (x + s * r * 0.55, y + thick * 0.15), (x + s * r * 0.5, y + thick * 0.55), (x, y + thick * 0.2)],
                       c * rng.uniform(0.85, 1.15))
            if height > 180:  # a near tree shows its needles
                for _ in range(int(r / 3.5)):
                    q = rng.random()
                    px, py = x + s * r * q, y - thick * (1 - q) * 0.6 + rng.uniform(-0.1, 0.45) * thick
                    layer.line([(px, py), (px + s * rng.uniform(2, 9), py + rng.uniform(3, 13))],
                               lerp(color, lit, rng.random() * (0.9 if s == side else 0.25)), 1.6)


# ---------------------------------------------------------------- mountain lake at sunset

def lake(rng):
    noise = Noise(rng)
    x, y = grid()
    horizon = 1420
    img = gradient(y, [(0, 0x17285c), (380, 0x2f4c8e), (700, 0x7a5f9e), (930, 0xd4688a), (1110, 0xf58a5c),
                       (1270, 0xffb45a), (1420, 0xffd98a), (2400, 0xffd98a)])
    sun_x, sun_y = 700.0, 1085.0
    d = np.hypot((x - sun_x), (y - sun_y) * 1.25)
    img = screen(img, rgb(0xffb060), np.exp(-d / 330) * 0.75)

    # clouds: long bands, lit from below
    for sx, sy, lo, top, bottom, dark, lit, strength in (
            (420, 85, 0.53, 120, 760, 0x57487e, 0xff8f78, 0.92),
            (260, 46, 0.55, 560, 1090, 0x8a5587, 0xffc072, 0.85),
            (170, 22, 0.57, 880, 1280, 0xc06a78, 0xffe0a0, 0.75)):
        n = cloud_field(noise, W, H, sx, sy, 0.45)
        band = smooth(top, top + 180, y) * (1 - smooth(bottom - 180, bottom, y))
        dens = smooth(lo, lo + 0.17, n) * band
        below = np.roll(dens, -int(sy * 0.35), axis=0)
        rim = np.clip(dens - below, 0, 1)
        near_sun = np.exp(-d / 620)
        col = lerp(rgb(dark), rgb(lit), np.clip(rim * 1.9 + near_sun * 0.55, 0, 1)[..., None])
        img = over(img, col, dens * strength)
        y_off = int(sy * 7)
        noise.table = np.roll(noise.table, y_off, axis=0)
    img = screen(img, rgb(0xfff0c0), np.exp(-(d / 70) ** 2) * 0.95 + np.exp(-d / 90) * 0.35)

    # mountains, far to near: ridged height fields seen from the water
    def range_layer(img, seed_x, z0, depth, amp, scale, valley, snowline, rock, rock_lit, snow, forest, haze, haze_color):
        def height(wx, wz):
            u, v = wx / scale + seed_x, wz / scale
            r = noise.ridged(u + 0.25 * noise.fbm(u * 2, v * 2, 3), v, 7)
            edge = smooth(z0, z0 + depth * 0.45, wz)
            sides = lerp(1.0, smooth(0.0, 1.0, np.abs(wx - valley[0]) / valley[1]), valley[2])
            return amp * edge * sides * (r * 1.45 - 0.12)

        def shade(wx, wz, hs, nx, nz):
            light = np.clip((nx * 0.95 - nz * 0.15) / np.sqrt(nx * nx + nz * nz + 1) * 1.5 + 0.18, 0, 1)[..., None]
            grain = noise.fbm(wx * 3.1, wz * 3.1, 4)[..., None]
            col = lerp(rgb(rock), rgb(rock_lit), light) * (0.75 + 0.5 * grain)
            if forest is not None:
                wood = smooth(amp * 0.42, amp * 0.26, hs + (grain[..., 0] - 0.5) * amp * 0.35)
                trees = noise(wx * 14, wz * 14)[..., None]
                col = over(col, rgb(forest) * (0.6 + 0.8 * trees) + light * rgb(0x3a2410), wood)
            if snowline is not None:
                s = smooth(snowline, snowline + 0.05 * amp, hs + (noise.fbm(wx * 1.3, wz * 1.3, 5) - 0.5) * amp * 0.55
                           - np.clip(np.abs(nx) - 1.2, 0, 2) * amp * 0.07)
                col = over(col, lerp(rgb(snow[0]), rgb(snow[1]), smooth(0.05, 0.6, light)), s)
            air = np.clip(haze + (1 - smooth(0, amp * 0.55, hs)) * 0.22, 0, 1)[..., None]
            return lerp(col, rgb(haze_color), air).astype(np.float32)

        col, cover, _ = terrain(1620, int(horizon * 1.5), height, shade, horizon * 1.5, 2100, 0.06, z0, z0 + depth)
        col = resize(col * cover[..., None], W, horizon)
        cover = resize(np.repeat(cover[..., None], 3, axis=2), W, horizon)[..., 0]
        img[:horizon] = img[:horizon] * (1 - cover[..., None]) + col
        return img

    img = range_layer(img, 3.1, 22, 16, 7.6, 7.5, (2.0, 9, 0.55), 2.9, 0x49406a, 0xc77a78, (0x8d83b8, 0xffc0a8), None,
                      0.42, 0xc98295)
    img = range_layer(img, 11.7, 11, 8, 3.5, 3.6, (0.7, 4.6, 0.85), 1.75, 0x2a2440, 0xb26050, (0x7670a8, 0xffb294),
                      0x1d2436, 0.17, 0xa86a86)
    img = range_layer(img, 23.9, 5.2, 2.6, 0.92, 1.35, (0.25, 1.9, 1.0), None, 0x181828, 0x6e4230, None, 0x0e1a1e,
                      0.07, 0x74506c)

    # the wooded far shore
    shore = Layer()
    xs = -5.0
    while xs < W + 5:
        side = min(1.0, abs(xs - 680) / 520)
        h = rng.uniform(14, 34) + 70 * side ** 2 * rng.uniform(0.5, 1.2) + 50 * noise(xs / 60.0, 3.0)
        conifer(shore, xs, horizon + 2, h, rgb(0x14171f), rgb(0x33241f), rng)
        xs += rng.uniform(3, 9)
    img = shore.onto(img)

    # the water mirrors all of it, broken by ripples that grow toward the viewer
    lower = H - horizon
    yy, xx = np.mgrid[0:lower, 0:W]
    depth = (yy + 6.0) / lower
    z = 1 / (depth + 0.09)
    r1 = noise.fbm(xx / 130.0 * (0.4 + 0.25 * z), z * 17.0, 4) - 0.5
    r2 = noise.fbm(xx / 34.0 * (0.5 + 0.1 * z), z * 61.0 + 9, 3) - 0.5
    calm = smooth(0.0, 0.2, depth)
    fine = smooth(0.05, 0.4, depth)  # the small ripples would only be stripes far away
    dy = (r1 * 110 + r2 * 45 * fine) * calm * np.clip(depth * 1.6, 0, 1)
    dx = r2 * 40 * calm * fine
    sy = np.clip(horizon - 1 - yy * 1.02 + dy, 0, horizon - 1).astype(np.int64)
    sx = np.clip(xx + dx, 0, W - 1).astype(np.int64)
    water = img[sy, sx]
    water = blur(water, 0.8, 2.5)
    water = water * lerp(0.82, 0.45, smooth(0, 1, depth))[..., None]
    water = over(water, rgb(0x172248), smooth(0.25, 1.0, depth) * 0.45)
    # glitter below the sun
    width = 40 + 260 * depth
    col = np.exp(-(((xx - sun_x) + r1 * 90) / width) ** 2)
    spark = smooth(0.62, 0.78, noise.fbm(xx / 16.0 * (0.5 + 0.12 * z), z * 75.0, 3))
    water = screen(water, rgb(0xffc070), col * spark * (1 - 0.55 * depth))
    wind = smooth(0.56, 0.7, noise.fbm(xx / 700.0, z * 6.0, 4)) * smooth(0.05, 0.15, depth) * (1 - smooth(0.3, 0.6, depth))
    water = screen(water, rgb(0xd89ab0), wind * 0.2 * (0.6 + r2 * fine))
    img[horizon:] = water

    # near shore: a dark bank with rocks, reeds and two firs
    bank = Layer()
    edge = [(px, 2235 - 175 * math.exp(-((px - 90) / 330.0) ** 2) - 60 * math.exp(-((px - 1050) / 260.0) ** 2)
             + 55 * float(noise.fbm(px / 140.0, 8.0, 4))) for px in range(-20, W + 40, 20)]
    bank.poly(edge + [(W + 20, H + 20), (-20, H + 20)], rgb(0x14100f))
    for _ in range(330):
        px = rng.uniform(-20, W + 20)
        ey = np.interp(px, [p[0] for p in edge], [p[1] for p in edge])
        py = ey + rng.uniform(-8, 1) + abs(rng.normal(0, 85))
        r = rng.uniform(8, 34) * (0.6 + (py - ey) / 180)
        n = 9
        ang = np.linspace(0, 2 * math.pi, n, endpoint=False) + rng.uniform(0, 1)
        rad = r * rng.uniform(0.75, 1.2, n)
        stone = [(px + math.cos(a) * q * 1.35, py + math.sin(a) * q * 0.62) for a, q in zip(ang, rad)]
        base = rgb(0x231b20) * rng.uniform(0.7, 1.35)
        bank.poly(stone, base)
        bank.poly([(px + math.cos(a) * q * 1.1, py - r * 0.18 + math.sin(a) * q * 0.38) for a, q in zip(ang, rad)],
                  lerp(base, rgb(0x8a5446), rng.uniform(0.15, 0.6)))
    for _ in range(1100):
        cx = rng.choice([60, 210, 960, 1060]) + rng.normal(0, 70)
        by = np.interp(cx, [p[0] for p in edge], [p[1] for p in edge]) + rng.uniform(10, 140)
        blade(bank, (cx, by), rng.uniform(30, 130), rng.normal(0, 30), rng.uniform(3, 6),
              lerp(rgb(0x15150f), rgb(0x9a6a32), rng.random() ** 3), rng)
    for px, h in ((40, 640), (150, 420), (232, 230), (1062, 390), (990, 220)):
        conifer(bank, px, np.interp(px, [p[0] for p in edge], [p[1] for p in edge]) + 40, h, rgb(0x0b0f14),
                rgb(0x2a1d1a), rng)
    speck = noise.fbm(x / 9.0, y / 6.0, 3)
    img = bank.onto(img, shade=0.7 + 0.6 * speck)

    haze = np.exp(-((y - horizon + 8) / 34.0) ** 2) * (0.6 + 0.8 * noise.fbm(x / 300.0, y / 40.0, 4))
    img = over(img, rgb(0xd79a9c), haze * 0.3)
    return finish(img, rng, grain=0.009)


# ---------------------------------------------------------------- flower meadow

def flower_sprite(kind, rng, size=300):
    """One blossom seen from slightly above, on a transparent square."""
    img = Image.new("RGBA", (size, size))
    d = ImageDraw.Draw(img)
    c = size / 2

    def petal(angle, length, width, base_col, tip_col, start=0.08):
        ca, sa = math.cos(angle), math.sin(angle)
        for part, col in ((1.0, base_col), (0.78, lerp(base_col, tip_col, 0.5)), (0.5, tip_col)):
            pts = []
            n = 14
            for i in range(n + 1):
                t = i / n
                pts.append((start + (part - start) * t, math.sin(math.pi * min(1, t * 0.93 + 0.03)) ** 0.7))
            poly = [(l, s) for l, s in pts] + [(l, -s) for l, s in pts[::-1]]
            d.polygon([(c + (ca * l * length - sa * s * width * (0.4 + 0.6 * part)),
                        c + (sa * l * length + ca * s * width * (0.4 + 0.6 * part))) for l, s in poly], fill=ink(col))

    r = size * 0.47
    turn = rng.uniform(0, 6.3)

    def ring(count, length, width, a, b, jitter=0.12, offset=0.0):
        for i in range(count):
            angle = turn + offset + i * 2 * math.pi / count + rng.normal(0, jitter)
            tone = rng.uniform(0.86, 1.06)
            petal(angle, length * rng.uniform(0.86, 1.06), width * rng.uniform(0.85, 1.15), rgb(a) * tone, rgb(b) * tone)

    def disc(radius, col, dots, dot_col):
        d.ellipse([c - radius, c - radius, c + radius, c + radius], fill=ink(rgb(col)))
        for _ in range(dots):
            q, ang = radius * math.sqrt(rng.random()), rng.uniform(0, 6.3)
            px, py = c + q * math.cos(ang), c + q * math.sin(ang)
            s = radius * 0.09
            d.ellipse([px - s, py - s, px + s, py + s], fill=ink(rgb(dot_col[rng.integers(len(dot_col))])))

    if kind == "daisy":
        ring(15, r, r * 0.11, 0xb9bfd4, 0xf2f0f4, 0.06, 0.2)
        ring(14, r * 0.96, r * 0.12, 0xdcdde6, 0xfffef8, 0.08)
        disc(r * 0.27, 0xe89a0c, 140, [0xffd21e, 0xf6b30f, 0xc97a05, 0xffe35a])
    elif kind == "poppy":
        for i, angle in enumerate(turn + np.array([0.0, math.pi, math.pi / 2, -math.pi / 2])):
            length, wide = r * rng.uniform(0.86, 1.0), r * rng.uniform(0.66, 0.8)
            base = rgb([0xc81510, 0xd41c12, 0xee2e16, 0xf6401c][i]) * rng.uniform(0.92, 1.05)
            angle += rng.normal(0, 0.12)
            petal(angle, length, wide, base, base * 1.06)
            for k in range(-5, 6):
                a = angle + k * 0.13 + rng.normal(0, 0.03)
                reach = length * rng.uniform(0.55, 0.9)
                d.line([(c, c), (c + math.cos(a) * reach, c + math.sin(a) * reach)],
                       fill=ink(base * (0.72 if k % 2 else 1.22)), width=size // 110)
        for _ in range(24):
            a, q = rng.uniform(0, 6.3), r * rng.uniform(0.2, 0.34)
            d.line([(c, c), (c + q * math.cos(a), c + q * math.sin(a))], fill=ink(rgb(0x2a0d18)), width=size // 100)
        disc(r * 0.2, 0x1b0d14, 60, [0x0d0509, 0x3a2030, 0x55324a])
    elif kind == "cornflower":
        ring(11, r, r * 0.13, 0x25309c, 0x4a7bf0, 0.15)
        ring(8, r * 0.66, r * 0.11, 0x2b2a92, 0x6a5ee8, 0.2, 0.3)
        disc(r * 0.17, 0x3a1f72, 50, [0x7a3fa8, 0x2a1458, 0xc58adf])
    elif kind == "buttercup":
        ring(5, r, r * 0.55, 0xd88a00, 0xffe018, 0.08)
        disc(r * 0.22, 0xd9a300, 70, [0xfff06a, 0xb87f00, 0x8a9a10])
    else:  # pink cosmos
        ring(8, r, r * 0.33, 0xb4246e, 0xff84bc, 0.08)
        disc(r * 0.17, 0xc27a0a, 70, [0xffc928, 0x8a4a05, 0xffe070])
    return img


def meadow(rng):
    noise = Noise(rng)
    x, y = grid()
    horizon = 760
    img = gradient(y, [(0, 0x4d93d8), (420, 0x9cc8ee), (700, 0xeaf2ec), (760, 0xfaf4dc), (2400, 0xfaf4dc)])
    n = cloud_field(noise, W, H, 300, 170, 0.25)
    lower_n = np.roll(n, -40, axis=0)
    cloud = lerp(rgb(0xc7d8ee), rgb(0xfffdf6), smooth(-0.04, 0.05, n - lower_n)[..., None])
    img = over(img, blur(cloud, 6), smooth(0.5, 0.72, n) * (1 - smooth(650, 800, y)))

    # distant trees, out of focus
    for count, base, lo, hi, cols, soft, hazing in (
            (900, 800, 40, 190, (0x4a7868, 0x6f9a7a, 0x8fb489), 9, 0.3),
            (1100, 860, 25, 130, (0x20482a, 0x3c6c2c, 0x6f9a30), 11, 0.05)):
        trees = Layer(W, H, 1)
        for _ in range(count):
            px = rng.uniform(-60, W + 60)
            crown = lo + (hi - lo) * noise.fbm(px / 190.0, base / 7.0, 3) ** 2 * 2.3
            py = base - rng.uniform(0, max(10, crown))
            r = rng.uniform(16, 46)
            col = rgb(cols[rng.integers(3)]) * rng.uniform(0.8, 1.2)
            trees.ellipse(px, py, r, r * 0.9, col)
            trees.ellipse(px - r * 0.2, py - r * 0.35, r * 0.55, r * 0.45, lerp(col, rgb(0xd9e27a), 0.28))
        trees.poly([(-10, base - lo), (W + 10, base - lo), (W + 10, base + 60), (-10, base + 60)], rgb(cols[0]))
        img = trees.onto(img, soft)
        img = over(img, rgb(0xcfe4e0), hazing * np.exp(-((y - base) / 110.0) ** 2))

    # the ground, with mottled color
    ground = gradient(y, [(800, 0xa8bc48), (1000, 0x86a82c), (1400, 0x4f7c1c), (1900, 0x2e5514), (2400, 0x16300c)])
    z = 1 / np.maximum((y - horizon) / (H - horizon), 0.04)
    mottle = noise.fbm((x - W / 2) * z / 150.0, z * 5.0, 5)
    ground = ground * (0.6 + 0.8 * mottle)[..., None]
    ground = over(ground, rgb(0xd8b23a), smooth(0.58, 0.75, noise.fbm((x - W / 2) * z / 420.0 + 7, z * 1.7, 4)) * 0.45)
    img = over(img, ground, smooth(830, 870, y + 40 * (noise.fbm(x / 50.0, y / 50.0, 3) - 0.5)))

    sprites = {k: [flower_sprite(k, rng) for _ in range(5)] for k in ("daisy", "poppy", "cornflower", "buttercup", "cosmos")}
    kinds = list(sprites)

    def place(layer, kind, cx, cy, size, tilt, squash, tone):
        sprite = sprites[kind][rng.integers(5)].rotate(rng.uniform(0, 360), Image.BICUBIC)
        w = max(3, int(size * layer.ss))
        h = max(2, int(size * layer.ss * squash))
        sprite = sprite.resize((w, h), Image.LANCZOS).rotate(tilt, Image.BICUBIC, expand=True)
        if tone != 1:
            a = np.asarray(sprite).astype(np.float32)
            a[..., :3] *= tone
            sprite = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA")
        layer.img.alpha_composite(sprite, (int(cx * layer.ss - sprite.width / 2), int(cy * layer.ss - sprite.height / 2))) \
            if 0 <= cx * layer.ss - sprite.width / 2 and 0 <= cy * layer.ss - sprite.height / 2 else \
            layer.img.paste(sprite, (int(cx * layer.ss - sprite.width / 2), int(cy * layer.ss - sprite.height / 2)), sprite)

    # bands of the meadow, far to near; the focus lies at about two thirds of the height
    bands = [(850, 930, 420, 10, 3.5), (920, 1040, 420, 17, 3.0), (1030, 1200, 360, 27, 4.0), (1190, 1420, 260, 43, 3.0),
             (1400, 1650, 170, 66, 1.4), (1630, 1900, 105, 94, 0.0), (1880, 2160, 68, 128, 0.0), (2130, 2400, 42, 168, 1.8)]
    for i, (top, bottom, count, size, soft) in enumerate(bands):
        layer = Layer(W, H, 2)
        nearness = i / (len(bands) - 1)
        for _ in range(int(count * 4.2)):  # grass first
            px = rng.uniform(-30, W + 30)
            by = rng.uniform(top, bottom) + size * 1.2
            green = lerp(rgb(0x2f5a12), rgb(0xa9c93a), rng.random() ** 1.6) * lerp(1.15, 0.8, nearness)
            blade(layer, (px, by), size * rng.uniform(0.7, 2.6), rng.normal(0, size * 0.6), max(1.5, size * 0.085),
                  green, rng)
        flowers = []
        for _ in range(count):
            px, py = rng.uniform(-20, W + 20), rng.uniform(top, bottom)
            # kinds grow in patches
            patch = noise.fbm(px / 330.0 + 3, py / 210.0, 3) + rng.normal(0, 0.085)
            k = kinds[int(np.clip((patch - 0.3) * 12.5, 0, 4.99))]
            flowers.append((py, px, k))
        for py, px, k in sorted(flowers):
            s = size * rng.uniform(0.55, 1.15) * {"daisy": 0.95, "poppy": 1.2, "cornflower": 0.85,
                                                   "buttercup": 0.65, "cosmos": 1.0}[k]
            lean = rng.normal(0, size * 0.25)
            layer.line(bezier((px - lean, py + size * 1.9), (px - lean, py + size * 0.7), (px, py)),
                       rgb(0x55801e) * rng.uniform(0.7, 1.2), max(1.0, size * 0.055))
            place(layer, k, px, py, s, rng.normal(0, 18), rng.uniform(0.42, 0.85), rng.uniform(0.85, 1.08))
        img = layer.onto(img, soft)
        if i < 3:
            img = over(img, rgb(0xdfeacb), (0.2 - i * 0.07) * np.exp(-((y - bottom) / 90.0) ** 2))

    # a few blossoms right in front of the lens
    front = Layer(W, H, 1)
    for k, px, py, s in (("poppy", 60, 2290, 430), ("daisy", 1045, 2140, 330), ("cosmos", 900, 2420, 300)):
        front.line(bezier((px + 40, H + 60), (px + 30, py + 200), (px, py)), rgb(0x3c6416), 20)
        place(front, k, px, py, s, rng.normal(0, 12), 0.62, 1.0)
    for _ in range(90):
        side = rng.choice([-1, 1])
        px = W / 2 + side * rng.uniform(250, 580)
        blade(front, (px, H + 30), rng.uniform(150, 560), side * rng.uniform(-60, 170), rng.uniform(10, 24),
              lerp(rgb(0x24480c), rgb(0x86ab28), rng.random()), rng)
    img = front.onto(img, 14)

    # soft specks of light where the depth of field ends
    mask = Layer(W, H, 1)
    for _ in range(110):
        px, py, r = rng.uniform(0, W), rng.uniform(560, 1150), rng.uniform(5, 19)
        mask.ellipse(px, py, r, r, np.ones(3), rng.uniform(0.15, 0.6))
    bokeh = blur(mask.arrays()[1], 2.5)
    img = screen(img, rgb(0xfdfbd0), bokeh * 0.6)
    glow = np.exp(-np.hypot(x - 1000, y - 300) / 420)
    img = screen(img, rgb(0xfff0b8), glow * 0.55)
    return finish(img, rng, grain=0.017, vignette=0.28, contrast=0.2, saturation=1.1)


# ---------------------------------------------------------------- coast

def coast(rng):
    noise = Noise(rng)
    x, y = grid()
    horizon = 1020
    img = gradient(y, [(0, 0x0a4fae), (400, 0x2b82d4), (760, 0x78bcea), (980, 0xcfe9f3), (2400, 0xcfe9f3)])

    # fair-weather cumulus: heaps with flat, shaded undersides
    def cumulus(img, centers, soft):
        for cx, cy, cw, ch in centers:
            x0, x1 = max(0, int(cx - cw * 1.3)), min(W, int(cx + cw * 1.3))
            y0, y1 = max(0, int(cy - ch * 2.2)), min(H, int(cy + ch * 0.8))
            if x1 <= x0:
                continue
            lx, ly = x[y0:y1, x0:x1], y[y0:y1, x0:x1]
            body = np.full(lx.shape, -9.0, np.float32)
            for _ in range(16):
                t = rng.uniform(-1, 1)
                px = cx + t * cw * 0.8
                r = ch * rng.uniform(0.45, 1.0) * (1 - 0.55 * abs(t))
                py = cy - r * rng.uniform(0.3, 0.85)
                body = np.maximum(body, 1 - np.hypot(lx - px, (ly - py) * 1.08) / r)
            k = ch * 0.42
            n = noise.fbm(lx / k + cx, ly / k, 6, 0.57) - 0.5
            dens = body + n * 1.5
            flat = 1 - smooth(cy - ch * 0.12, cy + ch * 0.22, ly + n * ch * 0.7)
            a = smooth(-0.05, soft, dens) * flat
            up = smooth(-0.05, 0.6, body + (noise.fbm((lx + ch * 0.2) / k + cx, (ly + ch * 0.25) / k, 6, 0.57) - 0.5) * 1.5)
            lit = np.clip((cy - ly) / (ch * 1.25) + (dens - up) * 0.9 + n * 0.45, 0, 1)
            col = gradient(lit, [(0, 0x93aac8), (0.35, 0xc3d3e6), (0.65, 0xeef2f6), (1, 0xfffdf6)])
            img[y0:y1, x0:x1] = over(img[y0:y1, x0:x1], col, a * 0.97)
        return img

    wisps = cloud_field(noise, W, H, 520, 60, 0.9)
    img = over(img, rgb(0xeaf4fb), smooth(0.52, 0.85, wisps) * (1 - smooth(500, 700, y)) * 0.55)
    img = cumulus(img, [(250, 560, 330, 185), (850, 380, 230, 125), (930, 790, 270, 95), (520, 860, 170, 55),
                        (120, 905, 200, 48), (690, 945, 150, 30), (330, 965, 120, 22), (1040, 950, 130, 30)], 0.22)

    # the sea, in ground coordinates
    lower = H - horizon
    yy, xx = x[horizon:] * 0 + np.arange(lower, dtype=np.float32)[:, None], x[horizon:]
    focal, cam = 1500.0, 9.0
    z = cam * focal / (yy + 4.0)
    wx = (xx - W / 2) * z / focal
    depth = yy / lower
    sea = gradient(yy + horizon, [(1020, 0x2f6d9e), (1075, 0x13669a), (1220, 0x0a7a9e), (1430, 0x12a0a8),
                                  (1640, 0x49c6b4), (1800, 0x9adcc2), (2400, 0x9adcc2)])

    def wave(dz):
        return (noise.fbm(wx / 5.0, (z + dz) / 2.1, 4) * 0.7 + noise.fbm(wx / 1.1 + 40, (z + dz) / 0.55, 4) * 0.3)

    slope = (wave(0.22) - wave(-0.22)) * np.clip(90 / z, 0, 1)
    sea = sea * (1 + np.clip(slope * 3.2, -0.34, 0.2))[..., None]
    sea = over(sea, rgb(0x8fd0ee), np.clip(slope * 5 - 0.05, 0, 0.55))
    sea = over(sea, rgb(0x05405e), np.clip(-slope * 4 - 0.1, 0, 0.45))
    patches = smooth(0.5, 0.72, noise.fbm(wx / 22.0, z / 16.0, 4))
    sea = over(sea, rgb(0x07486c), patches * 0.4 * smooth(1100, 1250, yy + horizon) * (1 - smooth(1700, 1850, yy + horizon)))
    glint = smooth(0.7, 0.82, noise.fbm(wx / 0.5, z / 0.35, 3)) * smooth(0.0, 0.06, slope + 0.02)
    sunside = np.exp(-((xx - 820) / (130 + 260 * depth)) ** 2)
    far_spark = smooth(0.72, 0.86, noise(xx / 3.0, yy / 1.6)) * (1 - smooth(0.02, 0.3, depth))
    sea = screen(sea, rgb(0xfffbe8), np.clip(glint * sunside * 1.2 + far_spark * sunside, 0, 1))
    sea = over(sea, rgb(0xa8d4e8), np.exp(-yy / 26.0) * 0.6)

    # the beach: a wavy water line, surf, wet and dry sand
    bend = (noise.fbm(xx / 260.0, 2.0, 4) - 0.5) * 120 + (noise.fbm(xx / 45.0, 4.0, 3) - 0.5) * 26
    ys = yy + horizon
    line = 1795 + 190 * np.sin((xx - 250) / 520.0) + bend
    lace = noise.ridged(xx / 62.0, ys / 30.0, 4)
    fine = noise.fbm(xx / 11.0, ys / 8.0, 3)

    def surf(sea, offset, thick, strength, lx):
        front = line - offset + (noise.fbm(xx / 120.0 + lx, 9.0, 4) - 0.5) * 70
        d = front - ys  # above the front: behind the wave
        crest = np.exp(-((d - 5) / (thick * 0.22)) ** 2) * (0.55 + 0.6 * fine)
        trail = np.exp(-np.maximum(d, 0) / thick) * smooth(-4, 6, d) * smooth(0.3, 0.75, lace + fine * 0.5 - 0.2)
        shadow = np.exp(-((d + 14) / 13.0) ** 2)
        sea = over(sea, rgb(0x0d6f70), shadow * 0.4 * strength)
        return over(sea, rgb(0xf6fbf8), np.clip(crest + trail, 0, 1) * strength)

    sea = surf(sea, 400, 20, 0.5 * smooth(0.45, 0.62, noise.fbm(xx / 190.0, 30.0, 3)), 3)
    sea = surf(sea, 215, 42, 0.9, 11)
    into = ys - line
    sand = gradient(into, [(-200, 0xc9a87a), (0, 0xa9865c), (90, 0xbd9a6c), (200, 0xe4c592), (700, 0xf0d6a6)])
    grainy = noise.fbm(xx / 3.2, ys / 2.6, 2)
    lumps = noise.fbm(xx / 85.0, ys / 36.0, 5)
    lit = lumps - noise.fbm((xx + 7) / 85.0, (ys - 7) / 36.0, 5)
    dry = smooth(120, 230, into + (noise.fbm(xx / 70.0, ys / 40.0, 4) - 0.5) * 90)
    sand = sand * (0.92 + 0.16 * grainy + lit * 1.6 * dry + (lumps - 0.5) * 0.18)[..., None]
    wet = (1 - dry) * smooth(-10, 20, into)
    sheen = smooth(0.4, 0.75, noise.fbm(xx / 180.0, ys / 26.0, 4))
    sand = over(sand, rgb(0x8ec4d6), wet * sheen * 0.55)
    ashore = smooth(-6, 30, into)
    ground = over(sea, sand, ashore * 0.93 + 0.07 * smooth(-60, 30, into))
    ground = surf(ground, 0, 46, 1.0, 23)
    img[horizon:] = ground

    # a headland on the left, and a far one
    def headland(img, width, x_end, z0, deep, amp, hazing, rock_a, rock_b, green):
        def height(hx, hz):
            u, v = hx / width, hz / width
            body = smooth(0, 1, (x_end - hx) / (width * 0.9) + (noise.fbm(u * 2.2, v * 2.2, 4) - 0.5) * 1.1)
            back = smooth(z0, z0 + deep * 0.25, hz + (noise.fbm(u * 5 + 3, v * 5, 4) - 0.5) * deep * 0.5)
            return amp * body * back * (0.45 + 0.75 * noise.fbm(u * 1.5, v * 1.5, 5)
                                        + 0.3 * noise.ridged(u * 5, v * 5, 5)) - 0.6

        def shade(hx, hz, hs, nx, nz):
            steep = smooth(0.7, 1.7, np.hypot(nx, nz))[..., None]
            light = np.clip((nx * 0.8 - nz * 0.35) / np.sqrt(nx * nx + nz * nz + 1) + 0.4, 0, 1)[..., None]
            strata = noise.fbm(hs / (amp * 0.05) + noise(hx / 9.0, hz / 9.0) * 2, hx / (width * 0.6), 4)[..., None]
            rock = lerp(rgb(rock_a), rgb(rock_b), strata) * (0.45 + 0.85 * light)
            crack = noise.ridged(hx / (amp * 0.16), hz / (amp * 0.16) + hs / (amp * 0.5), 4)[..., None]
            rock = rock * (0.55 + 0.85 * crack) * (0.8 + 0.4 * noise.fbm(hx / (amp * 0.03), hs / (amp * 0.03), 3))[..., None]
            scrub = noise.fbm(hx / (amp * 0.07), hz / (amp * 0.07), 4)[..., None]
            grass = rgb(green) * (0.35 + 0.9 * scrub + 0.45 * light)
            col = lerp(grass, rock, np.clip(steep + smooth(amp * 0.13, amp * 0.04, hs)[..., None], 0, 1))
            col = over(col, rgb(0x3b3428), smooth(amp * 0.03, 0.0, hs + 0.1))
            return lerp(col, rgb(0x9cc4e0), hazing).astype(np.float32)

        col, cover, dist = terrain(1620, 2100, height, shade, horizon * 1.5, focal * 1.5, cam, z0 - deep * 0.3, z0 + deep, 1100)
        # heights of nothing (below the sea) are cut at the water line
        rows = np.arange(2100, dtype=np.float32)[:, None]
        waterline = horizon * 1.5 + cam * focal * 1.5 / dist
        keep = cover * np.clip(waterline - rows, 0, 1)
        col = resize(col * keep[..., None], W, 1400)
        keep = resize(np.repeat(keep[..., None], 3, axis=2), W, 1400)[..., 0]
        img[:1400] = img[:1400] * (1 - keep[..., None]) + col
        edge = np.clip(keep - np.roll(keep, -7, axis=0), 0, 1) * smooth(horizon - 2, horizon + 6, y[:1400])
        foam = smooth(0.4, 0.65, noise.fbm(x[:1400] / 14.0, y[:1400] / 7.0, 3))
        img[:1400] = over(img[:1400], rgb(0xf4fbfa), blur(edge, 2.0) * foam * 1.6 * (1 - hazing))
        return img

    img = headland(img, 120.0, 0.0, 900.0, 500.0, 60.0, 0.55, 0x8a7a70, 0xc4ab90, 0x3f6a42)
    img = headland(img, 38.0, -17.0, 135.0, 90.0, 24.0, 0.07, 0x8a5c3c, 0xd9a268, 0x3d6a1c)

    # sails, and gulls
    things = Layer()
    for bx, by, s in ((700, 1052, 1.0), (930, 1031, 0.5)):
        things.poly([(bx, by - 62 * s), (bx - 1, by - 8 * s), (bx - 30 * s, by - 10 * s)], rgb(0xf6f4ee))
        things.poly([(bx + 4 * s, by - 52 * s), (bx + 26 * s, by - 10 * s), (bx + 4 * s, by - 9 * s)], rgb(0xdfe2e6))
        things.poly([(bx - 33 * s, by - 6 * s), (bx + 30 * s, by - 6 * s), (bx + 20 * s, by + 3 * s), (bx - 22 * s, by + 3 * s)],
                    rgb(0x1c3550))
    for gx, gy, s in ((640, 640, 34), (722, 600, 24), (590, 720, 18)):
        wing = np.concatenate([bezier((gx - s, gy + s * 0.1), (gx - s * 0.5, gy - s * 0.45), (gx, gy), 10),
                               bezier((gx, gy), (gx + s * 0.5, gy - s * 0.5), (gx + s, gy - s * 0.05), 10)])
        things.line(wing, rgb(0x2b3a52), max(2, s * 0.11))
        things.ellipse(gx, gy + 2, s * 0.17, s * 0.09, rgb(0xf0f2f4))
    # pebbles, shells and dune grass in front
    for _ in range(520):
        px, py = rng.uniform(0, W), H - abs(rng.normal(0, 190))
        if py < 2030 + 190 * math.sin((px - 250) / 520.0):
            continue
        r = rng.uniform(1.5, 5) * (1 + 2.2 * (rng.random() > 0.97)) * (0.4 + (py - 1900) / 600)
        col = rgb([0x8a7056, 0xf7ecd6, 0xc79a78, 0x6e6a68, 0xe8c8a0][rng.integers(5)])
        things.ellipse(px + r * 0.5, py + r * 0.45, r * 1.2, r * 0.55, rgb(0x9a7c58), 0.55)
        ang = np.sort(rng.uniform(0, 6.3, 9))
        things.poly([(px + math.cos(a) * r * 1.3 * q, py + math.sin(a) * r * 0.75 * q)
                     for a, q in zip(ang, rng.uniform(0.7, 1.15, 9))], col)
    img = things.onto(img)
    dune = Layer()
    for _ in range(1000):
        left = rng.random() < 0.72
        px = abs(rng.normal(0, 130)) if left else W - abs(rng.normal(0, 90))
        by = H + rng.uniform(0, 90)
        col = lerp(rgb(0x4c6424), rgb(0xe2c668), rng.random() ** 1.4)
        blade(dune, (px, by), rng.uniform(120, 420) * (1 if left else 0.75), rng.normal(70, 90), rng.uniform(4, 10), col, rng)
    img = dune.onto(img)
    img = screen(img, rgb(0xfff4d0), np.exp(-np.hypot(x - 1150, y + 60) / 330) * 0.8)
    return finish(img, rng, grain=0.01, vignette=0.2, contrast=0.16)


# ---------------------------------------------------------------- city street at night

def city(rng):
    noise = Noise(rng)
    x, y = grid()
    horizon, focal, eye = 1500.0, 1150.0, 2.0
    vx = 600.0
    dx = (x - vx) / focal
    dy = (horizon - y) / focal
    img = gradient(y, [(0, 0x070b26), (600, 0x14245a), (1100, 0x3a3a7c), (1350, 0x8a4c78), (1500, 0xd87a62), (2400, 0xd87a62)])
    sky_clouds = cloud_field(noise, W, H, 420, 130, 0.8)
    img = over(img, rgb(0x6a4a86), smooth(0.52, 0.8, sky_clouds) * 0.5)
    stars = (rng.random((H, W)) > 0.9994) * rng.random((H, W))
    img = screen(img, np.ones(3, np.float32), blur(stars.astype(np.float32), 0.7) * 3 * (1 - smooth(500, 900, y)))

    far = 190.0
    neon = np.stack([rgb(c) for c in (0xff3d77, 0x29e0ff, 0xffb327, 0x8b5cff, 0x45ff9a, 0xff5a2a)])
    lamps = []

    def side(img, wall, s):
        """One row of houses in the plane x = wall."""
        with np.errstate(divide="ignore", invalid="ignore"):
            t = np.where(dx * s > 1e-4, wall / dx, 1e6).astype(np.float32)
        hy = eye + t * dy
        edges = [0.0, 9.0]
        while edges[-1] < far:
            edges.append(edges[-1] + rng.uniform(7, 17))
        edges = np.array(edges, np.float32)
        n = len(edges)
        which = np.clip(np.searchsorted(edges, t) - 1, 0, n - 2)
        tall = rng.uniform(8.5, 24, n).astype(np.float32)
        tall[:3] = rng.uniform(11, 15, 3)
        tone = np.stack([rgb([0x1a1a30, 0x2a1c2c, 0x16242e, 0x241e26][rng.integers(4)]) for _ in range(n)])
        warm = np.stack([rgb([0xffc56a, 0xffe2a8, 0xbfdcff, 0xff9d58][rng.integers(4)]) for _ in range(n)])
        hit = (t < far) & (hy < tall[which]) & (hy > 0)
        u = t - edges[which]
        bay, floor_h = 1.55, 3.1
        bi, fi = np.floor(u / bay), np.floor((hy - 4.2) / floor_h)
        fu, fv = u / bay - bi, (hy - 4.2) / floor_h - fi
        seed = bi * 7.0 + which * 131.0 + (s + 1) * 911.0
        r1 = noise.table[(fi.astype(np.int64) * 37 + 11) % 512, seed.astype(np.int64) % 512]
        r2 = noise.table[(fi.astype(np.int64) * 91 + 5) % 512, (seed.astype(np.int64) * 3) % 512]
        col = tone[which] * (0.75 + 0.5 * noise.fbm(t * 1.3, hy * 1.3, 4))[..., None]
        # light from the street climbs the walls
        col = col + rgb(0x5a3420) * (np.exp(-np.maximum(hy - 4, 0) / 4.0) * 0.55)[..., None]
        px = np.maximum(t / focal, 1e-3)  # meters in a pixel, for soft edges
        soft_u = np.clip(px * t / abs(wall) / bay * 1.5, 0.02, 0.5)
        soft_v = np.clip(px / floor_h * 1.5, 0.02, 0.5)
        frame = smooth(0.2 - soft_u, 0.2 + soft_u, fu) * (1 - smooth(0.8 - soft_u, 0.8 + soft_u, fu))
        pane = frame * smooth(0.22 - soft_v, 0.22 + soft_v, fv) * (1 - smooth(0.8 - soft_v, 0.8 + soft_v, fv))
        pane = pane * (hy > 4.2) * (hy < tall[which] - 0.9) * (u > 0.4) * (u < edges[which + 1] - edges[which] - 0.5)
        lit = r1 > 0.48
        inside = noise.fbm(u * 3.0, hy * 3.0, 3)
        glow = lerp(warm[which], np.ones(3, np.float32), 0.12) * (0.45 + 0.75 * r2 + 0.6 * (inside - 0.5))[..., None]
        glow = glow * np.where((fu < 0.33) & (r2 > 0.6), 0.55, 1.0)[..., None]  # curtains
        glow = glow * np.where(np.abs(fu - 0.5) < 0.025, 0.45, 1.0)[..., None]
        dark = rgb(0x0d1230) + rgb(0x26305e) * (r2 * smooth(0.3, 0.8, fv))[..., None]
        col = over(col, np.where(lit[..., None], glow, dark), pane)
        sill = frame * (np.abs(fv - 0.19) < 0.035) * (hy > 4.2) * (hy < tall[which] - 0.9)
        col = over(col, rgb(0x5a4a60), sill * 0.7)
        roof = smooth(0.55, 0.35, tall[which] - hy)
        col = over(col, rgb(0x35304c), roof)
        # shops on the ground floor, with a sign board above each
        shop = np.floor(u / 4.2)
        key = (shop.astype(np.int64) * 53 + which * 17 + (s + 1) * 101) % 512
        q = noise.table[key, 7]
        sign = neon[(noise.table[key, 9] * len(neon)).astype(np.int64) % len(neon)]
        su = u / 4.2 - shop
        front = (hy < 2.9) & (su > 0.09) & (su < 0.91) & (hy > 0.35)
        stock = noise.fbm(u * 4.0, hy * 5.0, 4)
        window = lerp(rgb(0xffb45a), rgb(0xfff0cc), smooth(0.8, 2.9, hy)[..., None]) * (0.35 + 1.25 * stock)[..., None]
        window = window * np.where((np.abs(su - 0.36) < 0.012) | (np.abs(su - 0.64) < 0.012), 0.25, 1.0)[..., None]
        window = window * np.where(q < 0.25, 0.22, 1.0)[..., None]
        col = over(col, window, front * 0.95)
        board = (hy > 3.05) & (hy < 3.75) & (su > 0.12) & (su < 0.88)
        letters = (noise(u * 6.5, q * 90) > 0.52) & (np.abs(hy - 3.4) < 0.17) & (su > 0.2) & (su < 0.8)
        col = over(col, np.where(letters[..., None], sign * 0.4 + 0.6, sign * 0.75), board * (q > 0.2))
        air = smooth(15, far, t)[..., None] * 0.85
        col = lerp(col, rgb(0x7a4a74), air)
        out = np.where(hit[..., None], col, img).astype(np.float32)
        # where a house is taller than the one before it, its end wall shows above that roof
        for i in range(n - 2, 0, -1):
            z0, low, high = float(edges[i]), float(tall[i - 1]), float(tall[i])
            if high <= low:
                continue
            out_x = dx * z0 * s - abs(wall)
            ey = eye + z0 * dy
            face = (out_x >= 0) & (out_x < 9) & (ey > low) & (ey < high) & ~(hit & (t < z0))
            wu, wv = (out_x / 2.2) % 1, ((ey - 4.2) / 3.1) % 1
            pane = (np.abs(wu - 0.5) < 0.2) & (np.abs(wv - 0.5) < 0.27) & (ey < high - 0.9)
            key = (np.floor(out_x / 2.2).astype(np.int64) * 29 + np.floor((ey - 4.2) / 3.1).astype(np.int64) * 61 + i * 7) % 512
            end_col = np.where(pane[..., None], np.where((noise.table[key, 3] > 0.7)[..., None], warm[i] * 0.85,
                                                          rgb(0x141a3c)), tone[i] * 0.8)
            end_col = over(end_col, rgb(0x35304c), smooth(0.55, 0.35, high - ey))
            end_col = lerp(end_col, rgb(0x7a4a74), smooth(15, far, z0) * 0.85)
            out = np.where(face[..., None], end_col, out).astype(np.float32)
        return out

    img = side(img, -8.5, -1)
    img = side(img, 7.5, 1)
    # a tower at the end of the street, and the roofs before it
    end = Layer()
    for _ in range(46):
        px = rng.uniform(470, 730)
        hh, ww = rng.uniform(20, 120), rng.uniform(16, 46)
        end.poly([(px, horizon + 6), (px, horizon - hh), (px + ww, horizon - hh), (px + ww, horizon + 6)],
                 rgb(0x3a2a54) * rng.uniform(0.7, 1.2))
        for _ in range(int(hh / 9)):
            wx_, wy_ = px + rng.uniform(3, ww - 3), horizon - rng.uniform(5, hh - 3)
            end.ellipse(wx_, wy_, 1.6, 2.2, rgb([0xffd58a, 0xbfe4ff, 0xff9a70][rng.integers(3)]))
    end.poly([(622, horizon - 60), (622, 1030), (640, 985), (641, 900), (645, 900), (646, 985), (664, 1030), (664, horizon - 60)],
             rgb(0x3b2d60))
    for wy_ in range(1050, 1440, 17):
        for wx_ in range(628, 662, 9):
            if rng.random() < 0.45:
                end.ellipse(wx_, wy_, 2, 3.4, rgb(0xffe0a0))
    color, alpha = end.arrays()
    # only where the sky or the farthest houses are
    near_wall = ((dx < -1e-4) & (-8.5 / np.minimum(dx, -1e-4) < 70)) | ((dx > 1e-4) & (7.5 / np.maximum(dx, 1e-4) < 70))
    img = over(img, color, alpha * ~near_wall)

    # wet road and pavements
    below = dy < -1e-4
    tz = np.where(below, eye / np.maximum(-dy, 1e-4), 1e5)
    gx = tz * dx
    road = below & (tz < 1e4) & (gx > -8.5) & (gx < 7.5)
    wet = noise.fbm(gx / 1.4, tz / 4.0, 5)
    asphalt = rgb(0x0e0d1c) * (0.55 + 0.9 * noise.fbm(gx * 9.0, tz * 9.0, 3))[..., None]
    pavement = np.abs(gx + 0.5) > 5.0
    joints = ((np.abs((gx / 0.8) % 1 - 0.5) > 0.47) | (np.abs((tz / 0.8) % 1 - 0.5) > 0.47)) & pavement
    asphalt = np.where(pavement[..., None], rgb(0x1d1826) * (0.7 + 0.6 * wet)[..., None], asphalt)
    asphalt = asphalt * np.where(joints, 0.6, 1.0)[..., None]
    mirror_y = np.clip((2 * horizon - y) + (noise.fbm(x / 25.0, tz * 2.6, 4) - 0.5) * 120 * smooth(0, 500, y - horizon),
                       0, H - 1).astype(np.int64)
    mirror_x = np.clip(x + (noise.fbm(x / 60.0, tz * 5.0 + 9, 3) - 0.5) * 36, 0, W - 1).astype(np.int64)
    reflection = blur(img[mirror_y, mirror_x], 2.0, 26)
    gloss = np.where(pavement, 0.5, 0.45 + 0.55 * smooth(0.42, 0.62, wet))
    ground = asphalt + reflection * (gloss * (1 - 0.35 * smooth(1700, 2400, y)))[..., None]
    paint = (np.abs(gx + 0.5) < 0.09) & ((tz % 6.0) < 3.0)
    paint |= (np.abs(np.abs(gx + 0.5) - 4.7) < 0.08)
    paint |= (tz > 11.0) & (tz < 14.5) & (np.abs(gx + 0.5) < 4.4) & (((gx + 40) / 0.9) % 1 < 0.5)  # a crossing
    ground = over(ground, rgb(0x8d86a8) * (0.6 + 0.8 * wet)[..., None], 
                  (paint & road) * smooth(0.3, 0.55, noise.fbm(gx * 4, tz * 2, 4)) * 0.75)
    ground = lerp(ground, rgb(0x4a2c58), smooth(40, far, tz)[..., None] * 0.6)
    img = over(img, ground, smooth(horizon - 1, horizon + 3, y))

    def project(wx_, wy_, wz_):
        return vx + wx_ / wz_ * focal, horizon - (wy_ - eye) / wz_ * focal

    # posts of the street lamps, people far off
    posts = Layer()
    for z0, s in ((9, 1), (17, -1), (26, 1), (36, -1), (50, 1), (66, -1), (88, 1), (115, -1)):
        wx_ = 4.9 if s > 0 else -5.9
        px, py = project(wx_, 5.6, z0)
        bx_, by_ = project(wx_, 0, z0)
        posts.line([(bx_, by_), (px, py)], rgb(0x08070f), max(1.5, 0.16 * focal / z0))
        ax, ay = project(wx_ - s * 0.9, 5.75, z0)
        posts.line([(px, py), (ax, ay)], rgb(0x08070f), max(1.2, 0.09 * focal / z0))
        lamps.append((ax, ay + 4, z0))
    for z0, wx_ in ((13, -5.6), (15, -5.0), (22, 5.4), (31, -6.2), (19, 1.4)):
        px, foot = project(wx_, 0, z0)
        u_ = focal / z0
        posts.ellipse(px, foot - 1.66 * u_, 0.14 * u_, 0.16 * u_, rgb(0x07060d))
        posts.poly([(px - 0.28 * u_, foot - 0.75 * u_), (px - 0.24 * u_, foot - 1.45 * u_), (px, foot - 1.54 * u_),
                    (px + 0.24 * u_, foot - 1.45 * u_), (px + 0.28 * u_, foot - 0.75 * u_)], rgb(0x08070f))
        for leg in (-1, 1):
            posts.line([(px + leg * 0.1 * u_, foot - 0.8 * u_), (px + leg * 0.2 * u_, foot)], rgb(0x07060d), 0.13 * u_)
    img = posts.onto(img, 3.0)

    # the lens is focused a little way down the street: soften what is near and far
    soft = blur(img, 4.5)
    img = over(img, soft, np.clip(0.35 + smooth(1700, 2300, y) * 0.55 + (1 - smooth(100, 900, y)) * 0.4, 0, 1))

    # lights: halos, bokeh discs, and their streaks on the wet road
    def disc(img, cx, cy, r, color, strength):
        x0, x1 = max(0, int(cx - r - 4)), min(W, int(cx + r + 5))
        y0, y1 = max(0, int(cy - r - 4)), min(H, int(cy + r + 5))
        if x1 <= x0 or y1 <= y0:
            return
        d = np.hypot(x[y0:y1, x0:x1] - cx, y[y0:y1, x0:x1] - cy)
        body = 1 - smooth(r - 2.5, r + 1.5, d)
        rim = np.exp(-((d - r + 3) / 2.8) ** 2)
        a = body * (0.78 + 0.22 * (d / max(r, 1)) ** 2) + rim * 0.22 * body
        img[y0:y1, x0:x1] = screen(img[y0:y1, x0:x1], color, a * strength)

    glow = np.zeros_like(img)

    def halo(cx, cy, r, color, strength):
        x0, x1 = max(0, int(cx - 3 * r)), min(W, int(cx + 3 * r))
        y0, y1 = max(0, int(cy - 3 * r)), min(H, int(cy + 3 * r))
        if x1 <= x0 or y1 <= y0:
            return
        d = np.hypot(x[y0:y1, x0:x1] - cx, y[y0:y1, x0:x1] - cy)
        glow[y0:y1, x0:x1] += (np.exp(-d / r * 2.2) * strength)[..., None] * color

    streaks = np.zeros_like(img)

    def streak(cx, height_y, width, color, strength):
        mirrored = 2 * horizon - height_y
        x0, x1 = max(0, int(cx - width * 3)), min(W, int(cx + width * 3))
        if x1 <= x0:
            return
        yy, xx = y[int(horizon):, x0:x1], x[int(horizon):, x0:x1]
        a = np.exp(-((xx - cx) / width) ** 2) * np.exp(-((yy - min(mirrored, H - 150)) / 260.0) ** 2)
        streaks[int(horizon):, x0:x1] += (a * strength)[..., None] * color

    for ax, ay, z0 in lamps:
        r = max(5.0, 30 - z0 * 0.2) if z0 > 12 else 40.0
        halo(ax, ay, r * 2.4, rgb(0xffab4a), 0.5)
        disc(img, ax, ay, r, rgb(0xffd9a0), 0.95)
        streak(ax, ay, 5 + 70 / z0, rgb(0xffb060), 0.75)
    # tail lights ahead, head lights coming
    for z0, wx_, color, core in ((13, 1.5, 0xff1d28, 0xff7060), (34, 2.2, 0xff2a30, 0xff8a70), (19, -3.2, 0xdfe9ff, 0xffffff),
                                 (55, -2.6, 0xfff0d0, 0xffffff), (80, 2.0, 0xff3030, 0xff9080)):
        if z0 < 40:
            body = Layer()
            px, foot = project(wx_, 0, z0)
            u_ = focal / z0
            body.poly([(px - 0.95 * u_, foot - 0.3 * u_), (px - 0.9 * u_, foot - 0.95 * u_), (px - 0.6 * u_, foot - 1.45 * u_),
                       (px + 0.6 * u_, foot - 1.45 * u_), (px + 0.9 * u_, foot - 0.95 * u_), (px + 0.95 * u_, foot - 0.3 * u_)],
                      rgb(0x100d1c))
            body.poly([(px - 0.72 * u_, foot - 1.0 * u_), (px - 0.52 * u_, foot - 1.36 * u_), (px + 0.52 * u_, foot - 1.36 * u_),
                       (px + 0.72 * u_, foot - 1.0 * u_)], rgb(0x3a2e58))
            for leg in (-0.68, 0.68):
                body.ellipse(px + leg * u_, foot - 0.22 * u_, 0.2 * u_, 0.24 * u_, rgb(0x050408))
            img = body.onto(img, 2.0)
        for s in (-0.68, 0.68):
            px, py = project(wx_ + s, 0.8, z0)
            r = max(6.0, 0.14 * focal / z0 + 5)
            halo(px, py, r * 2.6, rgb(color), 0.55)
            disc(img, px, py, r, rgb(core), 0.95)
            streak(px, py + 40, 5 + 40 / z0, rgb(color), 0.55)
    # many small lights far down the street, and large soft ones from the signs
    palette = [rgb(c) for c in (0xffb24a, 0xff4f6a, 0x42d8ff, 0xfff0c0, 0x9a6bff, 0x50f0a0, 0xffc870)]
    for _ in range(150):
        cx = vx + rng.normal(0, 130)
        cy = horizon - abs(rng.normal(0, 70)) + rng.uniform(-10, 30)
        disc(img, cx, cy, rng.uniform(3, 13), palette[rng.integers(len(palette))], rng.uniform(0.25, 0.8))
    for i in range(46):
        sx = -1 if i % 2 else 1
        z0 = rng.uniform(8, 34)
        px, py = project(-8.2 if sx < 0 else 7.2, rng.choice([rng.uniform(2.6, 4.2), rng.uniform(4, 9)]), z0)
        color = palette[rng.integers(len(palette))]
        r = rng.uniform(13, 40) * (1.4 if z0 < 13 else 1.0)
        disc(img, px + rng.normal(0, 10), py, r, color, rng.uniform(0.2, 0.55))
        halo(px, py, r * 1.6, color, 0.16)
    for row, z0 in enumerate((12.0, 20.0, 31.0)):
        for i in range(17):
            f = i / 16
            px, py = project(lerp(-8.3, 7.3, f), 7.6 - 1.3 * math.sin(math.pi * f) + 0.4 * row, z0)
            r = max(3.5, 150 / z0)
            disc(img, px, py, r, rgb(0xffc56e), 0.78)
            halo(px, py, r * 2.2, rgb(0xff9a3a), 0.16)
    broken = smooth(0.3, 0.7, noise.fbm(x / 40.0, y / 7.0, 4)) * 0.8 + 0.25
    img = screen(img, np.clip(streaks * broken[..., None], 0, 1), 1.0)
    img = screen(img, np.clip(glow, 0, 1), 0.8)

    # a few raindrops' worth of light right before the lens
    for _ in range(9):
        side_ = rng.choice([-1, 1])
        disc(img, W / 2 + side_ * rng.uniform(380, 560), rng.uniform(900, 2300), rng.uniform(34, 76),
             palette[rng.integers(len(palette))], rng.uniform(0.07, 0.17))
    return finish(img, rng, grain=0.011, vignette=0.28, contrast=0.12, saturation=1.15)


# ---------------------------------------------------------------- autumn forest

LEAF = np.array([(1.0, 0), (0.55, 0.16), (0.62, 0.45), (0.25, 0.36), (0.12, 0.72), (-0.15, 0.42), (-0.55, 0.55),
                 (-0.45, 0.2), (-0.8, 0.05), (-1.15, 0.03), (-0.8, -0.03), (-0.45, -0.2), (-0.55, -0.55), (-0.15, -0.42),
                 (0.12, -0.72), (0.25, -0.36), (0.62, -0.45), (0.55, -0.16)], np.float32)


OVAL = np.array([(1.0, 0), (0.6, 0.38), (0.1, 0.55), (-0.45, 0.45), (-0.8, 0.14), (-1.15, 0.03), (-0.8, -0.14),
                 (-0.45, -0.45), (0.1, -0.55), (0.6, -0.38)], np.float32)


def leaf(layer, cx, cy, size, angle, squash, color, shape=LEAF):
    ca, sa = math.cos(angle), math.sin(angle)
    pts = [(cx + (px * ca - py * sa * squash) * size, cy + (px * sa + py * ca * squash) * size) for px, py in shape]
    layer.poly(pts, color)


def forest(rng):
    noise = Noise(rng)
    x, y = grid()
    horizon = 1360
    img = gradient(y, [(0, 0x6f8fb0), (500, 0xc8cfc0), (900, 0xffe6a8), (1360, 0xf2b860), (2400, 0xf2b860)])
    img = screen(img, rgb(0xfff2c0), np.exp(-np.hypot(x - 610, (y - 880) * 0.8) / 380) * 0.85)
    autumn = [0x8c1f0c, 0xc23a0e, 0xe4600f, 0xf28a14, 0xf8ae1e, 0xfccd32, 0x9a7a14, 0x6e4a10]

    def pick(bias):
        i = int(np.clip(bias * len(autumn) + rng.normal(0, 1.1), 0, len(autumn) - 1))
        return rgb(autumn[i])

    def foliage(layer, count, size, ys, spread, per, hues, bright):
        for _ in range(count):
            cx, cy = rng.uniform(-60, W + 60), rng.uniform(*ys)
            gap = math.hypot((cx - 610) / 230.0, (cy - 930) / 430.0)
            if gap < 1 and rng.random() > gap ** 2:
                continue
            hue = float(noise.fbm(cx / 330.0 + hues, cy / 290.0, 3)) * 2.2 - 0.6
            light = rng.uniform(0.75, 1.2) * bright
            for _ in range(per):
                ox, oy = rng.normal(0, spread), rng.normal(0, spread * 0.55)
                up = 1.0 - 0.35 * np.clip(oy / spread, -1, 1)
                leaf(layer, cx + ox, cy + oy, size * rng.uniform(0.7, 1.25), rng.uniform(0, 6.3), rng.uniform(0.45, 1.0),
                     pick(hue) * light * up)

    def trunk(layer, px, base, width, top, color, lean, lit=True):
        n = 40
        ys = np.linspace(base, top, n)
        t = (base - ys) / max(1.0, base - top)
        mid = px + lean * t + (noise.fbm(ys / 260.0, px / 7.0, 3) - 0.5) * min(width, 55) * 1.1
        half = width / 2 * (1 - 0.5 * t) + width * 0.3 * np.exp(-t * 22)
        layer.poly([(m - h, yy) for m, h, yy in zip(mid, half, ys)] + [(m + h, yy) for m, h, yy in zip(mid, half, ys)][::-1],
                   color)
        # lit side and limbs
        if lit:
            layer.poly([(m + h * 0.35, yy) for m, h, yy in zip(mid, half, ys)] +
                       [(m + h * 0.98, yy) for m, h, yy in zip(mid, half, ys)][::-1], lerp(color, rgb(0xc8844a), 0.33))
        for _ in range(int(rng.integers(2, 5))):
            i = int(rng.integers(n // 4, n - 4))
            s = rng.choice([-1, 1])
            bx, by = mid[i], ys[i]
            end = (bx + s * rng.uniform(80, 300), by - rng.uniform(90, 300))
            pts = bezier((bx, by), (bx + s * 60, by - 30), end, 10)
            for k in range(len(pts) - 1):
                layer.line(pts[k:k + 2], color, max(1.0, half[i] * 0.45 * (1 - k / 10)), 0.85)

    # the woods, far to near, with haze between
    bark = (noise.fbm(x / 7.0, y / 46.0, 4) - 0.5) * 1.3 + (noise.fbm(x / 26.0, y / 120.0, 3) - 0.5) * 0.9
    depths = [(90, 6, 16, 1360, 0xc09a78, 1700, 6.5, 12, 4.0, 0.60), (48, 14, 30, 1385, 0x86624c, 1300, 9, 22, 2.2, 0.38),
              (22, 30, 58, 1440, 0x4e362c, 760, 14, 38, 1.0, 0.16), (10, 58, 98, 1530, 0x302019, 300, 23, 55, 0.0, 0.04)]
    for k, (trunks, w0, w1, base, color, clumps, size, spread, soft, hazing) in enumerate(depths):
        layer = Layer(W, H, 2)
        for i in range(trunks):
            px = rng.uniform(-30, W + 30)
            if 480 < px < 740 and k > 0:
                px = 480 - rng.uniform(0, 420) if px < 610 else 740 + rng.uniform(0, 320)
            trunk(layer, px, base + rng.uniform(-15, 25), rng.uniform(w0, w1), rng.uniform(-200, 250),
                  rgb(color) * rng.uniform(0.82, 1.15), rng.normal(0, 40))
        img = layer.onto(img, soft, shade=1 + bark * (0.25 + 0.2 * k))
        crowns = Layer(W, H, 2)
        foliage(crowns, clumps, size, (-60, base - 330 + k * 30), spread, 22, k * 3.7, 1.0)
        foliage(crowns, clumps // 5, size, (base - 320, base - 20), spread * 0.7, 14, k * 3.7 + 9, 0.85)
        img = crowns.onto(img, soft)
        img = over(img, rgb(0xf6d08c), hazing * (0.35 + 0.65 * np.exp(-((y - 1100) / 520.0) ** 2)))

    # the floor: a path between banks of fallen leaves
    floor = gradient(y, [(1360, 0xc88a3c), (1500, 0x9a5418), (1900, 0x6a3410), (2400, 0x341806)])
    z = 1 / np.maximum((y - horizon) / (H - horizon), 0.03)
    wx = (x - W / 2) * z / 700.0
    floor = floor * (0.55 + 0.9 * noise.fbm(wx * 3.0, z * 3.0, 5))[..., None]
    bend = 0.55 * np.sin(z * 0.45 + 0.7) - 0.25
    pathness = 1 - smooth(0.42, 0.62, np.abs(wx - bend) + (noise.fbm(wx * 4, z * 4, 4) - 0.5) * 0.5)
    dirt = rgb(0x8a6444) * (0.6 + 0.75 * noise.fbm(wx * 14, z * 14, 4))[..., None]
    floor = over(floor, dirt, pathness)
    floor = over(floor, rgb(0xe6ae5c), np.exp(-(y - horizon) / 130.0) * 0.8)
    img = over(img, floor, smooth(1372, 1420, y + 46 * (noise.fbm(x / 70.0, y / 40.0, 4) - 0.5)))

    litter = Layer(W, H, 2)
    for i, py in enumerate(np.sort(1430 + (H + 40 - 1430) * rng.random(17000) ** 0.85)):
        px = rng.uniform(-30, W + 30)
        zz = 1 / max((py - horizon) / (H - horizon), 0.04)
        off = abs((px - W / 2) * zz / 700.0 - (0.55 * math.sin(zz * 0.45 + 0.7) - 0.25))
        if off < 0.45 and rng.random() < 0.82:
            continue
        size = 4 + 30 * ((py - horizon) / (H - horizon)) ** 1.25
        shade_ = lerp(1.1, 0.72, smooth(1700, 2400, py))
        col = pick(float(noise.fbm(px / 200.0, py / 90.0, 3)) * 1.8 - 0.4) * rng.uniform(0.55, 1.05) * shade_
        angle, squash = rng.uniform(0, 6.3), rng.uniform(0.6, 1.0)
        shape = OVAL if rng.random() < 0.65 else LEAF
        size *= rng.uniform(0.7, 1.2)
        leaf(litter, px + size * 0.12, py + size * 0.2, size, angle, squash * 0.6, col * 0.35, shape)
        leaf(litter, px, py, size, angle, squash * 0.62, col, shape)
        litter.line([(px - math.cos(angle) * size, py - math.sin(angle) * size * 0.4),
                     (px + math.cos(angle) * size * 0.7, py + math.sin(angle) * size * 0.28)], col * 1.35, size * 0.06)
    img = litter.onto(img)

    # two old trunks in front, with bark and moss
    old = Layer(W, H, 2)
    trunk(old, 82, 2090, 185, -150, rgb(0x3c2a1e), 30, False)
    trunk(old, 1020, 1880, 130, -150, rgb(0x443024), -46, False)
    color, alpha = old.arrays()
    wander = noise.fbm(x / 70.0, y / 160.0, 3) * 2.2
    ridges = noise.ridged(x / 15.0 + wander, y / 120.0, 5)
    plates = noise.fbm(x / 9.0 + wander, y / 22.0, 4)
    color = color * (0.35 + 1.25 * ridges + 0.7 * (plates - 0.5))[..., None]
    # round: dark at the edges, the side toward the middle of the picture catching the sun
    solid = blur(alpha, 24, 2)
    toward = np.where(x < W / 2, 1.0, -1.0)
    side_light = np.clip((np.roll(solid, 34, axis=1) - np.roll(solid, -34, axis=1)) * toward, 0, 1)
    color = color * (0.45 + 0.75 * smooth(0.45, 1.0, solid))[..., None]
    color = color + rgb(0xd08a38) * (side_light * (0.2 + 0.8 * ridges) * 0.55)[..., None]
    moss = smooth(0.52, 0.68, noise.fbm(x / 55.0, y / 130.0, 5)) * smooth(700, 1500, y)
    color = over(color, rgb(0x6c7a1c) * (0.4 + 1.2 * noise.fbm(x / 6.0, y / 6.0, 3))[..., None], moss * 0.85)
    img = over(img, color, alpha)
    ferns = Layer(W, H, 2)
    for cx, cy, s in ((150, 2130, 1.25), (30, 2290, 1.5), (990, 1930, 0.9), (1070, 2160, 1.3), (330, 1560, 0.45),
                      (860, 1600, 0.5)):
        for f in range(11):
            a = -math.pi / 2 + (f - 5) * 0.27 + rng.normal(0, 0.1)
            length = s * rng.uniform(150, 260)
            tip = (cx + math.cos(a) * length, cy + math.sin(a) * length * 0.55 + length * 0.12)
            pts = bezier((cx, cy), (cx + math.cos(a) * length * 0.5, cy + math.sin(a) * length * 0.9), tip, 16)
            col = lerp(rgb(0x7a4a0c), rgb(0xe0a020), rng.random()) * rng.uniform(0.7, 1.05)
            ferns.line(pts, col * 0.7, 3 * s)
            for k in range(2, 16):
                p, q = pts[k], pts[k - 1]
                d = math.atan2(p[1] - q[1], p[0] - q[0])
                for side_ in (-1, 1):
                    ang = d + side_ * 1.05
                    ln = s * 34 * (1 - k / 18)
                    ferns.poly([(p[0], p[1]), (p[0] + math.cos(ang - 0.25) * ln * 0.55, p[1] + math.sin(ang - 0.25) * ln * 0.55),
                                (p[0] + math.cos(ang) * ln, p[1] + math.sin(ang) * ln),
                                (p[0] + math.cos(ang + 0.3) * ln * 0.5, p[1] + math.sin(ang + 0.3) * ln * 0.5)],
                               col * (1.1 if side_ > 0 else 0.85))
    img = ferns.onto(img)

    # sun shafts through the gap
    ang = np.arctan2(y - 330.0, x - 760.0)
    rays = smooth(0.48, 0.75, noise.fbm(ang * 17.0, 3.0, 4)) * smooth(0.9, 1.5, ang) * (1 - smooth(2.3, 2.8, ang))
    dist = np.hypot(x - 760, y - 330)
    rays = blur(rays * smooth(120, 600, dist) * (1 - smooth(1100, 1900, dist)), 7)
    img = screen(img, rgb(0xffe4a0), rays * 0.34)

    near = Layer(W, H, 1)
    for cx, cy, n_ in ((40, 120, 46), (1040, 260, 36), (900, -10, 30), (170, -20, 40)):
        near.line(bezier((cx + (-260 if cx < 540 else 260), cy - 120), (cx, cy - 90), (cx, cy + 40)), rgb(0x1c100a), 11)
        for _ in range(n_):
            leaf(near, cx + rng.normal(0, 95), cy + rng.normal(0, 85), rng.uniform(26, 46), rng.uniform(0, 6.3),
                 rng.uniform(0.5, 1.0), pick(rng.uniform(0.1, 0.7)) * rng.uniform(0.6, 1.1))
    for _ in range(16):  # falling leaves
        leaf(near, rng.uniform(100, 980), rng.uniform(500, 1900), rng.uniform(10, 24), rng.uniform(0, 6.3),
             rng.uniform(0.35, 0.9), pick(rng.uniform(0.3, 0.8)) * 1.1)
    img = near.onto(img, 4.5)
    glow = blur(np.clip(img - 0.62, 0, 1), 18)
    img = screen(img, np.clip(glow * 1.3, 0, 1), 1.0)
    return finish(img, rng, grain=0.018, vignette=0.3, contrast=0.22, saturation=1.1)


# ---------------------------------------------------------------- covers

def font(name, size, weight=None):
    f = ImageFont.truetype(os.path.join(FONTS, name), size)
    if weight is not None:
        axes = f.get_variation_axes()
        values = [a["default"] for a in axes]
        for i, a in enumerate(axes):
            if a["name"] in (b"Weight", "Weight"):
                values[i] = weight
            if a["name"] in (b"Optical size", "Optical size"):
                values[i] = max(a["minimum"], min(a["maximum"], size / 3))
        f.set_variation_by_axes(values)
    return f


def text(img, xy, content, f, color, spacing=0, anchor="l"):
    """One line with letter spacing; anchor l, m or r about xy."""
    d = ImageDraw.Draw(img)
    widths = [d.textlength(c, font=f) for c in content]
    total = sum(widths) + spacing * (len(content) - 1)
    px = xy[0] - {"l": 0, "m": total / 2, "r": total}[anchor]
    if spacing == 0:
        d.text((px, xy[1]), content, font=f, fill=color)
        return
    for c, w in zip(content, widths):
        d.text((px, xy[1]), c, font=f, fill=color)
        px += w + spacing


def paper(a, noise, rng, amount=0.05):
    h, w = a.shape[:2]
    x, y = grid(w, h)
    mott = noise.fbm(x / 140.0, y / 140.0, 5) - 0.5
    fiber = noise.fbm(x / 3.0, y / 3.0, 3) - 0.5
    return finish(a * (1 + amount * 1.6 * mott + amount * fiber)[..., None], rng, grain=0.012, vignette=0.12,
                  contrast=0.05, saturation=1.0)


def cover_sun(rng):
    """A banded sun over layered hills."""
    noise = Noise(rng)
    s = 1000
    x, y = grid(s, s)
    a = gradient(y, [(0, 0x1d1b4c), (300, 0x6a2a6a), (520, 0xd9485a), (700, 0xf8a25a), (1000, 0xf8a25a)])
    d = np.hypot(x - 500, y - 500)
    sun = 1 - smooth(248, 250.5, d)
    for i in range(6):
        top = 510 + i * 40
        sun *= 1 - (smooth(top - 1, top + 1, y) * (1 - smooth(top + 5 + i * 3, top + 7 + i * 3, y)))
    a = over(a, gradient(y, [(250, 0xfff0a8), (500, 0xffc857), (750, 0xff6a4a)]), sun)
    a = screen(a, rgb(0xff9a60), np.exp(-np.maximum(d - 250, 0) / 90) * (d > 250) * 0.35)
    for base, amp, color, sc in ((700, 90, 0x8a2a5c, 230.0), (780, 105, 0x531d55, 190.0), (880, 90, 0x2a1242, 160.0)):
        ridge = base - amp * 2 * (noise.fbm(x / sc + base, 0.5, 4) - 0.35)
        a = over(a, rgb(color), smooth(-1.2, 1.2, y - ridge))
    img = paper(a, noise, rng)
    text(img, (500, 64), "COPPER HOURS", font("dm_sans_var.ttf", 92, 700), (255, 238, 205), 10, "m")
    text(img, (500, 182), "OTTILIE BRAND", font("dm_sans_var.ttf", 36, 500), (255, 190, 160), 14, "m")
    return img


def cover_blocks(rng):
    """A grid of half circles, quarter circles and bars on cream."""
    noise = Noise(rng)
    s = 1000
    layer = Layer(s, s, 3)
    colors = [rgb(c) for c in (0x14505c, 0xe4572e, 0xf3a712, 0x8fb996, 0x2b2d42, 0xd9a5a0)]
    cream = rgb(0xf1e8d6)
    layer.poly([(0, 0), (s, 0), (s, s), (0, s)], cream)
    cell, x0, y0 = 215, 70, 70
    for j in range(3):
        for i in range(4):
            cx, cy = x0 + i * cell, y0 + j * cell
            a, b = rng.choice(len(colors), 2, replace=False)
            fg, bg = colors[a], colors[b]
            layer.poly([(cx, cy), (cx + cell, cy), (cx + cell, cy + cell), (cx, cy + cell)], bg)
            kind, turn = rng.integers(4), int(rng.integers(4))
            box = [cx * 3, cy * 3, (cx + cell) * 3, (cy + cell) * 3]
            if kind == 0:
                corner = [(cx, cy), (cx + cell, cy), (cx + cell, cy + cell), (cx, cy + cell)][turn]
                layer.draw.pieslice([(corner[0] - cell) * 3, (corner[1] - cell) * 3, (corner[0] + cell) * 3,
                                     (corner[1] + cell) * 3], turn * 90, turn * 90 + 90, fill=ink(fg))
            elif kind == 1:
                layer.draw.pieslice(box, turn * 90, turn * 90 + 180, fill=ink(fg))
            elif kind == 2:
                layer.ellipse(cx + cell / 2, cy + cell / 2, cell * 0.36, cell * 0.36, fg)
                layer.ellipse(cx + cell / 2, cy + cell / 2, cell * 0.13, cell * 0.13, cream)
            else:
                for k in range(4):
                    off = cell / 4 * k
                    if turn % 2:
                        layer.poly([(cx + off, cy), (cx + off + cell / 8, cy), (cx + off + cell / 8, cy + cell),
                                    (cx + off, cy + cell)], fg)
                    else:
                        layer.poly([(cx, cy + off), (cx + cell, cy + off), (cx + cell, cy + off + cell / 8),
                                    (cx, cy + off + cell / 8)], fg)
    img = paper(layer.arrays()[0], noise, rng, 0.07)
    text(img, (70, 748), "Night Ferry", font("Nunito[wght].ttf", 118, 800), (36, 38, 58))
    text(img, (74, 892), "Velden Park", font("Nunito[wght].ttf", 46, 500), (196, 74, 40))
    return img


def cover_waves(rng):
    """Wide: stacked waves under a pale moon."""
    noise = Noise(rng)
    w, h = 1280, 720
    x, y = grid(w, h)
    a = gradient(y, [(0, 0x0b2a3a), (420, 0x1f6a73), (720, 0x1f6a73)])
    d = np.hypot(x - 965, y - 205)
    a = screen(a, rgb(0x9fe0d0), np.exp(-d / 140) * 0.4)
    a = over(a, rgb(0xf6efd8) * (0.88 + 0.24 * noise.fbm(x / 40.0, y / 40.0, 4))[..., None], 1 - smooth(108, 110.5, d))
    stars = (rng.random((h, w)) > 0.9993).astype(np.float32)
    a = screen(a, np.ones(3, np.float32), blur(stars, 0.8) * 4 * (1 - smooth(200, 380, y)) * (d > 130))
    for i, color in enumerate((0x2a8a86, 0x55ab92, 0xd9b36c, 0xe07a4f, 0xa8434f, 0x4a2246)):
        base = 400 + i * 62
        line = base + 26 * np.sin(x / (115.0 + 17 * i) + i * 2.1) + 34 * (noise.fbm(x / 210.0 + i * 5, 1.0, 3) - 0.5)
        a = over(a, rgb(0x05141c), np.exp(-np.maximum(line - y, 0) / 16.0) * (y < line) * 0.35)
        a = over(a, rgb(color) * (1.12 - 0.35 * np.clip((y - line) / 190.0, 0, 1))[..., None], smooth(-1.2, 1.2, y - line))
    img = paper(a, noise, rng)
    text(img, (76, 90), "Low Tide Letters", font("Quicksand[wght].ttf", 82, 700), (246, 239, 216))
    text(img, (80, 208), "MARLOW VANTER", font("Quicksand[wght].ttf", 34, 600), (159, 224, 208), 9)
    return img


def cover_orchard(rng):
    """Wide: an orchard of translucent discs on thin stems, on a dark ground."""
    noise = Noise(rng)
    w, h = 1280, 720
    x, y = grid(w, h)
    a = lerp(rgb(0x14182c), rgb(0x2c1c3c), ((x / w + y / h) / 2)[..., None])
    ground = 628
    a = over(a, rgb(0x0e0c18), smooth(ground - 1, ground + 1, y))
    colors = (0xff4d6d, 0xff9e3d, 0xffd84d, 0x3ddc97, 0x3db8ff, 0x8a6bff)
    trees = ((110, 430, 92), (262, 500, 66), (405, 370, 138), (600, 468, 90), (762, 400, 118), (930, 506, 72),
             (1085, 392, 128), (1215, 486, 80))
    for i, (cx, cy, r) in enumerate(trees):
        color = rgb(colors[(i * 5 + 2) % len(colors)])
        stem = (1 - smooth(2.0, 3.4, np.abs(x - cx))) * smooth(cy - 1, cy + 1, y) * (1 - smooth(ground - 1, ground + 1, y))
        a = over(a, rgb(0xd8cce8), stem * 0.75)
        d = np.hypot(x - cx, y - cy)
        inside = 1 - smooth(r - 1.5, r + 1, d)
        a = screen(a, color, inside * (0.5 + 0.4 * np.clip((cy - y) / r * 0.6 + 0.5, 0, 1)))
        a = screen(a, color, np.exp(-((d - r - 16) / 1.5) ** 2) * 0.45)
        a = screen(a, np.ones(3, np.float32), np.exp(-np.hypot(x - cx + r * 0.38, y - cy + r * 0.42) / (r * 0.16)) * inside * 0.7)
        shade = np.exp(-((x - cx) / (r * 0.7)) ** 2 - ((y - ground - 14) / 9.0) ** 2)
        a = screen(a, color, shade * 0.45)
    img = paper(a, noise, rng, 0.04)
    text(img, (1200, 56), "GLASS ORCHARD", font("atkinson_bold.ttf", 76), (248, 242, 250), 4, "r")
    text(img, (1200, 158), "Ilse Morrow and the Quiet Set", font("inter_var.ttf", 34, 500), (196, 180, 214), 0, "r")
    return img


PICTURES = {
    "lake": ("wall-lake.png", lake),
    "meadow": ("wall-meadow.png", meadow),
    "coast": ("wall-coast.png", coast),
    "city": ("wall-city.png", city),
    "forest": ("wall-forest.png", forest),
    "sun": ("cover-square-copper-hours.png", cover_sun),
    "blocks": ("cover-square-night-ferry.png", cover_blocks),
    "waves": ("cover-wide-low-tide.png", cover_waves),
    "orchard": ("cover-wide-glass-orchard.png", cover_orchard),
}


def main(argv):
    if not argv or argv[0].startswith("-") or any(n not in PICTURES for n in argv[1:]):
        print(__doc__ + "\nPictures: " + " ".join(PICTURES))
        return 2
    out = argv[0]
    os.makedirs(out, exist_ok=True)
    names = list(PICTURES)
    for name in argv[1:] or names:
        file, make = PICTURES[name]
        path = os.path.join(out, file)
        make(np.random.default_rng([SEED, names.index(name)])).save(path, optimize=False)
        print(path, flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
