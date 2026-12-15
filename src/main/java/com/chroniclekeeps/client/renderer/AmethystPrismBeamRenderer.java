package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AmethystPrismBeamEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Colossal Volumetric 3D Full-Bright Prismatic Laser Renderer for {@link AmethystPrismBeamEntity}.
 * ZERO flat 2D ribbon planes and ZERO floor magic circles!
 * <ul>
 *   <li><b>60+ FPS Smooth Interpolation:</b> Uses {@code Mth.rotLerp} on synced beam yaw/pitch/origin/length.</li>
 *   <li><b>Anti-Culling Lock:</b> {@link #shouldRender} always returns {@code true} so the 30-block beam
 *       never vanishes when the player looks at its midpoint or far impact end.</li>
 *   <li><b>3D Blazing Muzzle Orb ({@code ~1.4b} dia):</b> Dual-layer faceted crystal geodesic sphere spinning
 *       continuously on the Grand Resonance Lance tip throughout BOTH the {@code 0.95s} charge and {@code 2.20s} fire phases.</li>
 *   <li><b>Colossal 3D Beam:</b> {@code 0.65b}-diameter white-pink blazing octagonal core ({@code FULL_BRIGHT})
 *       + counter-spinning inner magenta prism sheath + {@code 1.45b}-diameter outer neon violet-magenta casing
 *       ({@code #D04CFF/#FF55EE}) rotating {@code 22°/tick} with {@code ±12%} sinusoidal pulse.</li>
 *   <li><b>5 High-Speed 3D Crystal Shockwave Rings</b> racing muzzle-to-impact + blazing 3D crystal scorch burst at wall/floor hit.</li>
 * </ul>
 */
public class AmethystPrismBeamRenderer extends EntityRenderer<AmethystPrismBeamEntity> {
	private static final ResourceLocation BEAM_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/vfx/amethyst_prism_beam.png");

	// Core = 0.65b dia (0.60 - 0.70b spec); Outer = 1.45b dia (1.35 - 1.55b spec); Orb = ~1.40b dia
	private static final float CORE_RADIUS         = 0.325f;
	private static final float MID_SHEATH_RADIUS   = 0.520f;
	private static final float OUTER_RADIUS        = 0.725f;
	private static final float MUZZLE_ORB_RADIUS   = 0.700f;
	private static final float OUTER_SPIN_DEG_TICK = 22.0f;

	public AmethystPrismBeamRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(AmethystPrismBeamEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		AmethystPrismBeamEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.getBeamAge() + partialTick;
		int chargeTicks = entity.getChargeTicks();
		int fireTicks = entity.getFireTicks();
		boolean firing = entity.isFiring();

		float yaw = entity.getLerpedBeamYaw(partialTick);
		float pitch = entity.getLerpedBeamPitch(partialTick);
		float len = entity.getLerpedBeamLength(partialTick);
		Vec3 syncedOrigin = entity.getLerpedOrigin(partialTick);
		Vec3 renderPos = entity.getPosition(partialTick);
		Vec3 localOffset = syncedOrigin.subtract(renderPos);

		Vec3 fwd = Vec3.directionFromRotation(pitch, yaw).normalize();
		Vec3 upRef = Math.abs(fwd.y) < 0.96 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
		Vec3 right = fwd.cross(upRef).normalize();
		Vec3 up = right.cross(fwd).normalize();

		poseStack.pushPose();
		poseStack.translate(localOffset.x, localOffset.y, localOffset.z);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEXTURE));

		if (!firing) {
			renderChargeOrb(pose, vc, right, up, fwd, age, chargeTicks);
		} else {
			float fireAge = Math.max(0.0f, age - chargeTicks);
			float fireLife = Mth.clamp(fireAge / Math.max(4.0f, (float) fireTicks), 0.0f, 1.0f);

			// Explosive 2-tick snap-in + crisp 4-tick cutoff fade
			float env = 1.0f;
			if (fireAge < 2.0f) {
				env = Mth.clamp(fireAge / 2.0f, 0.40f, 1.0f);
			} else if (fireLife > 0.90f) {
				env = Mth.clamp((1.0f - fireLife) / 0.10f, 0.0f, 1.0f);
			}

			if (env > 0.02f) {
				renderActivePrismBeam(pose, vc, right, up, fwd, age, fireAge, len, env, entity.hasHitSurface());
			}
		}

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	/**
	 * Renders the blazing rotating 3D energy orb (~1.4b full diameter) + converging prism rings
	 * directly on the Grand Resonance Lance tip during the 0.95s charge phase.
	 */
	private static void renderChargeOrb(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float age, int chargeTicks
	) {
		float frac = Mth.clamp(age / Math.max(1.0f, (float) chargeTicks), 0.0f, 1.0f);
		float pulse = 1.0f + 0.10f * Mth.sin(age * (1.2f + 1.8f * frac));
		float scale = (0.30f + 0.76f * frac) * pulse;

		float innerSpin = age * (0.28f + 0.45f * frac);
		float outerSpin = -age * (0.42f + 0.58f * frac);

		// 1. Blazing pure white-pink 3D crystal sphere core (#FFF5FF)
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.0f, 0.39f * scale, innerSpin,
			255, 244, 255, (int) (210 + 42 * frac));

		// 2. Outer spinning neon violet-magenta crystal energy shell (#D04CFF -> #FF55EE)
		int cr = (int) Mth.lerp(frac, 208.0f, 255.0f);
		int cg = (int) Mth.lerp(frac, 76.0f, 92.0f);
		int cb = (int) Mth.lerp(frac, 255.0f, 240.0f);
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.0f, MUZZLE_ORB_RADIUS * scale, outerSpin,
			cr, cg, cb, (int) (125 + 65 * frac));

		// 3. 2 Converging 3D beveled crystal rings collapsing inward into the muzzle orb!
		for (int i = 0; i < 2; i++) {
			float phase = ((age * 0.10f) + i * 0.5f) % 1.0f;
			float collapse = 1.0f - phase; // 1.0 outer -> 0.0 core
			float zOff = (i == 0 ? 1.0f : -1.0f) * collapse * 1.45f;
			float rOut = (0.58f + 1.15f * collapse) * (0.55f + 0.45f * frac);
			float rIn = rOut * 0.72f;
			int alpha = (int) (200 * Mth.sin(phase * Mth.PI) * (0.45f + 0.55f * frac));
			if (alpha > 8) {
				renderCrystalRing3D(pose, vc, right, up, fwd, zOff, rIn, rOut, 0.14f,
					age * (i == 0 ? 0.65f : -0.65f), 248, 175, 255, alpha);
			}
		}

		// 4. Final 0.25s pre-ignition focusing crystal needle darting out ahead of orb
		if (frac > 0.70f) {
			float pre = (frac - 0.70f) / 0.30f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, 3.8f * pre, 0.16f * pre, 0.02f,
				age * 0.8f, 255, 245, 255, (int) (220 * pre), -age * 0.4f, -age * 0.4f + 1.2f);
		}
	}

	/**
	 * Renders the full colossal 30-block volumetric 3D prism beam, blazing 1.4b muzzle orb,
	 * 5 rapidly streaming 3D crystal shockwave rings, and surface impact scorch crystal burst.
	 */
	private static void renderActivePrismBeam(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float age, float fireAge, float len, float env, boolean hitSurface
	) {
		// Sinusoidal ±12% energy breath on outer casing + sharp recoil surge on first 4 ticks!
		float recoilSurge = fireAge < 4.0f ? (1.0f + 0.22f * (1.0f - fireAge / 4.0f)) : 1.0f;
		float waveSin = 1.0f + 0.12f * Mth.sin(age * 1.45f);
		float corePulse = 1.0f + 0.07f * Mth.sin(age * 2.85f);

		float rCore = CORE_RADIUS * env * corePulse * recoilSurge;
		float rMid = MID_SHEATH_RADIUS * env * waveSin * recoilSurge;
		float rOuter = OUTER_RADIUS * env * waveSin * recoilSurge;

		// Dynamic neon violet-magenta shimmer (#D04CFF <-> #FF55EE)
		float colorMix = 0.5f + 0.5f * Mth.sin(age * 0.95f);
		int outR = (int) Mth.lerp(colorMix, 208.0f, 255.0f);
		int outG = (int) Mth.lerp(colorMix, 76.0f, 85.0f);
		int outB = (int) Mth.lerp(colorMix, 255.0f, 238.0f);

		// 1. Blazing pure-white/pink octagonal 3D core (diameter ~0.65b, Full-Bright!)
		if (len >= 0.15f) {
			float coreSpin = age * 11.0f * Mth.DEG_TO_RAD;
			float vCore = -age * 0.55f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, len, rCore, rCore * 0.96f, coreSpin,
				255, 240, 255, (int) (252 * env), vCore, vCore + len * 0.42f);

			// 2. Counter-spinning inner translucent magenta prism layer (volumetric no-shader depth!)
			float midSpin = -age * 15.0f * Mth.DEG_TO_RAD;
			float vMid = -age * 0.42f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, len, rMid, rMid * 0.98f, midSpin,
				255, 85, 238, (int) (118 * env), vMid, vMid + len * 0.30f);

			// 3. Colossal outer neon violet-magenta casing (diameter ~1.45b, rotating 22°/tick, ±12% pulse!)
			float outerSpin = age * OUTER_SPIN_DEG_TICK * Mth.DEG_TO_RAD;
			float vOuter = -age * 0.36f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, len, rOuter, rOuter * 0.97f, outerSpin,
				outR, outG, outB, (int) (152 * env), vOuter, vOuter + len * 0.24f);

			// 4. 5 High-speed 3D beveled crystal shockwave rings racing muzzle -> impact!
			int ringCount = 5;
			float travelSpan = Math.max(1.2f, len - 0.9f);
			for (int i = 0; i < ringCount; i++) {
				float phase = ((fireAge * 0.115f) + (float) i / (float) ringCount) % 1.0f;
				float zCenter = 0.45f + phase * travelSpan;
				float ringFade = Mth.sin(phase * Mth.PI);
				float rIn = rOuter * 0.88f;
				float rOut = (rOuter * 1.48f + 0.18f * ringFade);
				float halfThick = 0.24f;
				float ringSpin = -age * 28.0f * Mth.DEG_TO_RAD + i * 1.25f;
				int ringAlpha = (int) (232 * env * (0.45f + 0.55f * ringFade));

				renderCrystalRing3D(pose, vc, right, up, fwd, zCenter, rIn, rOut, halfThick, ringSpin,
					255, 194, 255, ringAlpha);
			}
		}

		// 5. Blazing 3D Rotating Muzzle Energy Orb (~1.40b diameter) spinning at spear tip!
		float orbPulse = (1.0f + 0.09f * Mth.sin(age * 2.4f)) * recoilSurge;
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.06f, 0.42f * env * orbPulse, age * 0.52f,
			255, 245, 255, (int) (250 * env));
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.06f, MUZZLE_ORB_RADIUS * env * orbPulse, -age * 0.68f,
			outR, outG, outB, (int) (178 * env));

		// 6. Blazing 3D Crystal Scorch Impact Burst at solid block hit point!
		if (hitSurface && len >= 0.25f) {
			float impactZ = Math.max(0.15f, len - 0.08f);
			float flarePulse = 1.0f + 0.14f * Mth.sin(age * 3.1f);
			renderCrystalSphere3D(pose, vc, right, up, fwd, impactZ, 0.54f * env * flarePulse, -age * 0.70f,
				255, 242, 255, (int) (245 * env));
			renderOctagonalFlare(pose, vc, right, up, fwd, impactZ, 1.18f * env * flarePulse, age * 0.85f,
				255, 92, 240, (int) (205 * env));
			renderCrystalRing3D(pose, vc, right, up, fwd, impactZ, 0.65f * env, 1.38f * env * flarePulse, 0.20f,
				-age * 0.95f, 224, 118, 255, (int) (185 * env));
		}
	}

	/**
	 * True 3D multi-ring faceted crystal sphere (4 latitude bands × 8 longitudinal facets, zero 2D billboards).
	 */
	private static void renderCrystalSphere3D(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float zCenter, float radius, float spinRad,
		int cr, int cg, int cb, int ca
	) {
		float[] zNorm = {-1.0f, -0.58f, 0.0f, 0.58f, 1.0f};
		float[] rNorm = {0.06f, 0.82f, 1.0f, 0.82f, 0.06f};
		for (int band = 0; band < zNorm.length - 1; band++) {
			float z0 = zCenter + zNorm[band] * radius;
			float z1 = zCenter + zNorm[band + 1] * radius;
			float r0 = rNorm[band] * radius;
			float r1 = rNorm[band + 1] * radius;
			float v0 = (float) band / (float) (zNorm.length - 1);
			float v1 = (float) (band + 1) / (float) (zNorm.length - 1);
			renderOctagonalTube(pose, vc, right, up, fwd, z0, z1, r0, r1, spinRad + band * 0.22f,
				cr, cg, cb, ca, v0, v1);
		}
	}

	private static void renderOctagonalTube(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float z0, float z1,
		float r0, float r1,
		float spinRad,
		int cr, int cg, int cb, int ca,
		float v0, float v1
	) {
		int sides = 8;
		float step = Mth.TWO_PI / sides;
		for (int i = 0; i < sides; i++) {
			float a0 = spinRad + i * step;
			float a1 = spinRad + (i + 1) * step;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

			float nx0 = (float) (right.x * c0 + up.x * s0);
			float ny0 = (float) (right.y * c0 + up.y * s0);
			float nz0 = (float) (right.z * c0 + up.z * s0);

			float nx1 = (float) (right.x * c1 + up.x * s1);
			float ny1 = (float) (right.y * c1 + up.y * s1);
			float nz1 = (float) (right.z * c1 + up.z * s1);

			float fx0 = (float) (fwd.x * z0), fy0 = (float) (fwd.y * z0), fz0 = (float) (fwd.z * z0);
			float fx1 = (float) (fwd.x * z1), fy1 = (float) (fwd.y * z1), fz1 = (float) (fwd.z * z1);

			float u0 = (float) i / (float) sides;
			float u1 = (float) (i + 1) / (float) sides;

			float mnx = (nx0 + nx1) * 0.5f;
			float mny = (ny0 + ny1) * 0.5f;
			float mnz = (nz0 + nz1) * 0.5f;

			addQuadDouble(
				pose, vc,
				fx0 + nx0 * r0, fy0 + ny0 * r0, fz0 + nz0 * r0,
				fx0 + nx1 * r0, fy0 + ny1 * r0, fz0 + nz1 * r0,
				fx1 + nx1 * r1, fy1 + ny1 * r1, fz1 + nz1 * r1,
				fx1 + nx0 * r1, fy1 + ny0 * r1, fz1 + nz0 * r1,
				cr, cg, cb, ca, u0, u1, v0, v1, mnx, mny, mnz
			);
		}
	}

	private static void renderCrystalRing3D(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float zCenter, float rIn, float rOut, float halfThick, float spinRad,
		int cr, int cg, int cb, int ca
	) {
		renderOctagonalTube(pose, vc, right, up, fwd, zCenter - halfThick, zCenter, rIn, rOut, spinRad,
			cr, cg, cb, ca, 0.0f, 0.5f);
		renderOctagonalTube(pose, vc, right, up, fwd, zCenter, zCenter + halfThick, rOut, rIn, spinRad,
			cr, cg, cb, ca, 0.5f, 1.0f);
	}

	private static void renderOctagonalFlare(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float zCenter, float radius, float spinRad,
		int cr, int cg, int cb, int ca
	) {
		renderOctagonalTube(pose, vc, right, up, fwd, zCenter - radius * 0.65f, zCenter, 0.04f, radius, spinRad,
			cr, cg, cb, ca, 0.0f, 0.5f);
		renderOctagonalTube(pose, vc, right, up, fwd, zCenter, zCenter + radius * 0.65f, radius, 0.04f, spinRad,
			cr, cg, cb, ca, 0.5f, 1.0f);
	}

	private static void addQuadDouble(
		PoseStack.Pose pose, VertexConsumer vc,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		int r, int g, int b, int a,
		float u0, float u1, float v0, float v1,
		float nx, float ny, float nz
	) {
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);

		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
	}

	@Override
	public ResourceLocation getTextureLocation(AmethystPrismBeamEntity entity) {
		return BEAM_TEXTURE;
	}
}
