#!/usr/bin/env python3
"""
Chronicle Keeps — Self-Contained 6-View Orthographic & 3/4 Hero Software Preview Renderer

Outputs:
  1. <out-prefix>_6views.png  -> FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM orthographic sheet
  2. <out-prefix>_hero34.png  -> Full 3/4 Hero Front + Upper Detail Close-Up (or paired dual-hand hero if --mirror-geo given)

Requires only Pillow (PIL). Uses exact GeckoLib 4.9.6 ZYX kinematics matching in-game Fabric rendering.
"""

import argparse
import json
import math
import sys
from pathlib import Path
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).parent))
import geo_validator as gv


def bake_quads(geo_json, base_img, emis_img=None, anim_pose=None):
    geom = geo_json["minecraft:geometry"][0]
    bmap = {b["name"]: b for b in geom["bones"]}
    base_rgba = base_img.convert("RGBA")
    emis_rgba = emis_img.convert("RGBA") if emis_img is not None else Image.new("RGBA", base_rgba.size, (0, 0, 0, 0))

    def chain(b):
        ch, cur = [], b
        while cur is not None:
            ch.append(cur)
            cur = bmap.get(cur.get("parent"))
        return ch

    quads = []
    for b in geom["bones"]:
        bchain = chain(b)
        for c in b.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            inf = float(c.get("inflate", 0.0))
            x0, x1 = -(ox + sx + inf), -(ox - inf)
            y0, y1 = oy - inf, oy + sy + inf
            z0, z1 = oz - inf, oz + sz + inf
            face_verts = {
                "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
                "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
                "east":  [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
                "west":  [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
                "up":    [(x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)],
                "down":  [(x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)],
            }
            rects = gv.extract_cube_uv_rects(c)
            c_rot, c_piv = c.get("rotation"), c.get("pivot")
            c_piv_gl = (-c_piv[0], c_piv[1], c_piv[2]) if c_piv else None
            for fn, pts in face_verts.items():
                if fn not in rects:
                    continue
                u0, v0, uw, vh = rects[fn]
                if uw == 0 or vh == 0:
                    continue
                tpts = []
                for p in pts:
                    q = p
                    if c_rot and c_piv_gl:
                        q = gv.apply_geo_rot(q, c_piv_gl, c_rot)
                    tpts.append(gv.apply_bone_chain(q, bchain, anim_pose))
                quads.append((tpts, (u0, v0, uw, vh), base_rgba, emis_rgba))
    return quads


def render_scene(quads, img_w, img_h, cam_fn, scale=12.0, offset=(0.0, 0.0), bg=(20, 20, 26, 255), light_dir=(0.35, 0.82, -0.45)):
    out = Image.new("RGBA", (img_w, img_h), bg)
    zbuf = [-1e9] * (img_w * img_h)
    lx, ly, lz = light_dir
    ll = math.hypot(lx, ly, lz)
    lx, ly, lz = lx / ll, ly / ll, lz / ll

    pix = out.load()
    bg_alt = (bg[0] + 5, bg[1] + 5, bg[2] + 7, 255)
    for py in range(img_h):
        row_chk = (py // 16) % 2
        for px in range(img_w):
            if ((px // 16) + row_chk) % 2 == 0:
                pix[px, py] = bg_alt

    cx, cy = img_w * 0.5 + offset[0], img_h * 0.5 + offset[1]
    px_cache = {}

    for pts, (u0, v0, uw, vh), bimg, eimg in quads:
        key = id(bimg)
        if key not in px_cache:
            px_cache[key] = (bimg.load(), eimg.load(), bimg.width, bimg.height)
        bpix, epix, bw, bh = px_cache[key]

        cp = [cam_fn(p) for p in pts]
        w1 = (pts[1][0] - pts[0][0], pts[1][1] - pts[0][1], pts[1][2] - pts[0][2])
        w2 = (pts[3][0] - pts[0][0], pts[3][1] - pts[0][1], pts[3][2] - pts[0][2])
        wnx = w1[1] * w2[2] - w1[2] * w2[1]
        wny = w1[2] * w2[0] - w1[0] * w2[2]
        wnz = w1[0] * w2[1] - w1[1] * w2[0]
        wnl = math.hypot(wnx, wny, wnz)
        if wnl < 1e-6:
            continue
        wnx, wny, wnz = wnx / wnl, wny / wnl, wnz / wnl
        dot = wnx * lx + wny * ly + wnz * lz
        shade = min(1.06, 0.64 + 0.40 * (abs(dot) * 0.30 + max(0.0, dot) * 0.70))
        sp = [(cx + p[0] * scale, cy - p[1] * scale, p[2]) for p in cp]

        for (i0, i1, i2), (t0, t1, t2) in (
            ((0, 1, 2), ((0.0, 0.0), (1.0, 0.0), (1.0, 1.0))),
            ((0, 2, 3), ((0.0, 0.0), (1.0, 1.0), (0.0, 1.0))),
        ):
            p0, p1, p2 = sp[i0], sp[i1], sp[i2]
            minx = max(0, int(math.floor(min(p0[0], p1[0], p2[0]))))
            maxx = min(img_w - 1, int(math.ceil(max(p0[0], p1[0], p2[0]))))
            miny = max(0, int(math.floor(min(p0[1], p1[1], p2[1]))))
            maxy = min(img_h - 1, int(math.ceil(max(p0[1], p1[1], p2[1]))))
            denom = (p1[1] - p2[1]) * (p0[0] - p2[0]) + (p2[0] - p1[0]) * (p0[1] - p2[1])
            if abs(denom) < 1e-5:
                continue
            inv_d = 1.0 / denom
            for py in range(miny, maxy + 1):
                for px in range(minx, maxx + 1):
                    w0 = ((p1[1] - p2[1]) * (px - p2[0]) + (p2[0] - p1[0]) * (py - p2[1])) * inv_d
                    w1b = ((p2[1] - p0[1]) * (px - p2[0]) + (p0[0] - p2[0]) * (py - p2[1])) * inv_d
                    w2b = 1.0 - w0 - w1b
                    if w0 < -1e-4 or w1b < -1e-4 or w2b < -1e-4:
                        continue
                    z = w0 * p0[2] + w1b * p1[2] + w2b * p2[2]
                    zi = py * img_w + px
                    if z <= zbuf[zi]:
                        continue
                    fu = w0 * t0[0] + w1b * t1[0] + w2b * t2[0]
                    fv = w0 * t0[1] + w1b * t1[1] + w2b * t2[1]
                    tx = max(0, min(bw - 1, int(u0 + fu * (uw - (0.001 if uw > 0 else -0.001)))))
                    ty = max(0, min(bh - 1, int(v0 + fv * (vh - (0.001 if vh > 0 else -0.001)))))
                    bc = bpix[tx, ty]
                    if bc[3] < 128:
                        continue
                    ec = epix[tx, ty]
                    zbuf[zi] = z
                    if ec[3] > 20:
                        ea = ec[3] / 255.0
                        pix[px, py] = (
                            min(255, int(bc[0] * shade * (1.0 - ea) + ec[0] * ea * 1.06)),
                            min(255, int(bc[1] * shade * (1.0 - ea) + ec[1] * ea * 1.06)),
                            min(255, int(bc[2] * shade * (1.0 - ea) + ec[2] * ea * 1.06)),
                            255,
                        )
                    else:
                        pix[px, py] = (
                            min(255, int(bc[0] * shade)),
                            min(255, int(bc[1] * shade)),
                            min(255, int(bc[2] * shade)),
                            255,
                        )
    return out


def render_previews(geo_json, base_img, emis_img, out_prefix, anim_pose=None, ground_line=False, mirror_geo=None):
    quads = bake_quads(geo_json, base_img, emis_img, anim_pose=anim_pose)
    if not quads:
        raise RuntimeError("No quads baked from geometry!")

    xs = [p[0] for q in quads for p in q[0]]
    ys = [p[1] for q in quads for p in q[0]]
    zs = [p[2] for q in quads for p in q[0]]
    cx, cy, cz = (min(xs) + max(xs)) * 0.5, (min(ys) + max(ys)) * 0.5, (min(zs) + max(zs)) * 0.5
    span_x = max(xs) - min(xs)
    span_y = max(ys) - min(ys)
    span_z = max(zs) - min(zs)
    max_span = max(span_x, span_y, span_z, 1.0)

    def ctr(p):
        return (p[0] - cx, p[1] - cy, p[2] - cz)

    PW, PH = 420, 420
    sc_ortho = (PW * 0.72) / max_span
    views = [
        ("FRONT VIEW",  lambda p: (-ctr(p)[0],  ctr(p)[1], -ctr(p)[2])),
        ("BACK VIEW",   lambda p: ( ctr(p)[0],  ctr(p)[1],  ctr(p)[2])),
        ("LEFT VIEW",   lambda p: ( ctr(p)[2],  ctr(p)[1], -ctr(p)[0])),
        ("RIGHT VIEW",  lambda p: (-ctr(p)[2],  ctr(p)[1],  ctr(p)[0])),
        ("TOP VIEW",    lambda p: (-ctr(p)[0],  ctr(p)[2],  ctr(p)[1])),
        ("BOTTOM VIEW", lambda p: (-ctr(p)[0], -ctr(p)[2], -ctr(p)[1])),
    ]

    sheet = Image.new("RGBA", (PW * 3, PH * 2), (18, 18, 24, 255))
    draw = ImageDraw.Draw(sheet)
    for i, (label, cfn) in enumerate(views):
        panel = render_scene(quads, PW, PH, cfn, scale=sc_ortho, offset=(0, 6))
        col, row = i % 3, i // 3
        sheet.paste(panel, (col * PW, row * PH))
        if ground_line and i < 4:
            gy = int(round(PH * 0.5 - (-cy * sc_ortho) + 6))
            if 4 <= gy < PH - 26:
                draw.line([(col * PW + 16, row * PH + gy), ((col + 1) * PW - 16, row * PH + gy)],
                          fill=(120, 108, 152, 255), width=1)
        draw.rectangle([col * PW, row * PH, (col + 1) * PW - 1, (row + 1) * PH - 1], outline=(58, 56, 72, 255))
        draw.text((col * PW + PW // 2 - 36, row * PH + PH - 22), label, fill=(235, 232, 245, 255))

    p_6views = Path(f"{out_prefix}_6views.png")
    p_6views.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(p_6views)

    # 3/4 Hero showcase (2 panels)
    yaw34 = math.radians(28.0)
    pit34 = math.radians(-12.0)
    cyw, syw = math.cos(yaw34), math.sin(yaw34)
    cpi, spi = math.cos(pit34), math.sin(pit34)

    def make_cam34(y_shift=0.0, yaw_rad=yaw34, pit_rad=pit34):
        c_y, s_y = math.cos(yaw_rad), math.sin(yaw_rad)
        c_p, s_p = math.cos(pit_rad), math.sin(pit_rad)
        def _c(p):
            x, y, z = -(p[0] - cx), p[1] - (cy + y_shift), -(p[2] - cz)
            xr = x * c_y - z * s_y
            zr = x * s_y + z * c_y
            yr = y * c_p - zr * s_p
            zz = y * s_p + zr * c_p
            return (xr, yr, zz)
        return _c

    HW, HH = 560, 600
    hero = Image.new("RGBA", (HW * 2, HH), (18, 18, 24, 255))
    hdraw = ImageDraw.Draw(hero)
    sc_hero = (min(HW, HH) * 0.72) / max_span
    p_left = render_scene(quads, HW, HH, make_cam34(0.0), scale=sc_hero, offset=(0, 12))
    hero.paste(p_left, (0, 0))

    if mirror_geo is not None:
        mquads = bake_quads(mirror_geo, base_img, emis_img, anim_pose=anim_pose)
        p_right = render_scene(mquads, HW, HH, make_cam34(0.0, -yaw34, pit34), scale=sc_hero, offset=(0, 12))
        lbl_l, lbl_r = "PRIMARY 3/4 HERO VIEW", "MIRRORED PAIR 3/4 VIEW"
    else:
        p_right = render_scene(quads, HW, HH, make_cam34(span_y * 0.14), scale=sc_hero * 1.55, offset=(0, 10))
        lbl_l, lbl_r = "3/4 HERO FRONT VIEW", "UPPER DETAIL CLOSE-UP"

    hero.paste(p_right, (HW, 0))
    hdraw.rectangle([0, 0, HW - 1, HH - 1], outline=(62, 58, 78, 255))
    hdraw.rectangle([HW, 0, HW * 2 - 1, HH - 1], outline=(62, 58, 78, 255))
    hdraw.text((HW // 2 - 72, HH - 24), lbl_l, fill=(235, 232, 245, 255))
    hdraw.text((HW + HW // 2 - 76, HH - 24), lbl_r, fill=(235, 232, 245, 255))

    p_hero = Path(f"{out_prefix}_hero34.png")
    hero.save(p_hero)
    print(f"PREVIEW_SAVED: {p_6views}")
    print(f"PREVIEW_SAVED: {p_hero}")
    return p_6views, p_hero


def main():
    ap = argparse.ArgumentParser(description="Chronicle Keeps 6-View + 3/4 Hero Preview Renderer")
    ap.add_argument("--geo", required=True, type=Path)
    ap.add_argument("--tex", required=True, type=Path)
    ap.add_argument("--emis", type=Path, default=None)
    ap.add_argument("--anim", type=Path, default=None)
    ap.add_argument("--clip", default="idle", help="Clip substring to sample if --anim provided")
    ap.add_argument("--time", type=float, default=0.0, help="Timestamp (seconds) to sample")
    ap.add_argument("--mirror-geo", type=Path, default=None, help="Optional paired left/right weapon geo for side-by-side hero")
    ap.add_argument("--ground-line", action="store_true", help="Draw Y=0.0 ground reference line on elevation views")
    ap.add_argument("--out-prefix", required=True, help="Output file path prefix (produces _6views.png and _hero34.png)")
    args = ap.parse_args()

    geo_json = json.loads(args.geo.read_text(encoding="utf-8"))
    base_img = Image.open(args.tex)
    emis_img = Image.open(args.emis) if args.emis and args.emis.exists() else None
    mirror_geo = json.loads(args.mirror_geo.read_text(encoding="utf-8")) if args.mirror_geo and args.mirror_geo.exists() else None

    anim_pose = None
    if args.anim and args.anim.exists():
        adoc = json.loads(args.anim.read_text(encoding="utf-8"))
        for cname, clip in adoc.get("animations", {}).items():
            if args.clip.lower() in cname.lower():
                anim_pose = gv.sample_clip(clip, args.time)
                print(f"SAMPLED_ANIM: {cname} @ t={args.time:.2f}s")
                break

    render_previews(geo_json, base_img, emis_img, args.out_prefix, anim_pose=anim_pose, ground_line=args.ground_line, mirror_geo=mirror_geo)


if __name__ == "__main__":
    main()

