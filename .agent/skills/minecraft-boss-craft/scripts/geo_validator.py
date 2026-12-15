#!/usr/bin/env python3
"""
Chronicle Keeps — Hard Geometry, UV, Rigging & Proportion Validator
Mandatory gate for all Boss/Mob 3D models (--type boss) and 3D Weapons (--type weapon).

Exit code:
  0 -> PASS (0 errors)
  1 -> FAIL (one or more hard ERROR violations; must fix before build/delivery)
"""

import argparse
import json
import math
import re
import sys
from pathlib import Path
from PIL import Image


# =============================================================================
# EXACT GECKOLIB 4.9.6 / BEDROCK ZYX KINEMATICS
# =============================================================================
def _rot_x(v, deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return (v[0], v[1] * c - v[2] * s, v[1] * s + v[2] * c)


def _rot_y(v, deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return (v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c)


def _rot_z(v, deg):
    r = math.radians(deg)
    c, s = math.cos(r), math.sin(r)
    return (v[0] * c - v[1] * s, v[0] * s + v[1] * c, v[2])


def apply_geo_rot(v, pivot, rot):
    vx, vy, vz = v[0] - pivot[0], v[1] - pivot[1], v[2] - pivot[2]
    vx, vy, vz = _rot_x((vx, vy, vz), -rot[0])
    vx, vy, vz = _rot_y((vx, vy, vz), -rot[1])
    vx, vy, vz = _rot_z((vx, vy, vz),  rot[2])
    return (vx + pivot[0], vy + pivot[1], vz + pivot[2])


def apply_bone_chain(pt, bchain, anim_pose=None):
    q = pt
    for anc in bchain:
        name = anc["name"]
        base_r = anc.get("rotation", [0.0, 0.0, 0.0])
        add_r = [0.0, 0.0, 0.0]
        add_p = [0.0, 0.0, 0.0]
        if anim_pose and name in anim_pose:
            if "rotation" in anim_pose[name]:
                add_r = anim_pose[name]["rotation"]
            if "position" in anim_pose[name]:
                add_p = anim_pose[name]["position"]
        tot_r = [base_r[0] + add_r[0], base_r[1] + add_r[1], base_r[2] + add_r[2]]
        if any(abs(v) > 1e-6 for v in tot_r):
            piv = anc.get("pivot", [0.0, 0.0, 0.0])
            ap = (-piv[0], piv[1], piv[2])
            q = apply_geo_rot(q, ap, tot_r)
        if any(abs(v) > 1e-6 for v in add_p):
            q = (q[0] - add_p[0], q[1] + add_p[1], q[2] + add_p[2])
    return q


def _extract_kf_vec(val):
    if isinstance(val, list) and len(val) == 3 and all(isinstance(x, (int, float)) for x in val):
        return [float(x) for x in val]
    if isinstance(val, dict):
        for k in ("vector", "post", "pre"):
            if k in val:
                return _extract_kf_vec(val[k])
    return None


def sample_clip(clip, t_val):
    pose = {}
    for bname, bdata in clip.get("bones", {}).items():
        bp = {}
        for ch in ("rotation", "position"):
            if ch not in bdata:
                continue
            raw = bdata[ch]
            vec_direct = _extract_kf_vec(raw)
            if vec_direct is not None:
                bp[ch] = vec_direct
                continue
            if not isinstance(raw, dict):
                continue
            kf = []
            for k, v in raw.items():
                try:
                    tk = float(k)
                except ValueError:
                    continue
                vec = _extract_kf_vec(v)
                if vec is not None:
                    kf.append((tk, vec))
            if not kf:
                continue
            kf.sort(key=lambda item: item[0])
            if t_val <= kf[0][0]:
                bp[ch] = list(kf[0][1])
            elif t_val >= kf[-1][0]:
                bp[ch] = list(kf[-1][1])
            else:
                for i in range(len(kf) - 1):
                    t0, v0 = kf[i]
                    t1, v1 = kf[i + 1]
                    if t0 <= t_val <= t1:
                        f = (t_val - t0) / max(1e-6, (t1 - t0))
                        bp[ch] = [v0[j] + (v1[j] - v0[j]) * f for j in range(3)]
                        break
        if bp:
            pose[bname] = bp
    return pose


def compute_bone_world_pts(geom, bone_names=None, anim_pose=None):
    bmap = {b["name"]: b for b in geom["bones"]}
    targets = bone_names if bone_names is not None else [b["name"] for b in geom["bones"]]
    pts = []
    for bn in targets:
        if bn not in bmap:
            continue
        b = bmap[bn]
        chain = []
        cur = b
        while cur is not None:
            chain.append(cur)
            cur = bmap.get(cur.get("parent"))
        for c in b.get("cubes", []):
            ox, oy, oz = c["origin"]
            sx, sy, sz = c["size"]
            inf = float(c.get("inflate", 0.0))
            x0, x1 = -(ox + sx + inf), -(ox - inf)
            y0, y1 = oy - inf, oy + sy + inf
            z0, z1 = oz - inf, oz + sz + inf
            c_rot, c_piv = c.get("rotation"), c.get("pivot")
            c_piv_gl = (-c_piv[0], c_piv[1], c_piv[2]) if c_piv else None
            for xx in (x0, x1):
                for yy in (y0, y1):
                    for zz in (z0, z1):
                        q = (xx, yy, zz)
                        if c_rot and c_piv_gl:
                            q = apply_geo_rot(q, c_piv_gl, c_rot)
                        q = apply_bone_chain(q, chain, anim_pose)
                        # Return in Bedrock space (X = -gl_x, Y = gl_y, Z = gl_z)
                        pts.append((-q[0], q[1], q[2]))
    return pts


def bbox_from_pts(pts):
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    zs = [p[2] for p in pts]
    return (min(xs), max(xs), min(ys), max(ys), min(zs), max(zs))


# =============================================================================
# UV RECT EXTRACTION (PER-FACE DICT + BEDROCK BOX UV)
# =============================================================================
def extract_cube_uv_rects(cube):
    uv = cube.get("uv")
    sx, sy, sz = cube["size"]
    rects = {}
    if isinstance(uv, dict):
        for fn in ("north", "south", "east", "west", "up", "down"):
            if fn not in uv:
                continue
            fspec = uv[fn]
            u0, v0 = fspec["uv"]
            uw, vh = fspec["uv_size"]
            rects[fn] = (u0, v0, uw, vh)
    elif isinstance(uv, list) and len(uv) == 2:
        u, v = uv[0], uv[1]
        dx = max(1, int(math.floor(sx)))
        dy = max(1, int(math.floor(sy)))
        dz = max(1, int(math.floor(sz)))
        rects = {
            "east":  (u,               v + dz, dz, dy),
            "north": (u + dz,          v + dz, dx, dy),
            "west":  (u + dz + dx,     v + dz, dz, dy),
            "south": (u + 2 * dz + dx, v + dz, dx, dy),
            "up":    (u + dz,          v,      dx, dz),
            "down":  (u + dz + dx,     v,      dx, dz),
        }
    return rects


def is_cutout_cube(bone_name, cube, cutout_tokens):
    bn = bone_name.lower()
    sx, sy, sz = cube["size"]
    min_dim = min(sx, sy, sz)
    if any(tok in bn for tok in cutout_tokens):
        return True
    # Thin alpha cutout card (<= 0.45u thickness) with foliage/cloth/cloud/fin/dragon mane semantics
    if min_dim <= 0.45 and any(k in bn for k in ("leaf", "leaves", "vine", "moss", "ribbon", "cloth", "cape", "banner", "feather", "wing", "petal", "fur", "flame", "trail", "cloud", "fin", "whisker", "mane")):
        return True
    return False


# =============================================================================
# CORE VALIDATION ENGINE
# =============================================================================
class AuditReport:
    def __init__(self):
        self.errors = []
        self.warnings = []
        self.metrics = []

    def err(self, code, msg):
        self.errors.append(f"[{code}] {msg}")

    def warn(self, code, msg):
        self.warnings.append(f"[{code}] {msg}")

    def info(self, msg):
        self.metrics.append(msg)


def validate_uv_and_textures(geom, albedo_img, emis_img, cutout_tokens, report):
    desc = geom["description"]
    tw, th = int(desc["texture_width"]), int(desc["texture_height"])
    aw, ah = albedo_img.size
    if (tw, th) != (aw, ah):
        report.err("TEX_DIM_MISMATCH", f"geo declares {tw}x{th} but albedo PNG is {aw}x{ah}")

    if emis_img is not None and emis_img.size != (aw, ah):
        report.err("EMIS_DIM_MISMATCH", f"emissive PNG is {emis_img.size}, expected {aw}x{ah}")

    pix = albedo_img.convert("RGBA").load()
    total_faces = 0
    oob_faces = 0
    trans_faces = 0
    black_faces = 0
    missing_face_cubes = 0

    for b in geom["bones"]:
        bname = b["name"]
        for ci, c in enumerate(b.get("cubes", [])):
            rects = extract_cube_uv_rects(c)
            if not rects:
                missing_face_cubes += 1
                report.err("MISSING_UV", f"bone={bname} cube[{ci}] has no valid UV definition")
                continue

            cutout = is_cutout_cube(bname, c, cutout_tokens)
            sx, sy, sz = c["size"]
            face_dims = {
                "north": (sx, sy), "south": (sx, sy),
                "east":  (sz, sy), "west":  (sz, sy),
                "up":    (sx, sz), "down":  (sx, sz),
            }

            for fn, (u0, v0, uw, vh) in rects.items():
                total_faces += 1
                # Handle negative uv_size (flipped UV in Bedrock)
                x_start = int(math.floor(min(u0, u0 + uw)))
                x_end   = int(math.ceil(max(u0, u0 + uw)))
                y_start = int(math.floor(min(v0, v0 + vh)))
                y_end   = int(math.ceil(max(v0, v0 + vh)))

                if x_start < 0 or y_start < 0 or x_end > aw or y_end > ah:
                    oob_faces += 1
                    report.err("UV_OUT_OF_BOUNDS", f"bone={bname} cube[{ci}].{fn} UV [{x_start}:{x_end}, {y_start}:{y_end}] exceeds {aw}x{ah}")
                    continue

                # Skip degenerate 0-area geometric faces (e.g., thin 0-thickness planes on edge faces)
                fdim = face_dims.get(fn, (1.0, 1.0))
                if fdim[0] < 1e-4 or fdim[1] < 1e-4 or x_end <= x_start or y_end <= y_start:
                    continue

                tot_px = (x_end - x_start) * (y_end - y_start)
                opaque_px = 0
                black_px = 0
                for py in range(y_start, y_end):
                    for px in range(x_start, x_end):
                        r, g, b_c, a = pix[px, py]
                        if a >= 128:
                            opaque_px += 1
                            # Pitch-black pixel check (dead shadow void / unlit box face)
                            if max(r, g, b_c) < 22 and (0.299 * r + 0.587 * g + 0.114 * b_c) < 18.0:
                                black_px += 1

                opaque_ratio = opaque_px / max(1, tot_px)
                if not cutout and opaque_ratio < 0.98:
                    trans_faces += 1
                    report.err(
                        "TRANSPARENT_FACE",
                        f"bone={bname} cube[{ci}].{fn} solid face hits transparent pixels ({opaque_px}/{tot_px} opaque; UV=[{x_start},{y_start},{x_end-x_start}x{y_end-y_start}])"
                    )

                if opaque_px > 0:
                    black_ratio = black_px / opaque_px
                    if black_ratio >= 0.90:
                        black_faces += 1
                        report.err(
                            "BLACK_FACE",
                            f"bone={bname} cube[{ci}].{fn} is {100.0*black_ratio:.1f}% pitch-black ({black_px}/{opaque_px} px; UV=[{x_start},{y_start},{x_end-x_start}x{y_end-y_start}])"
                        )

    # Check for coplanar Z-fighting duplicate cubes inside same bone
    zfight_pairs = 0
    for b in geom["bones"]:
        cubes = b.get("cubes", [])
        for i in range(len(cubes)):
            for j in range(i + 1, len(cubes)):
                c1, c2 = cubes[i], cubes[j]
                if c1.get("rotation") != c2.get("rotation"):
                    continue
                if all(abs(c1["origin"][k] - c2["origin"][k]) < 0.02 for k in range(3)) and \
                   all(abs(c1["size"][k] - c2["size"][k]) < 0.02 for k in range(3)):
                    zfight_pairs += 1
                    report.err("Z_FIGHTING_COPLANAR", f"bone={b['name']} cube[{i}] and cube[{j}] have identical coplanar bounds (Z-fighting risk)")

    # Emissive audit (if supplied)
    if emis_img is not None:
        epix = emis_img.convert("RGBA").load()
        active = []
        for y in range(ah):
            for x in range(aw):
                r, g, b_c, a = epix[x, y]
                if a > 16:
                    lum = 0.299 * r + 0.587 * g + 0.114 * b_c
                    active.append((r, g, b_c, a, lum))
        cov = len(active) / max(1, aw * ah)
        if cov > 0.85:
            report.err("EMISSIVE_OVERCOVERAGE", f"Emissive covers {100.0*cov:.1f}% of atlas — likely leaking onto non-glowing stone/armor!")
        if len(active) >= 64:
            lums = [p[4] for p in active]
            mean_l = sum(lums) / len(lums)
            std_l = math.sqrt(sum((v - mean_l) ** 2 for v in lums) / len(lums))
            if std_l < 3.5 and mean_l > 235.0:
                report.warn("EMISSIVE_FLAT_WHITE", f"Emissive looks flat blown-out white (mean_lum={mean_l:.1f}, std={std_l:.2f}); preserve facet contrast")
        report.info(f"EMISSIVE: {len(active)} active px ({100.0*cov:.1f}% of {aw}x{ah})")

    report.info(
        f"UV_AUDIT: faces={total_faces} oob={oob_faces} trans={trans_faces} black={black_faces} zfight={zfight_pairs} missing_uv={missing_face_cubes}"
    )


def validate_boss_geometry(geom, anim_doc, args, report):
    bmap = {b["name"]: b for b in geom["bones"]}
    all_pts = compute_bone_world_pts(geom)
    if not all_pts:
        report.err("EMPTY_MODEL", "Boss geometry contains zero cube vertices")
        return

    x0, x1, y0, y1, z0, z1 = bbox_from_pts(all_pts)
    report.info(f"BOSS_BOUNDS: X=[{x0:.2f},{x1:.2f}] ({x1-x0:.2f}u) Y=[{y0:.2f},{y1:.2f}] ({y1-y0:.2f}u) Z=[{z0:.2f},{z1:.2f}] ({z1-z0:.2f}u)")

    # 1. Ground contact / floating clearance
    if args.floating_boss:
        if y0 < 1.5:
            report.err("FLOATING_GROUND_CLIP", f"Floating boss bind Y_min={y0:.2f}u < 1.50u (too close to floor Y=0.0)")
    else:
        if y0 < -0.35:
            report.err("GROUND_SINK", f"Grounded boss sinks below Y=0.0 (Y_min={y0:.2f}u)")
        elif y0 > 0.75:
            report.err("GROUND_FLOAT", f"Grounded boss floats above floor Y=0.0 (Y_min={y0:.2f}u); pass --floating-boss if intentional")

    # 2. Stray cube far from owning bone pivot
    for b in geom["bones"]:
        piv = b.get("pivot", [0.0, 0.0, 0.0])
        for ci, c in enumerate(b.get("cubes", [])):
            cx = c["origin"][0] + c["size"][0] * 0.5
            cy = c["origin"][1] + c["size"][1] * 0.5
            cz = c["origin"][2] + c["size"][2] * 0.5
            dist = math.sqrt((cx - piv[0]) ** 2 + (cy - piv[1]) ** 2 + (cz - piv[2]) ** 2)
            # Exclude long weapon shafts/blades from short-pivot check
            max_allowed = 42.0 if any(k in b["name"].lower() for k in ("spear", "lance", "halberd", "weapon", "sword", "staff", "tail", "wing", "anchor", "chain")) else 28.0
            if dist > max_allowed:
                report.err("STRAY_CUBE", f"bone={b['name']} cube[{ci}] center is {dist:.2f}u away from its pivot {piv} (max {max_allowed:.1f}u)")

    # 3. Torso depth / width ratio (anti-flat-board check)
    if args.torso_bones:
        t_bones = [bn.strip() for bn in args.torso_bones.split(",") if bn.strip() in bmap]
    else:
        t_bones = [
            b["name"] for b in geom["bones"]
            if b.get("cubes") and any(k in b["name"].lower() for k in ("torso", "chest", "body", "amethyst_core", "calcite_crust", "shell_", "rib", "abdomen", "pelvis", "waist"))
            and not re.search(r"(^|_)(float|root|arm|arms|forearm|leg|head|neck|shoulder|weapon|spear|tail)(_|$)", b["name"].lower())
        ]
    if t_bones:
        t_pts = compute_bone_world_pts(geom, t_bones)
        if t_pts:
            tx0, tx1, _, _, tz0, tz1 = bbox_from_pts(t_pts)
            tw_u = tx1 - tx0
            td_u = tz1 - tz0
            ratio = td_u / max(1e-5, tw_u)
            report.info(f"TORSO_DEPTH: bones={len(t_bones)} width_x={tw_u:.2f}u depth_z={td_u:.2f}u ratio={100.0*ratio:.1f}% (min {100.0*args.min_torso_depth_ratio:.1f}%)")
            if ratio < args.min_torso_depth_ratio:
                report.err(
                    "TORSO_TOO_FLAT",
                    f"Torso depth_z/width_x = {100.0*ratio:.1f}% ({td_u:.2f}u / {tw_u:.2f}u) < required {100.0*args.min_torso_depth_ratio:.1f}% (flat-board silhouette!)"
                )
    else:
        report.warn("TORSO_NOT_DETECTED", "No torso bones matched auto-filter; pass --torso-bones to enforce depth ratio")

    # 4. Joint-chain collinear X/Z axis alignment
    chains = []
    if args.arm_chains:
        for grp in args.arm_chains.split(";"):
            ch = [n.strip() for n in grp.split(",") if n.strip()]
            if len(ch) >= 2:
                chains.append((ch, args.max_joint_drift))
    else:
        # Auto-discover standard left/right arm chains
        for suf in ("_l", "_r", "_left", "_right"):
            found = []
            for prefix_group in (
                ("shoulder", "pauldron"),
                ("elbow_crystal", "elbow"),
                ("forearm", "lower_arm", "arm_lower"),
                ("hand", "fist", "gauntlet"),
            ):
                for pfx in prefix_group:
                    cand = f"{pfx}{suf}"
                    if cand in bmap and bmap[cand].get("cubes"):
                        found.append(cand)
                        break
            if len(found) >= 2:
                chains.append((found, args.max_joint_drift))

    for ch, tol in chains:
        centers = []
        for bn in ch:
            if bn not in bmap or not bmap[bn].get("cubes"):
                report.err("MISSING_CHAIN_BONE", f"Chain bone '{bn}' missing or has no cubes")
                continue
            bx0, bx1, _, _, bz0, bz1 = bbox_from_pts(compute_bone_world_pts(geom, [bn]))
            centers.append((bn, (bx0 + bx1) * 0.5, (bz0 + bz1) * 0.5))
        if len(centers) >= 2:
            xs = [c[1] for c in centers]
            zs = [c[2] for c in centers]
            dx = max(xs) - min(xs)
            dz = max(zs) - min(zs)
            summary = " ".join(f"{n}=({cx:.3f},{cz:.3f})" for n, cx, cz in centers)
            report.info(f"JOINT_CHAIN: {summary} | dx={dx:.4f}u dz={dz:.4f}u (max {tol:.3f}u)")
            if dx > tol:
                report.err("JOINT_AXIS_MISALIGN_X", f"Chain {ch} X drift={dx:.4f}u > {tol:.3f}u ({summary})")
            if dz > tol:
                report.err("JOINT_AXIS_MISALIGN_Z", f"Chain {ch} Z drift={dz:.4f}u > {tol:.3f}u ({summary})")

    # 5. Animation clip checks (ZERO head keys + idle floor clearance)
    if anim_doc is not None:
        anims = anim_doc.get("animations", {})
        for cname, clip in anims.items():
            cbones = clip.get("bones", {})
            if args.no_head_keys and "head" in cbones:
                report.err("HEAD_KEYFRAME_CONFLICT", f"Clip '{cname}' animates 'head' bone (conflicts with GeckoLib head look-tracking!)")
            for bn in cbones:
                if bn not in bmap:
                    report.warn("UNKNOWN_ANIM_BONE", f"Clip '{cname}' references unknown bone '{bn}'")
            if "idle" in cname.lower():
                length = float(clip.get("animation_length", 2.0))
                steps = 16
                min_idle_y = 1e9
                for i in range(steps + 1):
                    t = length * (i / steps)
                    pose = sample_clip(clip, t)
                    pts = compute_bone_world_pts(geom, anim_pose=pose)
                    if pts:
                        min_idle_y = min(min_idle_y, min(p[1] for p in pts))
                report.info(f"IDLE_CLEARANCE ({cname}): Y_min={min_idle_y:.2f}u")
                if args.floating_boss and min_idle_y < 1.5:
                    report.err("IDLE_GROUND_CLIP", f"Floating boss dips to Y_min={min_idle_y:.2f}u < 1.50u in '{cname}' (weapon or spire clips floor!)")
                elif not args.floating_boss and min_idle_y < -0.5:
                    report.err("IDLE_GROUND_CLIP", f"Grounded boss pierces floor to Y_min={min_idle_y:.2f}u in '{cname}'")


def validate_weapon_geometry(geom, anim_doc, mirror_geom, args, report):
    bmap = {b["name"]: b for b in geom["bones"]}
    all_pts = compute_bone_world_pts(geom)
    if not all_pts:
        report.err("EMPTY_WEAPON", "Weapon geometry contains zero cube vertices")
        return

    x0, x1, y0, y1, z0, z1 = bbox_from_pts(all_pts)
    w_x, h_y, l_z = x1 - x0, y1 - y0, z1 - z0
    dims_sorted = sorted([w_x, h_y, l_z])
    max_len = dims_sorted[2]
    cross_a, cross_b = dims_sorted[0], dims_sorted[1]
    report.info(f"WEAPON_BOUNDS: X=[{x0:.2f},{x1:.2f}]({w_x:.2f}u) Y=[{y0:.2f},{y1:.2f}]({h_y:.2f}u) Z=[{z0:.2f},{z1:.2f}]({l_z:.2f}u)")

    # Auto-classify weapon kind if 'auto'
    wkind = args.weapon_kind
    if wkind == "auto":
        joined = (args.geo.stem + " " + " ".join(bmap.keys())).lower()
        if any(k in joined for k in ("gauntlet", "fist", "glove", "cuff", "knuckle", "claw")):
            wkind = "gauntlet"
        elif any(k in joined for k in ("spear", "lance", "halberd", "glaive", "polearm", "trident", "staff", "khopesh")):
            wkind = "polearm"
        else:
            wkind = "blade"
    report.info(f"WEAPON_KIND: {wkind}")

    # Root/grip pivot proximity check (prevents floating detached weapon in player's hand)
    root_piv = geom["bones"][0].get("pivot", [0.0, 0.0, 0.0])
    cx, cy, cz = (x0 + x1) * 0.5, (y0 + y1) * 0.5, (z0 + z1) * 0.5
    # Verify root pivot lies within expanded weapon bbox (margin 4.0u)
    if not (x0 - 4.0 <= root_piv[0] <= x1 + 4.0 and y0 - 4.0 <= root_piv[1] <= y1 + 4.0 and z0 - 4.0 <= root_piv[2] <= z1 + 4.0):
        report.err("WEAPON_PIVOT_DETACHED", f"Root pivot {root_piv} lies far outside weapon bounds X=[{x0:.1f},{x1:.1f}] Y=[{y0:.1f},{y1:.1f}] Z=[{z0:.1f},{z1:.1f}]")

    if wkind == "gauntlet":
        # Gauntlet strict dimensions:
        #   - Forearm cuff + vine cross-section <= max_gauntlet_width (default 5.60u, prevents shoulder/cape clipping!)
        #   - Overall fist + dorsal gem relief cross-section <= max_gauntlet_width + 0.60u (6.20u)
        #   - Total length <= max_gauntlet_length (default 9.50u)
        cuff_bones = [bn for bn in bmap if any(k in bn.lower() for k in ("cuff", "sleeve", "wrist", "vine", "forearm")) and bmap[bn].get("cubes")]
        if cuff_bones:
            cx0, cx1, cy0, cy1, cz0, cz1 = bbox_from_pts(compute_bone_world_pts(geom, cuff_bones))
            cuff_dims = sorted([cx1 - cx0, cy1 - cy0, cz1 - cz0])
            cuff_a, cuff_b = cuff_dims[0], cuff_dims[1]
            report.info(f"GAUNTLET_CUFF_SECTION: {cuff_a:.2f}u x {cuff_b:.2f}u (limit <= {args.max_gauntlet_width:.2f}u)")
            if cuff_a > args.max_gauntlet_width or cuff_b > args.max_gauntlet_width:
                report.err(
                    "GAUNTLET_CUFF_TOO_BULKY",
                    f"Gauntlet cuff/forearm cross-section {cuff_a:.2f}u x {cuff_b:.2f}u exceeds {args.max_gauntlet_width:.2f}u (risk swallowing shoulder / clipping cape!)"
                )
        overall_limit = args.max_gauntlet_width + 0.60
        if cross_a > overall_limit or cross_b > overall_limit:
            report.err(
                "GAUNTLET_TOO_BULKY",
                f"Gauntlet overall cross-section {cross_a:.2f}u x {cross_b:.2f}u exceeds {overall_limit:.2f}u"
            )
        if max_len > args.max_gauntlet_length:
            report.err(
                "GAUNTLET_TOO_LONG",
                f"Gauntlet total length {max_len:.2f}u exceeds {args.max_gauntlet_length:.2f}u (risk reaching shoulder!)"
            )
        # Check accessory bones (vines/chains/straps) don't protrude wildly beyond cuff body
        acc_bones = [bn for bn in bmap if any(k in bn.lower() for k in ("vine", "chain", "strap", "moss")) and bmap[bn].get("cubes")]
        body_bones = [bn for bn in bmap if bn not in acc_bones and bmap[bn].get("cubes")]
        if acc_bones and body_bones:
            bx0, bx1, by0, by1, bz0, bz1 = bbox_from_pts(compute_bone_world_pts(geom, body_bones))
            ax0, ax1, ay0, ay1, az0, az1 = bbox_from_pts(compute_bone_world_pts(geom, acc_bones))
            protrude = max(bx0 - ax0, ax1 - bx1, by0 - ay0, ay1 - by1, bz0 - az0, az1 - bz1, 0.0)
            report.info(f"GAUNTLET_ACCESSORY_PROTRUSION: {protrude:.3f}u (limit <= 0.65u including thin leaves)")
            if protrude > 0.65:
                report.err("ACCESSORY_PROTRUSION", f"Vine/chain accessories stick out {protrude:.2f}u beyond gauntlet shell (limit <= 0.65u; clips cape/body!)")

        # Dual-hand exact per-bone X-mirror check if --mirror-geo provided
        if mirror_geom is not None:
            m_pts = compute_bone_world_pts(mirror_geom)
            mx0, mx1, my0, my1, mz0, mz1 = bbox_from_pts(m_pts)
            if abs(mx0 - (-x1)) > 0.20 or abs(mx1 - (-x0)) > 0.20:
                report.err("MIRROR_ASYMMETRY_X", f"Mirror X mismatch: primary=[{x0:.2f},{x1:.2f}] vs mirror=[{mx0:.2f},{mx1:.2f}] (expected [{-x1:.2f},{-x0:.2f}])")
            if abs(my0 - y0) > 0.20 or abs(my1 - y1) > 0.20 or abs(mz0 - z0) > 0.20 or abs(mz1 - z1) > 0.20:
                report.err("MIRROR_ASYMMETRY_YZ", "Mirror Y/Z bounds diverge from primary hand")

            # Per-bone X-center check catches identical right-hand clone even when cuff is X-symmetric!
            mbmap = {b["name"]: b for b in mirror_geom["bones"]}
            asym_bones_checked = 0
            for bn, b in bmap.items():
                if not b.get("cubes") or bn not in mbmap or not mbmap[bn].get("cubes"):
                    continue
                px0, px1, _, _, _, _ = bbox_from_pts(compute_bone_world_pts(geom, [bn]))
                qx0, qx1, _, _, _, _ = bbox_from_pts(compute_bone_world_pts(mirror_geom, [bn]))
                pcx = (px0 + px1) * 0.5
                qcx = (qx0 + qx1) * 0.5
                if abs(pcx) > 0.25:
                    asym_bones_checked += 1
                    if abs(qcx - (-pcx)) > 0.20:
                        report.err("MIRROR_BONE_NOT_FLIPPED", f"Bone '{bn}' center X is {pcx:+.2f} in primary and {qcx:+.2f} in mirror (expected {-pcx:+.2f}; thumb/finger not mirrored!)")
            report.info(f"MIRROR_CHECK: primary_X=[{x0:.2f},{x1:.2f}] mirror_X=[{mx0:.2f},{mx1:.2f}] asym_bones_verified={asym_bones_checked}")

    elif wkind in ("blade", "polearm"):
        # Multi-tier blade edge bevel check (minimum 2 thickness/width steps so blade isn't a crude rectangular plank)
        blade_bones = [bn for bn in bmap if any(k in bn.lower() for k in ("blade", "edge", "head", "tip", "spearhead", "khopesh", "axe")) and bmap[bn].get("cubes")]
        if blade_bones:
            b_cubes = [c for bn in blade_bones for c in bmap[bn].get("cubes", [])]
            thicks = sorted(set(round(min(c["size"]), 2) for c in b_cubes))
            report.info(f"BLADE_THICKNESS_TIERS: {thicks} across {len(b_cubes)} blade cubes")
            if len(b_cubes) < 2 or len(thicks) < 2:
                report.err("FLAT_BOX_BLADE", f"Blade bones {blade_bones} lack 2-tier thickness bevel (found thickness tiers={thicks}, cubes={len(b_cubes)})")

        if wkind == "polearm":
            shaft_bones = [bn for bn in bmap if any(k in bn.lower() for k in ("shaft", "handle", "pole", "haft")) and bmap[bn].get("cubes")]
            if shaft_bones and blade_bones:
                sx0, sx1, sy0, sy1, sz0, sz1 = bbox_from_pts(compute_bone_world_pts(geom, shaft_bones))
                bx0, bx1, by0, by1, bz0, bz1 = bbox_from_pts(compute_bone_world_pts(geom, blade_bones))
                shaft_len = max(sx1 - sx0, sy1 - sy0, sz1 - sz0)
                blade_len = max(bx1 - bx0, by1 - by0, bz1 - bz0)
                ratio = blade_len / max(1e-5, max_len)
                report.info(f"POLEARM_BALANCE: total={max_len:.2f}u shaft={shaft_len:.2f}u blade={blade_len:.2f}u (blade/total={100.0*ratio:.1f}%)")
                if ratio < 0.18 or ratio > 0.72:
                    report.err("POLEARM_PROPORTION", f"Blade-to-total ratio {100.0*ratio:.1f}% outside balanced 18%–72% range")

        if anim_doc is not None:
            for cname, clip in anim_doc.get("animations", {}).items():
                if "idle" in cname.lower():
                    length = float(clip.get("animation_length", 2.0))
                    min_y = min(
                        min(p[1] for p in compute_bone_world_pts(geom, anim_pose=sample_clip(clip, length * i / 12.0)))
                        for i in range(13)
                    )
                    report.info(f"WEAPON_IDLE_Y_MIN ({cname}): {min_y:.2f}u")
                    if min_y < -2.0:
                        report.err("WEAPON_IDLE_GROUND_CLIP", f"Weapon dips to Y_min={min_y:.2f}u in '{cname}'")


def validate_server_split_and_no_magic_circles(java_root, report):
    bad_client_imports = []
    banned_circle_hits = []
    import_re = re.compile(r"^\s*import\s+net\.minecraft\.client\.", re.MULTILINE)
    banned_re = re.compile(r"\b(magic_circle|rune_circle|floor_sigil|ritual_circle_decal)\b", re.IGNORECASE)

    for jf in Path(java_root).rglob("*.java"):
        rel = str(jf.relative_to(java_root)).replace("\\", "/")
        txt = jf.read_text(encoding="utf-8", errors="ignore")
        is_client = ("/client/" in rel or rel.endswith("ClientMod.java") or jf.name.endswith("Renderer.java") or jf.name.endswith("Model.java"))
        if not is_client and import_re.search(txt):
            # Ignore client-only GeckoLib renderer registration guarded by @Environment(EnvType.CLIENT) inside GeoItem unless top-level import
            bad_client_imports.append(rel)
        if banned_re.search(txt):
            banned_circle_hits.append(rel)

    if bad_client_imports:
        report.err("CLIENT_IMPORT_ON_SERVER", f"Server/common Java files import net.minecraft.client.*: {bad_client_imports}")
    if banned_circle_hits:
        report.err("BANNED_MAGIC_CIRCLE", f"Banned floor magic-circle references detected in: {banned_circle_hits}")
    report.info(f"SERVER_SPLIT_AUDIT: bad_imports={len(bad_client_imports)} banned_circles={len(banned_circle_hits)}")


def main():
    ap = argparse.ArgumentParser(description="Chronicle Keeps 3D Geometry, UV & Rig Validator")
    ap.add_argument("--type", required=True, choices=["boss", "weapon"], help="Asset class to validate")
    ap.add_argument("--geo", required=True, type=Path, help="Path to .geo.json")
    ap.add_argument("--tex", "--texture", dest="tex", required=True, type=Path, help="Path to main albedo .png")
    ap.add_argument("--emis", type=Path, default=None, help="Optional path to _emissive.png")
    ap.add_argument("--anim", type=Path, default=None, help="Optional path to .animation.json")
    ap.add_argument("--mirror-geo", type=Path, default=None, help="Optional paired opposite-hand .geo.json (weapons)")
    ap.add_argument("--weapon-kind", default="auto", choices=["auto", "gauntlet", "blade", "polearm"])
    ap.add_argument("--floating-boss", "--floating", dest="floating_boss", action="store_true", help="Boss hovers above ground (enforces Y_min >= 1.5u)")
    ap.add_argument("--min-torso-depth-ratio", type=float, default=0.55, help="Min torso depth_z / width_x (use 0.72 for monolith/geode bosses)")
    ap.add_argument("--torso-bones", default="", help="Comma-separated torso bone names")
    ap.add_argument("--arm-chains", default="", help="Semicolon-separated limb bone chains (e.g. 'shoulder_l,elbow_l,forearm_l,hand_l;shoulder_r,...')")
    ap.add_argument("--max-joint-drift", type=float, default=0.05, help="Max allowed X/Z axis drift across linked limb chain (units)")
    ap.add_argument("--no-head-keys", action="store_true", default=True, help="Reject animations with keyframes on 'head' bone")
    ap.add_argument("--allow-head-keys", action="store_false", dest="no_head_keys", help="Permit animations with keyframes on 'head'")
    ap.add_argument("--max-gauntlet-width", type=float, default=5.60, help="Max gauntlet cross-section width/height (units)")
    ap.add_argument("--max-gauntlet-length", type=float, default=9.50, help="Max gauntlet total length (units)")
    ap.add_argument("--cutout-bones", default="vine_wraps,leaves,foliage,leaf,moss_fringe,ribbon,cloud_fin,feather,mane,whisker", help="Comma-separated bone substrings allowed to have alpha cutout pixels")
    ap.add_argument("--check-server-split", type=Path, default=None, help="Optional Java src root to audit Client/Server import isolation")
    args = ap.parse_args()

    geo_doc = json.loads(args.geo.read_text(encoding="utf-8"))
    geom = geo_doc["minecraft:geometry"][0]
    albedo_img = Image.open(args.tex)
    emis_img = Image.open(args.emis) if args.emis and args.emis.exists() else None
    anim_doc = json.loads(args.anim.read_text(encoding="utf-8")) if args.anim and args.anim.exists() else None
    mirror_geom = json.loads(args.mirror_geo.read_text(encoding="utf-8"))["minecraft:geometry"][0] if args.mirror_geo and args.mirror_geo.exists() else None

    cutout_tokens = [t.strip().lower() for t in args.cutout_bones.split(",") if t.strip()]
    report = AuditReport()

    validate_uv_and_textures(geom, albedo_img, emis_img, cutout_tokens, report)
    if args.type == "boss":
        validate_boss_geometry(geom, anim_doc, args, report)
    else:
        validate_weapon_geometry(geom, anim_doc, mirror_geom, args, report)

    if args.check_server_split:
        validate_server_split_and_no_magic_circles(args.check_server_split, report)

    print(f"=== GEO_VALIDATOR [{args.type.upper()}] {args.geo.name} ===")
    for m in report.metrics:
        print(f"  INFO  {m}")
    for w in report.warnings:
        print(f"  WARN  {w}")
    for e in report.errors:
        print(f"  ERROR {e}")

    if report.errors:
        print(f"RESULT: FAIL ({len(report.errors)} errors, {len(report.warnings)} warnings)")
        sys.exit(1)
    else:
        print(f"RESULT: PASS (0 errors, {len(report.warnings)} warnings)")
        sys.exit(0)


if __name__ == "__main__":
    main()
