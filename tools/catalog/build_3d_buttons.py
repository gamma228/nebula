#!/usr/bin/env python3
"""Build high-detail 3D Pixar-style animated WebP button packs for Nebula Cloud Catalog.

Reads 2x2 3D character pose sheets (OFF, CONNECTING, DANCE_A, DANCE_B) on clean
chroma-key backgrounds (#00FF00 green or #FF00FF magenta), performs boundary-seeded
soft alpha matting + color spill suppression (despill), and renders smooth 20-24 FPS
looping transparent Animated WebP slots (off.webp, connecting.webp, on.webp) into
catalog/buttons/<id>.zip, then updates catalog/index.json with exact SHA-256 hashes.
"""

from __future__ import annotations

import hashlib
import io
import json
import math
import zipfile
from collections import deque
from pathlib import Path
from typing import Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parents[2]
CATALOG_DIR = REPO_ROOT / "catalog"
BUTTONS_DIR = CATALOG_DIR / "buttons"
INDEX_PATH = CATALOG_DIR / "index.json"
ARTIFACT_DIR = Path(r"C:\Users\User\.gemini\antigravity\brain\733adc2f-8452-4988-8393-aacf6cc68a82")

CANVAS_SIZE = 288

CHARACTERS = [
    {
        "id": "groove_buddy",
        "sheet": ARTIFACT_DIR / "vinyl_boy_pose_sheet_1798317384135.jpg",
        "key": "green",
        "accent": (56, 189, 248),
        "accent2": (129, 140, 248),
        "despill": 1.0,
        "char_scale": 0.65,
    },
    {
        "id": "cyber_duck",
        "sheet": ARTIFACT_DIR / "duck_sprite_sheet_1798317373822.jpg",
        "key": "green",
        "accent": (250, 204, 21),
        "accent2": (56, 189, 248),
        "despill": 1.0,
        "char_scale": 0.66,
    },
    {
        "id": "astro_cat",
        "sheet": ARTIFACT_DIR / "cosmic_cyber_kitten_2x2_sheet_1798317379267.jpg",
        "key": "green",
        "accent": (168, 85, 247),
        "accent2": (56, 189, 248),
        "despill": 1.0,
        "char_scale": 0.66,
    },
    {
        "id": "chill_capybara",
        "sheet": ARTIFACT_DIR / "capybara_pose_sheet_v2_1798317423856.jpg",
        "key": "magenta",
        "accent": (251, 146, 60),
        "accent2": (250, 204, 21),
        "despill": 1.0,
        "char_scale": 0.66,
    },
    {
        "id": "cozy_frog",
        "sheet": ARTIFACT_DIR / "frog_king_pose_sheet_1798317408569.jpg",
        "key": "magenta",
        "accent": (52, 211, 153),
        "accent2": (250, 204, 21),
        "despill": 1.0,
        "char_scale": 0.66,
    },
    {
        "id": "bleep_bot",
        "sheet": ARTIFACT_DIR / "mini_robot_pose_sheet_1798317405664.jpg",
        "key": "green",
        "accent": (34, 211, 238),
        "accent2": (129, 140, 248),
        "despill": 1.0,
        "char_scale": 0.64,
    },
    {
        "id": "neon_slime",
        "sheet": ARTIFACT_DIR / "cosmic_jelly_slime_sheet_1798317398517.jpg",
        "key": "magenta",
        "accent": (16, 185, 129),
        "accent2": (56, 189, 248),
        "despill": 1.0,
        "char_scale": 0.64,
    },
    {
        "id": "cyber_flame",
        "sheet": ARTIFACT_DIR / "fire_spirit_3d_pixar_sheet_1798317478138.jpg",
        "key": "green",
        "accent": (249, 115, 22),
        "accent2": (250, 204, 21),
        "despill": 1.0,
        "char_scale": 0.66,
    },
]


def _flood_background(mask: np.ndarray) -> np.ndarray:
    """BFS flood fill from image borders over candidate background pixels."""
    h, w = mask.shape
    visited = np.zeros((h, w), dtype=bool)
    q: deque[Tuple[int, int]] = deque()

    for x in range(w):
        if mask[0, x] and not visited[0, x]:
            visited[0, x] = True
            q.append((0, x))
        if mask[h - 1, x] and not visited[h - 1, x]:
            visited[h - 1, x] = True
            q.append((h - 1, x))
    for y in range(h):
        if mask[y, 0] and not visited[y, 0]:
            visited[y, 0] = True
            q.append((y, 0))
        if mask[y, w - 1] and not visited[y, w - 1]:
            visited[y, w - 1] = True
            q.append((y, w - 1))

    while q:
        cy, cx = q.popleft()
        if cy > 0 and mask[cy - 1, cx] and not visited[cy - 1, cx]:
            visited[cy - 1, cx] = True
            q.append((cy - 1, cx))
        if cy + 1 < h and mask[cy + 1, cx] and not visited[cy + 1, cx]:
            visited[cy + 1, cx] = True
            q.append((cy + 1, cx))
        if cx > 0 and mask[cy, cx - 1] and not visited[cy, cx - 1]:
            visited[cy, cx - 1] = True
            q.append((cy, cx - 1))
        if cx + 1 < w and mask[cy, cx + 1] and not visited[cy, cx + 1]:
            visited[cy, cx + 1] = True
            q.append((cy, cx + 1))

    return visited


def _dilate_bool(mask: np.ndarray, radius: int) -> np.ndarray:
    img = Image.fromarray((mask.astype(np.uint8) * 255))
    img = img.filter(ImageFilter.MaxFilter(size=radius * 2 + 1))
    return np.asarray(img) > 127


def key_out_quadrant(img: Image.Image, key_type: str, despill_strength: float = 1.0) -> Image.Image:
    """High-precision chroma-key extraction with soft border alpha and color despill."""
    arr = np.asarray(img.convert("RGB"), dtype=np.float32)
    r, g, b = arr[:, :, 0], arr[:, :, 1], arr[:, :, 2]

    if key_type == "green":
        excess = g - np.maximum(r, b)
        # Background candidate: clearly green-dominant
        bg_seed_mask = (excess > 24.0) & (g > 110.0)
    else:  # magenta
        excess = np.minimum(r, b) - g
        bg_seed_mask = (excess > 26.0) & (r > 115.0) & (b > 115.0)

    # Outer connected background (protects interior details of the character)
    bg_region = _flood_background(bg_seed_mask)

    # Also catch small enclosed background holes (e.g., between legs/arms/handles) that are VERY pure key color
    if key_type == "green":
        pure_holes = (excess > 110.0) & (g > 180.0)
    else:
        pure_holes = (excess > 110.0) & (r > 180.0) & (b > 180.0)
    bg_region = bg_region | pure_holes

    # Transition fringe band around background region (radius 4px)
    fringe_band = _dilate_bool(bg_region, 4) & (~bg_region)
    near_edge = _dilate_bool(bg_region, 6)

    alpha = np.ones((arr.shape[0], arr.shape[1]), dtype=np.float32)
    alpha[bg_region] = 0.0

    # Smooth anti-aliased alpha ramp in the transition fringe
    ramp = np.clip(1.0 - (excess - 8.0) / 48.0, 0.0, 1.0)
    alpha = np.where(fringe_band, np.minimum(alpha, ramp), alpha)

    # Slight feathering on outer silhouette only to avoid hard jagged JPEG blocks
    alpha_img = Image.fromarray(np.clip(alpha * 255.0, 0, 255).astype(np.uint8))
    alpha_soft = np.asarray(alpha_img.filter(ImageFilter.GaussianBlur(radius=0.65)), dtype=np.float32) / 255.0
    alpha = np.where(near_edge, alpha_soft, alpha)
    alpha = np.where(alpha < 0.03, 0.0, alpha)

    # Color spill suppression (despill) so dark AMOLED backgrounds show ZERO green/magenta halo
    out_r, out_g, out_b = r.copy(), g.copy(), b.copy()
    if key_type == "green":
        max_rb = np.maximum(out_r, out_b)
        spill = np.maximum(0.0, out_g - max_rb)
        # Apply stronger despill near edges, gentle global despill for stray reflections
        edge_factor = np.where(near_edge, 1.0, 0.45) * despill_strength
        out_g = out_g - spill * edge_factor
        # Compensate slight luminance drop on bright fur/fire edges
        out_r = np.clip(out_r + spill * 0.14 * edge_factor, 0.0, 255.0)
        out_b = np.clip(out_b + spill * 0.08 * edge_factor, 0.0, 255.0)
    else:
        # Magenta spill: suppress excess R & B above G on edge/fringe pixels
        min_rb = np.minimum(out_r, out_b)
        spill = np.maximum(0.0, min_rb - out_g)
        edge_factor = np.where(near_edge, 1.0, 0.35) * despill_strength
        out_r = np.clip(out_r - spill * 0.85 * edge_factor, 0.0, 255.0)
        out_b = np.clip(out_b - spill * 0.85 * edge_factor, 0.0, 255.0)
        out_g = np.clip(out_g + spill * 0.12 * edge_factor, 0.0, 255.0)

    rgba = np.stack([
        np.clip(out_r, 0, 255).astype(np.uint8),
        np.clip(out_g, 0, 255).astype(np.uint8),
        np.clip(out_b, 0, 255).astype(np.uint8),
        np.clip(alpha * 255.0, 0, 255).astype(np.uint8),
    ], axis=-1)
    return Image.fromarray(rgba)


def extract_normalized_poses(sheet_path: Path, key_type: str, target_height: int, despill: float) -> list[Image.Image]:
    """Slice 2x2 sheet into [OFF, CONN, DANCE_A, DANCE_B], key out background, crop & normalize."""
    sheet = Image.open(sheet_path).convert("RGB")
    w, h = sheet.size
    hw, hh = w // 2, h // 2
    boxes = [
        (0, 0, hw, hh),        # top-left: OFF
        (hw, 0, w, hh),        # top-right: CONNECTING
        (0, hh, hw, h),        # bottom-left: DANCE_A
        (hw, hh, w, h),        # bottom-right: DANCE_B
    ]
    poses = []
    for box in boxes:
        quad = sheet.crop(box)
        cut = key_out_quadrant(quad, key_type, despill)
        # Tight bounding box based on alpha > 20
        alpha_arr = np.asarray(cut.getchannel("A"))
        ys, xs = np.where(alpha_arr > 20)
        if len(xs) == 0:
            raise RuntimeError(f"Empty cutout in {sheet_path} box={box}")
        x0, x1 = max(0, int(xs.min()) - 2), min(cut.width, int(xs.max()) + 3)
        y0, y1 = max(0, int(ys.min()) - 2), min(cut.height, int(ys.max()) + 3)
        cropped = cut.crop((x0, y0, x1, y1))

        # Scale so max(w, h) fits cleanly in target_height while keeping aspect ratio
        cw, ch = cropped.size
        scale = min(target_height / max(ch, 1), (target_height * 1.06) / max(cw, 1))
        nw = max(1, int(round(cw * scale)))
        nh = max(1, int(round(ch * scale)))
        resized = cropped.resize((nw, nh), Image.Resampling.LANCZOS)
        poses.append(resized)
    return poses


def _radial_glow_layer(size: int, color: Tuple[int, int, int], radius: float, peak_alpha: float) -> Image.Image:
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    cx = cy = size * 0.5
    dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / max(radius, 1.0)
    falloff = np.clip(1.0 - dist, 0.0, 1.0) ** 2.2
    a = np.clip(falloff * peak_alpha * 255.0, 0, 255).astype(np.uint8)
    arr = np.zeros((size, size, 4), dtype=np.uint8)
    arr[:, :, 0] = color[0]
    arr[:, :, 1] = color[1]
    arr[:, :, 2] = color[2]
    arr[:, :, 3] = a
    return Image.fromarray(arr)


def _draw_sparkle(draw: ImageDraw.ImageDraw, cx: float, cy: float, r: float, color: Tuple[int, int, int], alpha: int):
    if alpha <= 2 or r <= 1.2:
        return
    inner = r * 0.28
    pts = [
        (cx, cy - r),
        (cx + inner, cy - inner),
        (cx + r, cy),
        (cx + inner, cy + inner),
        (cx, cy + r),
        (cx - inner, cy + inner),
        (cx - r, cy),
        (cx - inner, cy - inner),
    ]
    draw.polygon(pts, fill=(color[0], color[1], color[2], alpha))
    # Bright white center dot
    cr = max(1.0, r * 0.25)
    draw.ellipse((cx - cr, cy - cr, cx + cr, cy + cr), fill=(255, 255, 255, min(255, int(alpha * 1.15))))


def _place_transformed(
    canvas: Image.Image,
    sprite: Image.Image,
    center_x: float,
    bottom_y: float,
    scale_x: float = 1.0,
    scale_y: float = 1.0,
    angle_deg: float = 0.0,
    opacity: float = 1.0,
) -> None:
    if opacity <= 0.01:
        return
    sw = max(1, int(round(sprite.width * scale_x)))
    sh = max(1, int(round(sprite.height * scale_y)))
    img = sprite.resize((sw, sh), Image.Resampling.BICUBIC)
    if abs(angle_deg) > 0.05:
        img = img.rotate(angle_deg, resample=Image.Resampling.BICUBIC, expand=True)
    if opacity < 0.995:
        a = img.getchannel("A").point(lambda p: int(p * opacity))
        img.putalpha(a)
    px = int(round(center_x - img.width * 0.5))
    py = int(round(bottom_y - img.height))
    canvas.alpha_composite(img, (px, py))


def _draw_ground_shadow(canvas: Image.Image, cx: float, cy: float, rx: float, ry: float, alpha: int):
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.ellipse((cx - rx, cy - ry, cx + rx, cy + ry), fill=(0, 0, 0, max(0, min(255, alpha))))
    layer = layer.filter(ImageFilter.GaussianBlur(radius=6))
    canvas.alpha_composite(layer)


def _draw_comet_ring(
    canvas: Image.Image,
    phase: float,
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    radius: float = 142.0,
) -> None:
    """Smooth dual glowing orbital comet arcs for CONNECTING state."""
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    cx = cy = canvas.width * 0.5

    # Subtle base ring
    d.ellipse(
        (cx - radius, cy - radius, cx + radius, cy + radius),
        outline=(accent[0], accent[1], accent[2], 42),
        width=2,
    )

    # Two opposing comet tails drawn from tapered segments
    for offset_angle, col in [(0.0, accent), (math.pi, accent2)]:
        head = phase * 2.0 * math.pi + offset_angle
        steps = 22
        arc_len = 2.05
        for s in range(steps):
            t0 = s / steps
            t1 = (s + 1) / steps
            a0 = head - t0 * arc_len
            a1 = head - t1 * arc_len
            fade = (1.0 - t0) ** 1.65
            w = max(2, int(round(6.5 * (1.0 - t0 * 0.72))))
            alpha = int(round(235 * fade))
            x0, y0 = cx + radius * math.cos(a0), cy + radius * math.sin(a0)
            x1, y1 = cx + radius * math.cos(a1), cy + radius * math.sin(a1)
            d.line([(x0, y0), (x1, y1)], fill=(col[0], col[1], col[2], alpha), width=w)
        # Luminous comet head flare
        hx, hy = cx + radius * math.cos(head), cy + radius * math.sin(head)
        d.ellipse((hx - 6, hy - 6, hx + 6, hy + 6), fill=(col[0], col[1], col[2], 180))
        d.ellipse((hx - 3.2, hy - 3.2, hx + 3.2, hy + 3.2), fill=(255, 255, 255, 245))

    glow = layer.filter(ImageFilter.GaussianBlur(radius=3.5))
    canvas.alpha_composite(glow)
    canvas.alpha_composite(layer)


def render_off_frames(
    pose_off: Image.Image,
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    n_frames: int = 24,
) -> list[Image.Image]:
    """Peaceful breathing idle animation."""
    frames = []
    base_glow = _radial_glow_layer(CANVAS_SIZE, accent, radius=CANVAS_SIZE * 0.43, peak_alpha=0.22)
    bottom_base = CANVAS_SIZE * 0.855
    cx = CANVAS_SIZE * 0.5

    sparkle_seeds = [
        (0.20, 0.25, 0.00, accent),
        (0.82, 0.22, 0.35, accent2),
        (0.16, 0.66, 0.65, accent2),
        (0.84, 0.60, 0.85, accent),
    ]

    for i in range(n_frames):
        p = i / n_frames
        th = p * 2.0 * math.pi
        breath = 0.5 - 0.5 * math.cos(th)  # 0 -> 1 -> 0 smoothly
        frame = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))

        # Calm ambient aura
        g_alpha = 0.72 + 0.28 * breath
        g_layer = base_glow.copy()
        g_layer.putalpha(g_layer.getchannel("A").point(lambda v: int(v * g_alpha)))
        frame.alpha_composite(g_layer)

        # Subtle calm ring
        ring_layer = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))
        rd = ImageDraw.Draw(ring_layer)
        rd.ellipse(
            (18, 18, CANVAS_SIZE - 18, CANVAS_SIZE - 18),
            outline=(accent[0], accent[1], accent[2], int(34 + 18 * breath)),
            width=2,
        )
        frame.alpha_composite(ring_layer)

        _draw_ground_shadow(frame, cx, bottom_base - 4, 62 + 4 * breath, 12, int(92 - 12 * breath))

        # Gentle breathing squash-and-stretch + tiny calm sway
        sx = 1.0 + 0.018 * breath
        sy = 1.0 - 0.022 * breath + 0.010 * math.sin(th)
        sway = math.sin(th) * 1.4
        _place_transformed(frame, pose_off, cx, bottom_base, scale_x=sx, scale_y=sy, angle_deg=sway)

        # Gentle drifting sparkles
        sp = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))
        sd = ImageDraw.Draw(sp)
        for sx_n, sy_n, offset, col in sparkle_seeds:
            sp_phase = (p + offset) % 1.0
            a = int(170 * (math.sin(sp_phase * math.pi) ** 1.4))
            drift_y = -14.0 * sp_phase
            _draw_sparkle(sd, sx_n * CANVAS_SIZE, sy_n * CANVAS_SIZE + drift_y, 5.5 + 2.5 * math.sin(sp_phase * math.pi), col, a)
        frame.alpha_composite(sp)
        frames.append(frame)
    return frames


def render_connecting_frames(
    pose_off: Image.Image,
    pose_conn: Image.Image,
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    n_frames: int = 26,
) -> list[Image.Image]:
    """Energetic turn-and-wave connecting animation with dual neon comet orbital ring."""
    frames = []
    base_glow = _radial_glow_layer(CANVAS_SIZE, accent, radius=CANVAS_SIZE * 0.46, peak_alpha=0.34)
    bottom_base = CANVAS_SIZE * 0.855
    cx = CANVAS_SIZE * 0.5

    for i in range(n_frames):
        p = i / n_frames
        th = p * 2.0 * math.pi
        pulse = 0.5 + 0.5 * math.sin(th * 2.0)
        frame = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))

        # Pulsing radial energy behind character
        g_layer = base_glow.copy()
        g_layer.putalpha(g_layer.getchannel("A").point(lambda v: int(v * (0.65 + 0.35 * pulse))))
        frame.alpha_composite(g_layer)

        # Expanding radar ripple ring
        ripple_layer = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))
        rdraw = ImageDraw.Draw(ripple_layer)
        rr = CANVAS_SIZE * (0.22 + 0.24 * p)
        ra = int(120 * (1.0 - p) ** 1.4)
        rdraw.ellipse((cx - rr, cx - rr, cx + rr, cx + rr), outline=(accent2[0], accent2[1], accent2[2], ra), width=2)
        frame.alpha_composite(ripple_layer)

        # Dual neon comet ring
        _draw_comet_ring(frame, p, accent, accent2, radius=CANVAS_SIZE * 0.445)

        # Lively anticipation bob + playful turn sway
        hop = abs(math.sin(th)) * 8.0
        tilt = math.sin(th) * 5.2
        sx = 1.0 - 0.03 * math.sin(th * 2.0)
        sy = 1.0 + 0.035 * math.sin(th * 2.0)

        _draw_ground_shadow(frame, cx, bottom_base - 3, 52 - hop * 0.7, 10, int(92 - hop * 2.2))

        _place_transformed(
            frame,
            pose_conn,
            cx + math.sin(th) * 3.0,
            bottom_base - hop,
            scale_x=sx,
            scale_y=sy,
            angle_deg=tilt,
        )

        # Orbiting energy sparks
        sp = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))
        sd = ImageDraw.Draw(sp)
        for k in range(4):
            ang = th + k * (math.pi * 0.5) + 0.4
            ox = cx + (CANVAS_SIZE * 0.39) * math.cos(ang)
            oy = cx + (CANVAS_SIZE * 0.39) * math.sin(ang)
            col = accent if k % 2 == 0 else accent2
            _draw_sparkle(sd, ox, oy, 7.0 + 2.5 * math.sin(th * 2.0 + k), col, 220)
        frame.alpha_composite(sp)
        frames.append(frame)
    return frames


def render_on_frames(
    pose_a: Image.Image,
    pose_b: Image.Image,
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    n_frames: int = 28,
) -> list[Image.Image]:
    """Joyful 2-beat dancing loop alternating DANCE_A and DANCE_B with bouncy physics and aura."""
    frames = []
    glow1 = _radial_glow_layer(CANVAS_SIZE, accent, radius=CANVAS_SIZE * 0.47, peak_alpha=0.40)
    glow2 = _radial_glow_layer(CANVAS_SIZE, accent2, radius=CANVAS_SIZE * 0.37, peak_alpha=0.24)
    bottom_base = CANVAS_SIZE * 0.865
    cx = CANVAS_SIZE * 0.5

    stars = [
        (0.14, 0.22, 0.00, 10.5, accent),
        (0.86, 0.20, 0.25, 10.0, accent2),
        (0.11, 0.58, 0.50, 8.5, (255, 232, 117)),
        (0.89, 0.56, 0.75, 9.0, (255, 160, 210)),
        (0.24, 0.12, 0.40, 7.5, accent2),
        (0.76, 0.13, 0.85, 7.5, (255, 255, 255)),
    ]

    half = n_frames // 2

    for i in range(n_frames):
        p = i / n_frames
        th = p * 2.0 * math.pi
        beat_idx = 0 if i < half else 1
        local_p = (i % half) / half  # 0..1 within one dance beat

        # Parabolic joyful hop arc with crisp squash at landing (local_p near 0 and 1)
        hop_arc = math.sin(local_p * math.pi)
        hop_y = (hop_arc ** 0.82) * 14.0
        squash = math.cos(local_p * 2.0 * math.pi)  # +1 at landing, -1 at apex
        sx = 1.0 + 0.055 * squash
        sy = 1.0 - 0.055 * squash
        lean = (-5.5 if beat_idx == 0 else 5.5) * (0.35 + 0.65 * hop_arc)
        shift_x = (-5.0 if beat_idx == 0 else 5.0) * hop_arc

        frame = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))

        # Vibrant breathing radiant aura behind dancing character
        aura_p = 0.78 + 0.22 * hop_arc
        g1 = glow1.copy()
        g1.putalpha(g1.getchannel("A").point(lambda v: int(v * aura_p)))
        frame.alpha_composite(g1)
        g2 = glow2.copy()
        g2.putalpha(g2.getchannel("A").point(lambda v: int(v * (0.65 + 0.35 * math.sin(th * 2.0) ** 2))))
        frame.alpha_composite(g2)

        # Luminous celebration halo ring
        ring = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))
        rd = ImageDraw.Draw(ring)
        rd.ellipse(
            (14, 14, CANVAS_SIZE - 14, CANVAS_SIZE - 14),
            outline=(accent[0], accent[1], accent[2], int(125 + 65 * hop_arc)),
            width=3,
        )
        # Rotating highlight glint on the ring
        ring_r = CANVAS_SIZE * 0.5 - 14.0
        glint_a = th
        gx = cx + ring_r * math.cos(glint_a)
        gy = cx + ring_r * math.sin(glint_a)
        rd.ellipse((gx - 5, gy - 5, gx + 5, gy + 5), fill=(255, 255, 255, 210))
        frame.alpha_composite(ring)

        # Ground shadow shrinks cleanly when jumping
        _draw_ground_shadow(frame, cx + shift_x * 0.4, bottom_base - 3, 52 - hop_y * 0.7, 10, int(96 - hop_y * 2.1))

        # Smooth 1-frame cross-blend right on the beat landing so the pose switch feels silky
        primary = pose_a if beat_idx == 0 else pose_b
        secondary = pose_b if beat_idx == 0 else pose_a
        if local_p < 0.12:
            blend = local_p / 0.12
            _place_transformed(frame, secondary, cx + shift_x, bottom_base - hop_y, sx, sy, lean * 0.3, opacity=1.0 - blend)
            _place_transformed(frame, primary, cx + shift_x, bottom_base - hop_y, sx, sy, lean, opacity=blend)
        else:
            _place_transformed(frame, primary, cx + shift_x, bottom_base - hop_y, sx, sy, lean, opacity=1.0)

        # Twinkling stars around the dancing character
        sp = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))
        sd = ImageDraw.Draw(sp)
        for sx_n, sy_n, phase_off, max_r, col in stars:
            sp_p = (p + phase_off) % 1.0
            twinkle = math.sin(sp_p * math.pi)
            bob = math.sin((sp_p * 2.0 * math.pi)) * 5.0
            _draw_sparkle(sd, sx_n * CANVAS_SIZE, sy_n * CANVAS_SIZE + bob, max_r * (0.45 + 0.55 * twinkle), col, int(245 * twinkle))
        frame.alpha_composite(sp)
        frames.append(frame)

    return frames


def encode_animated_webp(frames: list[Image.Image], fps: int, quality: int = 84) -> bytes:
    buf = io.BytesIO()
    duration_ms = max(20, int(round(1000.0 / fps)))
    frames[0].save(
        buf,
        format="WEBP",
        save_all=True,
        append_images=frames[1:],
        duration=duration_ms,
        loop=0,
        lossless=False,
        quality=quality,
        method=4,
        background=(0, 0, 0, 0),
        minimize_size=True,
    )
    return buf.getvalue()


def build_contact_sheet(samples: list[tuple[str, list[Image.Image]]], out_path: Path) -> None:
    """Create a dark AMOLED contact sheet of all 8 characters (OFF / CONN / ON) for visual QA."""
    cols = 3
    rows = len(samples)
    cell = 260
    sheet = Image.new("RGBA", (cols * cell, rows * cell), (7, 10, 18, 255))
    draw = ImageDraw.Draw(sheet)
    for r_idx, (cid, imgs) in enumerate(samples):
        for c_idx, frame in enumerate(imgs):
            thumb = frame.resize((cell - 16, cell - 16), Image.Resampling.LANCZOS)
            sheet.alpha_composite(thumb, (c_idx * cell + 8, r_idx * cell + 8))
            draw.rectangle(
                (c_idx * cell + 2, r_idx * cell + 2, (c_idx + 1) * cell - 2, (r_idx + 1) * cell - 2),
                outline=(40, 52, 74, 255),
                width=1,
            )
    sheet.convert("RGB").save(out_path, format="PNG")


def main() -> None:
    BUTTONS_DIR.mkdir(parents=True, exist_ok=True)
    index = json.loads(INDEX_PATH.read_text(encoding="utf-8"))
    btn_by_id = {b["id"]: b for b in index["buttons"]}

    qa_samples: list[tuple[str, list[Image.Image]]] = []

    for spec in CHARACTERS:
        cid = spec["id"]
        sheet_path: Path = spec["sheet"]
        if not sheet_path.is_file():
            raise FileNotFoundError(f"Missing sprite sheet for {cid}: {sheet_path}")

        target_h = int(round(CANVAS_SIZE * spec["char_scale"]))
        p_off, p_conn, p_a, p_b = extract_normalized_poses(sheet_path, spec["key"], target_h, spec["despill"])

        off_frames = render_off_frames(p_off, spec["accent"], spec["accent2"], n_frames=24)
        conn_frames = render_connecting_frames(p_off, p_conn, spec["accent"], spec["accent2"], n_frames=26)
        on_frames = render_on_frames(p_a, p_b, spec["accent"], spec["accent2"], n_frames=28)

        off_bytes = encode_animated_webp(off_frames, fps=16, quality=78)
        conn_bytes = encode_animated_webp(conn_frames, fps=22, quality=78)
        on_bytes = encode_animated_webp(on_frames, fps=22, quality=78)

        zip_buf = io.BytesIO()
        with zipfile.ZipFile(zip_buf, "w", compression=zipfile.ZIP_STORED) as zf:
            for fname, payload in [
                ("off.webp", off_bytes),
                ("connecting.webp", conn_bytes),
                ("on.webp", on_bytes),
            ]:
                zi = zipfile.ZipInfo(fname, date_time=(2026, 1, 1, 0, 0, 0))
                zi.compress_type = zipfile.ZIP_STORED
                zf.writestr(zi, payload)

        zip_bytes = zip_buf.getvalue()
        zip_path = BUTTONS_DIR / f"{cid}.zip"
        zip_path.write_bytes(zip_bytes)

        sha = hashlib.sha256(zip_bytes).hexdigest()
        entry = btn_by_id[cid]
        entry["sizeBytes"] = len(zip_bytes)
        entry["sha256"] = sha

        qa_samples.append((cid, [off_frames[0], conn_frames[7], on_frames[8]]))
        print(
            f"[OK] {cid:16s} | off={len(off_bytes)//1024:3d}KB conn={len(conn_bytes)//1024:3d}KB "
            f"on={len(on_bytes)//1024:3d}KB | zip={len(zip_bytes)//1024:4d}KB | sha={sha[:12]}"
        )

    index["updatedAt"] = "2026-12-26T23:45:00Z"
    INDEX_PATH.write_bytes((json.dumps(index, ensure_ascii=False, indent=2) + "\n").encode("utf-8"))

    qa_path = ARTIFACT_DIR / "qa_3d_buttons_amoled.png"
    build_contact_sheet(qa_samples, qa_path)
    print(f"Saved AMOLED QA contact sheet: {qa_path}")


if __name__ == "__main__":
    main()
