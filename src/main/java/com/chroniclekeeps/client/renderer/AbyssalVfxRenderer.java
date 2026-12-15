package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AbyssalVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Clean physical ocean VFX renderer for {@link AbyssalVfxEntity}:
 * <ul>
 *   <li>{@code AQUA_CLEAVE_ARC} (0): 16-segment 160° 3D beveled ocean-wave crescent ribbon.</li>
 *   <li>{@code ABYSSAL_GEYSER_PILLAR} (1): 4.5-block tall erupting foaming sea-water geyser column (zero floor rune rings).</li>
 * </ul>
 */
public class AbyssalVfxRenderer extends EntityRenderer<AbyssalVfxEntity> {
	private static final ResourceLocation CLEAVE_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/abyssal_cleave_ribbon.png");
	private static final ResourceLocation BEAM_TEX =
		ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

	public AbyssalVfxRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(AbyssalVfxEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		AbyssalVfxEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = (entity.tickCount + partialTick) - entity.getDelay();
		float maxAge = Math.max(4.0f, entity.getMaxAge());
		if (age < 0.0f || age >= maxAge) {
			return;
		}
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);
		int variant = entity.getVariant();

		poseStack.pushPose();
		if (variant == AbyssalVfxEntity.VARIANT_AQUA_CLEAVE_ARC) {
			poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getVfxYaw()));
			poseStack.mulPose(Axis.XP.rotationDegrees(entity.getVfxPitch()));
			poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getVfxRoll()));
			renderAquaCleaveArc(poseStack, bufferSource, entity.getRadius(), p);
		} else if (variant == AbyssalVfxEntity.VARIANT_ABYSSAL_GEYSER_PILLAR) {
			renderAbyssalGeyserPillar(poseStack, bufferSource, entity.getRadius(), age, p);
		}
		poseStack.popPose();

		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void renderAquaCleaveArc(PoseStack poseStack, MultiBufferSource bufferSource, float radius, float p) {
		float sweepFrac = Mth.clamp(p / 0.34f, 0.16f, 1.0f);
		float easeSweep = 1.0f - (1.0f - sweepFrac) * (1.0f - sweepFrac);
		float inv = 1.0f - p;
		float alpha = Mth.clamp(inv * inv * (0.45f + 0.55f * inv), 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		float totalArc = 160.0f * Mth.DEG_TO_RAD;
		float startAng = -totalArc * 0.5f;
		float endAng = Mth.lerp(easeSweep, startAng + 26.0f * Mth.DEG_TO_RAD, totalArc * 0.5f);
		float rOuter = radius * (0.86f + 0.16f * easeSweep);
		float chordWidth = Math.max(0.95f, radius * 0.36f) * (1.0f - 0.30f * p);
		float halfY = 0.22f * (1.0f - 0.35f * p);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(CLEAVE_TEX));

		int segs = 16;
		int a = (int) (245 * alpha);
		for (int i = 0; i < segs; i++) {
			float f0 = (float) i / (float) segs;
			float f1 = (float) (i + 1) / (float) segs;
			float a0 = Mth.lerp(f0, startAng, endAng);
			float a1 = Mth.lerp(f1, startAng, endAng);

			float env0 = Mth.sin(f0 * Mth.PI);
			float env1 = Mth.sin(f1 * Mth.PI);
			float w0 = chordWidth * (0.20f + 0.80f * env0);
			float w1 = chordWidth * (0.20f + 0.80f * env1);
			float y0 = halfY * env0;
			float y1 = halfY * env1;

			float ox0 = Mth.sin(a0) * rOuter, oz0 = Mth.cos(a0) * rOuter;
			float ox1 = Mth.sin(a1) * rOuter, oz1 = Mth.cos(a1) * rOuter;
			float ix0 = Mth.sin(a0) * (rOuter - w0), iz0 = Mth.cos(a0) * (rOuter - w0);
			float ix1 = Mth.sin(a1) * (rOuter - w1), iz1 = Mth.cos(a1) * (rOuter - w1);
			float mx0 = (ox0 + ix0) * 0.5f, mz0 = (oz0 + iz0) * 0.5f;
			float mx1 = (ox1 + ix1) * 0.5f, mz1 = (oz1 + iz1) * 0.5f;

			quadDouble(pose, vc, ox0, 0.0f, oz0, mx0, y0, mz0, mx1, y1, mz1, ox1, 0.0f, oz1,
				255, 255, 255, a, a, f0, f1, 0.0f, 0.48f, 0.0f, 1.0f, 0.0f);
			quadDouble(pose, vc, mx0, y0, mz0, ix0, 0.0f, iz0, ix1, 0.0f, iz1, mx1, y1, mz1,
				255, 255, 255, a, a, f0, f1, 0.48f, 1.0f, 0.0f, 1.0f, 0.0f);
			quadDouble(pose, vc, ox0, 0.0f, oz0, ox1, 0.0f, oz1, mx1, -y1, mz1, mx0, -y0, mz0,
				255, 255, 255, a, a, f0, f1, 0.0f, 0.48f, 0.0f, -1.0f, 0.0f);
		}
	}

	private static void renderAbyssalGeyserPillar(
		PoseStack poseStack, MultiBufferSource bufferSource, float baseRadius, float age, float p
	) {
		// Explosive upward jet to 4.5 blocks in first 25% of lifetime, then rapid spiral dissipation!
		float rise = Mth.clamp(p / 0.24f, 0.15f, 1.0f);
		float easeRise = 1.0f - (1.0f - rise) * (1.0f - rise);
		float height = 4.5f * easeRise;
		float taper = 1.0f - 0.55f * p;
		float alpha = Mth.clamp((1.0f - p * p) * 1.15f, 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		// Inner foaming white-aqua water geyser core (4.5b tall, zero floor magic rings!)
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 14.0f));
		VertexConsumer vcBeam = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEX));
		drawSpiralCylinder(poseStack.last(), vcBeam, baseRadius * 0.40f * taper, baseRadius * 0.24f * taper, height,
			224, 255, 253, (int) (235 * alpha), -p * 3.8f);
		poseStack.popPose();

		// Outer swirling sea-foam tidal sheath
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 10.5f));
		drawSpiralCylinder(poseStack.last(), vcBeam, baseRadius * 0.78f * taper, baseRadius * 1.02f * taper, height * 0.94f,
			46, 200, 210, (int) (155 * alpha), -p * 2.5f);
		poseStack.popPose();
	}

	private static void drawSpiralCylinder(
		PoseStack.Pose pose, VertexConsumer vc,
		float rBot, float rTop, float height,
		int cr, int cg, int cb, int alpha, float vScroll
	) {
		int sides = 10;
		float twist = 1.15f; // Spiral ocean vortex twist from base to top!
		for (int i = 0; i < sides; i++) {
			float a0 = (i / (float) sides) * Mth.TWO_PI;
			float a1 = ((i + 1) / (float) sides) * Mth.TWO_PI;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			float tc0 = Mth.cos(a0 + twist), ts0 = Mth.sin(a0 + twist);
			float tc1 = Mth.cos(a1 + twist), ts1 = Mth.sin(a1 + twist);
			quadDouble(pose, vc,
				c0 * rBot, 0.04f, s0 * rBot,
				c1 * rBot, 0.04f, s1 * rBot,
				tc1 * rTop, height, ts1 * rTop,
				tc0 * rTop, height, ts0 * rTop,
				cr, cg, cb, alpha, Math.max(12, alpha / 5),
				0.0f, 1.0f, vScroll, vScroll + 2.8f,
				c0, 0.0f, s0);
		}
	}

	private static void quadDouble(
		PoseStack.Pose pose, VertexConsumer vc,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		int r, int g, int b, int a0, int a1,
		float u0, float u1, float v0, float v1,
		float nx, float ny, float nz
	) {
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a0).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a0).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a1).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);

		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a1).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a0).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a0).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
	}

	@Override
	public ResourceLocation getTextureLocation(AbyssalVfxEntity entity) {
		return CLEAVE_TEX;
	}
}

