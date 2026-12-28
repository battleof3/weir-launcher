#!/usr/bin/env python3
"""Makes a photo-like wallpaper: an evening lake with a sunset sky, clouds, hazy hills, trees and reflections.

    tools/photo_wallpaper.py [OUT.png] [--seed N] [--size 1080x2400]

Everything is drawn here from gradients and smooth noise, so the same seed gives the same picture (with the same numpy and
PIL). Needs numpy and PIL; no network. To set it on a device see docs/BUILDING.md, "Themes and wallpapers".
"""
import argparse

import numpy as np
from PIL import Image


def rgb(value):
    return np.array([(value >> 16) & 255, (value >> 8) & 255, value & 255], np.float32) / 255


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def over(img, color, alpha):
    a = np.clip(alpha, 0, 1)[..., None]
    return img * (1 - a) + np.asarray(color, np.float32) * a


class Noise:
    def __init__(self, seed):
        self.table = np.random.default_rng(seed).random((512, 512)).astype(np.float32)

    def value(self, x, y):
        xi, yi = np.floor(x).astype(np.int64), np.floor(y).astype(np.int64)
        fx, fy = (x - xi).astype(np.float32), (y - yi).astype(np.float32)
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        t = self.table
        x0, y0, x1, y1 = xi & 511, yi & 511, (xi + 1) & 511, (yi + 1) & 511
        top = t[y0, x0] * (1 - fx) + t[y0, x1] * fx
        bottom = t[y1, x0] * (1 - fx) + t[y1, x1] * fx
        return top * (1 - fy) + bottom * fy

    def fbm(self, x, y, octaves=5, gain=0.55):
        total, norm, amp = 0, 0, 1.0
        for i in range(octaves):
            total = total + amp * self.value(x * 2 ** i + 17.3 * i, y * 2 ** i + 5.1 * i)
            norm += amp
            amp *= gain
        return total / norm


def render(w, h, seed):
    """Drawn in units of u = one pixel of a 1080-wide picture, so other sizes look the same."""
    n = Noise(seed)
    rng = np.random.default_rng(seed + 1)
    u = w / 1080.0
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    x, y = xx / u, yy / u
    wide, tall = 1080.0, h / u
    horizon = tall * 0.64
    sun_x = wide * rng.uniform(0.25, 0.75)
    sun_y = horizon - rng.uniform(330, 420)

    # Sky: deep blue through mauve to a warm band above the hills, with a soft glow around the sun.
    stops = [(0.0, 0x1B2F57), (0.28, 0x3D5C8C), (0.50, 0x8C85A8), (0.66, 0xD6939A), (0.80, 0xF4AE7C), (1.0, 0xFBD596)]
    t = np.clip(y / horizon, 0, 1)
    img = np.stack([np.interp(t, [s for s, _ in stops], [rgb(c)[i] for _, c in stops]) for i in range(3)], -1).astype(np.float32)
    dist = np.hypot(x - sun_x, (y - sun_y) * 1.15)
    img = over(img, rgb(0xFFC47E), 0.55 * np.exp(-(dist / 380) ** 2))
    img = over(img, rgb(0xFFE7B0), 0.70 * np.exp(-(dist / 130) ** 2))
    img = over(img, rgb(0xFFF8E4), smooth(52, 36, dist))

    # Clouds: stretched noise, warped so that no grid shows; lit from below, darker above.
    wx = x + 130 * (n.fbm(x / 300, y / 300) - 0.5)
    wy = y + 70 * (n.fbm(x / 250 + 40, y / 250) - 0.5)
    for scale_x, scale_y, lo, hi, top, bottom, strength in (
            (420, 120, 0.50, 0.76, 0.05, 0.74, 0.92), (170, 48, 0.55, 0.80, 0.30, 0.90, 0.70)):
        density = n.fbm(wx / scale_x + scale_y, wy / scale_y, 6, 0.6)
        below = n.fbm(wx / scale_x + scale_y, (wy + scale_y * 0.22) / scale_y, 6, 0.6)
        band = smooth(top - 0.08, top + 0.18, t) * smooth(bottom + 0.06, bottom - 0.14, t)
        alpha = smooth(lo, hi, density) * band * strength
        lit = smooth(-0.03, 0.09, density - below)
        warm = smooth(0.15, 0.75, t)[..., None]
        shade = rgb(0x324468) * (1 - warm) + rgb(0x8A5E7C) * warm
        light = rgb(0x95A0C4) * (1 - warm) + rgb(0xFFC095) * warm
        near = np.exp(-(dist / 420) ** 2)[..., None]
        light = light + (rgb(0xFFE3AE) - light) * near
        color = shade + (light - shade) * lit[..., None]
        img = img * (1 - alpha[..., None]) + color * alpha[..., None]

    # Hills from far to near: hazier and lighter far away, mottled with woodland nearer by, mist at their feet.
    col = x[0]
    haze = rgb(0xE2A99A)
    layers = ((330, 430, 0x8D7597, 0.30), (235, 330, 0x665C82, 0.18), (150, 250, 0x454763, 0.10), (60, 210, 0x29343F, 0.03))
    for i, (height, scale, base, mist) in enumerate(layers):
        ridge = n.fbm(col / scale + 31 * i, np.full_like(col, 3.7 * i + 0.5), 6, 0.52)
        crest = horizon - height * (0.25 + 1.7 * np.clip(ridge - 0.22, 0, 1))
        # The valley the sun sets into: the far hills dip there.
        crest = crest + (150 - 30 * i) * np.exp(-((col - sun_x) / 260) ** 2) * (i < 3)
        crest = np.minimum(crest, horizon - 14)
        if i > 0:  # tree tops along the ridge
            jag = n.fbm(col / (5 + 3 * i), np.full_like(col, 40.0 + i), 3, 0.7)
            crest = crest - (jag - 0.5) * (8 + 9 * i)
        depth = y - crest[None, :]
        alpha = smooth(-1.2, 1.2, depth) * (y <= horizon + 1)
        texture = n.fbm(x / (26 - 3 * i), y / (16 - 2 * i), 5, 0.65) - 0.5
        patches = n.fbm(x / 190 + 9 * i, y / 90, 4) - 0.5
        color = rgb(base) * (1 + (texture * (0.12 + 0.17 * i) + patches * 0.35)[..., None])
        color = over(color, haze, 0.28 * smooth(90, 0, depth) * np.exp(-((x - sun_x) / 420) ** 2))
        color = over(color, haze, mist + 0.42 * smooth(horizon - 90, horizon, y) * (1 - 0.2 * i))
        img = img * (1 - alpha[..., None]) + color * alpha[..., None]

    land = img
    # Water: the land and sky mirrored, shifted sideways by ripples that grow toward the viewer.
    first = int(horizon * u)
    rows = np.arange(first, h)
    wxp, wyp = xx[first:], yy[first:]
    below = (wyp - first) / u
    far = below / (tall - horizon)
    rx = n.fbm(x[first:] / 90, y[first:] / (5 + 22 * far), 4) - 0.5
    ry = n.fbm(x[first:] / 130 + 70, y[first:] / (6 + 26 * far), 4) - 0.5
    src_x = np.clip(wxp + rx * (6 + 90 * far) * u, 0, w - 1).astype(np.int64)
    src_y = np.clip(2 * first - wyp + ry * (4 + 70 * far) * u - below * 0.05 * u, 0, first - 1).astype(np.int64)
    water = land[src_y, src_x]
    for _ in range(2):  # a soft vertical smear, as on a real surface
        water = (water + np.roll(water, int(5 * u) + 1, 0) * (rows - first > 8 * u)[:, None, None] +
                 np.roll(water, -int(5 * u) - 1, 0) * (rows < h - 8 * u)[:, None, None]) / (
                     1 + (rows - first > 8 * u) * 1.0 + (rows < h - 8 * u) * 1.0)[:, None, None]
    tint = rgb(0x14233A)
    water = water * (0.86 - 0.30 * far)[..., None] + tint * (0.10 + 0.28 * far)[..., None]
    mirrored = dist[src_y, src_x]  # the sun's own reflection stays warm, not grayed by the water's tint
    water = over(water, rgb(0xFFE2AC), 0.75 * smooth(95, 20, mirrored))
    streak = n.fbm(x[first:] / 240, y[first:] / (3 + 9 * far), 4, 0.6)
    water = over(water, rgb(0xC9BBD0), smooth(0.60, 0.78, streak) * (0.34 - 0.22 * far))
    water = over(water, rgb(0x0D1828), smooth(0.45, 0.25, streak) * 0.30)
    # The sun's path: broken glints that spread out toward the viewer.
    spread = 40 + 190 * far
    path = np.exp(-((x[first:] - sun_x + rx * 120) / spread) ** 2)
    glint = smooth(0.54, 0.74, n.fbm(x[first:] / (16 + 30 * far), y[first:] / (3 + 7 * far), 3, 0.7))
    water = over(water, rgb(0xFFD9A0), path * glint * (0.95 - 0.60 * far))
    water = over(water, rgb(0xF2C4A4), 0.55 * smooth(26, 0, below))
    img = img.copy()
    img[first:] = water

    # The near shore: two wooded banks with firs at the sides, dark against water and sky.
    mask = np.zeros((h, w), np.float32)

    def stamp(cx, base_y, height, half):
        x0, x1 = max(0, int((cx - half * 1.5) * u)), min(w, int((cx + half * 1.5) * u) + 1)
        y0, y1 = max(0, int((base_y - height) * u)), min(h, int(base_y * u) + 1)
        if x0 >= x1 or y0 >= y1:
            return
        lx, ly = x[y0:y1, x0:x1], y[y0:y1, x0:x1]
        down = (ly - (base_y - height)) / height
        ragged = n.fbm(lx / 9 + cx, ly / 6, 4, 0.7) - 0.5
        tiers = ((down * height / 26 + np.abs(lx - cx) / 40) % 1.0)
        reach = half * np.clip(down, 0, 1) ** 0.85 * (0.55 + 0.55 * tiers) + ragged * half * 0.9 * np.clip(down * 3, 0, 1)
        tree = np.maximum(smooth(1.2, -1.2, np.abs(lx - cx) - reach), smooth(3.0, 1.0, np.abs(lx - cx)) * (down > 0.02))
        mask[y0:y1, x0:x1] = np.maximum(mask[y0:y1, x0:x1], tree)

    bank_left, bank_right = tall - 250, tall - 160
    edge = n.fbm(col / 70, np.full_like(col, 88.0), 5, 0.6) - 0.5
    crest = np.minimum(bank_left + 290 * smooth(120, 620, col), bank_right + 230 * smooth(1000, 640, col)) + edge * 70
    mask = np.maximum(mask, smooth(-2, 2, y - crest[None, :]))
    for side, count, base, biggest in ((0, 17, bank_left, 560), (1, 11, bank_right, 400)):
        for i in range(count):
            off = rng.uniform(0, 1) ** 1.3 * 400
            cx = off - 30 if side == 0 else wide + 30 - off * 0.85
            height = biggest * (1 - off / 500) * rng.uniform(0.55, 1.0) + 40
            foot = base + 290 * float(smooth(120, 620, off)) + rng.uniform(20, 70)
            stamp(cx, foot, height, height * rng.uniform(0.17, 0.24))
    for cx in rng.uniform(0, wide, 700):  # reeds and grass
        top = float(np.interp(cx, col, crest))
        if top < tall:
            length = rng.uniform(10, 55)
            lean = rng.uniform(-0.3, 0.3)
            x0, x1 = max(0, int((cx - 22) * u)), min(w, int((cx + 22) * u) + 1)
            y0, y1 = max(0, int((top - length) * u)), min(h, int((top + 6) * u) + 1)
            if x0 < x1 and y0 < y1:
                up = (top + 6 - y[y0:y1, x0:x1]) / (length + 6)
                off = np.abs(x[y0:y1, x0:x1] - cx - lean * length * up ** 2)
                mask[y0:y1, x0:x1] = np.maximum(mask[y0:y1, x0:x1], smooth(2.2, 0.2, off - 1.2 * (1 - up)))
    leaf = n.fbm(x / 7, y / 9, 4, 0.7) - 0.5
    clump = n.fbm(x / 60, y / 45, 4) - 0.5
    shore = rgb(0x111A1C) * (1 + (leaf * 0.9 + clump * 1.0)[..., None])
    shore = over(shore, rgb(0x7A5038), smooth(0.08, 0.35, leaf + clump * 0.5) * 0.30 * np.exp(-((x - sun_x) / 520) ** 2))
    img = img * (1 - mask[..., None]) + shore * mask[..., None]

    # What a lens does: a slight softness, light spilling from bright parts, darker corners, grain.
    soft = img.copy()
    for axis in (0, 1):
        soft = (np.roll(soft, 1, axis) + 2 * soft + np.roll(soft, -1, axis)) / 4
    soft[0], soft[-1], soft[:, 0], soft[:, -1] = img[0], img[-1], img[:, 0], img[:, -1]
    img = img * 0.35 + soft * 0.65
    small = Image.fromarray((np.clip(img - 0.62, 0, 1) * 255).astype(np.uint8)).resize((w // 24, h // 24), Image.BILINEAR)
    bloom = np.asarray(small.resize((w, h), Image.BICUBIC), np.float32) / 255
    img = 1 - (1 - np.clip(img, 0, 1)) * (1 - bloom * 0.6)
    r = np.hypot((x - wide / 2) / wide, (y - tall / 2) / tall)
    img = img * (1 - 0.32 * smooth(0.28, 0.72, r))[..., None]
    grain = rng.standard_normal((h, w)).astype(np.float32)
    grain = (grain + np.roll(grain, 1, 0) + np.roll(grain, 1, 1)) / 1.7
    img = img + (grain * 0.014)[..., None] + rng.standard_normal((h, w, 3)).astype(np.float32) * 0.004
    return (np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8)


def main():
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    p.add_argument("out", nargs="?", default="wallpaper.png")
    p.add_argument("--seed", type=int, default=7)
    p.add_argument("--size", default="1080x2400", help="WIDTHxHEIGHT, at least 120x200")
    a = p.parse_args()
    w, h = (int(v) for v in a.size.lower().split("x"))
    if w < 120 or h < 200:
        p.error("the size is too small")
    Image.fromarray(render(w, h, a.seed)).save(a.out)
    print(f"{a.out}: {w}x{h}, seed {a.seed}")


if __name__ == "__main__":
    main()
