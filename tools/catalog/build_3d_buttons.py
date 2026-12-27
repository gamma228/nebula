#!/usr/bin/env python3
"""Build 14 studio-grade 3D Pixar-style animated WebP button packs for Nebula Cloud Catalog.

V2 Animation Engine highlights:
- Supports both 3x3 (9-pose: idle, blink, conn1, conn2, dance1..dance5) and 2x2 (4-pose) sheets.
- Boundary-seeded chroma-key matting + edge despill for zero halo on dark AMOLED displays.
- Smooth analytical SDF glowing comet arcs in CONNECTING (zero jagged PIL line aliasing).
- Clean borderless studio rim-glow aura in OFF & ON (no harsh pixelated cage ring).
- Natural blinking idle in OFF, 2-phase lively turn-and-wave in CONNECTING, and
  5-phase choreography dance (Pocoyo-style bounce -> left -> jump -> right -> groove) in ON.
- Auto-updates catalog/index.json (all 5 locales: ru, en, uk, zh, de) with exact SHA-256 hashes.
"""

from __future__ import annotations

import hashlib
import io
import json
import math
import zipfile
from collections import deque
from pathlib import Path
from typing import Any, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parents[2]
CATALOG_DIR = REPO_ROOT / "catalog"
BUTTONS_DIR = CATALOG_DIR / "buttons"
INDEX_PATH = CATALOG_DIR / "index.json"
ARTIFACT_DIR = Path(r"C:\Users\User\.gemini\antigravity\brain\733adc2f-8452-4988-8393-aacf6cc68a82")

CANVAS_SIZE = 288

# Precompute pixel grids for analytical SDF rendering (zero aliasing!)
_YY, _XX = np.mgrid[0:CANVAS_SIZE, 0:CANVAS_SIZE].astype(np.float32)
_CX = CANVAS_SIZE * 0.5
_CY = CANVAS_SIZE * 0.5
_DX = _XX - _CX
_DY = _YY - _CY
_RAD = np.sqrt(_DX * _DX + _DY * _DY)
_ANG = np.arctan2(_DY, _DX)


CHARACTERS: list[dict[str, Any]] = [
    {
        "id": "groove_buddy",
        "sheet": ARTIFACT_DIR / "boy_dancer_3x3_grid_1798387059902.jpg",
        "grid": 3,
        "key": "green",
        "accent": (56, 189, 248),
        "accent2": (129, 140, 248),
        "accentHex": "#38BDF8",
        "badge": "HIT",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Весёлый Танцор",
            "en": "Groove Buddy",
            "uk": "Веселий Танцюрист",
            "zh": "活力舞者",
            "de": "Groove-Kumpel",
        },
        "subtitle": {
            "ru": "Моргает → Машет → 5-шаг танец",
            "en": "Blinks → Waves → 5-step dance",
            "uk": "Моргає → Махає → 5-крок танець",
            "zh": "眨眼 → 挥手 → 五步舞",
            "de": "Blinzelt → Winkt → 5-Schritt-Tanz",
        },
    },
    {
        "id": "chill_capybara",
        "sheet": ARTIFACT_DIR / "capybara_3x3_sprite_sheet_1798387064054.jpg",
        "grid": 3,
        "flip_pose_indices": [7],  # Mirror Dance 4 so left/right steps alternate cleanly
        "key": "magenta",
        "accent": (251, 146, 60),
        "accent2": (250, 204, 21),
        "accentHex": "#FB923C",
        "badge": "MEME",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Чилл Капибара",
            "en": "Chill Capybara",
            "uk": "Чіл Капібара",
            "zh": "淡定水豚",
            "de": "Chill-Capybara",
        },
        "subtitle": {
            "ru": "Дзен с мандаринкой → Машет → DJ-танец",
            "en": "Zen tangerine → Waves → DJ dance",
            "uk": "Дзен з мандаринкою → Махає → DJ-танець",
            "zh": "橘子禅意 → 挥手 → DJ热舞",
            "de": "Zen-Mandarine → Winkt → DJ-Tanz",
        },
    },
    {
        "id": "shiba_vibe",
        "sheet": ARTIFACT_DIR / "shiba_inu_3x3_spritesheet_1798387052502.jpg",
        "grid": 3,
        "key": "green",
        "accent": (245, 158, 11),
        "accent2": (239, 68, 68),
        "accentHex": "#F59E0B",
        "badge": "NEW",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Сиба-Ину Вайб",
            "en": "Shiba Vibe",
            "uk": "Сіба-Іну Вайб",
            "zh": "柴犬律动",
            "de": "Shiba-Vibe",
        },
        "subtitle": {
            "ru": "Дремлет → Машет лапкой → Танец в очках",
            "en": "Naps → Waves paw → Shades dance",
            "uk": "Дрімає → Махає лапкою → Танець в окулярах",
            "zh": "打盹 → 招手 → 墨镜热舞",
            "de": "Döst → Winkt → Sonnenbrillen-Tanz",
        },
    },
    {
        "id": "space_astronaut",
        "sheet": ARTIFACT_DIR / "chibi_astronaut_3x3_sheet_1798387056498.jpg",
        "grid": 3,
        "key": "green",
        "accent": (56, 189, 248),
        "accent2": (168, 85, 247),
        "accentHex": "#38BDF8",
        "badge": "SPACE",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Космонавт",
            "en": "Astro Walker",
            "uk": "Космонавт",
            "zh": "太空宇航员",
            "de": "Raumfahrer",
        },
        "subtitle": {
            "ru": "Невесомость → Джетпак → Лунный танец",
            "en": "Zero-G → Jetpack → Moonwalk",
            "uk": "Невагомість → Джетпак → Місячний танець",
            "zh": "失重 → 喷气背包 → 太空步",
            "de": "Schwerelos → Jetpack → Moonwalk",
        },
    },
    {
        "id": "red_panda",
        "sheet": ARTIFACT_DIR / "red_panda_3x3_sprite_sheet_1798387101984.jpg",
        "grid": 3,
        "key": "green",
        "accent": (249, 115, 22),
        "accent2": (251, 191, 36),
        "accentHex": "#F97316",
        "badge": "CUTE",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Красная Панда",
            "en": "Red Panda",
            "uk": "Червона Панда",
            "zh": "小熊猫",
            "de": "Roter Panda",
        },
        "subtitle": {
            "ru": "Обняла хвост → Оглянулась → Пляшет",
            "en": "Hugs tail → Perks up → Dances",
            "uk": "Обійняла хвіст → Озирнулась → Танцює",
            "zh": "抱尾巴 → 回头 → 欢快跳舞",
            "de": "Kuschelt → Schaut auf → Tanzt",
        },
    },
    {
        "id": "axolotl_glow",
        "sheet": ARTIFACT_DIR / "pink_axolotl_3x3_grid_fixed_1798387244675.jpg",
        "grid": 3,
        "key": "green",
        "accent": (244, 114, 182),
        "accent2": (56, 189, 248),
        "accentHex": "#F472B6",
        "badge": "CUTE",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Аксолотль",
            "en": "Glow Axolotl",
            "uk": "Аксолотль",
            "zh": "粉萌六角恐龙",
            "de": "Axolotl",
        },
        "subtitle": {
            "ru": "Моргает → Приветствует → Весёлый танец",
            "en": "Blinks → Waves → Joyful dance",
            "uk": "Моргає → Вітає → Веселий танець",
            "zh": "眨眼 → 打招呼 → 欢乐舞",
            "de": "Blinzelt → Winkt → Freudentanz",
        },
    },
    {
        "id": "pixel_ghost",
        "sheet": ARTIFACT_DIR / "glass_ghost_sprite_sheet_1798387100025.jpg",
        "grid": 3,
        "key": "green",
        "accent": (192, 132, 252),
        "accent2": (56, 189, 248),
        "accentHex": "#C084FC",
        "badge": "GLOW",
        "category": "character",
        "char_scale": 0.70,
        "title": {
            "ru": "Неон-Призрак",
            "en": "Glass Ghost",
            "uk": "Неон-Привид",
            "zh": "琉璃小幽灵",
            "de": "Neon-Geist",
        },
        "subtitle": {
            "ru": "Парит с нимбом → Кружится → Диско-танец",
            "en": "Floats → Twirls → Halo dance",
            "uk": "Ширяє з німбом → Крутиться → Диско-танець",
            "zh": "光环漂浮 → 旋转 → 迪斯科舞",
            "de": "Schwebt → Dreht → Disco-Tanz",
        },
    },
    {
        "id": "crystal_dragon",
        "sheet": ARTIFACT_DIR / "crystal_dragon_3x3_cgi_v3_1798387279744.jpg",
        "grid": 3,
        "key": "magenta",
        "accent": (129, 140, 248),
        "accent2": (34, 211, 238),
        "accentHex": "#818CF8",
        "badge": "EPIC",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Кристал-Дракон",
            "en": "Crystal Dragon",
            "uk": "Кристал-Дракон",
            "zh": "水晶小龙",
            "de": "Kristall-Drache",
        },
        "subtitle": {
            "ru": "Сложил крылья → Расправил → Полёт-танец",
            "en": "Naps → Spreads wings → Flight dance",
            "uk": "Склав крила → Розправив → Політ-танець",
            "zh": "收翼小憩 → 展翅 → 飞舞",
            "de": "Schläft → Flügel auf → Flugtanz",
        },
    },
    {
        "id": "cyber_duck",
        "sheet": ARTIFACT_DIR / "duck_sprite_sheet_1798317373822.jpg",
        "grid": 2,
        "key": "green",
        "accent": (250, 204, 21),
        "accent2": (56, 189, 248),
        "accentHex": "#FACC15",
        "badge": "TG",
        "category": "character",
        "char_scale": 0.71,
        "title": {
            "ru": "Кибер-Утка",
            "en": "Cyber Duck",
            "uk": "Кібер-Качка",
            "zh": "赛博鸭",
            "de": "Cyber-Ente",
        },
        "subtitle": {
            "ru": "Дремлет → Машет → Танец в очках",
            "en": "Chills → Flaps → Sunglasses dance",
            "uk": "Дрімає → Махає → В окулярах",
            "zh": "打盹 → 挥翅 → 墨镜热舞",
            "de": "Döst → Winkt → Sonnenbrille",
        },
    },
    {
        "id": "astro_cat",
        "sheet": ARTIFACT_DIR / "cosmic_cyber_kitten_2x2_sheet_1798317379267.jpg",
        "grid": 2,
        "key": "green",
        "accent": (168, 85, 247),
        "accent2": (56, 189, 248),
        "accentHex": "#A855F7",
        "badge": "CUTE",
        "category": "character",
        "char_scale": 0.71,
        "title": {
            "ru": "Космо-Кот",
            "en": "Astro Cat",
            "uk": "Космо-Кіт",
            "zh": "太空猫",
            "de": "Astro-Katze",
        },
        "subtitle": {
            "ru": "Мурчит → Тянет лапку → Пляшет",
            "en": "Purrs → Reaches paw → Grooves",
            "uk": "Муркоче → Тягне лапку → Танцює",
            "zh": "呼噜 → 伸爪 → 跳舞",
            "de": "Schnurrt → Winkt → Tanzt",
        },
    },
    {
        "id": "cozy_frog",
        "sheet": ARTIFACT_DIR / "frog_king_sprite_sheet_3x3_1798387729300.jpg",
        "grid": 3,
        "key": "magenta",
        "accent": (52, 211, 153),
        "accent2": (250, 204, 21),
        "accentHex": "#34D399",
        "badge": "KING",
        "category": "character",
        "char_scale": 0.72,
        "title": {
            "ru": "Король-Лягуш",
            "en": "Cozy Frog",
            "uk": "Король-Жабка",
            "zh": "青蛙国王",
            "de": "Froschkönig",
        },
        "subtitle": {
            "ru": "Дремлет → Прыгает → В золотой короне",
            "en": "Chills → Hops → Crown dance",
            "uk": "Дрімає → Стрибає → У короні",
            "zh": "小憩 → 跳跃 → 皇冠舞",
            "de": "Ruht → Hüpft → Kronentanz",
        },
    },
    {
        "id": "bleep_bot",
        "sheet": ARTIFACT_DIR / "mini_robot_3x3_grid_1798387738498.jpg",
        "grid": 3,
        "key": "green",
        "accent": (34, 211, 238),
        "accent2": (129, 140, 248),
        "accentHex": "#22D3EE",
        "badge": "TECH",
        "category": "character",
        "char_scale": 0.71,
        "title": {
            "ru": "Неон-Бот",
            "en": "Bleep Bot",
            "uk": "Неон-Бот",
            "zh": "霓虹机器人",
            "de": "Neon-Bot",
        },
        "subtitle": {
            "ru": "Спит → Радар → Реактивный танец",
            "en": "Idle LED → Radar → Thruster dance",
            "uk": "Спить → Радар → Реактивний танець",
            "zh": "待机 → 雷达 → 喷射舞",
            "de": "Standby → Radar → Party",
        },
    },
    {
        "id": "neon_slime",
        "sheet": ARTIFACT_DIR / "cosmic_jelly_slime_sheet_1798317398517.jpg",
        "grid": 2,
        "key": "magenta",
        "accent": (16, 185, 129),
        "accent2": (56, 189, 248),
        "accentHex": "#10B981",
        "badge": "GLOW",
        "category": "character",
        "char_scale": 0.69,
        "title": {
            "ru": "Космо-Слайм",
            "en": "Neon Slime",
            "uk": "Космо-Слайм",
            "zh": "星云史莱姆",
            "de": "Neon-Schleim",
        },
        "subtitle": {
            "ru": "Дышит → Вихрь → Звёздный прыжок",
            "en": "Breathes → Swirls → Star hop",
            "uk": "Дихає → Вихор → Зірковий стрибок",
            "zh": "呼吸 → 旋转 → 星跃",
            "de": "Atmet → Wirbelt → Sternsprung",
        },
    },
    {
        "id": "cyber_flame",
        "sheet": ARTIFACT_DIR / "fire_spirit_3d_pixar_sheet_1798317478138.jpg",
        "grid": 2,
        "key": "green",
        "accent": (249, 115, 22),
        "accent2": (250, 204, 21),
        "accentHex": "#F97316",
        "badge": "HOT",
        "category": "character",
        "char_scale": 0.71,
        "title": {
            "ru": "Живое Пламя",
            "en": "Cyber Flame",
            "uk": "Живе Полум'я",
            "zh": "赛博火焰",
            "de": "Cyber-Flamme",
        },
        "subtitle": {
            "ru": "Уголёк → Вспышка → Огненный танец",
            "en": "Ember → Flare → Blaze dance",
            "uk": "Вуглик → Спалах → Вогняний танець",
            "zh": "微火 → 燃起 → 火焰舞",
            "de": "Glut → Flamme → Feuertanz",
        },
    },
]


def _flood_background(mask: np.ndarray) -> np.ndarray:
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


def key_out_cell(img: Image.Image, key_type: str) -> Image.Image:
    """High-precision chroma-key matting with soft border alpha and color despill."""
    arr = np.asarray(img.convert("RGB"), dtype=np.float32)
    r, g, b = arr[:, :, 0], arr[:, :, 1], arr[:, :, 2]

    if key_type == "green":
        excess = g - np.maximum(r, b)
        bg_seed = (excess > 24.0) & (g > 108.0)
        pure_holes = (excess > 105.0) & (g > 175.0)
    else:
        excess = np.minimum(r, b) - g
        bg_seed = (excess > 26.0) & (r > 112.0) & (b > 112.0)
        pure_holes = (excess > 105.0) & (r > 175.0) & (b > 175.0)

    bg_region = _flood_background(bg_seed) | pure_holes
    fringe_band = _dilate_bool(bg_region, 4) & (~bg_region)
    near_edge = _dilate_bool(bg_region, 6)

    alpha = np.ones((arr.shape[0], arr.shape[1]), dtype=np.float32)
    alpha[bg_region] = 0.0
    ramp = np.clip(1.0 - (excess - 8.0) / 48.0, 0.0, 1.0)
    alpha = np.where(fringe_band, np.minimum(alpha, ramp), alpha)

    alpha_img = Image.fromarray(np.clip(alpha * 255.0, 0, 255).astype(np.uint8))
    alpha_soft = np.asarray(alpha_img.filter(ImageFilter.GaussianBlur(radius=0.6)), dtype=np.float32) / 255.0
    alpha = np.where(near_edge, alpha_soft, alpha)
    alpha = np.where(alpha < 0.03, 0.0, alpha)

    out_r, out_g, out_b = r.copy(), g.copy(), b.copy()
    if key_type == "green":
        max_rb = np.maximum(out_r, out_b)
        spill = np.maximum(0.0, out_g - max_rb)
        ef = np.where(near_edge, 1.0, 0.42)
        out_g = out_g - spill * ef
        out_r = np.clip(out_r + spill * 0.14 * ef, 0.0, 255.0)
        out_b = np.clip(out_b + spill * 0.08 * ef, 0.0, 255.0)
    else:
        min_rb = np.minimum(out_r, out_b)
        spill = np.maximum(0.0, min_rb - out_g)
        ef = np.where(near_edge, 1.0, 0.35)
        out_r = np.clip(out_r - spill * 0.86 * ef, 0.0, 255.0)
        out_b = np.clip(out_b - spill * 0.86 * ef, 0.0, 255.0)
        out_g = np.clip(out_g + spill * 0.12 * ef, 0.0, 255.0)

    rgba = np.stack([
        np.clip(out_r, 0, 255).astype(np.uint8),
        np.clip(out_g, 0, 255).astype(np.uint8),
        np.clip(out_b, 0, 255).astype(np.uint8),
        np.clip(alpha * 255.0, 0, 255).astype(np.uint8),
    ], axis=-1)
    return Image.fromarray(rgba)


def extract_poses(spec: dict[str, Any]) -> list[Image.Image]:
    """Slice NxN grid into clean normalized RGBA sprites."""
    sheet = Image.open(spec["sheet"]).convert("RGB")
    w, h = sheet.size
    n = spec["grid"]
    cw_step, ch_step = w / n, h / n
    target_h = int(round(CANVAS_SIZE * spec["char_scale"]))
    flip_set = set(spec.get("flip_pose_indices", []))

    poses: list[Image.Image] = []
    idx = 0
    for row in range(n):
        for col in range(n):
            x0 = int(round(col * cw_step))
            y0 = int(round(row * ch_step))
            x1 = int(round((col + 1) * cw_step))
            y1 = int(round((row + 1) * ch_step))
            cell = sheet.crop((x0, y0, x1, y1))
            cut = key_out_cell(cell, spec["key"])
            if idx in flip_set:
                cut = cut.transpose(Image.Transpose.FLIP_LEFT_RIGHT)

            alpha_arr = np.asarray(cut.getchannel("A"))
            ys, xs = np.where(alpha_arr > 20)
            if len(xs) == 0:
                raise RuntimeError(f"Empty cutout in {spec['id']} cell ({row},{col})")
            bx0, bx1 = max(0, int(xs.min()) - 2), min(cut.width, int(xs.max()) + 3)
            by0, by1 = max(0, int(ys.min()) - 2), min(cut.height, int(ys.max()) + 3)
            cropped = cut.crop((bx0, by0, bx1, by1))

            cw, ch = cropped.size
            scale = min(target_h / max(ch, 1), (target_h * 1.08) / max(cw, 1))
            nw = max(1, int(round(cw * scale)))
            nh = max(1, int(round(ch * scale)))
            poses.append(cropped.resize((nw, nh), Image.Resampling.LANCZOS))
            idx += 1
    return poses


def _radial_aura(color: Tuple[int, int, int], radius: float, peak_alpha: float, offset_y: float = 0.0) -> Image.Image:
    dist = np.sqrt(_DX * _DX + (_DY - offset_y) ** 2) / max(radius, 1.0)
    falloff = np.clip(1.0 - dist, 0.0, 1.0) ** 2.35
    a = np.clip(falloff * peak_alpha * 255.0, 0, 255).astype(np.uint8)
    arr = np.zeros((CANVAS_SIZE, CANVAS_SIZE, 4), dtype=np.uint8)
    arr[:, :, 0] = color[0]
    arr[:, :, 1] = color[1]
    arr[:, :, 2] = color[2]
    arr[:, :, 3] = a
    return Image.fromarray(arr)


def _sdf_comet_arc(
    phase: float,
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    radius: float = 132.0,
) -> Image.Image:
    """Analytical subpixel-antialiased dual neon comet arcs + soft glow (0% aliasing!)."""
    ring_dist = np.abs(_RAD - radius)
    # Soft faint track
    track_a = np.clip(1.0 - ring_dist / 1.8, 0.0, 1.0) * 0.14

    r_acc = np.zeros((CANVAS_SIZE, CANVAS_SIZE), dtype=np.float32)
    g_acc = np.zeros((CANVAS_SIZE, CANVAS_SIZE), dtype=np.float32)
    b_acc = np.zeros((CANVAS_SIZE, CANVAS_SIZE), dtype=np.float32)
    a_acc = track_a.copy()
    r_acc += accent[0] * track_a
    g_acc += accent[1] * track_a
    b_acc += accent[2] * track_a

    # Two silky opposing comet tails
    for offset, col in [(0.0, accent), (math.pi, accent2)]:
        head = (phase * 2.0 * math.pi + offset) % (2.0 * math.pi)
        # Angular lag behind head in [0, 2*pi)
        lag = (head - _ANG) % (2.0 * math.pi)
        tail_len = 2.15
        in_tail = lag < tail_len
        t = np.where(in_tail, lag / tail_len, 1.0)
        fade = np.where(in_tail, (1.0 - t) ** 1.75, 0.0)

        # Core stroke width tapers smoothly along tail
        half_w = 2.6 * (1.0 - 0.65 * t)
        core = np.clip(1.0 - (ring_dist - half_w) / 1.35, 0.0, 1.0) * fade
        bloom = np.exp(-((ring_dist / 6.5) ** 2)) * fade * 0.42

        # Bright luminous orb at comet head
        hx = _CX + radius * math.cos(head)
        hy = _CY + radius * math.sin(head)
        hdist = np.sqrt((_XX - hx) ** 2 + (_YY - hy) ** 2)
        head_glow = np.exp(-((hdist / 8.0) ** 2)) * 0.72
        head_core = np.clip(1.0 - (hdist - 2.3) / 1.4, 0.0, 1.0)

        contrib = np.clip(core + bloom + head_glow, 0.0, 1.0)
        r_acc += col[0] * contrib + 255.0 * head_core
        g_acc += col[1] * contrib + 255.0 * head_core
        b_acc += col[2] * contrib + 255.0 * head_core
        a_acc = np.clip(a_acc + contrib * 0.92 + head_core, 0.0, 1.0)

    safe_a = np.maximum(a_acc, 1e-4)
    rgba = np.stack([
        np.clip(r_acc / safe_a, 0, 255).astype(np.uint8),
        np.clip(g_acc / safe_a, 0, 255).astype(np.uint8),
        np.clip(b_acc / safe_a, 0, 255).astype(np.uint8),
        np.clip(a_acc * 255.0, 0, 255).astype(np.uint8),
    ], axis=-1)
    return Image.fromarray(rgba)


def _draw_soft_bokeh_sparkle(
    canvas: Image.Image,
    cx: float,
    cy: float,
    radius: float,
    color: Tuple[int, int, int],
    intensity: float,
) -> None:
    """Delicate anti-aliased glowing 4-point star flare (drawn locally with soft bloom)."""
    if intensity <= 0.03 or radius <= 1.5:
        return
    pad = int(math.ceil(radius * 2.2)) + 2
    size = pad * 2 + 1
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32) - pad
    dist = np.sqrt(xx * xx + yy * yy)

    # Soft circular halo + silky 4-point star rays
    halo = np.exp(-((dist / (radius * 0.65)) ** 2)) * 0.55
    ray_h = np.exp(-((yy / max(0.85, radius * 0.12)) ** 2)) * np.exp(-((xx / max(1.0, radius * 0.95)) ** 2))
    ray_v = np.exp(-((xx / max(0.85, radius * 0.12)) ** 2)) * np.exp(-((yy / max(1.0, radius * 0.95)) ** 2))
    star = np.clip(halo + (ray_h + ray_v) * 0.85, 0.0, 1.0) * intensity
    core = np.exp(-((dist / max(1.0, radius * 0.24)) ** 2)) * intensity

    r = np.clip(color[0] * (1.0 - core) + 255.0 * core, 0, 255).astype(np.uint8)
    g = np.clip(color[1] * (1.0 - core) + 255.0 * core, 0, 255).astype(np.uint8)
    b = np.clip(color[2] * (1.0 - core) + 255.0 * core, 0, 255).astype(np.uint8)
    a = np.clip(star * 255.0, 0, 255).astype(np.uint8)
    patch = Image.fromarray(np.stack([r, g, b, a], axis=-1))
    canvas.alpha_composite(patch, (int(round(cx - pad)), int(round(cy - pad))))


def _draw_ground_shadow(canvas: Image.Image, cx: float, cy: float, rx: float, ry: float, alpha: int) -> None:
    layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.ellipse((cx - rx, cy - ry, cx + rx, cy + ry), fill=(0, 0, 0, max(0, min(255, alpha))))
    layer = layer.filter(ImageFilter.GaussianBlur(radius=7))
    canvas.alpha_composite(layer)


def _place_sprite(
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
        img.putalpha(img.getchannel("A").point(lambda p: int(p * opacity)))
    px = int(round(center_x - img.width * 0.5))
    py = int(round(bottom_y - img.height))
    canvas.alpha_composite(img, (px, py))


def render_off_frames(
    pose_idle: Image.Image,
    pose_blink: Image.Image | None,
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    n_frames: int = 28,
) -> list[Image.Image]:
    """Borderless serene breathing idle with natural periodic eye blink."""
    frames = []
    aura = _radial_aura(accent, radius=126.0, peak_alpha=0.22, offset_y=8.0)
    bottom_base = CANVAS_SIZE * 0.875

    motes = [
        (0.22, 0.28, 0.00, 7.5, accent),
        (0.80, 0.25, 0.42, 6.5, accent2),
        (0.18, 0.65, 0.72, 6.0, accent2),
    ]

    for i in range(n_frames):
        p = i / n_frames
        th = p * 2.0 * math.pi
        breath = 0.5 - 0.5 * math.cos(th)

        frame = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))

        # Soft borderless studio rim glow
        a_layer = aura.copy()
        a_layer.putalpha(a_layer.getchannel("A").point(lambda v: int(v * (0.72 + 0.28 * breath))))
        frame.alpha_composite(a_layer)

        _draw_ground_shadow(frame, _CX, bottom_base - 4, 54 + 3 * breath, 10, int(92 - 12 * breath))

        sx = 1.0 + 0.017 * breath
        sy = 1.0 - 0.020 * breath + 0.008 * math.sin(th)
        sway = math.sin(th) * 1.2

        # Natural blink on frames 13..17 when a blink pose is available
        if pose_blink is not None and 13 <= i <= 17:
            if i == 13 or i == 17:
                _place_sprite(frame, pose_idle, _CX, bottom_base, sx, sy, sway, opacity=0.45)
                _place_sprite(frame, pose_blink, _CX, bottom_base, sx, sy, sway, opacity=0.55)
            else:
                _place_sprite(frame, pose_blink, _CX, bottom_base, sx, sy, sway, opacity=1.0)
        else:
            _place_sprite(frame, pose_idle, _CX, bottom_base, sx, sy, sway, opacity=1.0)

        for mx, my, off, mr, col in motes:
            mp = (p + off) % 1.0
            inten = (math.sin(mp * math.pi) ** 1.5) * 0.65
            _draw_soft_bokeh_sparkle(frame, mx * CANVAS_SIZE, my * CANVAS_SIZE - 12.0 * mp, mr, col, inten)

        frames.append(frame)
    return frames


def render_connecting_frames(
    conn_poses: list[Image.Image],
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
    n_frames: int = 28,
) -> list[Image.Image]:
    """Lively 2-phase wake-up / wave inside silky SDF neon comet arcs."""
    frames = []
    aura = _radial_aura(accent, radius=132.0, peak_alpha=0.30)
    bottom_base = CANVAS_SIZE * 0.865
    multi = len(conn_poses) >= 2
    half = n_frames // 2

    for i in range(n_frames):
        p = i / n_frames
        th = p * 2.0 * math.pi
        pulse = 0.5 + 0.5 * math.sin(th * 2.0)

        frame = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))

        # Soft pulsing studio aura
        a_layer = aura.copy()
        a_layer.putalpha(a_layer.getchannel("A").point(lambda v: int(v * (0.68 + 0.32 * pulse))))
        frame.alpha_composite(a_layer)

        # Ultra-smooth SDF dual neon comet ring (zero pixel stair-stepping!)
        frame.alpha_composite(_sdf_comet_arc(p, accent, accent2, radius=130.0))

        local_p = (i % half) / half
        hop = math.sin(local_p * math.pi) * 8.5
        squash = math.cos(local_p * 2.0 * math.pi)
        sx = 1.0 + 0.032 * squash
        sy = 1.0 - 0.032 * squash
        tilt = math.sin(th) * 4.2

        _draw_ground_shadow(frame, _CX, bottom_base - 3, 52 - hop * 0.7, 10, int(92 - hop * 2.2))

        if multi:
            idx = 0 if i < half else 1
            prev_idx = 1 - idx
            if local_p < 0.14:
                blend = local_p / 0.14
                _place_sprite(frame, conn_poses[prev_idx], _CX, bottom_base - hop, sx, sy, tilt * 0.4, opacity=1.0 - blend)
                _place_sprite(frame, conn_poses[idx], _CX, bottom_base - hop, sx, sy, tilt, opacity=blend)
            else:
                _place_sprite(frame, conn_poses[idx], _CX, bottom_base - hop, sx, sy, tilt, opacity=1.0)
        else:
            _place_sprite(frame, conn_poses[0], _CX + math.sin(th) * 3.0, bottom_base - hop, sx, sy, tilt, opacity=1.0)

        frames.append(frame)
    return frames


def render_on_frames(
    dance_poses: list[Image.Image],
    accent: Tuple[int, int, int],
    accent2: Tuple[int, int, int],
) -> tuple[list[Image.Image], int]:
    """Borderless multi-phase joyful dance (Pocoyo-style choreography) with silky bokeh aura."""
    aura1 = _radial_aura(accent, radius=138.0, peak_alpha=0.38, offset_y=4.0)
    aura2 = _radial_aura(accent2, radius=104.0, peak_alpha=0.22, offset_y=-6.0)
    bottom_base = CANVAS_SIZE * 0.875

    # 5-pose choreography (3x3 sheets): 5 beats * 7 frames = 35 frames @ 18 FPS (~1.94s groovy loop)
    # 2-pose choreography (2x2 sheets): 4 beats * 7 frames = 28 frames @ 20 FPS (~1.40s loop)
    if len(dance_poses) >= 5:
        # [bounce center, step left, jump center, step right, groove sway]
        choreography = [
            (dance_poses[0], 0.0, 0.0, 8.0, 0.0),       # groovy bounce down/up center
            (dance_poses[1], -5.5, -4.5, 13.0, -0.4),   # lean & step left
            (dance_poses[2], 0.0, 0.0, 19.0, 0.0),      # big happy jump center
            (dance_poses[3], 5.5, 4.5, 13.0, 0.4),      # lean & step right
            (dance_poses[4], -3.0, 2.5, 10.0, -0.2),    # playful hip sway
        ]
        frames_per_beat = 7
        fps = 18
    else:
        pa, pb = dance_poses[0], dance_poses[-1]
        choreography = [
            (pa, -5.0, -4.5, 14.0, -0.3),
            (pb, 5.0, 4.5, 14.0, 0.3),
        ]
        frames_per_beat = 12
        fps = 20

    total_frames = len(choreography) * frames_per_beat
    sparkles = [
        (0.15, 0.24, 0.00, 11.5, accent),
        (0.85, 0.22, 0.22, 10.5, accent2),
        (0.12, 0.60, 0.48, 9.0, (255, 236, 130)),
        (0.88, 0.58, 0.71, 9.5, (255, 175, 220)),
        (0.28, 0.12, 0.34, 8.0, (255, 255, 255)),
        (0.74, 0.13, 0.84, 8.5, accent2),
    ]

    frames: list[Image.Image] = []
    for i in range(total_frames):
        p = i / total_frames
        th = p * 2.0 * math.pi
        beat_idx = i // frames_per_beat
        local_p = (i % frames_per_beat) / frames_per_beat

        pose, target_x, target_tilt, max_hop, _ = choreography[beat_idx]
        prev_pose = choreography[(beat_idx - 1) % len(choreography)][0]

        hop_arc = math.sin(local_p * math.pi)
        hop_y = (hop_arc ** 0.85) * max_hop
        squash = math.cos(local_p * 2.0 * math.pi)  # +1 at landing squash, -1 at apex stretch
        sx = 1.0 + 0.052 * squash
        sy = 1.0 - 0.052 * squash
        cur_x = _CX + target_x * (0.35 + 0.65 * hop_arc)
        cur_tilt = target_tilt * (0.35 + 0.65 * hop_arc)

        frame = Image.new("RGBA", (CANVAS_SIZE, CANVAS_SIZE), (0, 0, 0, 0))

        # Lush borderless studio backlight pulsing to the dance beat
        g1 = aura1.copy()
        g1.putalpha(g1.getchannel("A").point(lambda v: int(v * (0.76 + 0.24 * hop_arc))))
        frame.alpha_composite(g1)

        g2 = aura2.copy()
        g2.putalpha(g2.getchannel("A").point(lambda v: int(v * (0.60 + 0.40 * (math.sin(th * 2.0) ** 2)))))
        frame.alpha_composite(g2)

        _draw_ground_shadow(frame, _CX + target_x * 0.35, bottom_base - 3, 52 - hop_y * 0.65, 10, int(95 - hop_y * 2.0))

        # Silky 1-frame blend right on the landing squash so pose transitions flow smoothly
        if local_p < 0.16:
            blend = local_p / 0.16
            _place_sprite(frame, prev_pose, cur_x, bottom_base - hop_y, sx, sy, cur_tilt * 0.35, opacity=1.0 - blend)
            _place_sprite(frame, pose, cur_x, bottom_base - hop_y, sx, sy, cur_tilt, opacity=blend)
        else:
            _place_sprite(frame, pose, cur_x, bottom_base - hop_y, sx, sy, cur_tilt, opacity=1.0)

        # Delicate glowing star bokeh floating around the dancing character
        for sx_n, sy_n, phase_off, max_r, col in sparkles:
            sp_p = (p + phase_off) % 1.0
            twinkle = math.sin(sp_p * math.pi) ** 1.35
            bob = math.sin(sp_p * 2.0 * math.pi) * 6.0
            _draw_soft_bokeh_sparkle(frame, sx_n * CANVAS_SIZE, sy_n * CANVAS_SIZE + bob, max_r * (0.55 + 0.45 * twinkle), col, twinkle * 0.95)

        frames.append(frame)

    return frames, fps


def encode_animated_webp(frames: list[Image.Image], fps: int, quality: int = 78) -> bytes:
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
    cols = 3
    rows = len(samples)
    cell = 220
    sheet = Image.new("RGBA", (cols * cell, rows * cell), (7, 10, 18, 255))
    draw = ImageDraw.Draw(sheet)
    for r_idx, (_, imgs) in enumerate(samples):
        for c_idx, frame in enumerate(imgs):
            thumb = frame.resize((cell - 12, cell - 12), Image.Resampling.LANCZOS)
            sheet.alpha_composite(thumb, (c_idx * cell + 6, r_idx * cell + 6))
            draw.rectangle(
                (c_idx * cell + 1, r_idx * cell + 1, (c_idx + 1) * cell - 1, (r_idx + 1) * cell - 1),
                outline=(30, 42, 62, 255),
                width=1,
            )
    sheet.convert("RGB").save(out_path, format="PNG")


def main() -> None:
    BUTTONS_DIR.mkdir(parents=True, exist_ok=True)
    index = json.loads(INDEX_PATH.read_text(encoding="utf-8"))

    new_buttons_manifest: list[dict[str, Any]] = []
    qa_samples: list[tuple[str, list[Image.Image]]] = []

    for spec in CHARACTERS:
        cid = spec["id"]
        if not spec["sheet"].is_file():
            raise FileNotFoundError(f"Missing sprite sheet for {cid}: {spec['sheet']}")

        poses = extract_poses(spec)
        if spec["grid"] == 3:
            pose_idle = poses[0]
            pose_blink = poses[1]
            conn_poses = [poses[2], poses[3]]
            dance_poses = [poses[4], poses[5], poses[6], poses[7], poses[8]]
        else:
            pose_idle = poses[0]
            pose_blink = None
            conn_poses = [poses[1]]
            dance_poses = [poses[2], poses[3]]

        off_frames = render_off_frames(pose_idle, pose_blink, spec["accent"], spec["accent2"], n_frames=26)
        conn_frames = render_connecting_frames(conn_poses, spec["accent"], spec["accent2"], n_frames=26)
        on_frames, on_fps = render_on_frames(dance_poses, spec["accent"], spec["accent2"])

        off_bytes = encode_animated_webp(off_frames, fps=16, quality=78)
        conn_bytes = encode_animated_webp(conn_frames, fps=20, quality=78)
        on_bytes = encode_animated_webp(on_frames, fps=on_fps, quality=78)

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
        new_buttons_manifest.append(
            {
                "id": cid,
                "title": spec["title"],
                "subtitle": spec["subtitle"],
                "category": spec["category"],
                "badge": spec["badge"],
                "accentHex": spec["accentHex"],
                "downloadPath": f"buttons/{cid}.zip",
                "sizeBytes": len(zip_bytes),
                "sha256": sha,
            }
        )

        qa_samples.append((cid, [off_frames[0], conn_frames[6], on_frames[min(10, len(on_frames) - 1)]]))
        print(
            f"[OK] {cid:16s} ({spec['grid']}x{spec['grid']}) | "
            f"off={len(off_bytes)//1024:3d}KB conn={len(conn_bytes)//1024:3d}KB on={len(on_bytes)//1024:3d}KB | "
            f"zip={len(zip_bytes)//1024:4d}KB | sha={sha[:12]}"
        )

    index["updatedAt"] = "2026-12-27T19:05:00Z"
    index["buttons"] = new_buttons_manifest
    INDEX_PATH.write_bytes((json.dumps(index, ensure_ascii=False, indent=2) + "\n").encode("utf-8"))

    qa_path = ARTIFACT_DIR / "qa_14_buttons_v2_amoled.png"
    build_contact_sheet(qa_samples, qa_path)
    print(f"\nBuilt {len(new_buttons_manifest)} animated 3D button packs. QA sheet: {qa_path}")


if __name__ == "__main__":
    main()
