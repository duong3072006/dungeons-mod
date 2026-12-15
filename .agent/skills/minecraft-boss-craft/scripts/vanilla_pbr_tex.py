#!/usr/bin/env python3
"""
Chronicle Keeps — No-Shader Minecraft Vanilla HD Texture Engine & GeckoLib Kinematics Library

Enforces:
  - True HSV Hue Shifting (cool shadows, warm highlights — never muddy linear greyscale)
  - Structured 2x2 mineral grain (ZERO random 1px TV-static speckle noise)
  - Monolithic stacking (exposed_top / exposed_bot flags prevent fake horizontal barcode stripes)
  - Deep Baked AO + crisp 1px top-edge bevel on exposed ridges
  - Layered Contrast Emissive (dark facet troughs dimmed to preserve 3D depth in pitch darkness)
  - Zero-Overlap 2D AtlasPacker (with 1px gutter padding)
  - Exact GeckoLib 4.9.6 ZYX rotation & X-axis mirror solver for dual-hand weapons
"""

import colorsys
import copy
import math
import numpy as np
from PIL import Image


TRANSP = (0, 0, 0, 0)


# =============================================================================
# COLOR MATH: HEX + TRUE HUE SHIFTING RAMP BUILDER
# =============================================================================
def hex_rgba(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def hue_shift_color(rgba, value_delta, cool_hue=0.68, warm_hue=0.11, hue_pull=0.14, sat_boost=0.08):
    """
    Shift color brightness with authentic pixel-art Hue Shifting:
      - Negative value_delta (shadow): shifts hue slightly toward cool_hue (deep indigo/blue) & increases saturation.
      - Positive value_delta (highlight): shifts hue slightly toward warm_hue (cream/gold) & trims harsh saturation.
    """
    r, g, b, a = rgba
    h, s, v = colorsys.rgb_to_hsv(r / 255.0, g / 255.0, b / 255.0)
    nv = max(0.06, min(1.0, v + value_delta))

    target_h = cool_hue if value_delta < 0 else warm_hue
    # Shortest circular arc between h and target_h
    dh = ((target_h - h + 0.5) % 1.0) - 0.5
    strength = min(1.0, abs(value_delta) * 2.5) * hue_pull
    nh = (h + dh * strength) % 1.0

    if value_delta < 0:
        ns = min(1.0, s + sat_boost * abs(value_delta) * 2.0)
    else:
        ns = max(0.0, s - sat_boost * abs(value_delta) * 1.4)

    nr, ng, nb = colorsys.hsv_to_rgb(nh, ns, nv)
    return (int(round(nr * 255)), int(round(ng * 255)), int(round(nb * 255)), a)


def build_hue_ramp(base_hex, steps=6, v_span=0.52, cool_hue=0.68, warm_hue=0.12):
    """Build a N-stop hue-shifted pixel-art ramp from darkest shadow [0] to brightest bevel [steps-1]."""
    base = hex_rgba(base_hex)
    ramp = []
    for i in range(steps):
        f = (i / max(1, steps - 1)) - 0.5  # -0.5 .. +0.5
        ramp.append(hue_shift_color(base, f * v_span, cool_hue=cool_hue, warm_hue=warm_hue))
    return tuple(ramp)


# =============================================================================
# DETERMINISTIC HASH & STRUCTURED 2x2 MINERAL GRAIN (ZERO 1px STATIC NOISE!)
# =============================================================================
def h2(ix, iy, seed):
    n = (ix * 374761393 + iy * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def cluster_2x2(x, y, seed):
    """Structured diagonal 2x2 pixel cluster — authentic Minecraft rock grain, zero confetti static."""
    gx = (x + (y // 2)) // 2
    gy = y // 2
    return h2(gx, gy, seed)


# =============================================================================
# CURATED VANILLA HD MATERIAL PALETTES
# =============================================================================
PAL_BASALT = (
    hex_rgba("#14121A"),  # 0: Crack / deep crevice
    hex_rgba("#211E2B"),  # 1: Baked AO
    hex_rgba("#2D2938"),  # 2: Dark smooth_basalt
    hex_rgba("#3C374A"),  # 3: Mid smooth_basalt
    hex_rgba("#4F4961"),  # 4: Lit volcanic plate
    hex_rgba("#69627D"),  # 5: Crisp 1px exposed top bevel
)

PAL_CALCITE = (
    hex_rgba("#A69D88"),  # 0: Mineral vein / bottom AO
    hex_rgba("#C2B9A3"),  # 1: Shaded ivory
    hex_rgba("#D9D1BC"),  # 2: Main warm calcite body
    hex_rgba("#EDE6D3"),  # 3: Lit ivory
    hex_rgba("#FAF5E6"),  # 4: Sunlit top edge
)

PAL_LIMESTONE = (
    hex_rgba("#383C36"),  # 0: Cool temple mortar (never pitch black!)
    hex_rgba("#484C45"),  # 1: Deep shaded stone
    hex_rgba("#5A5E56"),  # 2: Shaded brick
    hex_rgba("#6D7168"),  # 3: Mid temple limestone
    hex_rgba("#80847A"),  # 4: Lit brick
    hex_rgba("#92968C"),  # 5: Sunlit bevel
)

PAL_AMETHYST = (
    hex_rgba("#3B0A6B"),  # 0: Deep violet facet trough
    hex_rgba("#6A1BB3"),  # 1: Dark royal purple facet
    hex_rgba("#9D34ED"),  # 2: Vivid amethyst body
    hex_rgba("#D36BFF"),  # 3: Bright magenta-violet plane
    hex_rgba("#F5B5FF"),  # 4: Pale lavender highlight
    hex_rgba("#FFFFFF"),  # 5: Razor 1px 45° crest
)

PAL_EMERALD = (
    hex_rgba("#065E32"),  # 0: Carved emerald bezel
    hex_rgba("#0B8F4C"),  # 1: Deep emerald facet
    hex_rgba("#14CC6B"),  # 2: Vivid emerald body
    hex_rgba("#3CE88F"),  # 3: Bright facet
    hex_rgba("#80FFBE"),  # 4: Pale mint highlight
    hex_rgba("#E6FFF5"),  # 5: Crisp corner specular
)

PAL_GOLD = (
    hex_rgba("#59330E"),  # 0: Warm bronze crevice
    hex_rgba("#8C5614"),  # 1: Shaded antique gold
    hex_rgba("#C4871D"),  # 2: Rich gold body
    hex_rgba("#E6B32E"),  # 3: Bright hammered gold
    hex_rgba("#FAE066"),  # 4: Specular sheen
    hex_rgba("#FFF7CC"),  # 5: Razor edge glint
)

PAL_STEEL = (
    hex_rgba("#242A36"),  # 0: Cool blued crevice
    hex_rgba("#3B4454"),  # 1: Shaded forged steel
    hex_rgba("#5C687A"),  # 2: Mid steel body
    hex_rgba("#8391A6"),  # 3: Lit steel plane
    hex_rgba("#B4C2D4"),  # 4: Anisotropic highlight
    hex_rgba("#E6EFFA"),  # 5: Razor honed cutting edge
)

PAL_MOSS = (
    hex_rgba("#2A401A"),  # 0: Deep vine shadow
    hex_rgba("#3A5422"),  # 1: Dark jungle moss
    hex_rgba("#50702D"),  # 2: Mid moss body
    hex_rgba("#688A3C"),  # 3: Sunlit moss highlight
)

# Curated Indexed Dragon / Creature Pixel-Art Palettes (Sharp Hue Shifting, Anti-Plastic, Anti-Checkerboard)
PAL_AZURE_SCALE = (
    hex_rgba("#0F2157"),  # 0: Thin 1px deep royal-navy U-rim shadow (zero pitch-black checkerboard!)
    hex_rgba("#18378A"),  # 1: Rich indigo-blue scale contour
    hex_rgba("#2451BD"),  # 2: Silky royal-azure main scale body
    hex_rgba("#3672E6"),  # 3: Bright cerulean scale upper sheen
    hex_rgba("#4B8BFF"),  # 4: Crisp 1px top catch-light crest
)

PAL_IMPERIAL_GOLD = (
    hex_rgba("#A66B12"),  # 0: Warm antique-gold 1px Baked AO groove (zero muddy brown!)
    hex_rgba("#C98A1A"),  # 1: Curved metallic gold flank
    hex_rgba("#E2B032"),  # 2: Rich sunlit royal gold
    hex_rgba("#F2C94C"),  # 3: Gleaming bright imperial gold belly plate
    hex_rgba("#FCE27E"),  # 4: Specular gold highlight
    hex_rgba("#FFF3A1"),  # 5: Crisp 1px top catch-light glint
)

PAL_MARBLE = (
    hex_rgba("#526887"),  # 0: Deep cool slate-blue Baked AO
    hex_rgba("#829AB8"),  # 1: Shaded cool marble contour
    hex_rgba("#C2D4E8"),  # 2: Clean mid white-marble body
    hex_rgba("#E6EFF8"),  # 3: Lit ivory-white marble highlight
    hex_rgba("#FAFCFF"),  # 4: Crisp 1px sunlit white-marble crest
)

PAL_CYAN_CRYSTAL = (
    hex_rgba("#1259B8"),  # 0: Deep cobalt-azure crystal trough
    hex_rgba("#1FA8F0"),  # 1: Vivid sky-azure facet
    hex_rgba("#66F4FF"),  # 2: Luminous electric cyan core
    hex_rgba("#B8FFFF"),  # 3: Bright ice-cyan highlight
    hex_rgba("#E8FFFF"),  # 4: Near-white plasma gleam
    hex_rgba("#FFFFFF"),  # 5: Razor 1px specular crest
)

# Legacy alias palettes (preserved for backwards compatibility)
PAL_DRAGON_MARBLE_5 = PAL_MARBLE
PAL_DRAGON_GOLD_BELLY_5 = (
    hex_rgba("#6B3B10"),
    hex_rgba("#9E6218"),
    hex_rgba("#D69B2B"),
    hex_rgba("#F5CA4B"),
    hex_rgba("#FFF4B8"),
)
PAL_DRAGON_CLOUD_CORE_5 = PAL_CYAN_CRYSTAL[:5]


def make_layered_emissive_palette(crystal_pal, alphas=(135, 175, 215, 240, 252, 255)):
    """Keep dark crystal troughs dimmer (~45-55% alpha) so glowing crystals stay 3D faceted in darkness."""
    return tuple((c[0], c[1], c[2], a) for c, a in zip(crystal_pal, alphas))


# =============================================================================
# ZERO-OVERLAP 2D ATLAS PACKER (SUPPORTS PER-FACE UV + 1PX GUTTER)
# =============================================================================
class AtlasPacker:
    def __init__(self, w=256, h=256):
        self.w = int(w)
        self.h = int(h)
        self.main = Image.new("RGBA", (self.w, self.h), TRANSP)
        self.emis = Image.new("RGBA", (self.w, self.h), TRANSP)
        self.occ = np.zeros((self.h, self.w), dtype=np.uint8)

    def occupancy_pct(self):
        return 100.0 * float(self.occ.sum()) / float(self.w * self.h)

    def alloc(self, rw, rh):
        rw = max(2, int(math.ceil(rw)))
        rh = max(2, int(math.ceil(rh)))
        for pad in (1, 0):
            pw, ph = rw + pad, rh + pad
            for y in range(0, self.h - ph + 1):
                if self.occ[y:y + ph, :].all():
                    continue
                for x in range(0, self.w - pw + 1):
                    if not self.occ[y:y + ph, x:x + pw].any():
                        self.occ[y:y + ph, x:x + pw] = 1
                        return (x, y, rw, rh)
        raise RuntimeError(f"Atlas {self.w}x{self.h} full while allocating {rw}x{rh} (occ={self.occupancy_pct():.1f}%)")

    def paint(self, rect, fn, efn=None):
        x, y, rw, rh = rect
        sub = Image.new("RGBA", (rw, rh), TRANSP)
        ret = fn(sub, rw, rh)
        if isinstance(ret, Image.Image):
            sub = ret.convert("RGBA")
            if sub.size != (rw, rh):
                sub = sub.resize((rw, rh), Image.NEAREST)
        self.main.paste(sub, (x, y))
        if efn is not None:
            esub = Image.new("RGBA", (rw, rh), TRANSP)
            eret = efn(esub, rw, rh)
            if isinstance(eret, Image.Image):
                esub = eret.convert("RGBA")
                if esub.size != (rw, rh):
                    esub = esub.resize((rw, rh), Image.NEAREST)
            self.emis.paste(esub, (x, y))
        return rect

    def make_cube(self, origin, size, painters, pivot=None, rotation=None, inflate=0.0, px_scale=1.5):
        sx, sy, sz = size
        dims = {
            "north": (max(2, int(round(sx * px_scale))), max(2, int(round(sy * px_scale)))),
            "south": (max(2, int(round(sx * px_scale))), max(2, int(round(sy * px_scale)))),
            "east":  (max(2, int(round(sz * px_scale))), max(2, int(round(sy * px_scale)))),
            "west":  (max(2, int(round(sz * px_scale))), max(2, int(round(sy * px_scale)))),
            "up":    (max(2, int(round(sx * px_scale))), max(2, int(round(sz * px_scale)))),
            "down":  (max(2, int(round(sx * px_scale))), max(2, int(round(sz * px_scale)))),
        }
        uv_dict = {}
        for fn in ("north", "east", "south", "west", "up", "down"):
            if fn not in painters or painters[fn] is None:
                continue
            spec = painters[fn]
            pfn, efn = spec if isinstance(spec, tuple) else (spec, None)
            rect = self.alloc(*dims[fn])
            self.paint(rect, pfn, efn)
            uv_dict[fn] = {"uv": [rect[0], rect[1]], "uv_size": [rect[2], rect[3]]}
        cube = {
            "origin": [round(float(o), 3) for o in origin],
            "size":   [round(float(s), 3) for s in size],
            "uv":     uv_dict,
        }
        if pivot is not None:
            cube["pivot"] = [round(float(p), 3) for p in pivot]
        if rotation is not None:
            cube["rotation"] = [round(float(r), 3) for r in rotation]
        if inflate != 0.0:
            cube["inflate"] = round(float(inflate), 3)
        return cube


def all_faces(fn, efn=None):
    return {f: (fn, efn) for f in ("north", "south", "east", "west", "up", "down")}


def face_aware(factory_fn):
    """Build per-face painter map where factory_fn(face_name) -> (albedo_fn, emis_fn_or_None)."""
    return {f: factory_fn(f) for f in ("north", "south", "east", "west", "up", "down")}


# =============================================================================
# 6 ANTI-PLASTIC VANILLA HD MATERIAL PAINTERS
# =============================================================================
def paint_volcanic_basalt(img, w, h, seed=11, pal=PAL_BASALT, face="north", exposed_top=False, exposed_bot=False, cuff_px=0, cuff_pal=PAL_AMETHYST, dark_cavity=False):
    """
    Voronoi fractured Minecraft smooth_basalt / deepslate_tiles with 2x2 diagonal mineral grain.
    Zero flat cartoon boxes, zero fake horizontal stripes on stacked vertical armor plates.
    """
    px = img.load()
    if dark_cavity:
        for y in range(h):
            for x in range(w):
                px[x, y] = pal[0] if (y == 0 or y == h - 1) else pal[1]
        return

    cell = 5.2 if (w >= 8 or h >= 8) else 3.8
    gx_n = max(1, int(math.ceil(w / cell)) + 2)
    gy_n = max(1, int(math.ceil(h / cell)) + 2)
    pts = []
    for cy in range(-1, gy_n):
        for cx in range(-1, gx_n):
            pts.append((
                (cx + 0.20 + 0.60 * h2(cx, cy, seed)) * cell,
                (cy + 0.20 + 0.60 * h2(cx, cy, seed + 31)) * cell,
                h2(cx, cy, seed + 67),
            ))

    is_up = (face == "up")
    is_dn = (face == "down")

    for y in range(h):
        vf = y / max(1.0, float(h - 1))
        for x in range(w):
            if cuff_px > 0 and not is_up and not is_dn and y >= h - cuff_px:
                px[x, y] = cuff_pal[0] if y == h - cuff_px else (cuff_pal[4] if x % 3 == 0 else cuff_pal[2])
                continue

            d1, d2, t1 = 1e9, 1e9, 0.5
            for px_c, py_c, tn in pts:
                d = math.hypot(x - px_c, (y - py_c) * 1.12)
                if d < d1:
                    d2 = d1; d1 = d; t1 = tn
                elif d < d2:
                    d2 = d
            seam = d2 - d1
            grain = cluster_2x2(x, y, seed + 101)

            if is_up:
                ao = 0.24
            elif is_dn:
                ao = -0.26
            else:
                ao = (0.14 * (1.0 - vf)) - (0.24 if (exposed_bot and vf > 0.78) else (0.08 if vf > 0.72 else 0.0))

            v = t1 * 0.44 + grain * 0.36 + ao
            if is_up and (x == 0 or y == 0) and w >= 3 and h >= 3:
                px[x, y] = pal[5] if grain > 0.32 else pal[4]
            elif not is_up and not is_dn and exposed_top and y == 0 and h >= 4:
                px[x, y] = pal[5] if grain > 0.52 else pal[4]
            elif not is_up and not is_dn and exposed_bot and y >= h - 1 and h >= 4:
                px[x, y] = pal[0]
            elif w >= 5 and h >= 5 and seam < 0.54:
                px[x, y] = pal[0] if v < 0.58 else pal[1]
            elif w >= 6 and h >= 6 and 0.54 <= seam < 1.05 and (is_up or vf < 0.60) and grain > 0.46:
                px[x, y] = pal[4]
            elif v < 0.20:
                px[x, y] = pal[1]
            elif v < 0.44:
                px[x, y] = pal[2]
            elif v < 0.72:
                px[x, y] = pal[3]
            else:
                px[x, y] = pal[4]


def paint_ashlar_masonry(img, w, h, seed=17, pal=PAL_LIMESTONE, brick_w=6, brick_h=4, moss_top=0.0, moss_pal=PAL_MOSS, inner_wall=False):
    """
    Staggered stonebrick / temple limestone masonry with baked mortar seams & optional clustered moss.
    inner_wall=True paints shaded interior masonry (guaranteed non-black, zero cuff black-box defect!).
    """
    px = img.load()
    for y in range(h):
        row = y // brick_h
        in_r = y % brick_h
        off = (brick_w // 2) if (row % 2 == 1) else 0
        for x in range(w):
            col_i = (x + off) // brick_w
            in_c = (x + off) % brick_w
            is_seam = ((in_r == brick_h - 1 and h >= 5) or (in_c == brick_w - 1 and w >= 6))
            if inner_wall:
                g = cluster_2x2(x, y, seed + 5)
                px[x, y] = pal[0] if is_seam else (pal[2] if g > 0.55 else pal[1])
                continue

            if is_seam:
                px[x, y] = pal[0]
            else:
                bt = h2(col_i, row, seed)
                idx = 2 if bt < 0.28 else (3 if bt < 0.72 else 4)
                if in_r == 0 and h >= 4:
                    idx = min(5, idx + 1)
                elif in_r == brick_h - 2 and h >= 5:
                    idx = max(1, idx - 1)
                if cluster_2x2(x, y, seed + 41) < 0.14:
                    idx = max(1, idx - 1)
                if x == w - 1 or y == h - 1:
                    idx = max(1, idx - 1)
                px[x, y] = pal[idx]

    if moss_top > 0.01 and not inner_wall and h >= 3 and w >= 3:
        max_drop = max(1, int(round(h * moss_top)))
        for x in range(w):
            drop = int(round((0.5 + 0.5 * math.sin(x * 0.85 + seed * 1.3)) * max_drop))
            if (x + seed) % 4 == 0:
                drop = max(0, drop - 1)
            for y in range(min(h, drop)):
                px[x, y] = moss_pal[3] if y == 0 else (moss_pal[2] if y < drop - 1 else moss_pal[1])


def paint_calcite_strata(img, w, h, seed=31, pal=PAL_CALCITE):
    """Warm stratified Minecraft calcite.png ivory geode crust with 35° mineral veins."""
    px = img.load()
    for y in range(h):
        vf = y / max(1.0, float(h - 1))
        for x in range(w):
            diag = (x + y * 2 + seed) % 7
            g = cluster_2x2(x, y, seed + 43)
            if y == 0 and h >= 2:
                px[x, y] = pal[4]
            elif y == h - 1 and h >= 3:
                px[x, y] = pal[0]
            elif diag == 0 and g < 0.68:
                px[x, y] = pal[0] if vf > 0.45 else pal[1]
            elif diag == 1 and vf < 0.65:
                px[x, y] = pal[4] if g > 0.55 else pal[3]
            else:
                v = g * 0.62 + 0.32 * (1.0 - vf)
                px[x, y] = pal[1] if v < 0.28 else (pal[2] if v < 0.62 else pal[3])


def paint_faceted_crystal(img, w, h, seed=61, pal=PAL_AMETHYST, emis=False, is_visor=False):
    """
    6-stop 45° interlocking diamond & triangular crystal mosaic (minecraft:amethyst_block.png feel).
    When emis=True, applies layered alpha dimming on troughs so 3D facets stay crisp in darkness!
    """
    px = img.load()
    active_pal = make_layered_emissive_palette(pal) if emis else pal

    if is_visor:
        cx, cy = (w - 1) * 0.5, (h - 1) * 0.5
        for y in range(h):
            for x in range(w):
                dx = abs(x - cx) / max(0.5, w * 0.5)
                dy = abs(y - cy) / max(0.5, h * 0.5)
                d = max(dx, dy * 0.72)
                px[x, y] = active_pal[5] if d < 0.46 else (active_pal[4] if d < 0.78 else active_pal[3])
        return

    cell = 4.2 if (w >= 6 or h >= 6) else 2.6
    cx0, cy0 = (w - 1) * 0.5, (h - 1) * 0.5

    for y in range(h):
        ny = (y - cy0) / max(1.0, h * 0.5)
        for x in range(w):
            nx = (x - cx0) / max(1.0, w * 0.5)
            u = (x + y) / cell
            v = (x - y) / cell
            iu, iv = int(math.floor(u)), int(math.floor(v))
            fu, fv = u - iu, v - iv
            upper_tri = 1 if (fu + fv) < 1.0 else 0
            facet_rand = h2(iu * 2 + upper_tri, iv, seed)
            center_glow = max(0.0, 1.0 - math.hypot(nx * 0.85, ny * 0.75))
            on_cleavage = min(min(fu, 1.0 - fu), min(fv, 1.0 - fv)) < 0.13

            lit = facet_rand * 0.48 + center_glow * 0.36 + (0.13 if upper_tri else -0.11) - ny * 0.10
            if (x == 0 or x == w - 1) and w >= 6 and h >= 6:
                px[x, y] = active_pal[1] if lit > 0.45 else active_pal[0]
            elif on_cleavage and upper_tri and lit > 0.74 and (w >= 4 and h >= 4):
                px[x, y] = active_pal[5]
            elif on_cleavage and not upper_tri and lit < 0.42 and (w >= 5 and h >= 5):
                px[x, y] = active_pal[0]
            elif lit > 0.84:
                px[x, y] = active_pal[4]
            elif lit > 0.62:
                px[x, y] = active_pal[3]
            elif lit > 0.40:
                px[x, y] = active_pal[2]
            elif lit > 0.20:
                px[x, y] = active_pal[1]
            else:
                px[x, y] = active_pal[0]


def paint_forged_metal(img, w, h, seed=71, pal=PAL_STEEL, blade_edge="left", exposed_top=True):
    """
    Anisotropic 45° diagonal metallic sheen (for forged blades, crossguards, gold/steel trim).
    Zero flat grey rectangles; cool shadow troughs and warm specular cutting edge.
    """
    px = img.load()
    for y in range(h):
        vf = y / max(1.0, float(h - 1))
        for x in range(w):
            hf = x / max(1.0, float(w - 1))
            # Diagonal metallic luster band
            band = math.sin((x * 0.55 + y * 0.42 + seed) * 0.75) * 0.5 + 0.5
            grain = cluster_2x2(x, y, seed + 13)
            edge_boost = 0.0
            if blade_edge == "left" and x == 0 and w >= 3:
                edge_boost = 0.36
            elif blade_edge == "right" and x == w - 1 and w >= 3:
                edge_boost = 0.36
            elif blade_edge == "both" and (x == 0 or x == w - 1) and w >= 4:
                edge_boost = 0.32

            v = band * 0.48 + grain * 0.24 + (1.0 - vf) * 0.18 + edge_boost
            if exposed_top and y == 0 and h >= 4:
                px[x, y] = pal[5] if band > 0.45 else pal[4]
            elif y == h - 1 and h >= 4:
                px[x, y] = pal[0]
            elif v > 0.92:
                px[x, y] = pal[5]
            elif v > 0.72:
                px[x, y] = pal[4]
            elif v > 0.50:
                px[x, y] = pal[3]
            elif v > 0.30:
                px[x, y] = pal[2]
            elif v > 0.14:
                px[x, y] = pal[1]
            else:
                px[x, y] = pal[0]


def paint_vine_strap(img, w, h, pal=PAL_MOSS):
    """Tight surface-hugging organic vine wrap band."""
    px = img.load()
    for y in range(h):
        for x in range(w):
            if y == 0 and h >= 2:
                px[x, y] = pal[3] if (x % 3 != 0) else pal[2]
            elif y == h - 1 and h >= 3:
                px[x, y] = pal[0]
            else:
                px[x, y] = pal[2] if ((x + y) % 3 != 0) else pal[1]


def paint_leaf_cutout(img, w, h, pal=PAL_MOSS):
    """True alpha-cutout diamond leaf sprite (use only on thin cutout cards <= 0.15u!)."""
    px = img.load()
    cx, cy = (w - 1) * 0.5, (h - 1) * 0.5
    for y in range(h):
        for x in range(w):
            d = abs(x - cx) / max(1.0, w * 0.52) + abs(y - cy) / max(1.0, h * 0.52)
            if d <= 0.95:
                px[x, y] = pal[3] if (y < cy) else (pal[2] if d < 0.65 else pal[1])
            else:
                px[x, y] = TRANSP


# =============================================================================
# 3 DRAGON / CREATURE PIXEL-ART PAINTERS (5-STOP INDEXED, CATACLYSM / MOWZIE HD)
# ZERO stone brick grids, ZERO volcanic cracks, ZERO 1px noise, ZERO blur!
# =============================================================================
def _normalize_palette(pal, min_stops=5):
    """Convert any sequence of hex strings or RGB/RGBA tuples into a tuple of RGBA stops (preserving 5 or 6 stops)."""
    cols = []
    for c in pal:
        if isinstance(c, str):
            cols.append(hex_rgba(c))
        elif len(c) == 3:
            cols.append((int(c[0]), int(c[1]), int(c[2]), 255))
        else:
            cols.append((int(c[0]), int(c[1]), int(c[2]), int(c[3])))
    if len(cols) >= min_stops:
        return tuple(cols)
    if len(cols) < 2:
        raise ValueError("Indexed creature palette must provide at least 2 color stops (5-6 recommended).")
    out = []
    for i in range(min_stops):
        pos = i * (len(cols) - 1) / float(min_stops - 1)
        lo = int(math.floor(pos))
        hi = min(len(cols) - 1, lo + 1)
        f = pos - lo
        out.append(tuple(int(round(cols[lo][k] * (1.0 - f) + cols[hi][k] * f)) for k in range(4)))
    return tuple(out)


def _pal_pick(pal, norm_idx_0_to_4):
    """Map logical 5-tier shade index [0..4] cleanly onto a 5-stop or 6-stop palette without IndexError."""
    n = len(pal)
    if n == 5:
        return pal[norm_idx_0_to_4]
    # For 6-stop palettes (e.g. PAL_GOLD, PAL_CYAN_CRYSTAL): map 0->0, 1->1, 2->2/3, 3->4, 4->5
    tbl6 = (0, 1, 3, 4, 5)
    if n == 6:
        return pal[tbl6[norm_idx_0_to_4]]
    return pal[int(round(norm_idx_0_to_4 * (n - 1) / 4.0))]


def paint_dragon_scales(
    img,
    w,
    h,
    seed=19,
    pal=PAL_AZURE_SCALE,
    scale_w=6,
    scale_h=6,
    direction="down",
    ao_top=False,
    ao_bot=False,
    ao_left=False,
    ao_right=False,
):
    """
    Silky, smooth overlapping U-arc dragon scales (ZERO checkerboard squares, ZERO brick grids, 100% Nearest-Neighbor).
      - Uses exact morphological owner boundary detection (`owner(x,y) != owner(x,y+1)`) so the deep royal-navy
        lower U-shadow (`pal[0]`) is STRICTLY a razor-thin 1px curved arc under each overlapping scale!
      - Smooth royal-azure interior (`pal[2]`/`pal[3]`) fills ~75% of each scale with subtle directional dorsal
        sheen (`pal[4]` along upper crown ridge) — sleek, regal, zero noisy checkerboard contrast even at 3.2x scale!
    """
    w = max(1, int(w))
    h = max(1, int(h))
    p = _normalize_palette(pal, min_stops=5)
    d_norm = str(direction).lower()
    if d_norm not in ("down", "up", "left", "right"):
        raise ValueError(f"Unsupported dragon scale direction '{direction}'; expected down/up/left/right")

    cw, ch = (h, w) if d_norm in ("left", "right") else (w, h)
    canvas = Image.new("RGBA", (cw, ch), TRANSP)
    px = canvas.load()

    sw = max(4, int(round(scale_w)))
    sh = max(4, int(round(scale_h)))
    row_step = max(3, int(round(sh * 0.72)))
    eff_scale_h = row_step + max(2, int(round(sh * 0.42)))
    half_shift = max(1, sw // 2)
    rx = max(1.4, sw * 0.52)

    # Precompute exact foreground scale ownership & local normalized coordinates for every pixel
    owner = [[(0, 0)] * cw for _ in range(ch)]
    local_info = [[(0.0, 0.5, 0.0)] * cw for _ in range(ch)]  # (adx, ny, u_dist)

    def _query_owner(x, y):
        base_row = y // row_step
        for rr in (base_row - 1, base_row, base_row - 2):
            ox = half_shift if (rr & 1) else 0
            shifted_x = x + ox
            col = shifted_x // sw
            lx = shifted_x % sw
            ly = y - rr * row_step
            if ly < 0 or ly >= eff_scale_h:
                continue
            cx = (sw - 1) * 0.5
            dx_n = (lx - cx) / rx
            ny = (ly + 0.5) / float(eff_scale_h)
            if ny <= 0.32:
                u_dist = abs(dx_n) * 0.90
            else:
                ty = (ny - 0.32) / 0.68
                u_dist = math.hypot(dx_n, ty)
            if u_dist <= 1.02:
                return (rr, col), (abs(dx_n), ny, u_dist)
        rr = base_row
        ox = half_shift if (rr & 1) else 0
        col = (x + ox) // sw
        return (rr, col), (0.85, 0.15, 0.90)

    for y in range(ch):
        for x in range(cw):
            ow, info = _query_owner(x, y)
            owner[y][x] = ow
            local_info[y][x] = info

    for y in range(ch):
        vf = y / max(1.0, float(ch - 1))
        for x in range(cw):
            rr, col = owner[y][x]
            adx, ny, u_dist = local_info[y][x]
            s_tone = h2(col, rr, seed)

            # Exact 1px thin curved lower U-rim: pixel whose neighbor below belongs to a different scale!
            below_ow = owner[y + 1][x] if (y + 1 < ch) else _query_owner(x, y + 1)[0]
            is_lower_u_1px = (below_ow != (rr, col))
            # Exact 1px curved side-bottom corner rounding (only on bottom half of scale!)
            left_diff = (x > 0 and owner[y][x - 1] != (rr, col))
            right_diff = (x + 1 < cw and owner[y][x + 1] != (rr, col))
            is_side_lower = (ny >= 0.62) and (left_diff or right_diff)

            # Smooth upper highlight ridge (dorsal catch-light, stronger toward top of face vf < 0.45)
            above_ow = owner[y - 1][x] if (y > 0) else _query_owner(x, y - 1)[0]
            is_upper_lip = (above_ow != (rr, col))

            if is_lower_u_1px:
                # Thin 1px deep royal-navy shadow strictly hugging the curved bottom edge of each scale
                idx = 0
            elif is_side_lower:
                idx = 1
            elif is_upper_lip and adx < 0.62:
                # Subtle bright cerulean sheen along the exposed upper scale lip (stronger near dorsal spine!)
                idx = 4 if (vf < 0.42 and adx < 0.42) else 3
            elif ny <= 0.48 and adx < 0.56 and (vf < 0.55 or s_tone > 0.35):
                # Smooth lit upper-mid scale body
                idx = 3
            elif ny >= 0.72 and adx > 0.48:
                # Soft transitional inner bevel right above the 1px U-shadow
                idx = 1
            else:
                # Silky royal-azure main body (~65-75% of scale area -> zero checkerboard!)
                idx = 2 if (vf < 0.78 or s_tone > 0.25) else 1

            px[x, y] = _pal_pick(p, idx)

    if d_norm == "up":
        out = canvas.transpose(Image.ROTATE_180)
    elif d_norm == "left":
        out = canvas.transpose(Image.ROTATE_270)
    elif d_norm == "right":
        out = canvas.transpose(Image.ROTATE_90)
    else:
        out = canvas

    if ao_top or ao_bot or ao_left or ao_right:
        opx = out.load()
        c0, c1 = _pal_pick(p, 0), _pal_pick(p, 1)
        bright_set = {_pal_pick(p, 2), _pal_pick(p, 3), _pal_pick(p, 4)}
        for y in range(h):
            for x in range(w):
                dark_edge = (
                    (ao_top and y == 0 and h >= 3)
                    or (ao_bot and y == h - 1 and h >= 3)
                    or (ao_left and x == 0 and w >= 3)
                    or (ao_right and x == w - 1 and w >= 3)
                )
                soft_edge = (
                    (ao_top and y == 1 and h >= 5)
                    or (ao_bot and y == h - 2 and h >= 5)
                    or (ao_left and x == 1 and w >= 5)
                    or (ao_right and x == w - 2 and w >= 5)
                )
                if dark_edge:
                    opx[x, y] = c0
                elif soft_edge and opx[x, y] in bright_set:
                    opx[x, y] = c1

    if img is not None:
        img.paste(out, (0, 0))
        return img
    return out


def paint_segmented_belly(
    img,
    w,
    h,
    seed=23,
    pal=PAL_IMPERIAL_GOLD,
    seg_h=6,
    direction="down",
    curved_arch=True,
):
    """
    Gleaming Bright Imperial-Gold horizontal layered dragon belly armor plates (ventral scutes).
      - Uses luminous royal gold (#FFF3A1 -> #F2C94C -> #C98A1A, ZERO muddy dark brown!).
      - Top 1px of every segment: blazing #FFF3A1 catch-light bevel across the ridge.
      - Mid segment: bright gleaming metallic gold (#F2C94C / #E2B032) with soft curved gold flanks (#C98A1A).
      - Bottom 1px of every segment: crisp 1px warm antique-gold Baked AO groove (#A66B12).
    """
    w = max(1, int(w))
    h = max(1, int(h))
    p = _normalize_palette(pal, min_stops=5)
    d_norm = str(direction).lower()
    if d_norm not in ("down", "up", "left", "right"):
        raise ValueError(f"Unsupported belly direction '{direction}'; expected down/up/left/right")

    cw, ch = (h, w) if d_norm in ("left", "right") else (w, h)
    canvas = Image.new("RGBA", (cw, ch), TRANSP)
    px = canvas.load()

    rh = max(3, int(round(seg_h)))
    cx = (cw - 1) * 0.5
    hi_top = p[-1]
    hi_mid = p[-2]
    body_lit = p[-3] if len(p) >= 6 else p[3]
    body_mid = p[2]
    body_shade = p[1]
    seam_ao = p[0]

    for y in range(ch):
        for x in range(cw):
            dx_n = abs(x - cx) / max(1.0, cw * 0.5)
            arch = 1 if (curved_arch and cw >= 10 and dx_n > 0.78) else 0
            seg_y = y + arch
            seg_idx = seg_y // rh
            in_r = seg_y % rh
            seg_var = h2(seg_idx, 0, seed)

            if in_r == rh - 1:
                px[x, y] = seam_ao
            elif in_r == 0:
                # Crisp bright catch-light top rim across entire belly scute
                px[x, y] = hi_top if dx_n < 0.72 else hi_mid
            elif in_r == 1 and rh >= 5:
                # Secondary sunlit gold bevel
                px[x, y] = hi_mid if dx_n < 0.56 else body_lit
            elif rh >= 4 and in_r == rh - 2:
                # Soft gold lower bevel rolling cleanly into the 1px groove
                px[x, y] = body_shade if dx_n > 0.55 else body_mid
            else:
                # Luminous gleaming imperial gold plate body (brighter center, warm gold flanks)
                if dx_n < 0.48:
                    px[x, y] = body_lit if (seg_var > 0.20 or (x // 2) % 2 == 0) else hi_mid
                elif dx_n < 0.80:
                    px[x, y] = body_mid if dx_n > 0.68 else body_lit
                else:
                    px[x, y] = body_shade

    if d_norm == "up":
        out = canvas.transpose(Image.ROTATE_180)
    elif d_norm == "left":
        out = canvas.transpose(Image.ROTATE_270)
    elif d_norm == "right":
        out = canvas.transpose(Image.ROTATE_90)
    else:
        out = canvas

    if img is not None:
        img.paste(out, (0, 0))
        return img
    return out


def paint_cloud_or_feather_cutout(
    img,
    w,
    h,
    border_pal=PAL_IMPERIAL_GOLD,
    core_pal=PAL_CYAN_CRYSTAL,
    pattern="cloud",
    direction="right",
    emissive_core=False,
):
    """
    True Alpha-Cutout (`TRANSP` outside) Pixel-Art painter for sleek Eastern-Dragon swirling cloud scrolls
    (`pattern='cloud'`) or layered dragon feathers (`pattern='feather'`).
      - Crisp 1px gleaming gold silhouette rim (`border_pal`) + internal spiral curl accent.
      - Sharp 3-tier layered shading inside (`#1FA8F0` sky-azure -> `#66F4FF` electric cyan -> `#E8FFFF` white-cyan
        inner scroll crest; ZERO flat foam-like blobs!).
    """
    w = max(4, int(w))
    h = max(4, int(h))
    bpal = _normalize_palette(border_pal, min_stops=5)
    cpal = _normalize_palette(core_pal, min_stops=5)
    p_norm = str(pattern).lower()
    d_norm = str(direction).lower()
    if p_norm not in ("cloud", "feather"):
        raise ValueError(f"Unsupported cutout pattern '{pattern}'; expected 'cloud' or 'feather'")
    if d_norm not in ("right", "left", "up", "down"):
        raise ValueError(f"Unsupported cutout direction '{direction}'; expected right/left/up/down")

    cw, ch = (h, w) if d_norm in ("up", "down") else (w, h)
    mask = [[False] * cw for _ in range(ch)]
    swirl_val = [[0.0] * cw for _ in range(ch)]
    spiral_line = [[False] * cw for _ in range(ch)]

    if p_norm == "cloud":
        # Sleek S-curved Imperial Eastern Cloud Scroll (narrow sweeping root -> rising curled hook -> slender wisps!)
        for y in range(ch):
            vn = (y + 0.5) / float(ch)
            for x in range(cw):
                un = (x + 0.5) / float(cw)
                if (y == 0 or y == ch - 1) and ch >= 6:
                    continue
                if x == cw - 1 and cw >= 6:
                    continue
                # Sweeping S-spine curve: y_spine(u) rises gracefully from 0.66 at root to 0.34 near tip
                spine_v = 0.66 - 0.34 * (un ** 0.85) + 0.08 * math.sin(un * math.pi * 2.2)
                # Sleek tapered ribbon half-thickness (thicker at two scroll knots, slim waist in between!)
                ribbon_r = 0.16 * (1.0 - 0.55 * un) + 0.05 * math.cos((un - 0.35) * math.pi * 3.0)
                d_ribbon = abs(vn - spine_v) / max(0.06, ribbon_r)

                # Two crisp Eastern cloud spiral curls: main front spiral (0.34, 0.44) & trailing upper curl (0.76, 0.34)
                d_curl1 = math.hypot((un - 0.34) / 0.19, (vn - 0.44) / 0.25)
                d_curl2 = math.hypot((un - 0.74) / 0.16, (vn - 0.34) / 0.21)
                # Lower wispy tail hook curling backward
                d_tail = math.hypot((un - 0.58) / 0.17, (vn - 0.66) / 0.13)

                min_d = min(d_ribbon, d_curl1, d_curl2, d_tail)
                # Crisp carved C-notches between scrolls so silhouette reads as graceful filigree cloud, NOT sponge!
                notch_a = math.hypot((un - 0.54) / 0.08, (vn - 0.24) / 0.11) < 1.0
                notch_b = math.hypot((un - 0.78) / 0.08, (vn - 0.52) / 0.10) < 1.0
                notch_c = math.hypot((un - 0.24) / 0.07, (vn - 0.78) / 0.10) < 1.0
                if min_d <= 1.0 and not (notch_a or notch_b or notch_c):
                    mask[y][x] = True
                    swirl_val[y][x] = max(0.0, 1.0 - min_d)
                    # Crisp golden/sky spiral vortex hook etched inside the primary scroll knot!
                    ang1 = math.atan2(vn - 0.44, (un - 0.34) * 1.2)
                    if cw >= 12 and ch >= 10 and 0.34 <= d_curl1 <= 0.58 and (ang1 > -0.4 and ang1 < 2.2):
                        spiral_line[y][x] = True
                    ang2 = math.atan2(vn - 0.34, (un - 0.74) * 1.2)
                    if cw >= 14 and ch >= 10 and 0.32 <= d_curl2 <= 0.56 and (ang2 > -1.0 and ang2 < 1.8):
                        spiral_line[y][x] = True
    else:
        for y in range(ch):
            vn = ((y + 0.5) / float(ch) - 0.5) * 2.0
            for x in range(cw):
                un = (x + 0.5) / float(cw)
                if un < 0.14:
                    half_w = 0.40 + (un / 0.14) * 0.46
                else:
                    t = (un - 0.14) / 0.86
                    half_w = 0.86 * (1.0 - (t ** 1.45))
                if cw >= 14 and ch >= 8:
                    for notch_u in (0.48, 0.74):
                        du = abs(un - notch_u)
                        if du < 0.035 and abs(vn) > half_w * 0.72:
                            half_w *= 0.80
                if abs(vn) <= max(0.08, half_w) and (un < 0.98 or abs(vn) < 0.16):
                    mask[y][x] = True
                    swirl_val[y][x] = max(0.0, 1.0 - abs(vn) / max(0.15, half_w))

    cleaned = [[mask[y][x] for x in range(cw)] for y in range(ch)]
    for y in range(ch):
        for x in range(cw):
            if not mask[y][x]:
                continue
            nbrs = 0
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < cw and 0 <= ny < ch and mask[ny][nx]:
                    nbrs += 1
            if nbrs < 2 and cw >= 6 and ch >= 6:
                cleaned[y][x] = False
    mask = cleaned

    canvas = Image.new("RGBA", (cw, ch), TRANSP)
    px = canvas.load()
    cy_mid = (ch - 1) * 0.5

    for y in range(ch):
        vn = (y + 0.5) / float(ch)
        for x in range(cw):
            if not mask[y][x]:
                px[x, y] = TRANSP
                continue

            un = (x + 0.5) / float(cw)
            is_border = False
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if nx < 0 or nx >= cw or ny < 0 or ny >= ch or not mask[ny][nx]:
                    is_border = True
                    break

            is_rachis = (p_norm == "feather") and (abs(y - cy_mid) < 0.72) and (un < 0.86)

            if is_border or (is_rachis and un < 0.35):
                if emissive_core:
                    px[x, y] = TRANSP
                else:
                    b_lit = (1.0 - vn) * 0.65 + un * 0.25 + (0.12 if ((x + y) % 3 == 0) else 0.0)
                    b_idx = 4 if b_lit > 0.72 else (3 if b_lit > 0.48 else (2 if b_lit > 0.28 else 1))
                    px[x, y] = _pal_pick(bpal, b_idx)
                continue

            if p_norm == "cloud":
                # Crisp 3-tier shading: sky-blue outer shadow (cpal[1]) -> electric cyan mid (cpal[2])
                # -> luminous white-cyan inner crest (cpal[4]), with delicate gold/deep-azure inner spiral hook!
                if spiral_line[y][x]:
                    if emissive_core:
                        px[x, y] = TRANSP
                    else:
                        px[x, y] = _pal_pick(bpal, 3) if vn < 0.50 else _pal_pick(cpal, 0)
                    continue
                sv = swirl_val[y][x]
                tier = sv * 0.58 + (1.0 - vn) * 0.32 + un * 0.16
                c_idx = 4 if tier > 0.74 else (2 if tier > 0.44 else 1)
            else:
                dist_axis = abs(y - cy_mid)
                barb = int(x - dist_axis * 1.4) % 4
                tone = un * 3.8 + (0.75 if is_rachis else 0.0) + (0.35 if barb == 0 else (-0.40 if barb == 3 else 0.0)) + swirl_val[y][x] * 0.45
                c_idx = max(0, min(4, int(round(tone))))

            col = _pal_pick(cpal, c_idx)
            if emissive_core:
                emis_alphas = (85, 130, 195, 232, 255)
                if p_norm == "feather" and un < 0.32 and not is_rachis:
                    px[x, y] = TRANSP
                else:
                    px[x, y] = (col[0], col[1], col[2], emis_alphas[c_idx])
            else:
                px[x, y] = col

    if d_norm == "left":
        out = canvas.transpose(Image.FLIP_LEFT_RIGHT)
    elif d_norm == "up":
        out = canvas.transpose(Image.ROTATE_90)
    elif d_norm == "down":
        out = canvas.transpose(Image.ROTATE_270)
    else:
        out = canvas

    if img is not None:
        img.paste(out, (0, 0))
        return img
    return out


# =============================================================================
# EXACT GECKOLIB 4.9.6 KINEMATICS & DUAL-HAND X-AXIS MIRROR SOLVER
# =============================================================================
def rot_x(v, deg):
    r = math.radians(deg); c, s = math.cos(r), math.sin(r)
    return (v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c)


def rot_y(v, deg):
    r = math.radians(deg); c, s = math.cos(r), math.sin(r)
    return (v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c)


def rot_z(v, deg):
    r = math.radians(deg); c, s = math.cos(r), math.sin(r)
    return (v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2])


def apply_geo_rot(v, pivot, rot):
    vx, vy, vz = v[0] - pivot[0], v[1] - pivot[1], v[2] - pivot[2]
    vx, vy, vz = rot_x((vx, vy, vz), -rot[0])
    vx, vy, vz = rot_y((vx, vy, vz), -rot[1])
    vx, vy, vz = rot_z((vx, vy, vz),  rot[2])
    return (vx + pivot[0], vy + pivot[1], vz + pivot[2])


def _mat_mul(A, B):
    return [[sum(A[i][k] * B[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def geo_rot_matrix(rot):
    ax, ay, az = math.radians(-rot[0]), math.radians(-rot[1]), math.radians(rot[2])
    cx, sx = math.cos(ax), math.sin(ax)
    cy, sy = math.cos(ay), math.sin(ay)
    cz, sz = math.cos(az), math.sin(az)
    Rx = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]
    Ry = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
    Rz = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]
    return _mat_mul(Rz, _mat_mul(Ry, Rx))


def decompose_geo_rot(M):
    sy = max(-1.0, min(1.0, -M[2][0]))
    ay = math.asin(sy)
    cy = math.cos(ay)
    if abs(cy) > 1e-6:
        ax = math.atan2(M[2][1], M[2][2])
        az = math.atan2(M[1][0], M[0][0])
    else:
        ax = math.atan2(-M[1][2], M[1][1])
        az = 0.0
    return [round(-math.degrees(ax), 3), round(-math.degrees(ay), 3), round(math.degrees(az), 3)]


def mirror_rot_x(rot):
    """Exact reflection of a Bedrock/GeckoLib ZYX Euler rotation across X=0."""
    S = [[-1, 0, 0], [0, 1, 0], [0, 0, 1]]
    M = geo_rot_matrix(rot)
    M_mir = _mat_mul(S, _mat_mul(M, S))
    return decompose_geo_rot(M_mir)


def mirror_bones_x(src_bones):
    """
    Produce an exact X-axis mirror of a GeckoLib bone list (e.g., right gauntlet -> left gauntlet).
    Mirrors bone pivots, rotations, cube origins, cube pivots, cube rotations, and swaps east/west UVs!
    """
    out = []
    for b in src_bones:
        nb = copy.deepcopy(b)
        piv = nb.get("pivot", [0.0, 0.0, 0.0])
        nb["pivot"] = [round(-float(piv[0]), 3), round(float(piv[1]), 3), round(float(piv[2]), 3)]
        if "rotation" in nb:
            nb["rotation"] = mirror_rot_x(nb["rotation"])
        for c in nb.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            c["origin"] = [round(-(ox + sx), 3), round(oy, 3), round(oz, 3)]
            if "pivot" in c:
                cp = c["pivot"]
                c["pivot"] = [round(-float(cp[0]), 3), round(float(cp[1]), 3), round(float(cp[2]), 3)]
            if "rotation" in c:
                c["rotation"] = mirror_rot_x(c["rotation"])
            if isinstance(c.get("uv"), dict):
                uv = c["uv"]
                if "east" in uv and "west" in uv:
                    uv["east"], uv["west"] = uv["west"], uv["east"]
        out.append(nb)
    return out

