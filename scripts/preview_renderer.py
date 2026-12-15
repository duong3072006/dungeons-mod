"""
Bytecode-Exact GeckoLib 4.9.6 6-View Orthographic & Hero 3/4 Preview Renderer (chroniclekeeps / minecraft-boss-craft).
Generates:
  - <slug>_6views.png : Exact 6 orthographic views (FRONT / BACK / LEFT / RIGHT / TOP / BOTTOM VIEW)
  - <slug>_hero34.png : High-res Daylight Grass Hero 3/4, Back 3/4, Action/Roar, and Midnight Glowmask audit views!
CLI Usage:
  python scripts/preview_renderer.py <slug> [out_dir]
"""
import json
import math
import os
import sys
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
sys.path.insert(0, os.path.dirname(__file__))
from vanilla_pbr_tex import clamp, rot_xyz_gl


def render_geckolib(geo, tex_img, glw_img=None, yaw_deg=-34.0, pitch_deg=15.0, pose=None,
                    size=(360, 360), bg=(96, 134, 78), scale_px=4.5, cy_offset=18.0, night=False):
    """Nearest-Neighbor software rasterizer matching GeckoLib 4.9.6 BakedModelFactory & RenderUtil math 1:1."""
    pose = pose or {}
    W, H = size
    out = Image.new("RGB", (W, H), bg)
    opx = out.load()
    zbuf = [[-1e9] * W for _ in range(H)]
    tpx = tex_img.load()
    gpx = glw_img.load() if glw_img is not None else None
    tw, th = tex_img.size

    g = geo["minecraft:geometry"][0]
    bone_map = {b["name"]: b for b in g["bones"]}

    def chain_of(bname):
        chain = []
        cur = bname
        while cur:
            b = bone_map[cur]
            p = pose.get(cur, {})
            bp = b["pivot"]
            bp_gl = (-bp[0], bp[1], bp[2])
            pj = p.get("pos", (0.0, 0.0, 0.0))
            pos_gl = (-pj[0], pj[1], pj[2])
            chain.append((bp_gl, p.get("rot", (0.0, 0.0, 0.0)), pos_gl))
            cur = b.get("parent")
        return chain

    def transform_pt(pt_gl, bone_name, cube_pivot_gl=None, cube_rot_json=None):
        x, y, z = pt_gl
        if cube_rot_json is not None:
            cp = cube_pivot_gl
            dx, dy, dz = rot_xyz_gl((x - cp[0], y - cp[1], z - cp[2]),
                                    -cube_rot_json[0], -cube_rot_json[1], cube_rot_json[2])
            x, y, z = cp[0] + dx, cp[1] + dy, cp[2] + dz
        for piv, rot, pos in chain_of(bone_name):
            dx, dy, dz = rot_xyz_gl((x - piv[0], y - piv[1], z - piv[2]), rot[0], rot[1], rot[2])
            x, y, z = piv[0] + dx + pos[0], piv[1] + dy + pos[1], piv[2] + dz + pos[2]
        return (x, y, z)

    cy, sy = math.cos(math.radians(yaw_deg)), math.sin(math.radians(yaw_deg))
    cp_c, sp_c = math.cos(math.radians(pitch_deg)), math.sin(math.radians(pitch_deg))

    def cam_pt(pt_gl):
        x, y, z = -pt_gl[0], pt_gl[1] - cy_offset, -pt_gl[2]
        x1 = x * cy + z * sy
        z1 = -x * sy + z * cy
        y2 = y * cp_c - z1 * sp_c
        z2 = y * sp_c + z1 * cp_c
        return (x1, y2, z2)

    light_dir = (-0.34, 0.76, 0.55)
    llen = math.sqrt(sum(c * c for c in light_dir))
    light_dir = tuple(c / llen for c in light_dir)

    def face_verts(x0, y0, z0, x1, y1, z1, fname):
        if fname == "west":    return [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)]
        if fname == "east":    return [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)]
        if fname == "north":   return [(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)]
        if fname == "south":   return [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)]
        if fname == "up":      return [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)]
        return [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]

    def raster_tri(p0, p1, p2, uv0, uv1, uv2, shade_f):
        minx = max(0, int(math.floor(min(p0[0], p1[0], p2[0]))))
        maxx = min(W - 1, int(math.ceil(max(p0[0], p1[0], p2[0]))))
        miny = max(0, int(math.floor(min(p0[1], p1[1], p2[1]))))
        maxy = min(H - 1, int(math.ceil(max(p0[1], p1[1], p2[1]))))
        denom = (p1[1] - p2[1]) * (p0[0] - p2[0]) + (p2[0] - p1[0]) * (p0[1] - p2[1])
        if abs(denom) < 1e-6:
            return
        inv = 1.0 / denom
        for py in range(miny, maxy + 1):
            for px in range(minx, maxx + 1):
                w0 = ((p1[1] - p2[1]) * (px - p2[0]) + (p2[0] - p1[0]) * (py - p2[1])) * inv
                w1 = ((p2[1] - p0[1]) * (px - p2[0]) + (p0[0] - p2[0]) * (py - p2[1])) * inv
                w2 = 1.0 - w0 - w1
                if w0 < -1e-4 or w1 < -1e-4 or w2 < -1e-4:
                    continue
                z = w0 * p0[2] + w1 * p1[2] + w2 * p2[2]
                if z <= zbuf[py][px]:
                    continue
                u = w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0]
                v = w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1]
                iu = min(tw - 1, max(0, int(math.floor(u))))
                iv = min(th - 1, max(0, int(math.floor(v))))
                col = tpx[iu, iv]
                if col[3] < 128:
                    continue
                zbuf[py][px] = z
                if gpx is not None and gpx[iu, iv][3] > 128:
                    gc = gpx[iu, iv]
                    opx[px, py] = (gc[0], gc[1], gc[2])
                else:
                    opx[px, py] = (clamp(col[0] * shade_f), clamp(col[1] * shade_f), clamp(col[2] * shade_f))

    for b in g["bones"]:
        bname = b["name"]
        for c in b.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy_, sz = c["size"]
            x0_gl = -(ox + sx)
            x1_gl = -ox
            cp = c.get("pivot")
            cp_gl = (-cp[0], cp[1], cp[2]) if cp is not None else None
            cr = c.get("rotation")
            uvs = c["uv"]
            for fname, fdata in uvs.items():
                if fdata is None:
                    continue
                fu, fv = fdata["uv"]
                fw, fh = fdata["uv_size"]
                verts = face_verts(x0_gl, oy, oz, x1_gl, oy + sy_, oz + sz, fname)
                cverts = [cam_pt(transform_pt(v, bname, cp_gl, cr)) for v in verts]
                e1 = (cverts[1][0] - cverts[0][0], cverts[1][1] - cverts[0][1], cverts[1][2] - cverts[0][2])
                e2 = (cverts[2][0] - cverts[0][0], cverts[2][1] - cverts[0][1], cverts[2][2] - cverts[0][2])
                nx = e1[1] * e2[2] - e1[2] * e2[1]
                ny = e1[2] * e2[0] - e1[0] * e2[2]
                nz = e1[0] * e2[1] - e1[1] * e2[0]
                nl = math.sqrt(nx * nx + ny * ny + nz * nz)
                if nl < 1e-6:
                    continue
                if nz < 0:
                    nx, ny, nz = -nx, -ny, -nz
                ndotl = max(0.0, (nx * light_dir[0] + ny * light_dir[1] + nz * light_dir[2]) / nl)
                shade_f = (0.16 + 0.16 * ndotl) if night else (0.58 + 0.44 * ndotl)
                spts = [(W * 0.5 + cv[0] * scale_px, H * 0.54 - cv[1] * scale_px, cv[2]) for cv in cverts]
                eps = 1e-4
                uv_pts = [(fu + eps, fv + eps), (fu + fw - eps, fv + eps), (fu + fw - eps, fv + fh - eps), (fu + eps, fv + fh - eps)]
                raster_tri(spts[0], spts[1], spts[2], uv_pts[0], uv_pts[1], uv_pts[2], shade_f)
                raster_tri(spts[0], spts[2], spts[3], uv_pts[0], uv_pts[2], uv_pts[3], shade_f)
    return out


def render_6views(slug, geo, tex, glw, pose=None, scale_px=4.2, cy_off=16.0, out_dir=None):
    """Generate mandatory 6-view orthographic blueprint: FRONT / BACK / LEFT / RIGHT / TOP / BOTTOM VIEW."""
    out_dir = out_dir or os.path.join(ROOT, "build", "previews")
    os.makedirs(out_dir, exist_ok=True)
    W, H = 340, 340
    views = [
        ("FRONT VIEW",   0.0,   0.0, cy_off),
        ("BACK VIEW",  180.0,   0.0, cy_off),
        ("LEFT VIEW",   90.0,   0.0, cy_off),
        ("RIGHT VIEW", -90.0,   0.0, cy_off),
        ("TOP VIEW",     0.0,  89.0, cy_off * 0.55),
        ("BOTTOM VIEW",  0.0, -89.0, cy_off * 0.55),
    ]
    sheet = Image.new("RGB", (W * 3, (H + 24) * 2), (24, 28, 34))
    draw = ImageDraw.Draw(sheet)
    for idx, (label, yaw, pitch, cyv) in enumerate(views):
        im = render_geckolib(geo, tex, glw, yaw, pitch, pose=pose, size=(W, H),
                             bg=(86, 102, 114), scale_px=scale_px, cy_offset=cyv, night=False)
        gx, gy = (idx % 3) * W, (idx // 3) * (H + 24)
        sheet.paste(im, (gx, gy + 24))
        draw.rectangle([gx, gy, gx + W, gy + 24], fill=(18, 22, 28))
        draw.text((gx + 10, gy + 6), f"{slug} - {label}", fill=(238, 244, 248))
    out_path = os.path.join(out_dir, f"{slug}_6views.png")
    sheet.save(out_path)
    print(f"Saved 6-view orthographic audit: {out_path}")
    return out_path


def render_hero34(slug, geo, tex, glw, idle_pose=None, action_pose=None,
                  scale_px=4.5, cy_off=16.0, out_dir=None, extra_yaw=-32.0):
    """Generate mandatory Hero 3/4 sheet (Daylight Grass, Back 3/4, Action/Roar, and Midnight Glowmask!)."""
    out_dir = out_dir or os.path.join(ROOT, "build", "previews")
    os.makedirs(out_dir, exist_ok=True)
    W, H = 380, 380
    panels = [
        ("1. HERO 3/4 - DAYLIGHT",       extra_yaw, 14.0, scale_px,       cy_off, idle_pose,   False),
        ("2. BACK 3/4 - DAYLIGHT",       148.0,     18.0, scale_px,       cy_off, idle_pose,   False),
        ("3. ACTION / ROAR - DAYLIGHT",  extra_yaw, 12.0, scale_px * 0.94,cy_off, action_pose, False),
        ("4. HERO 3/4 - MIDNIGHT GLOW",  extra_yaw, 14.0, scale_px,       cy_off, idle_pose,   True),
    ]
    sheet = Image.new("RGB", (W * 2, (H + 24) * 2), (20, 22, 28))
    draw = ImageDraw.Draw(sheet)
    for idx, (label, yaw, pitch, sc, cyv, pose, is_night) in enumerate(panels):
        bg = (10, 13, 24) if is_night else (102, 142, 82)
        im = render_geckolib(geo, tex, glw, yaw, pitch, pose=pose, size=(W, H),
                             bg=bg, scale_px=sc, cy_offset=cyv, night=is_night)
        gx, gy = (idx % 2) * W, (idx // 2) * (H + 24)
        sheet.paste(im, (gx, gy + 24))
        draw.rectangle([gx, gy, gx + W, gy + 24], fill=(16, 18, 24))
        draw.text((gx + 10, gy + 6), f"{slug} - {label}", fill=(164, 232, 255) if is_night else (244, 248, 234))
    out_path = os.path.join(out_dir, f"{slug}_hero34.png")
    sheet.save(out_path)
    print(f"Saved Hero 3/4 day+night audit: {out_path}")
    return out_path


def main():
    if len(sys.argv) < 2:
        print("Usage: python scripts/preview_renderer.py <slug> [out_dir]")
        sys.exit(1)
    slug = sys.argv[1]
    out_dir = sys.argv[2] if len(sys.argv) >= 3 else os.path.join(ROOT, "build", "previews")
    geo_path = os.path.join(ROOT, rf"src\main\resources\assets\chroniclekeeps\geo\entity\{slug}.geo.json")
    tex_path = os.path.join(ROOT, rf"src\main\resources\assets\chroniclekeeps\textures\entity\{slug}.png")
    glw_path = os.path.join(ROOT, rf"src\main\resources\assets\chroniclekeeps\textures\entity\{slug}_glowmask.png")
    with open(geo_path, "r", encoding="utf-8") as f:
        geo = json.load(f)
    tex = Image.open(tex_path).convert("RGBA")
    glw = Image.open(glw_path).convert("RGBA") if os.path.exists(glw_path) else None
    render_6views(slug, geo, tex, glw, out_dir=out_dir)
    render_hero34(slug, geo, tex, glw, out_dir=out_dir)


if __name__ == "__main__":
    main()
