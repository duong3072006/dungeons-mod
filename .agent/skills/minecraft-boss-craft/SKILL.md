---
name: minecraft-boss-craft
description: >-
  Mandatory engineering pipeline, automated geometry/UV audit gates, no-shader
  Vanilla HD texture library, 3-perspective weapon rendering standards, and
  pure-physical 3D VFX rules for building or editing any 3D Boss/Mob, 3D Weapon,
  GeckoLib 4 model/texture/animation, or combat skill in the Minecraft Fabric
  1.21.1 Chronicle Keeps mod (chroniclekeeps). Activate before creating,
  rebuilding, or modifying any boss entity, weapon item, .geo.json, .png
  texture, .animation.json, or combat VFX.
---

# Chronicle Keeps — Minecraft Boss & 3D Weapon Craft

Hard engineering standard for **Boss/Mob 3D** and **3D Weapons + Combat Skills** in `chroniclekeeps` (Minecraft Fabric 1.21.1, Java 21, GeckoLib 4.9.6). Every script in `./scripts/` is executable with `py -3.14` (Pillow + NumPy).

---

## 0. Mandatory Execution Gate (Zero-Skip Pipeline)

Execute in strict order for every Boss or Weapon deliverable. Never run `./gradlew.bat build` or report completion until Gates 2 and 3 pass cleanly.

1. **Generate assets using [vanilla_pbr_tex.py](./scripts/vanilla_pbr_tex.py):** Use `AtlasPacker` (per-face UV, 1px gutter), hue-shifted Vanilla HD painters, and `mirror_bones_x` for dual-hand weapons.
2. **Run hard automated validation via [geo_validator.py](./scripts/geo_validator.py):**
   - **Boss mode:**
     ```powershell
     py -3.14 .agent/skills/minecraft-boss-craft/scripts/geo_validator.py `
       --type boss --geo <model.geo.json> --tex <albedo.png> `
       --emis <emissive.png> --anim <model.animation.json> `
       --min-torso-depth-ratio 0.72 --floating-boss `
       --arm-chains "shoulder_l,elbow_crystal_l,forearm_l,hand_l;shoulder_r,elbow_crystal_r,forearm_r,hand_r"
     ```
     *(Omit `--floating-boss` for grounded bosses; adjust `--min-torso-depth-ratio` to `>= 0.50` for dragons / Eastern serpentine beasts, `>= 0.55` for slender quadrupeds, or `>= 0.72` for humanoid monolith/armored bosses.)*
   - **Weapon mode:**
     ```powershell
     py -3.14 .agent/skills/minecraft-boss-craft/scripts/geo_validator.py `
       --type weapon --weapon-kind gauntlet|blade|polearm `
       --geo <weapon_right.geo.json> --mirror-geo <weapon_left.geo.json> `
       --tex <albedo.png> --emis <emissive.png> --anim <weapon.animation.json>
     ```
   - **Gate rule:** If exit code != `0`, fix the generator script and re-run until output prints `RESULT: PASS (0 errors)`.
3. **Render & visually self-inspect via [preview_renderer.py](./scripts/preview_renderer.py):**
   ```powershell
   py -3.14 .agent/skills/minecraft-boss-craft/scripts/preview_renderer.py `
     --geo <model.geo.json> --tex <albedo.png> --emis <emissive.png> `
     --anim <model.animation.json> --clip idle --time 0.0 --ground-line `
     --out-prefix <artifact_dir>/preview_<name>
   ```
   Open both `<prefix>_6views.png` (`FRONT`, `BACK`, `LEFT`, `RIGHT`, `TOP`, `BOTTOM`) and `<prefix>_hero34.png` with `read_file`, compare side-by-side against any reference sheet, and fix silhouette/proportion/material flaws before proceeding.
4. **Build & JAR parity check:** Run `.\gradlew.bat build --no-daemon` (`BUILD SUCCESSFUL`, 0 errors) and verify packaged assets inside `build/libs/chroniclekeeps-1.0.0.jar` match `src/main/resources/` byte-for-byte. If `resourcepacks_out/` exists, sync updated textures/models there too.

---

## 1. Automated Geometry & UV Audit Contract (`scripts/geo_validator.py`)

`geo_validator.py` enforces hard `ERROR` failures on:

- **UV & Black-Face Prevention (Boss + Weapon):**
  - `TEX_DIM_MISMATCH` / `UV_OUT_OF_BOUNDS`: Atlas dimensions must match `texture_width`/`texture_height` and every face UV must stay strictly inside bounds.
  - `TRANSPARENT_FACE`: Solid non-cutout faces must be `>= 98%` opaque (`alpha >= 128`). Only explicit cutout bones (`vine_wraps`, `leaves`, `foliage`, `ribbon`) or thin alpha cards (`<= 0.15u`) may contain transparency.
  - `BLACK_FACE` & `Z_FIGHTING_COPLANAR`: Rejects any face with `>= 90%` pitch-black pixels (`max(R,G,B) < 22`, `lum < 18`) and blocks coplanar overlapping inner/outer cubes (prevents pitch-black gauntlet cuff interiors and black weapon flanks).
  - `EMISSIVE_OVERCOVERAGE`: Blocks emissive maps covering `> 85%` of the atlas (stone/armor must keep `alpha = 0` in `_emissive.png`).
- **Boss Rig & Form Checks (`--type boss`):**
  - `JOINT_AXIS_MISALIGN_X/Z`: Enforces collinear X/Z centers along linked limb chains (`shoulder -> elbow -> forearm -> hand`, default tolerance `<= 0.05u`).
  - `TORSO_TOO_FLAT`: Enforces `depth_z / width_x >= 0.55` (standard) or `>= 0.72` (octagonal/monolith bosses) to kill flat-board silhouettes.
  - `STRAY_CUBE`: Rejects cubes detached far from their owning bone pivot.
  - `GROUND_SINK` / `GROUND_FLOAT` / `IDLE_GROUND_CLIP`: Grounded bosses anchor cleanly at `Y = 0.0`; floating bosses stay `>= 1.5u` clear of floor in both bind pose and sampled `idle` animation (including held weapons/spires).
  - `HEAD_KEYFRAME_CONFLICT`: Rejects any animation clip containing keyframes on `head` (preserves GeckoLib `GeoModel` head look-tracking).
- **Weapon Proportion & Mirror Checks (`--type weapon`):**
  - **Gauntlets:** Cross-section strictly `<= 5.6u × 5.6u`, total length `<= 9.5u` (never swallows shoulders or clips capes); accessories (`vine*`, `chain*`, `strap*`) protrusion bounded cleanly around the shell; `--mirror-geo` enforces true X-axis reflection (rejects identical right-hand clones).
  - **Blades & Polearms:** Enforces minimum 2 distinct thickness tiers on blade bones (blocks crude flat-box planks); polearms require balanced blade-to-total ratio (`18%–72%`) and ground-safe `idle` pose; root pivot must sit anchored at the grip.
- **Server Safety (`--check-server-split src/main/java`):** Flags any `import net.minecraft.client.*` in server/common classes and rejects banned floor magic-circle references.

---

## 2. Module A — Boss / Mob 3D Construction Rules

- **No Long Exposed Necks on Armored Humanoid / Golem Bosses:** Applies strictly to armored humanoid, knight, golem, and monolith bosses (`--min-torso-depth-ratio 0.72`). Seat helmets directly inside the collar (`head_min_y <= collar_max_y + 0.2u`). Never float a humanoid helmet atop a skinny tube neck.
- **Exception — Dragon / Eastern Serpentine Dragon (Lung Dragon / Wyvern / Creature) Bosses:**
  - Long articulated **S-curve necks** (`neck_1..N`), sleek multi-segment smoothly tapering **serpentine / gliding bodies**, articulated tails, and alpha-cutout cloud-fins/crests are explicitly permitted and encouraged (modeled after *L_Ender's Cataclysm* & *Mowzie's Mobs*).
  - Use `--min-torso-depth-ratio 0.50` when validating dragons and serpentine creatures in `geo_validator.py`.
- **No Horizontal Layer-Cake / Drill-Bit Spires:** Build tapering levitating lower spires or rock skirts from **overlapping angled vertical stone slabs** (4 cardinal + 4 diagonal, `16°–22°` inward converge) over a solid inner tapered core (zero see-through inter-slab holes).
- **Monolithic Armor Stacking:** Pass `exposed_top=False` on lower stacked armor/horn cubes so `paint_volcanic_basalt` never draws fake grey horizontal stripes across chest plates, back mantles, or horns.
- **Head Look-Tracking Safety:** Always keep the Java-bound `head` bone intact and emit **zero keyframes on `head`** in `*.animation.json`.
- **Scale & Hitbox Alignment:** When scaling boss renderers (e.g. `withScale(2.0f)`), match `EntityDimensions` hitbox/eyeHeight, grant `inWall` immunity if giant horns/shoulders graze tight dungeon walls, and verify idle weapon/spire tip clearance at final in-game scale.

---

## 3. Module B — 3D Weapon Craft & 3-Perspective In-Game Render Rules

### 3.1 Sharp Non-Blocky Modeling
- **2-Tier Beveled Blades (Swords, Greatswords, Spears, Halberds, Axes):** Build every blade with **at least 2 thickness layers** — a thicker structural central spine transitioning to a thinner honed cutting edge and multi-step tapered tip. Never build a uniform rectangular box blade, and never paint candy-cane / speckled stripes on shafts.
- **Clenched-Fist Gauntlets:** Default pose is a compact, rigid **clenched fist**:
  - All 4 fingers folded cleanly at 90° knuckle curls with zero intersecting overlap.
  - Thumb wraps horizontally across the inner knuckles locking the fist closed.
  - Hollow forearm cuff uses 4 true outer/inner masonry walls painted with `inner_wall=True` (warm/cool shaded interior stone — **never** an inner pitch-black box).
  - Surface accessories (vines, chains, straps) hug the exterior shell with gap `<= 0.15u` and compact cross-section (`<= 5.6u × 5.6u`, length `<= 9.5u`) so they never poke through capes or swallow the player's shoulder.
- **True 3D Recessed Energy / Gem Cores:** Place crystals, cores, or runes inside a real 3D carved bezel (4 raised stone/metal rim walls framing a recessed crystal block). Never paste flat glowing squares onto a flat face.

### 3.2 Mandatory Dual-Hand X-Mirroring
- Every dual-wielded weapon/gauntlet MUST ship **two distinct geometry files**:
  - `assets/chroniclekeeps/geo/item/<id>_right.geo.json`
  - `assets/chroniclekeeps/geo/item/<id>_left.geo.json`
- Generate `*_left.geo.json` using `vanilla_pbr_tex.mirror_bones_x(right_bones)` so pivots, cube origins, Euler rotations, and east/west UVs mirror cleanly across `X = 0` (**thumb always points inward toward torso**). Never reuse a right-hand model on the left hand.

### 3.3 Exact 3-Perspective In-Game Render Alignment
- **First-Person (`FIRST_PERSON_RIGHT_HAND` / `FIRST_PERSON_LEFT_HAND`):**
  - Compact scale `0.60 – 0.68`, anchored cleanly into the lower-left and lower-right screen corners so the center crosshair/field-of-view stays completely open.
  - Rotate to showcase the hero face (gauntlet dorsal gem/carving or blade spine/bevel).
  - For dual gauntlets, cancel/hide vanilla bare player hands via `HeldItemRenderer` mixin so bare skin never clips through the gauntlet cuff.
- **Third-Person (`THIRD_PERSON_RIGHT_HAND` / `THIRD_PERSON_LEFT_HAND`):**
  - Bind tightly to `PlayerEntityModel.rightArm` / `leftArm` pivot.
  - Gauntlets wrap strictly from mid-bicep/elbow downward (`length <= 9.5u`), leaving the player's shoulder armor and cape completely clear.
  - Hand-held swords/polearms anchor the grip handle center squarely inside the palm with zero floating gap.
- **GUI / Hotbar / Ground:**
  - Configure clean isometric 3D display transforms so the weapon fills the inventory slot crisply without clipping slot edges or obscuring durability/stack counts.

---

## 4. Module C — Pure Physical Combat Skills & 3D VFX (Zero Floor Magic Circles)

- **ABSOLUTE BAN:** Never render flat floor magic circles, rotating rune discs, glowing spell decals, or ground sigil quads for **any** Boss or Weapon skill.
- **Pure Physical 3D Effects Only:**
  - **Terrain-Hugging 3D Spikes / Eruptions** (Right-Click / Shift+Right-Click): Spawn real 3D GeckoLib spike entities (stone, crystal, ice, bone) that scan surface height up/down `±3` blocks to climb stairs/slopes, **never break or modify world blocks**, deal physical/AoE damage with knockback, and cleanly `discard()` after lifespan ends.
  - **3D Melee & Projectile Feedback:** Sharp 3D geometric slash arcs/ribbons, real terrain debris particles (`BlockParticleOption`), directional spark bursts, distance-attenuated camera shake packet (`BossCameraShakeS2CPacket` / gauntlet shake S2C), and 2-layer sound design (heavy low-end impact + crisp material crack/shatter).
- **Strict Client/Server Separation & Gameplay Safety:**
  - **NEVER** import `net.minecraft.client.*` in Entity, Item, AI Goal, Projectile, Worldgen, or Server Packet classes (Dedicated Server must never crash).
  - Always enforce explicit item cooldowns (`player.getItemCooldownManager().set(this, ticks)`), track caster UUID/reference to prevent **self-damage**, and validate damage/spawning strictly on `!world.isClient`.

---

## 5. Module D — No-Shader Vanilla HD Texture Standard (`scripts/vanilla_pbr_tex.py`)

### Banned Artifacts
- **NO** Gaussian blur or soft airbrush gradients.
- **NO** random 1px salt-and-pepper / TV-static noise speckles.
- **NO** flat single-color rectangles boxed inside thick black cartoon outlines.
- **NO** blown-out uniform white/neon emissive slabs that erase crystal facets in darkness.
- **NO** `paint_ashlar_masonry` (stone bricks) or `paint_volcanic_basalt` on organic dragon/creature skin or scales — **HARD BAN** (causes brick-wall texture defect on dragons!). Always use the 5-stop indexed creature painters below.

### Mandatory Techniques (Implemented in `scripts/vanilla_pbr_tex.py`)
1. **HSV Hue Shifting (`hue_shift_color` / `build_hue_ramp`):** Shadows shift cooler (toward deep indigo/blue) with higher saturation; highlights shift warmer (toward cream/gold/lavender).
2. **Structured 2×2 Mineral Grain (`cluster_2x2`):** Organic pixel clusters matching Vanilla 1.21 blocks (`smooth_basalt`, `calcite`, `deepslate_tiles`, `amethyst_block`).
3. **Baked AO + Exposed-Only `1px` Top Bevel:** Deep 2–3px ambient occlusion in crevices, joints, and recessed core sockets; crisp `1px` bright bevel strictly on genuinely exposed top surfaces (`exposed_top=True` / `"up"` faces).
4. **Material-Faithful Painters:**
   - `paint_volcanic_basalt` — Voronoi fractured stone plates (golems/monoliths/armor ONLY — never creature skin).
   - `paint_ashlar_masonry` — Staggered stone bricks + `inner_wall=True` non-black interiors + clustered moss (**STRICTLY BANNED on dragon/creature scales & skin**).
   - `paint_calcite_strata` — Warm ivory with 35° mineral veins.
   - `paint_faceted_crystal` — 6-stop 45° diamond/triangular crystal mosaic with **layered alpha emissive** (`135 -> 255` alpha ramp so shadowed facets stay readable in total darkness).
   - `paint_forged_metal` — 45° anisotropic diagonal metallic sheen + razor honed edge.
   - `paint_vine_strap` & `paint_leaf_cutout` — Tight straps & true alpha-cutout leaves.
   - **Dragon / Creature Pixel-Art Painters (5-Stop Indexed Hue-Shifted Clusters, *Cataclysm* / *Mowzie's Mobs* HD):**
     - `paint_dragon_scales(w, h, palette_5_stops, scale_size=4, direction='down')` — Staggered overlapping rounded-U/diamond dragon scales in crisp Pixel Clusters (`1px` bright warm upper rim, Base body, deep cool U-shaped crevice shadow underneath; `direction` in `down/up/left/right`).
     - `paint_segmented_belly(w, h, palette_5_stops, ridge_height=4)` — Horizontal overlapping ventral dragon belly scutes with `1px` sunlit top catch-light bevel and `1px` Baked AO joint seam between every segment.
     - `paint_cloud_or_feather_cutout(w, h, border_palette, core_palette, pattern='cloud')` — True Alpha-Cutout (`alpha = 0` exterior) swirling Eastern-dragon cloud fins (`pattern='cloud'`) or notched plume feathers (`pattern='feather'`) with crisp `1px` metallic/gold outline, stepped core shading, and optional `emissive_core=True` selective glow mask.

### Mandatory Visual Self-Inspection Checklist (Before Build)
After generating `<prefix>_6views.png` and `<prefix>_hero34.png`, inspect every panel and verify:
- [ ] Silhouette matches reference across `FRONT`, `BACK`, `LEFT`, `RIGHT`, `TOP`, `BOTTOM`, and `3/4`.
- [ ] Zero pitch-black faces, zero transparent holes on solid cubes, zero Z-fighting flickers.
- [ ] Zero fake horizontal stripe lines across stacked armor or horns.
- [ ] Boss limbs collinear on X/Z, torso volumetric in `TOP`/`SIDE` views, spire/weapon clear of `Y = 0.0` ground line.
- [ ] Weapons have crisp 2-tier blade bevels or tight clenched-fist gauntlets with proper X-mirrored thumbs and `<= 0.15u` vine/chain clearance.

