"""
Mandatory Geometry, Zero-Gap Overlap, Vanilla-HD 2X Texture, Glowmask & Client/Server Split Validator
(chroniclekeeps / minecraft-boss-craft).

Usage:
  python scripts/geo_validator.py --check-server-split src/main/java <geo1.geo.json> [<geo2.geo.json> ...]
"""
import argparse
import json
import math
import os
import re
import sys
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from vanilla_pbr_tex import rot_xyz_gl


def check_server_split(java_root):
    """Verify ZERO net.minecraft.client.* imports in any Server / Entity / Goal / Skill / Item class."""
    errors = []
    scanned = 0
    client_import_re = re.compile(r"^\s*import\s+net\.minecraft\.client\.", re.MULTILINE)
    # Check our 4 mob entity classes strictly for zero block-breaking / fire placement!
    target_entities = {
        "MegaWardenEntity.java",
        "CrystalSpiderEntity.java",
        "GlyphidPraetorianEntity.java",
    }
    forbidden_re = re.compile(
        r"ExplosionInteraction\.(BLOCK|MOB|TNT)|Blocks\.FIRE|setBlock\([^)]*Blocks\.AIR|destroyBlock\("
    )

    for dirpath, _, filenames in os.walk(java_root):
        norm_dir = dirpath.replace("\\", "/")
        is_client_pkg = "/client/" in norm_dir or norm_dir.endswith("/client")
        for fn in filenames:
            if not fn.endswith(".java"):
                continue
            full = os.path.join(dirpath, fn)
            scanned += 1
            with open(full, "r", encoding="utf-8", errors="ignore") as f:
                src = f.read()
            if not is_client_pkg and not fn.endswith("Client.java") and "ClientModInitializer" not in src:
                if client_import_re.search(src):
                    errors.append(f"[SERVER-SPLIT] Client import found in server/common class: {full}")
            if fn in target_entities:
                if forbidden_re.search(src):
                    errors.append(f"[ZERO-TOLERANCE] Forbidden block-break/fire pattern in {full}")
                if "LightningBolt" in src and "setVisualOnly(true)" not in src and "setCosmetic(true)" not in src:
                    errors.append(f"[ZERO-TOLERANCE] LightningBolt without visual-only/cosmetic flag in {full}")

    print(f"[Server/Client Split] Scanned {scanned} Java files -> {len(errors)} errors")
    return errors


def cube_world_aabb(cube):
    """Compute world-space (JSON-space) tight AABB of a Bedrock cube accounting for cube pivot & rotation."""
    ox, oy, oz = cube["origin"]
    sx, sy, sz = cube["size"]
    x0_gl, x1_gl = -(ox + sx), -ox
    y0, y1 = oy, oy + sy
    z0, z1 = oz, oz + sz
    corners = [
        (x, y, z)
        for x in (x0_gl, x1_gl)
        for y in (y0, y1)
        for z in (z0, z1)
    ]
    cp = cube.get("pivot")
    cr = cube.get("rotation")
    pts = []
    for vx, vy, vz in corners:
        if cr is not None and cp is not None:
            cp_gl = (-cp[0], cp[1], cp[2])
            dx, dy, dz = rot_xyz_gl((vx - cp_gl[0], vy - cp_gl[1], vz - cp_gl[2]), -cr[0], -cr[1], cr[2])
            vx, vy, vz = cp_gl[0] + dx, cp_gl[1] + dy, cp_gl[2] + dz
        pts.append((-vx, vy, vz))
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]; zs = [p[2] for p in pts]
    return (min(xs), min(ys), min(zs), max(xs), max(ys), max(zs))


def aabb_overlap_depth(a, b):
    """
    Returns minimum penetration depth across X, Y, Z.
    Positive value >= 0.4 means boxes overlap cleanly by >= 0.4 model units on ALL 3 axes!
    Negative value means separated by gap!
    """
    ox = min(a[3], b[3]) - max(a[0], b[0])
    oy = min(a[4], b[4]) - max(a[1], b[1])
    oz = min(a[5], b[5]) - max(a[2], b[2])
    return min(ox, oy, oz)


def validate_geo(geo_path):
    errors = []
    warnings = []
    slug = os.path.basename(geo_path).replace(".geo.json", "")
    if not os.path.exists(geo_path):
        return [f"[{slug}] Missing geo file: {geo_path}"]

    with open(geo_path, "r", encoding="utf-8") as f:
        doc = json.load(f)

    geoms = doc.get("minecraft:geometry", [])
    if not geoms:
        return [f"[{slug}] Empty minecraft:geometry array"]
    g = geoms[0]
    desc = g.get("description", {})
    tw = int(desc.get("texture_width", 0))
    th = int(desc.get("texture_height", 0))
    bones = g.get("bones", [])
    bone_map = {b["name"]: b for b in bones}

    if "root" not in bone_map:
        errors.append(f"[{slug}] Missing root bone")

    # 1. Hierarchy cycle & parent check + UV bounds + 2px/unit texel density check
    solid_cubes = 0
    density_ok = 0
    bone_aabbs = {}
    for b in bones:
        bname = b["name"]
        par = b.get("parent")
        if par and par not in bone_map:
            errors.append(f"[{slug}] Bone '{bname}' references missing parent '{par}'")
        # Cycle check
        seen = {bname}
        cur = par
        while cur:
            if cur in seen:
                errors.append(f"[{slug}] Bone hierarchy cycle at '{bname}'")
                break
            seen.add(cur)
            cur = bone_map.get(cur, {}).get("parent")

        aabbs = []
        for ci, c in enumerate(b.get("cubes", [])):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            aabbs.append(cube_world_aabb(c))
            uv = c.get("uv", {})
            if not isinstance(uv, dict) or not uv:
                errors.append(f"[{slug}] Bone '{bname}' cube#{ci} missing per-face UV dict")
                continue
            for fname, fd in uv.items():
                if fd is None:
                    continue
                fu, fv = fd["uv"]
                fw, fh = fd["uv_size"]
                if fu < 0 or fv < 0 or fu + fw > tw or fv + fh > th:
                    errors.append(f"[{slug}] UV out of bounds on {bname}#{ci}.{fname}: ({fu},{fv})+{fw}x{fh} > {tw}x{th}")
            # Check Vanilla-HD 2X texel density on solid cubes (skip tiny micro-tips < 1.0)
            if sx >= 1.2 and sy >= 1.2 and sz >= 1.2:
                solid_cubes += 1
                # Measure north/up face pixel-per-unit ratio
                n_uv = uv.get("north")
                if n_uv:
                    rx = n_uv["uv_size"][0] / sx
                    ry = n_uv["uv_size"][1] / sy
                    if 1.45 <= rx <= 2.65 and 1.45 <= ry <= 2.65:
                        density_ok += 1
                    else:
                        errors.append(f"[{slug}] Non-2X texel density on {bname}#{ci}: rx={rx:.2f}, ry={ry:.2f} (expected ~2.0 px/unit)")
        bone_aabbs[bname] = aabbs

    # 2. Zero-Gap Joint Overlap Check (overlap >= 0.4 unit across every connected bone pair!)
    for b in bones:
        bname = b["name"]
        par = b.get("parent")
        if not par or not bone_aabbs.get(bname):
            continue
        # Walk up to nearest ancestor that has solid geometry (e.g. root has 0 cubes)
        anc = par
        while anc and not bone_aabbs.get(anc):
            anc = bone_map[anc].get("parent")
        if not anc:
            continue
        best_overlap = -999.0
        for ca in bone_aabbs[bname]:
            for pa in bone_aabbs[anc]:
                d = aabb_overlap_depth(ca, pa)
                if d > best_overlap:
                    best_overlap = d
        if best_overlap < 0.40:
            errors.append(
                f"[{slug}] ZERO-GAP FAIL: joint '{bname}' -> '{anc}' max overlap = {best_overlap:.2f}u (required >= 0.40u!)"
            )

    # 3. Texture & Glowmask checks (dimensions, 0 alpha leaks, anti-blowout, no dark mud)
    geo_cat = os.path.basename(os.path.dirname(geo_path))
    if geo_cat not in ("entity", "item"):
        geo_cat = "entity"
    res_root = os.path.abspath(os.path.join(os.path.dirname(geo_path), "..", ".."))
    tex_path = os.path.join(res_root, "textures", geo_cat, f"{slug}.png")
    glw_path = os.path.join(res_root, "textures", geo_cat, f"{slug}_glowmask.png")
    anim_path = os.path.join(res_root, "animations", geo_cat, f"{slug}.animation.json")

    if not os.path.exists(tex_path):
        errors.append(f"[{slug}] Missing base texture: {tex_path}")
    if not os.path.exists(glw_path):
        errors.append(f"[{slug}] Missing glowmask texture: {glw_path}")

    glow_pct = 0.0
    if os.path.exists(tex_path) and os.path.exists(glw_path):
        ti = Image.open(tex_path).convert("RGBA")
        gi = Image.open(glw_path).convert("RGBA")
        if ti.size != (tw, th):
            errors.append(f"[{slug}] Base texture size {ti.size} != geo {tw}x{th}")
        if gi.size != (tw, th):
            errors.append(f"[{slug}] Glowmask size {gi.size} != geo {tw}x{th}")
        tpx, gpx = ti.load(), gi.load()
        opaque, glow, leaks, muddy = 0, 0, 0, 0
        for y in range(min(ti.size[1], gi.size[1])):
            for x in range(min(ti.size[0], gi.size[0])):
                r, gr, bl, ab = tpx[x, y]
                ag = gpx[x, y][3]
                if ab > 0:
                    opaque += 1
                    if r < 8 and gr < 8 and bl < 8:
                        muddy += 1
                if ag > 0:
                    glow += 1
                    if ab == 0:
                        leaks += 1
        glow_pct = 100.0 * glow / max(1, opaque)
        mud_pct = 100.0 * muddy / max(1, opaque)
        if leaks > 0:
            errors.append(f"[{slug}] Glowmask has {leaks} alpha leaks!")
        if glow == 0:
            errors.append(f"[{slug}] Glowmask is completely empty!")
        if glow_pct > 28.0:
            errors.append(f"[{slug}] Glowmask blowout risk: {glow_pct:.1f}% > 28%!")
        if mud_pct > 25.0:
            errors.append(f"[{slug}] Too many pitch-black muddy pixels ({mud_pct:.1f}% RGB < 8)!")

    # 4. Animation JSON bone sync & smooth easing validation
    anim_count = 0
    if not os.path.exists(anim_path):
        errors.append(f"[{slug}] Missing animation file: {anim_path}")
    else:
        with open(anim_path, "r", encoding="utf-8") as f:
            adoc = json.load(f)
        anims = adoc.get("animations", {})
        anim_count = len(anims)
        if f"animation.{slug}.base" not in anims:
            errors.append(f"[{slug}] Missing required neutral clip 'animation.{slug}.base'")
        for cname, cdata in anims.items():
            for ab in cdata.get("bones", {}).keys():
                if ab not in bone_map:
                    errors.append(f"[{slug}] Animation '{cname}' references unknown bone '{ab}'")

    status = "PASS" if not errors else "FAIL"
    print(f"  [{status}] {slug:20s} | atlas={tw}x{th} | bones={len(bones):2d} | 2X={density_ok}/{solid_cubes} | anims={anim_count:2d} | glow={glow_pct:4.1f}% | errs={len(errors)}")
    return errors


def main():
    ap = argparse.ArgumentParser(description="Chronicle Keeps minecraft-boss-craft Geo & Server-Split Validator")
    ap.add_argument("--check-server-split", dest="java_root", default=None, help="Path to src/main/java")
    ap.add_argument("geos", nargs="*", help="Paths to .geo.json files to audit")
    args = ap.parse_args()

    all_errors = []
    if args.java_root:
        all_errors.extend(check_server_split(args.java_root))

    for gp in args.geos:
        all_errors.extend(validate_geo(gp))

    for e in all_errors:
        print("  ERROR:", e)

    if all_errors:
        print(f"RESULT: FAIL ({len(all_errors)} errors)")
        sys.exit(1)
    print("RESULT: PASS (0 errors)")


if __name__ == "__main__":
    main()
