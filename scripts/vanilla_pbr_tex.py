"""
Vanilla-HD 2X Pixel-Art Texture & GeckoLib 4.9.6 Geometry Builder (chroniclekeeps / minecraft-boss-craft).
STRICT STANDARDS ENFORCED:
  - Resolution: Strict 2px / 1 unit (Nearest-Neighbor 100%).
  - ZERO blur, ZERO smooth plastic linear gradients, ZERO messy random 1px static noise!
  - Structured 4-tier discrete tone hierarchy: [ao, dark, mid, edge_hi] with crisp bevel highlights & joint AO.
  - Clean architectural / anatomical pixel motifs (staggered scales, beveled chitin plates, carved bone ridges,
    cut-facet crystals, dark-veined acid pustules) that stay readable both in daylight AND at midnight.
  - TRUE 0px double-sided alpha-cutout planes (single-face UV with omitted faces -> zero Z-fighting via entityCutoutNoCull).
  - Strict anti-blowout _glowmask.png: ONLY eyes, energy cores, inner crystal streaks, inner flame veins & pustule
    centers glow; ALL non-glowing skin, armor, bone, stone, dark rims & dark veins keep alpha = 0!
"""
import json
import math
import os
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
CLEAR = (0, 0, 0, 0)


def hhash(x, y, s=0):
    n = (int(x) * 374761393 + int(y) * 668265263 + int(s) * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def clamp(v, lo=0, hi=255):
    return max(lo, min(hi, int(v)))


def rot_xyz_gl(v, rx_deg, ry_deg, rz_deg):
    """Exact GeckoLib 4.9.6 OpenGL XYZ Euler rotation (rx, then ry, then rz)."""
    x, y, z = v
    if rx_deg:
        a = math.radians(rx_deg); c, s = math.cos(a), math.sin(a)
        y, z = y * c - z * s, y * s + z * c
    if ry_deg:
        a = math.radians(ry_deg); c, s = math.cos(a), math.sin(a)
        x, z = x * c + z * s, -x * s + z * c
    if rz_deg:
        a = math.radians(rz_deg); c, s = math.cos(a), math.sin(a)
        x, y = x * c - y * s, x * s + y * c
    return (x, y, z)


def joint_end_json(pivot, local_delta_gl, rot_json):
    """
    Compute the exact rotated endpoint in Bedrock JSON coordinates from `pivot`
    using GeckoLib's proven cube rotation sign law: rot_gl = (-rx_json, -ry_json, +rz_json),
    x_gl = -x_json, y_gl = +y_json, z_gl = +z_json.
    """
    d_gl = rot_xyz_gl(local_delta_gl, -rot_json[0], -rot_json[1], rot_json[2])
    return (pivot[0] - d_gl[0], pivot[1] + d_gl[1], pivot[2] + d_gl[2])


class VanillaHD2XAtlas:
    """
    Strict 2px/unit (Vanilla-HD 2X) per-face UV atlas builder with synchronized selective _glowmask.png.
    Zero smooth gradients, zero 1px TV-static noise — pure structured Minecraft pixel-art craft!
    """
    def __init__(self, w=512, h=512, texel_scale=2.0):
        self.w = w
        self.h = h
        self.texel_scale = texel_scale
        self.img = Image.new("RGBA", (w, h), CLEAR)
        self.glw = Image.new("RGBA", (w, h), CLEAR)
        self.px = self.img.load()
        self.gp = self.glw.load()
        self.cx = 2
        self.cy = 2
        self.row_h = 0

    def alloc(self, pw, ph):
        pw = max(2, int(pw))
        ph = max(2, int(ph))
        if self.cx + pw + 2 > self.w:
            self.cx = 2
            self.cy += self.row_h + 2
            self.row_h = 0
        if self.cy + ph + 2 > self.h:
            raise RuntimeError(
                f"VanillaHD2XAtlas overflow ({self.w}x{self.h}) at ({self.cx},{self.cy}) requesting {pw}x{ph}"
            )
        u, v = self.cx, self.cy
        self.cx += pw + 2
        self.row_h = max(self.row_h, ph)
        return u, v

    def put(self, x, y, col, glow=None):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[x, y] = col
            if col[3] == 0:
                self.gp[x, y] = CLEAR
            elif glow is not None:
                self.gp[x, y] = glow

    # =========================================================================
    # 4-TIER VANILLA-HD 2X STRUCTURED MATERIAL PAINTERS
    # ZERO AUTO BOX OUTLINES! ZERO SMOOTH GRADIENTS! ZERO 1PX RANDOM NOISE!
    #   - Crystals/Glow: Brightest refractive edges (#E8FFFF/#FFFFFF), NO dark box border!
    #   - Chitin/Carapace/Sculk/Bone: Directional AO ONLY (bottom/joint seams) + bright
    #     Edge Highlight on top ridges so adjacent cubes fuse seamlessly day & night!
    # =========================================================================

    def paint_scales_2x(self, u, v, w, h, ramp, salt=0,
                        ao_top=False, ao_bottom=True, ao_sides=False,
                        edge_hi=True, trim_col=None):
        """4-tier layered reptilian / obsidian stone scales at 2px/unit (directional AO only, ZERO box outline!)."""
        c_ao, c_dk, c_md, c_hi = ramp
        for j in range(h):
            tile_row = j // 4
            ly = j % 4
            for i in range(w):
                shift = 2 if (tile_row % 2 == 1) else 0
                lx = (i + shift) % 4
                tile_id = hhash((i + shift) // 4, tile_row, salt)

                if ly == 3 or (ly == 2 and lx in (0, 3)):
                    c = c_ao if (tile_id < 140) else c_dk
                elif ly == 0 and lx in (1, 2):
                    c = c_hi if (tile_id > 95) else c_md
                elif ly == 1 and lx == 1 and tile_id > 155:
                    c = c_hi
                elif lx in (0, 3):
                    c = c_dk
                else:
                    c = c_md if (tile_id > 75) else c_dk

                # Directional AO strictly on bottom/joint overlap edges — NEVER 4-side box outline!
                if ao_bottom and j == h - 1 and h >= 4:
                    c = c_ao
                elif ao_top and j == 0 and h >= 4:
                    c = c_ao
                elif edge_hi and not ao_top and j == 0 and h >= 3:
                    c = c_hi
                self.put(u + i, v + j, c)

    def paint_sculk_2x(self, u, v, w, h, ramp, salt=0,
                       ao_top=False, ao_bottom=True, ao_sides=False,
                       edge_hi=True, speck_col=None):
        """
        Clean 4-tier organic Sculk skin/stone at 2px/unit (ZERO busy 1px static, ZERO 4-side box outline!):
        - Large coherent 4x4 organic muscle/stone plates (#08131E -> #0F2336 -> #193A52 -> #254F6B)
        - Subtle dark anatomical vein creases & rare clustered bioluminescent spots (not scattered 1px noise!)
        - Soft directional AO toward bottom joints + subtle Edge Highlight on upper shoulder/muscle crests!
        """
        c_ao, c_dk, c_md, c_hi = ramp
        for j in range(h):
            by = j // 4
            ly = j % 4
            for i in range(w):
                bx = i // 4
                lx = i % 4
                # Large calm 4x4 coherent organic sculk patches (ZERO noisy static!)
                b_macro = hhash(bx, by, salt)
                b_sub   = hhash(i // 2, j // 2, salt + 19)
                if b_macro < 72:
                    c = c_dk if b_sub > 55 else c_ao
                elif b_macro > 192 and b_sub > 105:
                    c = c_hi if (ly <= 1) else c_md
                else:
                    c = c_md if b_sub > 88 else c_dk

                # Subtle curved dark organic muscle/stone vein seams (never boxy!)
                if 2 <= i <= w - 3 and 2 <= j <= h - 3:
                    vein_y = (j + (i // 3)) % 9
                    if vein_y == 0 and b_macro < 120:
                        c = c_ao

                # Rare CLUSTERED organic teal sculk pockets (2x2 clean blotches, NEVER scattered 1px static!)
                if speck_col is not None and 3 <= i <= w - 4 and 3 <= j <= h - 4:
                    if b_macro > 241 and lx in (1, 2) and ly in (1, 2):
                        c = speck_col

                # Directional joint AO (downward/tucked) + soft Edge Highlight on top muscle crests!
                if ao_bottom and j >= h - 2 and h >= 5:
                    c = c_ao if j == h - 1 else (c_dk if c != c_ao else c_ao)
                elif ao_top and j == 0 and h >= 4:
                    c = c_ao
                elif edge_hi and not ao_top and j == 0 and h >= 4:
                    c = c_hi if (bx % 2 == 0 or lx in (1, 2)) else c_md

                self.put(u + i, v + j, c)

    def paint_bone_2x(self, u, v, w, h, ramp, salt=0,
                      ribbed_vertical=False, carved_rings=False,
                      ao_top=False, ao_bottom=True, moss_col=None):
        """
        4-tier weathered moldy bone / warm ivory at 2px/unit (ZERO auto box outline, ZERO uniform |||| stripes!):
        Organic bone grain, optional carved growth rings, directional root AO, and bright sunlit bone ridges!
        """
        c_ao, c_dk, c_md, c_hi = ramp
        for j in range(h):
            for i in range(w):
                bx, by = i // 2, j // 2
                cell = hhash(bx, by, salt)
                if ribbed_vertical:
                    # Irregular organic bone grain & subtle marrow ridges (NO uniform fence stripes!)
                    col_var = hhash(bx, 3, salt + 11)
                    if (i + (col_var % 3)) % 6 == 0 and cell < 125:
                        c = c_dk
                    elif cell > 175:
                        c = c_hi
                    elif cell < 65:
                        c = c_dk
                    else:
                        c = c_md
                elif carved_rings:
                    # Organic worn growth rings for curved tusks/horns (softened, no harsh dark stripes!)
                    phase = j % 5
                    if phase == 4 and cell < 130:
                        c = c_dk
                    elif phase == 0 and cell > 90:
                        c = c_hi
                    elif cell < 68:
                        c = c_dk
                    else:
                        c = c_md
                else:
                    c = c_hi if (cell > 180) else (c_dk if cell < 68 else c_md)

                # Subtle olive-moss weathering near bottom socket
                if moss_col is not None and j >= h - 3 and h >= 6 and cell < 110:
                    c = moss_col

                # Directional AO strictly at embedded root + bright bone tip/crest highlight!
                if ao_bottom and j == h - 1 and h >= 4:
                    c = c_ao
                elif ao_top and j == 0 and h >= 4:
                    c = c_ao
                elif not ao_top and j == 0 and h >= 3:
                    c = c_hi

                self.put(u + i, v + j, c)

    def paint_chitin_2x(self, u, v, w, h, ramp, salt=0,
                        ao_top=False, ao_bottom=True, ao_sides=False,
                        edge_hi=True, rim_col=None, panel_lines=False, scratches=True):
        """
        4-tier seamless armor chitin / carapace at 2px/unit (ZERO auto 4-side black box outline!):
        - Organic 2x2 armor mottling + deliberate subtle weathered scratches
        - Directional AO ONLY on bottom overlap lip / tucked joint (NEVER wrapping all 4 edges in black!)
        - Crisp Edge Highlight (+1 tone brighter) along top & raised ridges so plates read cleanly even at night!
        """
        c_ao, c_dk, c_md, c_hi = ramp
        for j in range(h):
            by = j // 2
            for i in range(w):
                bx = i // 2
                b_macro = hhash(bx // 2, by // 2, salt)
                b_cell  = hhash(bx, by, salt + 23)
                if b_macro < 62 or b_cell < 48:
                    c = c_dk
                elif b_macro > 185 and b_cell > 125:
                    c = c_hi
                else:
                    c = c_md

                # Optional subtle internal chitin crease (short, organic — never dividing face into boxes!)
                if panel_lines and w >= 10 and h >= 8:
                    mid_j = h // 2
                    if j == mid_j and 3 <= i <= w - 4 and (bx % 3 != 0):
                        c = c_dk
                    elif j == mid_j - 1 and 3 <= i <= w - 4 and (bx % 3 == 1):
                        c = c_hi

                # Subtle diagonal battle scratch (dark groove + bright raised edge)
                if scratches and w >= 8 and h >= 8:
                    sc_id = hhash((i + j) // 7, (i - j) // 7, salt + 71)
                    if sc_id == 19 and (i - j) % 7 == 0 and 2 <= i <= w - 3 and 2 <= j <= h - 3:
                        c = c_dk
                    elif sc_id == 19 and (i - j) % 7 == 1 and 2 <= i <= w - 3 and 2 <= j <= h - 3:
                        c = c_hi

                # Directional AO ONLY at bottom overlap lip / tucked top socket — ZERO 4-side black frame!
                if ao_bottom and j == h - 1 and h >= 4:
                    c = c_ao
                elif ao_bottom and rim_col is not None and j == h - 2 and h >= 5 and (bx % 2 == 0):
                    c = rim_col
                elif ao_top and j == 0 and h >= 4:
                    c = c_ao
                elif edge_hi and not ao_top and h >= 3:
                    if j == 0:
                        c = c_hi
                    elif j == 1 and h >= 6 and (bx % 3 != 0):
                        c = c_hi if c == c_md else c

                self.put(u + i, v + j, c)

    def paint_crystal_2x(self, u, v, w, h, ramp, salt=0, glow_core=True, bright_cap=False, root_bottom=True):
        """
        Refractive 4-tier Vanilla-HD 2X Crystal Painter (ZERO DARK BOX OUTLINE ON EDGES!):
        ramp = [c_root, c_deep, c_mid, c_edge] (e.g. #1A5C8A -> #2FA4D6 -> #7EE8FF -> #E8FFFF)
        - Outer edges & top/side bevel corners use the BRIGHTEST refractive edge color (c_edge / #E8FFFF)!
        - Interior transitions cleanly from translucent bright body (c_mid) to deeper internal crystal core (c_deep),
          with subtle diagonal specular sparkle streaks and optional root_bottom blending into host rock/flesh!
        - ZERO dark outline around crystal edges on either base texture OR _glowmask.png!
        """
        c_rt, c_dp, c_md, c_wh = ramp
        for j in range(h):
            ny = j / max(1.0, h - 1)  # 0 = crystal tip/top, 1 = crystal base/root
            for i in range(w):
                nx = i / max(1.0, w - 1)
                bx, by = i // 2, j // 2
                cell = hhash(bx, by, salt)
                on_top_or_side = (j == 0 or i == 0 or i == w - 1)
                near_root = (root_bottom and h >= 4 and j >= h - 2)
                # Diagonal refractive facet planes inside crystal
                diag1 = abs(nx * 0.85 + ny * 0.70 - 0.62)
                diag2 = abs(nx * 0.90 - ny * 0.65 - 0.15)

                if bright_cap:
                    # Bright gleaming crystal top cap — edges brightest #E8FFFF, translucent bright center!
                    if i == 0 or j == 0 or i == w - 1 or j == h - 1:
                        c = c_wh
                        g = c_wh if glow_core else None
                    elif diag1 < 0.28:
                        c = c_wh
                        g = c_wh if glow_core else None
                    else:
                        c = c_md
                        g = c_md if glow_core else None
                elif near_root:
                    # Embedded crystal base blends smoothly into rock/flesh (deeper glacial blue, unlit!)
                    if j == h - 1:
                        c = c_rt if (i not in (0, w - 1)) else c_dp
                    else:
                        c = c_dp if (cell < 170) else c_md
                    g = None
                elif on_top_or_side:
                    # BRIGHT REFRACTIVE CRYSTAL OUTER BEVELS (#E8FFFF -> #7EE8FF, NEVER dark black outline!)
                    if j == 0 or ny < 0.55 or (i == 0 and ny < 0.82):
                        c = c_wh
                        g = c_wh if (glow_core and ny < 0.72) else (c_md if glow_core else None)
                    else:
                        c = c_md
                        g = c_md if glow_core else None
                elif diag1 < 0.16 or (diag2 < 0.12 and ny < 0.65):
                    # Internal crisp specular light refraction streak!
                    c = c_wh if ny < 0.65 else c_md
                    g = c if glow_core else None
                elif ny < 0.48 or (cell > 135 and ny < 0.78):
                    # Luminous translucent upper/mid crystal body
                    c = c_md
                    g = c_md if (glow_core and ny < 0.70) else None
                else:
                    # Deeper refractive internal crystal core (gives 3D crystalline depth WITHOUT dark outer borders!)
                    c = c_dp
                    g = None

                self.put(u + i, v + j, c, g)

    def paint_veined_sac_2x(self, u, v, w, h, vein_dark, vein_deep, sac_rim, sac_mid, sac_core, sac_hot, salt=0):
        """
        True Asymmetric Organic Multi-Scale Acid Pustules at 2px/unit (ZERO checkerboard, ZERO square borders!):
        - Irregular non-grid large/medium/small swollen pustules via weighted Laguerre/Voronoi + domain-warped veins
        - Radiant neon core (#C8FF47 / #E4FF8A) -> vivid green halo (#59D91E) -> shaded rim -> dark winding veins (#1C3D12)
        - _glowmask.png glows ONLY at the swollen pustule centers & inner halos; 100% alpha=0 on dark veins & shaded grooves!
        """
        # Generate asymmetric multi-scale organic pustule centers (large dominant sacs + medium + small satellite blisters)
        area = max(16, w * h)
        n_large = max(2, int(round(area / 95.0)))
        n_med   = max(2, int(round(area / 62.0)))
        n_small = max(2, int(round(area / 52.0)))
        pustules = []  # (px, py, radius)
        idx = 0
        for count, r_lo, r_hi in ((n_large, 4.4, 6.2), (n_med, 2.8, 4.1), (n_small, 1.7, 2.6)):
            for k in range(count):
                idx += 1
                # Golden-ratio quasi-random placement + strong organic hash jitter -> ZERO grid alignment!
                fx = ((idx * 0.6180339887 + hhash(idx, 13, salt) / 255.0 * 0.42) % 1.0)
                fy = ((idx * 0.3819660113 + hhash(idx, 37, salt + 7) / 255.0 * 0.42) % 1.0)
                px = -1.5 + fx * (w + 3.0)
                py = -1.5 + fy * (h + 3.0)
                rad = r_lo + (hhash(idx, 71, salt + 19) / 255.0) * (r_hi - r_lo)
                pustules.append((px, py, rad))

        for j in range(h):
            for i in range(w):
                # Low-frequency organic tissue domain warp so pustules & veins curve naturally!
                wx = i + math.sin(j * 0.42 + salt * 0.7) * 1.15 + math.cos((i + j) * 0.28 + salt) * 0.65
                wy = j + math.cos(i * 0.39 + salt * 1.1) * 1.15 + math.sin((i - j) * 0.25 + salt) * 0.65

                # Weighted multi-scale pustule distance: normalized d_norm = dist / rad
                best1, best2 = 999.0, 999.0
                best_rad = 3.0
                for (px, py, rad) in pustules:
                    dn = math.hypot(wx - px, wy - py) / rad
                    if dn < best1:
                        best2 = best1
                        best1 = dn
                        best_rad = rad
                    elif dn < best2:
                        best2 = dn

                seam = best2 - best1  # Small along irregular curved vein grooves between pustules!

                if seam < 0.14 or best1 > 1.32:
                    # Deep winding dark-green vein groove (#1C3D12 / #12290B) — STRICTLY alpha=0 on glowmask!
                    c = vein_deep if (seam < 0.065 or best1 > 1.48) else vein_dark
                    self.put(u + i, v + j, c, None)
                elif best1 < 0.44 and seam > 0.22:
                    # Swollen pustule bright core (#C8FF47 -> #E4FF8A) — FULL_BRIGHT glow!
                    c = sac_hot if (best1 < 0.24 and best_rad >= 3.0) else sac_core
                    self.put(u + i, v + j, c, c)
                elif best1 < 0.78 and seam > 0.18:
                    # Vivid organic green pustule swell (#59D91E) — inner halo glows, outer softens!
                    g = sac_mid if (best1 < 0.64 and seam > 0.23) else None
                    self.put(u + i, v + j, sac_mid, g)
                else:
                    # Curved shaded sloping shoulder dipping into dark vein crease — UNLIT for rich 3D organic bulge!
                    self.put(u + i, v + j, sac_rim, None)

    # =========================================================================
    # GEOMETRY PRIMITIVES (STRICT 2PX/UNIT & TRUE 0PX ALPHA-CUTOUTS)
    # =========================================================================

    def add_cube(self, origin, size, face_specs, pivot=None, rotation=None):
        """Bedrock 1.12.0 cube with per-face UV; omitted faces are skipped by GeckoLib (true 0px cutouts!)."""
        uv_dict = {}
        for fname in ("north", "south", "east", "west", "up", "down"):
            spec = face_specs.get(fname)
            if spec is not None:
                pw, ph, fn = spec
                u, v = self.alloc(pw, ph)
                fn(u, v, pw, ph)
                uv_dict[fname] = {"uv": [u, v], "uv_size": [pw, ph]}
        cube = {
            "origin": [round(origin[0], 3), round(origin[1], 3), round(origin[2], 3)],
            "size": [round(size[0], 3), round(size[1], 3), round(size[2], 3)],
            "uv": uv_dict,
        }
        if pivot is not None:
            cube["pivot"] = [round(pivot[0], 3), round(pivot[1], 3), round(pivot[2], 3)]
        if rotation is not None:
            cube["rotation"] = [round(rotation[0], 2), round(rotation[1], 2), round(rotation[2], 2)]
        return cube

    def box_2x(self, origin, size, fn_face, salt=0, pivot=None, rot=None):
        """Strict Vanilla-HD 2X (2px / 1 model unit) solid cube!"""
        s = self.texel_scale
        bw = max(2, int(round(size[0] * s)))
        bh = max(2, int(round(size[1] * s)))
        bd = max(2, int(round(size[2] * s)))
        return self.add_cube(
            origin, size,
            {
                "north": (bw, bh, lambda u, v, w, h, k=salt:     fn_face("north", u, v, w, h, k)),
                "south": (bw, bh, lambda u, v, w, h, k=salt + 1: fn_face("south", u, v, w, h, k)),
                "east":  (bd, bh, lambda u, v, w, h, k=salt + 2: fn_face("east",  u, v, w, h, k)),
                "west":  (bd, bh, lambda u, v, w, h, k=salt + 3: fn_face("west",  u, v, w, h, k)),
                "up":    (bw, bd, lambda u, v, w, h, k=salt + 4: fn_face("up",    u, v, w, h, k)),
                "down":  (bw, bd, lambda u, v, w, h, k=salt + 5: fn_face("down",  u, v, w, h, k)),
            },
            pivot=pivot, rotation=rot,
        )

    def cutout_xy_2x(self, origin, w_len, h_len, fn, pivot=None, rot=None, pw=None, ph=None):
        """TRUE 0px double-sided alpha-cutout XY quad at Vanilla-HD 2X density."""
        tw = max(4, int(round(w_len * self.texel_scale))) if pw is None else pw
        th = max(4, int(round(h_len * self.texel_scale))) if ph is None else ph
        return self.add_cube(
            [origin[0], origin[1], origin[2]], [w_len, h_len, 0.0],
            {"north": (tw, th, fn)},
            pivot=pivot, rotation=rot,
        )

    def cutout_zy_2x(self, origin, h_len, z_len, fn, pivot=None, rot=None, pw=None, ph=None):
        """TRUE 0px double-sided alpha-cutout ZY quad at Vanilla-HD 2X density."""
        tw = max(4, int(round(z_len * self.texel_scale))) if pw is None else pw
        th = max(4, int(round(h_len * self.texel_scale))) if ph is None else ph
        return self.add_cube(
            [origin[0], origin[1], origin[2]], [0.0, h_len, z_len],
            {"west": (tw, th, fn)},
            pivot=pivot, rotation=rot,
        )

    def cutout_xz_2x(self, origin, w_len, z_len, fn, pivot=None, rot=None, pw=None, ph=None):
        """TRUE 0px double-sided alpha-cutout XZ quad at Vanilla-HD 2X density."""
        tw = max(4, int(round(w_len * self.texel_scale))) if pw is None else pw
        th = max(4, int(round(z_len * self.texel_scale))) if ph is None else ph
        return self.add_cube(
            [origin[0], origin[1], origin[2]], [w_len, 0.0, z_len],
            {"up": (tw, th, fn)},
            pivot=pivot, rotation=rot,
        )

    def cross_x_zy_2x(self, cx, y0, z0, h_len, z_len, fn, angle=34.0):
        """Volumetric X-crossed pair of 0px alpha-cutout planes along dorsal spine/crest (0.02 offset avoids Z-fighting!)."""
        zc = z0 + z_len * 0.5
        yc = y0 + h_len * 0.5
        return [
            self.cutout_zy_2x([cx - 0.02, y0, z0], h_len, z_len, fn, pivot=[cx, yc, zc], rot=[0.0,  angle, 0.0]),
            self.cutout_zy_2x([cx + 0.02, y0, z0], h_len, z_len, fn, pivot=[cx, yc, zc], rot=[0.0, -angle, 0.0]),
        ]


def kf_smooth(vec, easing="catmullrom"):
    """Helper to build clean GeckoLib 4.9.6 smooth keyframe dict (catmullrom or easeInOutSine)."""
    if easing == "catmullrom":
        return {"post": list(vec), "lerp_mode": "catmullrom"}
    return {"vector": list(vec), "easing": easing}


def save_boss_assets(slug, bones, atlas, anim_clips, vis_w=5.0, vis_h=4.5, vis_y=1.5, category="entity"):
    """Save .geo.json, .png, _glowmask.png, and .animation.json cleanly with zero-leak assertion."""
    geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.{slug}",
                "texture_width": atlas.w,
                "texture_height": atlas.h,
                "visible_bounds_width": vis_w,
                "visible_bounds_height": vis_h,
                "visible_bounds_offset": [0.0, vis_y, 0.0],
            },
            "bones": bones,
        }],
    }
    glow_cnt, leak_cnt, opaque_cnt = 0, 0, 0
    for y in range(atlas.h):
        for x in range(atlas.w):
            a_base = atlas.px[x, y][3]
            a_glw  = atlas.gp[x, y][3]
            if a_base > 0:
                opaque_cnt += 1
            if a_glw > 0:
                glow_cnt += 1
                if a_base == 0:
                    leak_cnt += 1
    assert leak_cnt == 0 and glow_cnt > 0, f"[{slug}] Glowmask error: glow={glow_cnt}, leaks={leak_cnt}"

    geo_path  = os.path.join(ROOT, "src", "main", "resources", "assets", "chroniclekeeps", "geo", category, f"{slug}.geo.json")
    tex_path  = os.path.join(ROOT, "src", "main", "resources", "assets", "chroniclekeeps", "textures", category, f"{slug}.png")
    glw_path  = os.path.join(ROOT, "src", "main", "resources", "assets", "chroniclekeeps", "textures", category, f"{slug}_glowmask.png")
    anim_path = os.path.join(ROOT, "src", "main", "resources", "assets", "chroniclekeeps", "animations", category, f"{slug}.animation.json")
    for p in (geo_path, tex_path, glw_path, anim_path):
        os.makedirs(os.path.dirname(p), exist_ok=True)

    with open(geo_path, "w", encoding="utf-8") as f:
        json.dump(geo, f, indent=2)
    atlas.img.save(tex_path)
    atlas.glw.save(glw_path)

    if anim_clips is not None:
        anim_doc = {"format_version": "1.8.0", "animations": anim_clips}
        with open(anim_path, "w", encoding="utf-8") as f:
            json.dump(anim_doc, f, indent=2)

    total_cubes = sum(len(b.get("cubes", [])) for b in bones)
    glow_pct = 100.0 * glow_cnt / max(1, opaque_cnt)
    print(f"[{slug}] Vanilla-HD 2X atlas={atlas.w}x{atlas.h} | bones={len(bones)} | cubes={total_cubes} | anims={len(anim_clips) if anim_clips else 0} | glow={glow_cnt}px ({glow_pct:.1f}%) | leaks={leak_cnt}")
    return geo
