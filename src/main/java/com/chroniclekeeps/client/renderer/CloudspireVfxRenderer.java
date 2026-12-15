package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.CloudspireVfxEntity;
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
 * Pure Physical 3D Crystal-Wind VFX Renderer for {@link CloudspireVfxEntity}.
 * <ul>
 *   <li>{@link CloudspireVfxEntity#MODE_WIND_SLASH}: Razor-beveled 136° cyan-white 3D wing-cleave arc (Skill 1).</li>
 *   <li>{@link CloudspireVfxEntity#MODE_SHOCKWAVE_BURST}: Expanding volumetric 3D ring of 12 outward-angled faceted
 *       crystal shards &amp; upright billowing gale crests (Skill 4 — ZERO flat floor magic circles!).</li>
 * </ul>
 */
public class CloudspireVfxRenderer extends EntityRenderer<CloudspireVfxEntity> {
	private static final ResourceLocation WIND_SLASH_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/wind_slash_ribbon.png");

	public CloudspireVfxRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(CloudspireVfxEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		CloudspireVfxEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		float maxAge = Math.max(4.0f, entity.getMaxAge());
		if (age >= maxAge) {
			return;
		}
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);

		poseStack.pushPose();
		if (entity.getMode() == CloudspireVfxEntity.MODE_SHOCKWAVE_BURST) {
			render3DShockwaveBurst(poseStack, bufferSource, entity.getRadius(), p);
		} else {
			poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getVfxYaw()));
			poseStack.mulPose(Axis.XP.rotationDegrees(entity.getVfxPitch()));
			poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getVfxRoll()));
			renderWindSlashArc(poseStack, bufferSource, entity.getRadius(), p);
		}
		poseStack.popPose();

		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void renderWindSlashArc(PoseStack poseStack, MultiBufferSource bufferSource, float radius, float p) {
		float sweepFrac = Mth.clamp(p / 0.30f, 0.18f, 1.0f);
		float easeSweep = 1.0f - (1.0f - sweepFrac) * (1.0f - sweepFrac);
		float inv = 1.0f - p;
		float alpha = Mth.clamp(inv * inv * (0.50f + 0.50f * inv), 0.0f, 1.0f);
		if (alpha <= 0.02f) return;

		float totalArc = 136.0f * Mth.DEG_TO_RAD;
		float startAng = -totalArc * 0.5f;
		float endAng = Mth.lerp(easeSweep, startAng + 26.0f * Mth.DEG_TO_RAD, totalArc * 0.5f);
		float rOuter = radius * (0.84f + 0.18f * easeSweep);
		float chordW = Math.max(1.05f, radius * 0.36f) * (1.0f - 0.28f * p);
		float halfY = 0.26f * (1.0f - 0.32f * p);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(WIND_SLASH_TEX));
		int a = (int) (248 * alpha);

		int segs = 16;
		for (int i = 0; i < segs; i++) {
			float f0 = i / (float) segs;
			float f1 = (i + 1) / (float) segs;
			float a0 = Mth.lerp(f0, startAng, endAng);
			float a1 = Mth.lerp(f1, startAng, endAng);
			float env0 = Mth.sin(f0 * Mth.PI);
			float env1 = Mth.sin(f1 * Mth.PI);
			float w0 = chordW * (0.20f + 0.80f * env0);
			float w1 = chordW * (0.20f + 0.80f * env1);
			float y0 = halfY * env0;
			float y1 = halfY * env1;

			float ox0 = Mth.sin(a0) * rOuter, oz0 = Mth.cos(a0) * rOuter;
			float ox1 = Mth.sin(a1) * rOuter, oz1 = Mth.cos(a1) * rOuter;
			float ix0 = Mth.sin(a0) * (rOuter - w0), iz0 = Mth.cos(a0) * (rOuter - w0);
			float ix1 = Mth.sin(a1) * (rOuter - w1), iz1 = Mth.cos(a1) * (rOuter - w1);
			float mx0 = (ox0 + ix0) * 0.5f, mz0 = (oz0 + iz0) * 0.5f;
			float mx1 = (ox1 + ix1) * 0.5f, mz1 = (oz1 + iz1) * 0.5f;

			quadDouble(pose, vc, ox0, 0, oz0, mx0, y0, mz0, mx1, y1, mz1, ox1, 0, oz1, 255, 255, 255, a, f0, f1, 0.0f, 0.45f, 0, 1, 0);
			quadDouble(pose, vc, mx0, y0, mz0, ix0, 0, iz0, ix1, 0, iz1, mx1, y1, mz1, 255, 255, 255, a, f0, f1, 0.45f, 1.0f, 0, 1, 0);
			quadDouble(pose, vc, ox0, 0, oz0, ox1, 0, oz1, mx1, -y1, mz1, mx0, -y0, mz0, 255, 255, 255, a, f0, f1, 0.0f, 0.45f, 0, -1, 0);
		}
	}

	/**
	 * Pure 3D Volumetric Crystal-Gale Shockwave Burst (Skill 4):
	 * 12 upright angled 3D crystal-wind shockwave fins + billowing vertical gale wall racing outward
	 * from 0.9b to maxRadius (5.5b) — ZERO flat decals pasted on the ground!
	 */
	private static void render3DShockwaveBurst(PoseStack poseStack, MultiBufferSource bufferSource, float maxRadius, float p) {
		float easeOut = 1.0f - (1.0f - p) * (1.0f - p) * (1.0f - p);
		float inv = 1.0f - p;
		float alpha = Mth.clamp(inv * (0.45f + 0.55f * inv), 0.0f, 1.0f);
		if (alpha <= 0.02f) return;

		float curR = Mth.lerp(easeOut, 0.85f, maxRadius);
		float wallH = (2.15f - 1.05f * p) * (0.55f + 0.45f * Mth.sin(Math.min(1.0f, p * 1.4f) * Mth.PI));
		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(WIND_SLASH_TEX));

		// 1. Expanding upright 3D billowing gale-crest cylinder wall (angled outward 35° like a real sonic blast wave!)
		int segs = 16;
		int wallA = (int) (198 * alpha);
		float rTop = curR + wallH * 0.58f;
		float rBot = Math.max(0.35f, curR - 0.35f);
		for (int i = 0; i < segs; i++) {
			float a0 = (i / (float) segs) * Mth.TWO_PI;
			float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quadDouble(
				pose, vc,
				c0 * rTop, wallH, s0 * rTop,
				c0 * rBot, 0.08f, s0 * rBot,
				c1 * rBot, 0.08f, s1 * rBot,
				c1 * rTop, wallH, s1 * rTop,
				210, 248, 255, wallA,
				i / (float) segs, (i + 1) / (float) segs, 0.0f, 0.92f,
				(c0 + c1) * 0.5f, 0.35f, (s0 + s1) * 0.5f
			);
		}

		// 2. 12 Dramatic outward-exploding 3D faceted crystal shockwave spikes flying radially outward!
		int spikes = 12;
		int spA = (int) (240 * alpha);
		for (int i = 0; i < spikes; i++) {
			float ang = (i / (float) spikes) * Mth.TWO_PI + 0.14f;
			float ca = Mth.cos(ang), sa = Mth.sin(ang);
			float tx = -sa, tz = ca;
			float rBase = Math.max(0.4f, curR - 0.55f);
			float rTip = curR + 1.10f * (1.0f - 0.35f * p);
			float hTip = (i % 2 == 0 ? 2.65f : 1.95f) * (1.0f - 0.30f * p);
			float halfW = 0.28f * (1.0f - 0.25f * p);

			float bx0 = ca * rBase + tx * halfW, bz0 = sa * rBase + tz * halfW;
			float bx1 = ca * rBase - tx * halfW, bz1 = sa * rBase - tz * halfW;
			float mx = ca * (rBase + 0.35f), mz = sa * (rBase + 0.35f);
			float tipX = ca * rTip, tipZ = sa * rTip;

			// Two angled 3D ridge faces forming a sharp V-bevel crystal shard erupting outward!
			quadDouble(pose, vc, bx0, 0.12f, bz0, mx, 0.45f, mz, tipX, hTip, tipZ, tipX, hTip * 0.92f, tipZ,
				155, 242, 255, spA, 0.2f, 0.8f, 0.0f, 0.55f, tx, 0.5f, tz);
			quadDouble(pose, vc, mx, 0.45f, mz, bx1, 0.12f, bz1, tipX, hTip * 0.92f, tipZ, tipX, hTip, tipZ,
				242, 255, 255, spA, 0.2f, 0.8f, 0.0f, 0.55f, -tx, 0.5f, -tz);
		}
	}

	private static void quadDouble(
		PoseStack.Pose pose, VertexConsumer vc,
		float x0, float y0, float z0, float x1, float y1, float z1,
		float x2, float y2, float z2, float x3, float y3, float z3,
		int r, int g, int b, int a,
		float u0, float u1, float v0, float v1, float nx, float ny, float nz
	) {
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);

		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
	}

	@Override
	public ResourceLocation getTextureLocation(CloudspireVfxEntity entity) {
		return WIND_SLASH_TEX;
	}
}
