package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AnubisVfxEntity;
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
 * Emissive 3D Cataclysm-style Egyptian solar-sand VFX renderer for {@link AnubisVfxEntity}:
 * <ul>
 *   <li>{@code KHOPESH_SLASH_ARC} (0): 16-segment 150° 3-layer beveled golden-cyan Khopesh crescent ({@code #FFFBF0 -> #FFD04D -> #1AD9D9}).</li>
 *   <li>{@code SOLAR_OBELISK_PILLAR} (1): 6.0-block tall rotating spiral golden-cyan solar obelisk beam + glowing base shockwave ring.</li>
 *   <li>{@code JUDGMENT_CIRCLE} (2): 9.5-block dual counter-rotating outer Egyptian hieroglyph ring ({@code Y + 0.08}) &amp; inner Eye of Horus lotus seal ({@code Y + 0.11}).</li>
 *   <li>{@code SHOCKWAVE_RING} (3): Rapidly expanding golden-cyan wave crest with flared 3D conical golden energy lip.</li>
 *   <li>{@code OBELISK_WARNING} (4): 12-tick floor telegraph warning circle tightening sharply before obelisk eruption.</li>
 * </ul>
 */
public class AnubisVfxRenderer extends EntityRenderer<AnubisVfxEntity> {
	private static final ResourceLocation KHOPESH_RIBBON_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/anubis_khopesh_ribbon.png");
	private static final ResourceLocation JUDGMENT_OUTER_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/anubis_judgment_outer.png");
	private static final ResourceLocation JUDGMENT_INNER_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/anubis_judgment_inner.png");
	private static final ResourceLocation SHOCKWAVE_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/anubis_shockwave_ring.png");
	private static final ResourceLocation BEAM_TEX =
		ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

	public AnubisVfxRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(AnubisVfxEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		AnubisVfxEntity entity,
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
		if (variant == AnubisVfxEntity.VARIANT_KHOPESH_SLASH_ARC) {
			poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getVfxYaw()));
			poseStack.mulPose(Axis.XP.rotationDegrees(entity.getVfxPitch()));
			poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getVfxRoll()));
			renderKhopeshSlashArc(poseStack, bufferSource, entity.getRadius(), p);
		} else if (variant == AnubisVfxEntity.VARIANT_SOLAR_OBELISK_PILLAR) {
			renderSolarObeliskPillar(poseStack, bufferSource, entity.getRadius(), age, p);
		} else if (variant == AnubisVfxEntity.VARIANT_JUDGMENT_CIRCLE) {
			renderJudgmentCircle(poseStack, bufferSource, age, maxAge, entity.getRadius());
		} else if (variant == AnubisVfxEntity.VARIANT_SHOCKWAVE_RING) {
			renderShockwaveRing(poseStack, bufferSource, age, maxAge, entity.getRadius());
		} else if (variant == AnubisVfxEntity.VARIANT_OBELISK_WARNING) {
			renderObeliskWarning(poseStack, bufferSource, age, entity.getRadius(), p);
		}
		poseStack.popPose();

		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void renderKhopeshSlashArc(PoseStack poseStack, MultiBufferSource bufferSource, float radius, float p) {
		float sweepFrac = Mth.clamp(p / 0.32f, 0.16f, 1.0f);
		float easeSweep = 1.0f - (1.0f - sweepFrac) * (1.0f - sweepFrac);
		float inv = 1.0f - p;
		float alpha = Mth.clamp(inv * inv * (0.45f + 0.55f * inv), 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		float totalArc = 152.0f * Mth.DEG_TO_RAD;
		float startAng = -totalArc * 0.5f;
		float endAng = Mth.lerp(easeSweep, startAng + 26.0f * Mth.DEG_TO_RAD, totalArc * 0.5f);
		float rOuter = radius * (0.86f + 0.16f * easeSweep);
		float chordWidth = Math.max(0.95f, radius * 0.35f) * (1.0f - 0.30f * p);
		float halfY = 0.22f * (1.0f - 0.35f * p);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(KHOPESH_RIBBON_TEX));

		int segs = 16;
		int a = (int) (248 * alpha);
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

	private static void renderSolarObeliskPillar(
		PoseStack poseStack, MultiBufferSource bufferSource, float baseRadius, float age, float p
	) {
		// Explosive upward solar beam to 6.0 blocks in first 22% of lifetime, then rapid spiral dissipation!
		float rise = Mth.clamp(p / 0.22f, 0.16f, 1.0f);
		float easeRise = 1.0f - (1.0f - rise) * (1.0f - rise);
		float height = 6.0f * easeRise;
		float taper = 1.0f - 0.52f * p;
		float alpha = Mth.clamp((1.0f - p * p) * 1.18f, 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		// Golden-cyan solar burst ring at obelisk base
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.09f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 11.0f));
		VertexConsumer vcRing = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(SHOCKWAVE_TEX));
		drawHorizontalQuad(poseStack.last(), vcRing, baseRadius * (0.90f + 0.65f * p), 255, 255, 255, (int) (240 * alpha));
		poseStack.popPose();

		// Inner blazing white-gold solar obelisk core (6.0b tall!)
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 15.0f));
		VertexConsumer vcBeam = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEX));
		drawSpiralCylinder(poseStack.last(), vcBeam, baseRadius * 0.42f * taper, baseRadius * 0.22f * taper, height,
			255, 248, 206, (int) (248 * alpha), -p * 4.0f);
		poseStack.popPose();

		// Middle counter-spinning Pharaoh Gold energy sheath
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 11.5f));
		drawSpiralCylinder(poseStack.last(), vcBeam, baseRadius * 0.78f * taper, baseRadius * 0.55f * taper, height * 0.96f,
			255, 208, 77, (int) (185 * alpha), -p * 2.8f);
		poseStack.popPose();

		// Outer cyan hieroglyph soul aura rim
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 8.0f));
		drawSpiralCylinder(poseStack.last(), vcBeam, baseRadius * 1.02f * taper, baseRadius * 0.88f * taper, height * 0.86f,
			26, 217, 217, (int) (125 * alpha), -p * 2.2f);
		poseStack.popPose();
	}

	private static void renderJudgmentCircle(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float maxAge, float outerMaxR
	) {
		float scale;
		float alpha;
		if (age < 8.0f) {
			float t = age / 8.0f;
			float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
			scale = Mth.lerp(ease, 0.14f, 1.0f);
			alpha = Mth.clamp(t * 1.3f, 0.20f, 1.0f);
		} else if (age > maxAge - 9.0f) {
			float t = Mth.clamp((maxAge - age) / 9.0f, 0.0f, 1.0f);
			scale = Mth.lerp(t * t, 0.78f, 1.0f);
			alpha = t * t;
		} else {
			scale = 1.0f;
			alpha = 1.0f;
		}
		if (alpha <= 0.02f) {
			return;
		}

		float outerR = outerMaxR * scale;
		float innerR = outerMaxR * 0.56f * scale;

		// Outer 9.5b Egyptian hieroglyph ring at Y + 0.08 rotating clockwise
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.08f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 1.6f));
		VertexConsumer vcOut = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(JUDGMENT_OUTER_TEX));
		drawHorizontalQuad(poseStack.last(), vcOut, outerR, 255, 255, 255, (int) (242 * alpha));
		poseStack.popPose();

		// Inner Eye of Horus + 8-petal lotus sun disk at Y + 0.11 counter-rotating!
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.11f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 2.8f));
		VertexConsumer vcIn = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(JUDGMENT_INNER_TEX));
		drawHorizontalQuad(poseStack.last(), vcIn, innerR, 255, 255, 255, (int) (248 * alpha));
		poseStack.popPose();
	}

	private static void renderShockwaveRing(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float maxAge, float maxR
	) {
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);
		float ease = 1.0f - (1.0f - p) * (1.0f - p) * (1.0f - p);
		float radius = Mth.lerp(ease, 0.55f, maxR);
		float alpha = Mth.clamp((1.0f - p) * (1.0f - p * 0.6f), 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		poseStack.pushPose();
		poseStack.translate(0.0f, 0.10f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 5.0f));
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(SHOCKWAVE_TEX));
		drawHorizontalQuad(poseStack.last(), vc, radius, 255, 255, 255, (int) (245 * alpha));
		poseStack.popPose();

		float lipH = Math.max(0.20f, 1.05f * (1.0f - p * 0.75f));
		float rIn = Math.max(0.25f, radius * 0.84f);
		PoseStack.Pose pose = poseStack.last();
		int aLip = (int) (185 * alpha);
		int segs = 16;
		for (int i = 0; i < segs; i++) {
			float a0 = (i / (float) segs) * Mth.TWO_PI;
			float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quadDouble(pose, vc,
				c0 * radius, 0.10f, s0 * radius,
				c1 * radius, 0.10f, s1 * radius,
				c1 * rIn, 0.10f + lipH, s1 * rIn,
				c0 * rIn, 0.10f + lipH, s0 * rIn,
				255, 218, 92, aLip, 14,
				0.5f, 0.5f, 0.04f, 0.25f,
				c0, 0.5f, s0);
		}
	}

	private static void renderObeliskWarning(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float radius, float p
	) {
		// Telegraph intensity ramps briskly from 0.45 -> 1.0 right before eruption!
		float pulse = 0.75f + 0.25f * Mth.sin(age * 1.4f);
		float alpha = Mth.clamp((0.55f + 0.45f * p) * pulse, 0.25f, 1.0f);

		// Fixed outer golden Eye of Horus target zone at Y + 0.09
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.09f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 5.0f));
		VertexConsumer vcIn = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(JUDGMENT_INNER_TEX));
		drawHorizontalQuad(poseStack.last(), vcIn, radius, 255, 224, 100, (int) (225 * alpha));
		poseStack.popPose();

		// Rapidly contracting cyan-gold timer ring converging to center as p -> 1.0!
		float shrinkR = Mth.lerp(p, radius * 1.25f, radius * 0.18f);
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.12f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 9.0f));
		VertexConsumer vcRing = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(SHOCKWAVE_TEX));
		drawHorizontalQuad(poseStack.last(), vcRing, shrinkR, 120, 255, 245, (int) (245 * alpha));
		poseStack.popPose();
	}

	private static void drawSpiralCylinder(
		PoseStack.Pose pose, VertexConsumer vc,
		float rBot, float rTop, float height,
		int cr, int cg, int cb, int alpha, float vScroll
	) {
		int sides = 10;
		float twist = 1.25f;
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
				0.0f, 1.0f, vScroll, vScroll + 3.0f,
				c0, 0.0f, s0);
		}
	}

	private static void drawHorizontalQuad(PoseStack.Pose pose, VertexConsumer vc, float r, int cr, int cg, int cb, int a) {
		quadDouble(pose, vc,
			-r, 0.0f, -r,
			-r, 0.0f,  r,
			 r, 0.0f,  r,
			 r, 0.0f, -r,
			cr, cg, cb, a, a,
			0.0f, 1.0f, 0.0f, 1.0f,
			0.0f, 1.0f, 0.0f);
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
	public ResourceLocation getTextureLocation(AnubisVfxEntity entity) {
		return KHOPESH_RIBBON_TEX;
	}
}

