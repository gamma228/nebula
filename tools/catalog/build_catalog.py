#!/usr/bin/env python3
"""
Builds Nebula's GitHub Cloud Catalog (catalog/buttons/*.zip, catalog/themes/*.json, catalog/index.json).
Generates 8 expressive 3-state Lottie vector character button packs (off / connecting / on)
plus 10 curated downloadable themes, computes exact SHA-256 checksums, and validates every asset
against Nebula's StickerFormat and ThemeExchange constraints.
"""
import hashlib
import json
import math
import os
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CATALOG_DIR = ROOT / "catalog"
BUTTONS_DIR = CATALOG_DIR / "buttons"
THEMES_DIR = CATALOG_DIR / "themes"


def hex_to_rgba(h: str, a: float = 1.0):
    h = h.lstrip("#")
    return [int(h[0:2], 16) / 255.0, int(h[2:4], 16) / 255.0, int(h[4:6], 16) / 255.0, a]


def kf(t: float, s, ease_out=(0.42, 0.0), ease_in=(0.58, 1.0)):
    """Single keyframe with smooth cubic-bezier easing."""
    if not isinstance(s, list):
        s = [s]
    return {
        "t": t,
        "s": s,
        "o": {"x": [ease_out[0]] * len(s), "y": [ease_out[1]] * len(s)},
        "i": {"x": [ease_in[0]] * len(s), "y": [ease_in[1]] * len(s)},
    }


def kf_end(t: float, s):
    if not isinstance(s, list):
        s = [s]
    return {"t": t, "s": s}


def anim_prop(frames):
    return {"a": 1, "k": frames}


def static_prop(val):
    return {"a": 0, "k": val}


def shape_ellipse(w: float, h: float, x: float = 0, y: float = 0, fill: str = "#FFFFFF",
                  alpha: float = 100.0, stroke: str = None, stroke_w: float = 0.0, name: str = "el"):
    items = [
        {"ty": "el", "d": 1, "s": static_prop([w, h]), "p": static_prop([x, y]), "nm": name},
    ]
    if fill:
        items.append({"ty": "fl", "c": static_prop(hex_to_rgba(fill)), "o": static_prop(alpha), "r": 1, "nm": "fill"})
    if stroke and stroke_w > 0:
        items.append({"ty": "st", "c": static_prop(hex_to_rgba(stroke)), "o": static_prop(alpha),
                      "w": static_prop(stroke_w), "lc": 2, "lj": 2, "nm": "stroke"})
    items.append({"ty": "tr", "p": static_prop([0, 0]), "a": static_prop([0, 0]),
                  "s": static_prop([100, 100]), "r": static_prop(0), "o": static_prop(100)})
    return {"ty": "gr", "it": items, "nm": name}


def shape_rect(w: float, h: float, r: float = 16.0, x: float = 0, y: float = 0,
               fill: str = "#FFFFFF", alpha: float = 100.0, stroke: str = None, stroke_w: float = 0.0, name: str = "rc"):
    items = [
        {"ty": "rc", "d": 1, "s": static_prop([w, h]), "p": static_prop([x, y]), "r": static_prop(r), "nm": name},
    ]
    if fill:
        items.append({"ty": "fl", "c": static_prop(hex_to_rgba(fill)), "o": static_prop(alpha), "r": 1, "nm": "fill"})
    if stroke and stroke_w > 0:
        items.append({"ty": "st", "c": static_prop(hex_to_rgba(stroke)), "o": static_prop(alpha),
                      "w": static_prop(stroke_w), "lc": 2, "lj": 2, "nm": "stroke"})
    items.append({"ty": "tr", "p": static_prop([0, 0]), "a": static_prop([0, 0]),
                  "s": static_prop([100, 100]), "r": static_prop(0), "o": static_prop(100)})
    return {"ty": "gr", "it": items, "nm": name}


def shape_path(vertices, in_tangents=None, out_tangents=None, closed=True,
               fill: str = "#FFFFFF", alpha: float = 100.0, stroke: str = None, stroke_w: float = 0.0, name: str = "sh"):
    n = len(vertices)
    if in_tangents is None:
        in_tangents = [[0, 0]] * n
    if out_tangents is None:
        out_tangents = [[0, 0]] * n
    items = [
        {"ty": "sh", "d": 1, "ks": static_prop({"c": closed, "v": vertices, "i": in_tangents, "o": out_tangents}), "nm": name}
    ]
    if fill:
        items.append({"ty": "fl", "c": static_prop(hex_to_rgba(fill)), "o": static_prop(alpha), "r": 1, "nm": "fill"})
    if stroke and stroke_w > 0:
        items.append({"ty": "st", "c": static_prop(hex_to_rgba(stroke)), "o": static_prop(alpha),
                      "w": static_prop(stroke_w), "lc": 2, "lj": 2, "nm": "stroke"})
    items.append({"ty": "tr", "p": static_prop([0, 0]), "a": static_prop([0, 0]),
                  "s": static_prop([100, 100]), "r": static_prop(0), "o": static_prop(100)})
    return {"ty": "gr", "it": items, "nm": name}


def shape_star(points: int, outer_r: float, inner_r: float, x: float = 0, y: float = 0,
               fill: str = "#FFF59D", alpha: float = 100.0, name: str = "star"):
    verts = []
    for i in range(points * 2):
        ang = -math.pi / 2 + i * math.pi / points
        rad = outer_r if i % 2 == 0 else inner_r
        verts.append([round(x + rad * math.cos(ang), 2), round(y + rad * math.sin(ang), 2)])
    return shape_path(verts, closed=True, fill=fill, alpha=alpha, name=name)


def make_layer(ind: int, name: str, shapes: list, pos=(256, 256), anchor=(0, 0),
               scale=(100, 100), rot=0, opacity=100, parent: int = None, op: int = 60):
    ks = {
        "p": pos if isinstance(pos, dict) else static_prop(list(pos)),
        "a": anchor if isinstance(anchor, dict) else static_prop(list(anchor)),
        "s": scale if isinstance(scale, dict) else static_prop(list(scale)),
        "r": rot if isinstance(rot, dict) else static_prop(rot),
        "o": opacity if isinstance(opacity, dict) else static_prop(opacity),
    }
    layer = {
        "ddd": 0,
        "ind": ind,
        "ty": 4,
        "nm": name,
        "sr": 1,
        "ks": ks,
        "ao": 0,
        "shapes": shapes,
        "ip": 0,
        "op": op,
        "st": 0,
        "bm": 0,
    }
    if parent is not None:
        layer["parent"] = parent
    return layer


def make_lottie(layers: list, op: int = 60, fr: int = 30, name: str = "NebulaSticker"):
    return {
        "v": "5.7.4",
        "fr": fr,
        "ip": 0,
        "op": op,
        "w": 512,
        "h": 512,
        "nm": name,
        "ddd": 0,
        "assets": [],
        "layers": layers,
    }


def make_orbit_ring_layer(ind: int, accent: str, accent2: str, mode: str, op: int = 60):
    """Ambient halo / spinning ring / pulsing dance ring behind the character."""
    if mode == "off":
        shapes = [
            shape_ellipse(372, 372, 0, 0, fill=accent, alpha=10, stroke=accent, stroke_w=4, name="halo_off"),
        ]
        sc = anim_prop([kf(0, [98, 98]), kf(op / 2, [102, 102]), kf_end(op, [98, 98])])
        return make_layer(ind, "ring", shapes, pos=(256, 266), scale=sc, op=op)
    elif mode == "connecting":
        # Two orbital arcs + glowing satellite dot rotating 360 deg
        arc1 = shape_path(
            [[0, -196], [196, 0]],
            in_tangents=[[-108, 0], [0, -108]],
            out_tangents=[[108, 0], [0, 108]],
            closed=False, fill=None, stroke=accent, stroke_w=12, alpha=95, name="arc1"
        )
        arc2 = shape_path(
            [[0, 196], [-196, 0]],
            in_tangents=[[108, 0], [0, 108]],
            out_tangents=[[-108, 0], [0, -108]],
            closed=False, fill=None, stroke=accent2, stroke_w=10, alpha=85, name="arc2"
        )
        dot = shape_ellipse(24, 24, 0, -196, fill="#FFFFFF", stroke=accent, stroke_w=5, name="sat")
        rot = anim_prop([kf(0, [0], (0, 0), (1, 1)), kf_end(op, [360])])
        return make_layer(ind, "ring_spin", [arc1, arc2, dot], pos=(256, 256), rot=rot, op=op)
    else:
        # Connected: bright pulsing aura + rhythmic rotating star-ring
        ring_outer = shape_ellipse(408, 408, 0, 0, fill=accent, alpha=16, stroke=accent, stroke_w=7, name="aura_on")
        ring_inner = shape_ellipse(344, 344, 0, 0, fill=accent2, alpha=14, name="aura_inner")
        sc = anim_prop([
            kf(0, [96, 96]), kf(op * 0.25, [104, 104]),
            kf(op * 0.5, [97, 97]), kf(op * 0.75, [105, 105]), kf_end(op, [96, 96])
        ])
        return make_layer(ind, "ring_dance", [ring_outer, ring_inner], pos=(256, 258), scale=sc, op=op)


def make_sparkles_layers(start_ind: int, accent: str, accent2: str, mode: str, op: int = 60):
    """Floating stars / music notes / sparks around the character."""
    layers = []
    if mode == "off":
        # Tiny sleepy z-dot sparkles drifting softly
        for i, (x, y, col) in enumerate([(372, 130, accent), (398, 102, accent2)]):
            pos = anim_prop([kf(0, [x, y + 8]), kf(op * 0.5, [x + 6, y - 10]), kf_end(op, [x, y + 8])])
            opa = anim_prop([kf(0, [25]), kf(op * 0.5, [85]), kf_end(op, [25])])
            layers.append(make_layer(start_ind + i, f"sleep_{i}", [shape_star(4, 14 - i * 3, 5, fill=col)], pos=pos, opacity=opa, op=op))
    elif mode == "connecting":
        # Curious ? / sparkle burst while turning
        coords = [(118, 128, accent), (396, 124, accent2), (104, 340, accent2), (408, 336, accent)]
        for i, (x, y, col) in enumerate(coords):
            phase_t = (i * op / 4) % op
            sc = anim_prop([kf(0, [50, 50]), kf(op * 0.5, [120, 120]), kf_end(op, [50, 50])])
            rot = anim_prop([kf(0, [i * 30]), kf_end(op, [i * 30 + 180])])
            layers.append(make_layer(start_ind + i, f"spark_{i}", [shape_star(4, 16, 6, fill=col)], pos=(x, y), scale=sc, rot=rot, op=op))
    else:
        # Party mode! Bouncing stars + music note accents
        coords = [(104, 122, accent), (408, 118, accent2), (92, 260, "#FDE047"), (420, 266, "#F472B6")]
        for i, (x, y, col) in enumerate(coords):
            dy = -20 if i % 2 == 0 else 18
            pos = anim_prop([
                kf(0, [x, y]), kf(op * 0.25, [x, y + dy]),
                kf(op * 0.5, [x, y]), kf(op * 0.75, [x, y - dy * 0.7]), kf_end(op, [x, y])
            ])
            rot = anim_prop([kf(0, [0]), kf(op * 0.5, [180]), kf_end(op, [360])])
            sc = anim_prop([kf(0, [90, 90]), kf(op * 0.25, [125, 125]), kf(op * 0.5, [90, 90]), kf(op * 0.75, [125, 125]), kf_end(op, [90, 90])])
            layers.append(make_layer(start_ind + i, f"party_{i}", [shape_star(5, 18, 8, fill=col)], pos=pos, scale=sc, rot=rot, op=op))
    return layers


def build_character_lottie(spec: dict, mode: str) -> dict:
    """
    Generates a rich multi-layer character animation for mode in ('off', 'connecting', 'on'):
      - off:        Sits calmly, gentle breathing bob, blinking eyes, subtle foot/tail wiggle
      - connecting: Turns around / looks side-to-side (scaleX turn flip + head tilt + spinning orbit ring)
      - on:         Dances joyfully (rhythmic bounce + sway + raised waving arms + happy eyes/sunglasses + stars)
    """
    op = 60  # 2.0 seconds @ 30 FPS (seamless loop)
    c_body = spec["body"]
    c_belly = spec["belly"]
    c_head = spec["head"]
    c_accent = spec["accent"]
    c_accent2 = spec["accent2"]
    c_cheek = spec.get("cheek", "#FF8FA3")
    c_eye = spec.get("eye", "#111827")
    kind = spec["kind"]

    layers = []
    # 1. Ground shadow
    if mode == "on":
        sh_sc = anim_prop([kf(0, [105, 100]), kf(15, [82, 85]), kf(30, [105, 100]), kf(45, [82, 85]), kf_end(op, [105, 100])])
    elif mode == "connecting":
        sh_sc = anim_prop([kf(0, [100, 100]), kf(30, [86, 92]), kf_end(op, [100, 100])])
    else:
        sh_sc = anim_prop([kf(0, [100, 100]), kf(30, [104, 102]), kf_end(op, [100, 100])])
    layers.append(make_layer(1, "shadow", [shape_ellipse(190, 36, 0, 0, fill="#000000", alpha=30)], pos=(256, 408), scale=sh_sc, op=op))

    # 2. Root body transform (parent ind=2)
    if mode == "off":
        # Sitting low & cozy, gentle breath
        root_pos = anim_prop([kf(0, [256, 302]), kf(30, [256, 308]), kf_end(op, [256, 302])])
        root_scale = anim_prop([kf(0, [100, 100]), kf(30, [103, 97]), kf_end(op, [100, 100])])
        root_rot = anim_prop([kf(0, [-1.5]), kf(30, [1.5]), kf_end(op, [-1.5])])
    elif mode == "connecting":
        # Turning around curiously! Smooth squash-flip turn left -> right -> front
        root_pos = anim_prop([kf(0, [256, 294]), kf(15, [256, 278]), kf(30, [256, 294]), kf(45, [256, 278]), kf_end(op, [256, 294])])
        root_scale = anim_prop([
            kf(0, [100, 100]),
            kf(15, [-100, 104]),
            kf(30, [100, 98]),
            kf(45, [-100, 104]),
            kf_end(op, [100, 100]),
        ])
        root_rot = anim_prop([kf(0, [0]), kf(15, [-6]), kf(30, [0]), kf(45, [6]), kf_end(op, [0])])
    else:
        # Dancing! Energetic bounce + joyful sway
        root_pos = anim_prop([
            kf(0, [256, 294]), kf(15, [244, 256]),
            kf(30, [256, 294]), kf(45, [268, 256]), kf_end(op, [256, 294])
        ])
        root_scale = anim_prop([
            kf(0, [106, 94]), kf(15, [95, 107]),
            kf(30, [106, 94]), kf(45, [95, 107]), kf_end(op, [106, 94])
        ])
        root_rot = anim_prop([kf(0, [-8]), kf(15, [7]), kf(30, [8]), kf(45, [-7]), kf_end(op, [-8])])

    body_shapes = []
    if kind == "flame":
        # Expressive layered flame silhouette
        body_shapes.append(shape_path(
            [[0, -155], [98, -25], [84, 78], [0, 105], [-84, 78], [-98, -25]],
            in_tangents=[[-45, 55], [15, -65], [35, -35], [55, 0], [-35, 35], [-15, 65]],
            out_tangents=[[45, 55], [-15, 65], [-35, 35], [-55, 0], [35, -35], [15, -65]],
            fill=c_body, name="flame_outer"
        ))
        body_shapes.append(shape_path(
            [[0, -95], [58, 0], [46, 66], [0, 82], [-46, 66], [-58, 0]],
            in_tangents=[[-25, 35], [10, -40], [20, -20], [30, 0], [-20, 20], [-10, 40]],
            out_tangents=[[25, 35], [-10, 40], [-20, 20], [-30, 0], [20, -20], [10, -40]],
            fill=c_belly, name="flame_inner"
        ))
    elif kind == "slime":
        body_shapes.append(shape_path(
            [[0, -108], [116, 18], [94, 92], [0, 100], [-94, 92], [-116, 18]],
            in_tangents=[[-68, 0], [0, -75], [38, -28], [62, 0], [-38, 28], [0, 75]],
            out_tangents=[[68, 0], [0, 75], [-38, 28], [-62, 0], [38, -28], [0, -75]],
            fill=c_body, stroke=c_accent2, stroke_w=5, name="slime_blob"
        ))
        body_shapes.append(shape_ellipse(52, 26, -42, -48, fill="#FFFFFF", alpha=38, name="slime_shine"))
    else:
        # Chubby rounded torso + belly highlight
        body_shapes.append(shape_rect(136, 134, r=58, x=0, y=18, fill=c_body, name="torso"))
        body_shapes.append(shape_ellipse(84, 82, 0, 28, fill=c_belly, alpha=90, name="belly"))

    layers.append(make_layer(2, "body_root", body_shapes, pos=root_pos, scale=root_scale, rot=root_rot, op=op))

    # 3. Legs / Feet (children of body_root=2)
    if kind not in ("slime", "flame"):
        for side, idx in [(-1, 3), (1, 4)]:
            if mode == "off":
                # Sitting: feet forward/outward, gentle toe wiggle
                lx = side * 44
                ly = 82
                lrot = anim_prop([kf(0, [side * 12]), kf(30, [side * 22]), kf_end(op, [side * 12])])
            elif mode == "connecting":
                lx = side * 38
                ly = 88
                lrot = anim_prop([kf(0, [side * 8]), kf(15, [-side * 16]), kf(30, [side * 8]), kf(45, [-side * 16]), kf_end(op, [side * 8])])
            else:
                # Dancing kicks!
                lx = side * 40
                ly = 88
                lrot = anim_prop([
                    kf(0, [side * 26]), kf(15, [-side * 22]),
                    kf(30, [side * 26]), kf(45, [-side * 22]), kf_end(op, [side * 26])
                ])
            foot_col = spec.get("feet", c_accent)
            layers.append(make_layer(
                idx, f"foot_{side}",
                [shape_ellipse(46, 32, 0, 12, fill=foot_col, name="foot")],
                pos=(lx, ly), rot=lrot, parent=2, op=op
            ))

    # 4. Arms / Wings (children of body_root=2)
    if kind not in ("slime", "flame"):
        for side, idx in [(-1, 5), (1, 6)]:
            ax = side * 66
            ay = 8
            if mode == "off":
                # Arms resting down on lap
                arot = anim_prop([kf(0, [side * 28]), kf(30, [side * 34]), kf_end(op, [side * 28])])
            elif mode == "connecting":
                # Arms lifted curiously out to sides
                arot = anim_prop([kf(0, [-side * 25]), kf(15, [-side * 65]), kf(30, [-side * 25]), kf(45, [-side * 65]), kf_end(op, [-side * 25])])
            else:
                # Happy dancing arms pumping up and waving!
                arot = anim_prop([
                    kf(0, [-side * 125]), kf(15, [-side * 70]),
                    kf(30, [-side * 135]), kf(45, [-side * 65]), kf_end(op, [-side * 125])
                ])
            arm_col = spec.get("arms", c_body)
            arm_shape = shape_ellipse(34, 68, 0, 22, fill=arm_col, name="arm")
            layers.append(make_layer(idx, f"arm_{side}", [arm_shape], pos=(ax, ay), rot=arot, parent=2, op=op))

    # 5. Tail for Cat / Capybara
    if kind in ("cat", "capybara"):
        t_rot = anim_prop([kf(0, [-18]), kf(15, [22]), kf(30, [-18]), kf(45, [22]), kf_end(op, [-18])]) if mode != "off" else \
                anim_prop([kf(0, [-10]), kf(30, [14]), kf_end(op, [-10])])
        tail_sh = shape_path([[0, 0], [56, -24], [72, -62]],
                             in_tangents=[[0, 0], [-18, 12], [-8, 22]],
                             out_tangents=[[22, -4], [18, -14], [0, 0]],
                             closed=False, fill=None, stroke=c_body, stroke_w=20, name="tail")
        layers.append(make_layer(7, "tail", [tail_sh], pos=(54, 52), rot=t_rot, parent=2, op=op))

    # 6. Head + Ears / Hat / Props (parent ind=8, child of body_root=2)
    head_y = -68 if kind not in ("slime", "flame") else -12
    if mode == "off":
        h_rot = anim_prop([kf(0, [-3]), kf(30, [3]), kf_end(op, [-3])])
    elif mode == "connecting":
        h_rot = anim_prop([kf(0, [-10]), kf(15, [12]), kf(30, [-10]), kf(45, [12]), kf_end(op, [-10])])
    else:
        h_rot = anim_prop([kf(0, [10]), kf(15, [-10]), kf(30, [10]), kf(45, [-10]), kf_end(op, [10])])

    head_shapes = []
    if kind == "buddy":
        # Cute toddler-style round face + signature blue cap with ear flaps!
        head_shapes.append(shape_ellipse(152, 144, 0, 0, fill=c_head, name="face"))
        # Cap dome + visor + ear flaps
        head_shapes.append(shape_path(
            [[-76, -12], [0, -86], [76, -12], [58, -28], [0, -36], [-58, -28]],
            in_tangents=[[0, 20], [-56, 0], [0, -20], [18, 0], [28, 0], [18, 0]],
            out_tangents=[[0, -42], [56, 0], [0, 20], [-18, 0], [-28, 0], [-18, 0]],
            fill=c_body, name="cap_dome"
        ))
        head_shapes.append(shape_rect(34, 56, r=16, x=-74, y=10, fill=c_body, name="flap_l"))
        head_shapes.append(shape_rect(34, 56, r=16, x=74, y=10, fill=c_body, name="flap_r"))
        head_shapes.append(shape_ellipse(74, 24, 0, -44, fill=c_accent, name="cap_visor"))
    elif kind == "duck":
        head_shapes.append(shape_ellipse(148, 138, 0, 0, fill=c_head, name="duck_head"))
        # Cute hair tuft
        head_shapes.append(shape_ellipse(24, 34, -8, -74, fill=c_head, name="tuft1"))
        head_shapes.append(shape_ellipse(20, 28, 10, -70, fill=c_head, name="tuft2"))
        # Orange beak
        head_shapes.append(shape_ellipse(56, 30, 0, 24, fill="#FF8C00", name="beak"))
        head_shapes.append(shape_ellipse(40, 14, 0, 20, fill="#FFB703", name="beak_top"))
    elif kind == "cat":
        # Pointy ears + inner pink
        head_shapes.append(shape_path([[-64, -26], [-72, -92], [-18, -56]], fill=c_head, name="ear_l"))
        head_shapes.append(shape_path([[64, -26], [72, -92], [18, -56]], fill=c_head, name="ear_r"))
        head_shapes.append(shape_path([[-56, -34], [-62, -76], [-28, -52]], fill=c_cheek, name="ear_li"))
        head_shapes.append(shape_path([[56, -34], [62, -76], [28, -52]], fill=c_cheek, name="ear_ri"))
        head_shapes.append(shape_ellipse(154, 134, 0, 0, fill=c_head, name="cat_head"))
        # Whiskers + tiny nose
        head_shapes.append(shape_path([[0, 14], [-8, 4], [8, 4]], fill=c_cheek, name="nose"))
    elif kind == "capybara":
        head_shapes.append(shape_ellipse(30, 32, -56, -54, fill=c_body, name="capy_ear_l"))
        head_shapes.append(shape_ellipse(30, 32, 56, -54, fill=c_body, name="capy_ear_r"))
        head_shapes.append(shape_rect(158, 128, r=56, x=0, y=4, fill=c_head, name="capy_head"))
        head_shapes.append(shape_ellipse(68, 44, 0, 26, fill=c_belly, name="capy_snout"))
        head_shapes.append(shape_ellipse(18, 12, 0, 14, fill="#3E2723", name="capy_nose"))
        # Iconic tangerine on head!
        head_shapes.append(shape_ellipse(46, 40, 0, -76, fill="#FF9800", name="tangerine"))
        head_shapes.append(shape_ellipse(20, 10, 10, -96, fill="#4CAF50", name="leaf"))
        if mode == "on":
            # Cool neon headphones when connected!
            head_shapes.append(shape_rect(26, 56, r=12, x=-86, y=0, fill=c_accent, name="hp_l"))
            head_shapes.append(shape_rect(26, 56, r=12, x=86, y=0, fill=c_accent, name="hp_r"))
    elif kind == "frog":
        # Big frog eye bumps on top of head
        head_shapes.append(shape_ellipse(56, 56, -42, -52, fill=c_head, name="eye_bump_l"))
        head_shapes.append(shape_ellipse(56, 56, 42, -52, fill=c_head, name="eye_bump_r"))
        head_shapes.append(shape_ellipse(158, 114, 0, 4, fill=c_head, name="frog_head"))
        if mode == "on":
            # Golden crown when dancing!
            head_shapes.append(shape_path([[-30, -68], [-34, -102], [-12, -84], [0, -108], [12, -84], [34, -102], [30, -68]],
                                          fill="#FACC15", stroke="#F59E0B", stroke_w=3, name="crown"))
    elif kind == "robot":
        # Antenna + rounded cyber helmet + dark visor screen
        head_shapes.append(shape_rect(10, 38, r=5, x=0, y=-86, fill=c_accent, name="ant_stem"))
        head_shapes.append(shape_ellipse(26, 26, 0, -106, fill=c_accent2 if mode == "on" else c_accent, name="ant_tip"))
        head_shapes.append(shape_rect(156, 126, r=36, x=0, y=0, fill=c_head, stroke=c_accent, stroke_w=5, name="bot_head"))
        head_shapes.append(shape_rect(122, 74, r=22, x=0, y=4, fill="#0B1220", name="bot_screen"))
    # slime & flame draw eyes directly on body

    # Blush cheeks
    if kind not in ("robot", "flame"):
        head_shapes.append(shape_ellipse(28, 16, -46, 18, fill=c_cheek, alpha=70, name="cheek_l"))
        head_shapes.append(shape_ellipse(28, 16, 46, 18, fill=c_cheek, alpha=70, name="cheek_r"))

    # Smile / Mouth
    if kind not in ("duck",):
        if mode == "on":
            # Big happy open smile!
            head_shapes.append(shape_ellipse(32, 24, 0, 30, fill="#F43F5E" if kind != "robot" else c_accent, name="mouth_happy"))
        elif mode == "connecting":
            # Cute surprised 'o' mouth!
            head_shapes.append(shape_ellipse(18, 22, 0, 28, fill=c_eye if kind != "robot" else c_accent2, name="mouth_o"))
        else:
            # Gentle calm smile arc
            head_shapes.append(shape_path([[-16, 24], [0, 32], [16, 24]],
                                          in_tangents=[[0, 0], [-8, 0], [0, 0]],
                                          out_tangents=[[0, 0], [8, 0], [0, 0]],
                                          closed=False, fill=None, stroke=c_eye if kind != "robot" else c_accent, stroke_w=5, name="mouth_calm"))

    layers.append(make_layer(8, "head", head_shapes, pos=(0, head_y), rot=h_rot, parent=2, op=op))

    # 7. Eyes / Sunglasses layer (child of head=8)
    eye_y = -52 if kind == "frog" else (-4 if kind != "flame" else 16)
    eye_dx = 42 if kind == "frog" else 32
    eye_shapes = []
    if mode == "on" and kind == "duck":
        # Iconic deal-with-it neon sunglasses!
        eye_shapes.append(shape_rect(48, 30, r=8, x=-30, y=eye_y, fill="#0F172A", stroke=c_accent, stroke_w=4, name="sg_l"))
        eye_shapes.append(shape_rect(48, 30, r=8, x=30, y=eye_y, fill="#0F172A", stroke=c_accent, stroke_w=4, name="sg_r"))
        eye_shapes.append(shape_rect(22, 7, r=3, x=0, y=eye_y - 4, fill=c_accent, name="sg_bridge"))
        eye_shapes.append(shape_rect(14, 5, r=2, x=-36, y=eye_y - 6, fill="#FFFFFF", alpha=70, name="sg_glint_l"))
        eye_shapes.append(shape_rect(14, 5, r=2, x=24, y=eye_y - 6, fill="#FFFFFF", alpha=70, name="sg_glint_r"))
        eye_scale = static_prop([100, 100])
    elif mode == "on":
        # Joyful ^ ^ arched eyes!
        col = c_accent if kind == "robot" else c_eye
        for s in (-1, 1):
            cx = s * eye_dx
            eye_shapes.append(shape_path(
                [[cx - 16, eye_y + 6], [cx, eye_y - 10], [cx + 16, eye_y + 6]],
                in_tangents=[[0, 0], [-8, 0], [0, 0]],
                out_tangents=[[0, 0], [8, 0], [0, 0]],
                closed=False, fill=None, stroke=col, stroke_w=7, name=f"happy_eye_{s}"
            ))
        eye_scale = static_prop([100, 100])
    else:
        # Expressive round eyes with specular highlight + periodic blink!
        col = c_accent if kind == "robot" else c_eye
        for s in (-1, 1):
            cx = s * eye_dx
            if kind == "frog":
                eye_shapes.append(shape_ellipse(36, 36, cx, eye_y, fill="#FFFFFF", name=f"eyew_{s}"))
            eye_shapes.append(shape_ellipse(22, 24, cx, eye_y, fill=col, name=f"eye_{s}"))
            eye_shapes.append(shape_ellipse(7, 7, cx + 5, eye_y - 5, fill="#FFFFFF", name=f"shine_{s}"))
        # Smooth blink around frame 24-30
        eye_scale = anim_prop([
            kf(0, [100, 100]), kf(22, [100, 100]),
            kf(25, [105, 10]), kf(28, [100, 100]), kf_end(op, [100, 100])
        ])

    layers.append(make_layer(9, "eyes", eye_shapes, pos=(0, 0), scale=eye_scale, parent=8, op=op))

    # 8. Background orbital ring (placed at bottom of Lottie layers array so it renders behind!)
    ring_layer = make_orbit_ring_layer(20, c_accent, c_accent2, mode, op)
    spark_layers = make_sparkles_layers(30, c_accent, c_accent2, mode, op)

    # In Lottie, earlier index = foreground, later index = background!
    ordered = spark_layers + [layers[-1]] + list(reversed(layers[:-1])) + [ring_layer]
    return make_lottie(ordered, op=op, fr=30, name=f"{spec['id']}_{mode}")


BUTTON_SPECS = [
    {
        "id": "groove_buddy",
        "kind": "buddy",
        "title": {"ru": "Весёлый Танцор", "en": "Groove Buddy", "uk": "Веселий Танцюрист", "zh": "律动小伙伴", "de": "Groove-Kumpel"},
        "subtitle": {"ru": "Сидит → Оборачивается → Танцует", "en": "Sits → Turns around → Dances", "uk": "Сидить → Обертається → Танцює", "zh": "坐着 → 转身 → 跳舞", "de": "Sitzt → Dreht sich → Tanzt"},
        "badge": "HIT",
        "body": "#38BDF8", "belly": "#BAE6FD", "head": "#FFE0BD", "feet": "#2563EB", "arms": "#38BDF8",
        "accent": "#38BDF8", "accent2": "#A855F7", "cheek": "#FB7185",
    },
    {
        "id": "cyber_duck",
        "kind": "duck",
        "title": {"ru": "Кибер-Утка", "en": "Cyber Duck", "uk": "Кібер-Качка", "zh": "赛博小鸭", "de": "Cyber-Ente"},
        "subtitle": {"ru": "Дремлет → Машет → В очках", "en": "Chills → Flaps → Sunglasses", "uk": "Дрімає → Махає → В окулярах", "zh": "发呆 → 扑腾 → 墨镜舞", "de": "Chillt → Flattert → Sonnenbrille"},
        "badge": "TG",
        "body": "#FACC15", "belly": "#FEF08A", "head": "#FDE047", "feet": "#F97316", "arms": "#FACC15",
        "accent": "#FACC15", "accent2": "#06B6D4", "cheek": "#FB923C",
    },
    {
        "id": "astro_cat",
        "kind": "cat",
        "title": {"ru": "Космо-Кот", "en": "Astro Cat", "uk": "Космо-Кіт", "zh": "太空萌猫", "de": "Astro-Katze"},
        "subtitle": {"ru": "Виляет хвостом → Искры → Пляшет", "en": "Wags tail → Sparks → Grooves", "uk": "Махає хвостом → Іскри → Танцює", "zh": "摇尾巴 → 星光 → 摇摆舞", "de": "Wedelt → Funken → Tanzt"},
        "badge": "NEW",
        "body": "#A78BFA", "belly": "#EDE9FE", "head": "#C4B5FD", "feet": "#7C3AED", "arms": "#A78BFA",
        "accent": "#A78BFA", "accent2": "#EC4899", "cheek": "#F472B6",
    },
    {
        "id": "chill_capybara",
        "kind": "capybara",
        "title": {"ru": "Чилл Капибара", "en": "Chill Capybara", "uk": "Чіл Капібара", "zh": "佛系水豚", "de": "Chill-Capybara"},
        "subtitle": {"ru": "С мандаринкой → Вертится → В наушниках", "en": "Tangerine → Turns → Headphones", "uk": "З мандаринкою → Крутиться → У навушниках", "zh": "顶橘子 → 转身 → 戴耳机", "de": "Mandarine → Dreht → Kopfhörer"},
        "badge": "MEME",
        "body": "#B47B4C", "belly": "#E6C7A8", "head": "#C68B59", "feet": "#7C4D2B", "arms": "#A66E3E",
        "accent": "#F97316", "accent2": "#22C55E", "cheek": "#F59E0B",
    },
    {
        "id": "cozy_frog",
        "kind": "frog",
        "title": {"ru": "Король-Лягуш", "en": "Cozy Frog", "uk": "Король-Жабка", "zh": "皇冠青蛙", "de": "Froschkönig"},
        "subtitle": {"ru": "Моргает → Прыгает → В короне", "en": "Blinks → Hops → Crown dance", "uk": "Моргає → Стрибає → У короні", "zh": "眨眼 → 跳跃 → 皇冠舞", "de": "Blinzelt → Hüpft → Krönung"},
        "badge": "CUTE",
        "body": "#22C55E", "belly": "#BBF7D0", "head": "#4ADE80", "feet": "#16A34A", "arms": "#22C55E",
        "accent": "#22C55E", "accent2": "#FACC15", "cheek": "#FB7185",
    },
    {
        "id": "bleep_bot",
        "kind": "robot",
        "title": {"ru": "Неон-Бот", "en": "Bleep Bot", "uk": "Неон-Бот", "zh": "霓虹机器人", "de": "Neon-Bot"},
        "subtitle": {"ru": "Спит → Радар → Танец-сигнал", "en": "Idle LED → Radar → Party", "uk": "Спить → Радар → Вечірка", "zh": "待机 → 雷达扫描 → 派对", "de": "Standby → Radar → Party"},
        "badge": "TECH",
        "body": "#334155", "belly": "#475569", "head": "#475569", "feet": "#06B6D4", "arms": "#64748B",
        "accent": "#00E5FF", "accent2": "#8B5CF6", "cheek": "#00E5FF",
    },
    {
        "id": "neon_slime",
        "kind": "slime",
        "title": {"ru": "Космо-Слайм", "en": "Neon Slime", "uk": "Космо-Слайм", "zh": "星云史莱姆", "de": "Neon-Slime"},
        "subtitle": {"ru": "Дышит → Вихрь → Звёздный прыжок", "en": "Breathes → Swirl → Star bounce", "uk": "Дихає → Вихор → Зоряний стрибок", "zh": "呼吸 → 旋涡 → 星光跳", "de": "Atmet → Wirbel → Sternsprung"},
        "badge": "GLOW",
        "body": "#00D084", "belly": "#6EE7B7", "head": "#00D084",
        "accent": "#00D084", "accent2": "#38BDF8", "cheek": "#F472B6",
    },
    {
        "id": "cyber_flame",
        "kind": "flame",
        "title": {"ru": "Живое Пламя", "en": "Cyber Flame", "uk": "Живе Полум'я", "zh": "赛博烈焰", "de": "Cyber-Flamme"},
        "subtitle": {"ru": "Уголёк → Вихрь → Огненный танец", "en": "Ember → Vortex → Blaze dance", "uk": "Жаринка → Вихор → Танець вогню", "zh": "余烬 → 旋涡 → 舞动火焰", "de": "Glut → Wirbel → Flammentanz"},
        "badge": "HOT",
        "body": "#FF5722", "belly": "#FDE047", "head": "#FF5722",
        "accent": "#FF6B35", "accent2": "#FACC15", "cheek": "#FDE047", "eye": "#431407",
    },
]

CLOUD_THEMES = [
    {
        "id": "tokyo_cyber_rain",
        "title": {"ru": "Токио Кибердождь", "en": "Tokyo Cyber Rain", "uk": "Токіо Кібердощ", "zh": "东京赛博雨夜", "de": "Tokio Cyber-Regen"},
        "subtitle": {"ru": "Неоновый циан и маджента", "en": "Neon cyan & magenta", "uk": "Неоновий ціан і маджента", "zh": "霓虹青与洋红", "de": "Neon-Cyan & Magenta"},
        "mode": "DARK", "primary": "#00E5FF", "accent": "#FF2A85", "bg": "#080B18", "scenery": "FLOW", "button": "CLASSIC_ORB", "direction": "AURORA_GLASS",
    },
    {
        "id": "sakura_twilight",
        "title": {"ru": "Сумерки Сакуры", "en": "Sakura Twilight", "uk": "Сутінки Сакури", "zh": "暮色樱花", "de": "Sakura-Dämmerung"},
        "subtitle": {"ru": "Лепестки сакуры на закате", "en": "Drifting twilight petals", "uk": "Пелюстки сакури на заході", "zh": "暮光飘落樱瓣", "de": "Blüten im Abendlicht"},
        "mode": "DARK", "primary": "#F472B6", "accent": "#C084FC", "bg": "#120916", "scenery": "SAKURA", "button": "CLASSIC_ORB", "direction": "AURORA_GLASS",
    },
    {
        "id": "nordic_aurora",
        "title": {"ru": "Северное Сияние", "en": "Nordic Aurora", "uk": "Північне Сяйво", "zh": "北欧极光", "de": "Nordlicht"},
        "subtitle": {"ru": "Шёлковые полярные волны", "en": "Silky polar waves", "uk": "Шовкові полярні хвилі", "zh": "丝滑极光波纹", "de": "Seidige Polarwellen"},
        "mode": "DARK", "primary": "#2DD4BF", "accent": "#38BDF8", "bg": "#051014", "scenery": "SILK", "button": "CLASSIC_ORB", "direction": "AURORA_GLASS",
    },
    {
        "id": "solar_flare_amoled",
        "title": {"ru": "Солнечная Вспышка", "en": "Solar Flare AMOLED", "uk": "Сонячний Спалах", "zh": "耀斑黑金 AMOLED", "de": "Sonneneruption"},
        "subtitle": {"ru": "Чистый #000000 + янтарное сияние", "en": "Pure #000000 + amber glow", "uk": "Чистий #000000 + бурштин", "zh": "纯黑省电与琥珀光晕", "de": "Echtes #000000 + Bernstein"},
        "mode": "AMOLED", "primary": "#FF9F1C", "accent": "#FF4D6D", "bg": "#000000", "scenery": "GLOW", "button": "ROUND_BUTTON", "direction": "AURORA_GLASS",
    },
    {
        "id": "synthwave_1984",
        "title": {"ru": "Синтвейв 1984", "en": "Synthwave 1984", "uk": "Синтвейв 1984", "zh": "蒸汽波 1984", "de": "Synthwave 1984"},
        "subtitle": {"ru": "Живой ретро-меш 80-х", "en": "Retro 80s living mesh", "uk": "Живий ретро-меш 80-х", "zh": "80年代复古网格", "de": "Retro-80er Mesh"},
        "mode": "DARK", "primary": "#E879F9", "accent": "#22D3EE", "bg": "#110720", "scenery": "MESH", "button": "SQUIRCLE", "direction": "AURORA_GLASS",
    },
    {
        "id": "emerald_matrix",
        "title": {"ru": "Изумрудная Матрица", "en": "Emerald Matrix", "uk": "Смарагдова Матриця", "zh": "翡翠黑客帝国", "de": "Smaragd-Matrix"},
        "subtitle": {"ru": "AMOLED + цифровой дождь", "en": "AMOLED + digital rain", "uk": "AMOLED + цифровий дощ", "zh": "纯黑数字雨", "de": "AMOLED + Digitalregen"},
        "mode": "AMOLED", "primary": "#00FF87", "accent": "#10B981", "bg": "#000000", "scenery": "MATRIX", "button": "SQUIRCLE", "direction": "CLEAN_MONO",
    },
    {
        "id": "deep_ocean_abyss",
        "title": {"ru": "Океанская Бездна", "en": "Deep Ocean Abyss", "uk": "Океанська Безодня", "zh": "深海幽蓝", "de": "Tiefsee-Abgrund"},
        "subtitle": {"ru": "Биолюминесцентные глубины", "en": "Bioluminescent depths", "uk": "Біолюмінесцентні глибини", "zh": "深海微光流波", "de": "Biolumineszente Tiefe"},
        "mode": "DARK", "primary": "#38BDF8", "accent": "#818CF8", "bg": "#040D1A", "scenery": "SILK", "button": "CLASSIC_ORB", "direction": "AURORA_GLASS",
    },
    {
        "id": "velvet_rose_gold",
        "title": {"ru": "Розовое Золото", "en": "Velvet Rose Gold", "uk": "Рожеве Золото", "zh": "丝绒玫瑰金", "de": "Samt-Roségold"},
        "subtitle": {"ru": "Тёплый премиум-градиент", "en": "Warm luxury gradient", "uk": "Теплий преміум-градієнт", "zh": "温润轻奢渐变", "de": "Warmer Luxus-Verlauf"},
        "mode": "DARK", "primary": "#F59E0B", "accent": "#FB7185", "bg": "#140D10", "scenery": "GRADIENT", "button": "ROUND_BUTTON", "direction": "SOFT_MATERIAL",
    },
    {
        "id": "arctic_frosted",
        "title": {"ru": "Арктический Лёд", "en": "Arctic Frosted", "uk": "Арктичний Лід", "zh": "极地冰霜", "de": "Arktis-Frost"},
        "subtitle": {"ru": "Светлая тема со снегопадом", "en": "Crisp light mode with snow", "uk": "Світла тема зі снігопадом", "zh": "清透浅色雪花", "de": "Helles Design mit Schnee"},
        "mode": "LIGHT", "primary": "#0284C7", "accent": "#6366F1", "bg": "#F3F7FC", "scenery": "SNOW", "button": "SQUIRCLE", "direction": "SOFT_MATERIAL",
    },
    {
        "id": "cosmic_nebula_pro",
        "title": {"ru": "Туманность Ориона", "en": "Orion Nebula", "uk": "Туманність Оріона", "zh": "猎户座星云", "de": "Orion-Nebel"},
        "subtitle": {"ru": "Глубокий космос и метеоры", "en": "Deep space & meteors", "uk": "Глибокий космос і метеори", "zh": "深空流星星海", "de": "Tiefraum & Meteore"},
        "mode": "AMOLED", "primary": "#818CF8", "accent": "#F472B6", "bg": "#000000", "scenery": "SPACE", "button": "CLASSIC_ORB", "direction": "AURORA_GLASS",
    },
]


def sha256_file(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def build():
    BUTTONS_DIR.mkdir(parents=True, exist_ok=True)
    THEMES_DIR.mkdir(parents=True, exist_ok=True)

    button_entries = []
    for spec in BUTTON_SPECS:
        zip_path = BUTTONS_DIR / f"{spec['id']}.zip"
        with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
            for mode in ("off", "connecting", "on"):
                lottie = build_character_lottie(spec, mode)
                payload = json.dumps(lottie, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
                # Validate against StickerFormat constraints
                assert len(payload) <= 1024 * 1024
                assert 1 <= len(lottie["layers"]) <= 160
                zf.writestr(f"{mode}.json", payload)
        button_entries.append({
            "id": spec["id"],
            "title": spec["title"],
            "subtitle": spec["subtitle"],
            "category": "character",
            "badge": spec["badge"],
            "accentHex": spec["accent"],
            "downloadPath": f"buttons/{spec['id']}.zip",
            "sizeBytes": zip_path.stat().st_size,
            "sha256": sha256_file(zip_path),
        })

    theme_entries = []
    for t in CLOUD_THEMES:
        theme_path = THEMES_DIR / f"{t['id']}.json"
        exchange = {
            "schema": 1,
            "name": t["title"]["en"],
            "mode": t["mode"],
            "primary": t["primary"],
            "accent": t["accent"],
            "scenery": t["scenery"],
            "button": t["button"],
            "direction": t["direction"],
            "dim": 0.3,
            "blur": 0,
        }
        payload = json.dumps(exchange, indent=2, ensure_ascii=False) + "\n"
        theme_path.write_bytes(payload.encode("utf-8"))
        assert len(payload.encode("utf-8")) <= 8192
        theme_entries.append({
            "id": t["id"],
            "title": t["title"],
            "subtitle": t["subtitle"],
            "mode": t["mode"],
            "primaryHex": t["primary"],
            "accentHex": t["accent"],
            "backgroundHex": t["bg"],
            "scenery": t["scenery"],
            "direction": t["direction"],
            "downloadPath": f"themes/{t['id']}.json",
            "sizeBytes": theme_path.stat().st_size,
            "sha256": sha256_file(theme_path),
        })

    manifest = {
        "schemaVersion": 1,
        "updatedAt": "2026-12-26",
        "buttons": button_entries,
        "themes": theme_entries,
    }
    manifest_path = CATALOG_DIR / "index.json"
    manifest_path.write_bytes((json.dumps(manifest, indent=2, ensure_ascii=False) + "\n").encode("utf-8"))
    print(f"Built {len(button_entries)} animated button packs and {len(theme_entries)} cloud themes -> {manifest_path}")
    for b in button_entries:
        print(f"  [BTN] {b['id']:16s} {b['sizeBytes']:6d} B  sha256={b['sha256'][:12]}...")
    for t in theme_entries:
        print(f"  [THM] {t['id']:18s} {t['sizeBytes']:6d} B  sha256={t['sha256'][:12]}...")


if __name__ == "__main__":
    build()
