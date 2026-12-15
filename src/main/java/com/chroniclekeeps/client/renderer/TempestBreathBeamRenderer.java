package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.TempestBreathBeamEntity;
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
 * Pure 3D Volumetric Tempest Lightning Breath Renderer for {@link TempestBreathBeamEntity}.
 * <ul>
 *   <li>{@link #shouldRender} always returns {@code true} (zero frustum disappearances across all 28 blocks).</li>
 *   <li>60+ FPS smooth {@code Mth.rotLerp} interpolation for tracking yaw, pitch, length, and mouth origin.</li>
 *   <li>Blazing 3D rotating lightning-storm orb ({@code ~1.35b} dia) inside dragon jaws during both charge and fire.</li>
 *   <li>{@code 0.65b}-diameter white-cyan octagonal core ({@code FULL_BRIGHT}) + {@code 1.40b}-diameter spinning
 *       storm-crystal vortex outer casing + 5 high-speed sliding 3D wind-crystal rings + impact crystal flare.</li>
 * </ul>
 */
public class TempestBreathBeamRenderer extends EntityRenderer<TempestBreathBeamEntity> {
	private static final ResourceLocation BEAM_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/vfx/tempest_breath_beam.png");

	private static final float CORE_RADIUS       = 0.325f; // 0.65b dia
	private static final float MID_RADIUS        = 0.500f; // 1.00b dia
	private static final float OUTER_RADIUS      = 0.700f; // 1.40b dia
	private static final float MOUTH_ORB_RADIUS  = 0.680f; // ~1.36b dia

	public TempestBreathBeamRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(TempestBreathBeamEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		TempestBreathBeamEntity entity,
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
		Vec3 localOffset = syncedOrigin.subtract(entity.getPosition(partialTick));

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
			float env = 1.0f;
			if (fireAge < 2.0f) {
				env = Mth.clamp(fireAge / 2.0f, 0.40f, 1.0f);
			} else if (fireLife > 0.88f) {
				env = Mth.clamp((1.0f - fireLife) / 0.12f, 0.0f, 1.0f);
			}
			if (env > 0.02f) {
				renderActiveBreath(pose, vc, right, up, fwd, age, fireAge, len, env, entity.hasHitSurface());
			}
		}

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void renderChargeOrb(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float age, int chargeTicks
	) {
		float frac = Mth.clamp(age / Math.max(1.0f, (float) chargeTicks), 0.0f, 1.0f);
		float pulse = 1.0f + 0.12f * Mth.sin(age * (1.4f + 1.8f * frac));
		float scale = (0.28f + 0.78f * frac) * pulse;

		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.0f, 0.38f * scale, age * 0.45f,
			244, 255, 255, (int) (215 + 40 * frac));
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.0f, MOUTH_ORB_RADIUS * scale, -age * 0.65f,
			70, 212, 255, (int) (130 + 65 * frac));

		for (int i = 0; i < 2; i++) {
			float phase = ((age * 0.11f) + i * 0.5f) % 1.0f;
			float collapse = 1.0f - phase;
			float zOff = (i == 0 ? 1.0f : -1.0f) * collapse * 1.35f;
			float rOut = (0.55f + 1.15f * collapse) * (0.55f + 0.45f * frac);
			int alpha = (int) (205 * Mth.sin(phase * Mth.PI) * (0.45f + 0.55f * frac));
			if (alpha > 8) {
				renderCrystalRing3D(pose, vc, right, up, fwd, zOff, rOut * 0.72f, rOut, 0.14f,
					age * (i == 0 ? 0.72f : -0.72f), 178, 246, 255, alpha);
			}
		}
	}

	private static void renderActiveBreath(
		PoseStack.Pose pose, VertexConsumer vc,
		Vec3 right, Vec3 up, Vec3 fwd,
		float age, float fireAge, float len, float env, boolean hitSurface
	) {
		float surge = fireAge < 4.0f ? (1.0f + 0.20f * (1.0f - fireAge / 4.0f)) : 1.0f;
		float wave = 1.0f + 0.12f * Mth.sin(age * 1.55f);
		float corePulse = 1.0f + 0.07f * Mth.sin(age * 2.95f);

		float rCore = CORE_RADIUS * env * corePulse * surge;
		float rMid = MID_RADIUS * env * wave * surge;
		float rOuter = OUTER_RADIUS * env * wave * surge;

		if (len >= 0.15f) {
			// 1. Blazing white-cyan octagonal core (0.65b dia, Full-Bright!)
			float vCore = -age * 0.58f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, len, rCore, rCore * 0.96f, age * 12.0f * Mth.DEG_TO_RAD,
				244, 255, 255, (int) (252 * env), vCore, vCore + len * 0.44f);

			// 2. Counter-spinning electric-sky mid crystal vortex
			float vMid = -age * 0.45f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, len, rMid, rMid * 0.98f, -age * 17.0f * Mth.DEG_TO_RAD,
				112, 236, 255, (int) (130 * env), vMid, vMid + len * 0.32f);

			// 3. Outer storm-cyan vortex casing (1.40b dia, rotating 24°/tick, ±12% pulse!)
			float vOut = -age * 0.38f;
			renderOctagonalTube(pose, vc, right, up, fwd, 0.0f, len, rOuter, rOuter * 0.97f, age * 24.0f * Mth.DEG_TO_RAD,
				54, 186, 255, (int) (152 * env), vOut, vOut + len * 0.25f);

			// 4. 5 High-speed 3D beveled wind-crystal shockwave rings streaming mouth -> impact!
			int ringCount = 5;
			float span = Math.max(1.2f, len - 0.9f);
			for (int i = 0; i < ringCount; i++) {
				float phase = ((fireAge * 0.125f) + (float) i / (float) ringCount) % 1.0f;
				float zc = 0.45f + phase * span;
				float fade = Mth.sin(phase * Mth.PI);
				float rIn = rOuter * 0.88f;
				float rOut = rOuter * 1.48f + 0.18f * fade;
				int alpha = (int) (232 * env * (0.45f + 0.55f * fade));
				renderCrystalRing3D(pose, vc, right, up, fwd, zc, rIn, rOut, 0.24f,
					-age * 30.0f * Mth.DEG_TO_RAD + i * 1.25f, 196, 248, 255, alpha);
			}
		}

		// 5. Blazing 3D storm-lightning orb spinning in dragon jaws!
		float orbPulse = (1.0f + 0.09f * Mth.sin(age * 2.5f)) * surge;
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.05f, 0.40f * env * orbPulse, age * 0.55f,
			244, 255, 255, (int) (250 * env));
		renderCrystalSphere3D(pose, vc, right, up, fwd, 0.05f, MOUTH_ORB_RADIUS * env * orbPulse, -age * 0.72f,
			64, 206, 255, (int) (176 * env));

		// 6. Surface scorch 3D lightning-crystal burst at impact point!
		if (hitSurface && len >= 0.25f) {
			float iz = Math.max(0.15f, len - 0.08f);
			float fp = 1.0f + 0.14f * Mth.sin(age * 3.2f);
			renderCrystalSphere3D(pose, vc, right, up, fwd, iz, 0.52f * env * fp, -age * 0.72f,
				244, 255, 255, (int) (245 * env));
			renderOctagonalFlare(pose, vc, right, up, fwd, iz, 1.15f * env * fp, age * 0.88f,
				82, 222, 255, (int) (205 * env));
			renderCrystalRing3D(pose, vc, right, up, fwd, iz, 0.62f * env, 1.36f * env * fp, 0.20f,
				-age * 0.95f, 178, 246, 255, (int) (185 * env));
		}
	}

	private static void renderCrystalSphere3D(
		PoseStack.Pose pose, VertexConsumer vc, Vec3 right, Vec3 up, Vec3 fwd,
		float zCenter, float radius, float spinRad, int cr, int cg, int cb, int ca
	) {
		float[] zNorm = {-1.0f, -0.58f, 0.0f, 0.58f, 1.0f};
		float[] rNorm = {0.06f, 0.82f, 1.0f, 0.82f, 0.06f};
		for (int b = 0; b < zNorm.length - 1; b++) {
			renderOctagonalTube(pose, vc, right, up, fwd,
				zCenter + zNorm[b] * radius, zCenter + zNorm[b + 1] * radius,
				rNorm[b] * radius, rNorm[b + 1] * radius,
				spinRad + b * 0.22f, cr, cg, cb, ca, b / 4.0f, (b + 1) / 4.0f);
		}
	}

	private static void renderOctagonalTube(
		PoseStack.Pose pose, VertexConsumer vc, Vec3 right, Vec3 up, Vec3 fwd,
		float z0, float z1, float r0, float r1, float spinRad,
		int cr, int cg, int cb, int ca, float v0, float v1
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
			addQuadDouble(pose, vc,
				fx0 + nx0 * r0, fy0 + ny0 * r0, fz0 + nz0 * r0,
				fx0 + nx1 * r0, fy0 + ny1 * r0, fz0 + nz1 * r0,
				fx1 + nx1 * r1, fy1 + ny1 * r1, fz1 + nz1 * r1,
				fx1 + nx0 * r1, fy1 + ny0 * r1, fz1 + nz0 * r1,
				cr, cg, cb, ca, i / 8.0f, (i + 1) / 8.0f, v0, v1,
				(nx0 + nx1) * 0.5f, (ny0 + ny1) * 0.5f, (nz0 + nz1) * 0.5f);
		}
	}

	private static void renderCrystalRing3D(
		PoseStack.Pose pose, VertexConsumer vc, Vec3 right, Vec3 up, Vec3 fwd,
		float zc, float rIn, float rOut, float halfThick, float spinRad,
		int cr, int cg, int cb, int ca
	) {
		renderOctagonalTube(pose, vc, right, up, fwd, zc - halfThick, zc, rIn, rOut, spinRad, cr, cg, cb, ca, 0.0f, 0.5f);
		renderOctagonalTube(pose, vc, right, up, fwd, zc, zc + halfThick, rOut, rIn, spinRad, cr, cg, cb, ca, 0.5f, 1.0f);
	}

	private static void renderOctagonalFlare(
		PoseStack.Pose pose, VertexConsumer vc, Vec3 right, Vec3 up, Vec3 fwd,
		float zc, float radius, float spinRad, int cr, int cg, int cb, int ca
	) {
		renderOctagonalTube(pose, vc, right, up, fwd, zc - radius * 0.65f, zc, 0.04f, radius, spinRad, cr, cg, cb, ca, 0.0f, 0.5f);
		renderOctagonalTube(pose, vc, right, up, fwd, zc, zc + radius * 0.65f, radius, 0.04f, spinRad, cr, cg, cb, ca, 0.5f, 1.0f);
	}

	private static void addQuadDouble(
		PoseStack.Pose pose, VertexConsumer vc,
		float x0, float y0, float z0, float x1, float y1, float z1,
		float x2, float y2, float z2, float x3, float y3, float z3,
		int r, int g, int b, int a,
		float u0, float u1, float v0, float v1, float nx, float ny, float nz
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
	public ResourceLocation getTextureLocation(TempestBreathBeamEntity entity) {
		return BEAM_TEXTURE;
	}
}
