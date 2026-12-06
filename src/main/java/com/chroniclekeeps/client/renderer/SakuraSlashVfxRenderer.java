package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SakuraSlashVfxEntity;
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
 * Emissive 3D mesh renderer for {@link SakuraSlashVfxEntity}:
 * <ul>
 *   <li>{@code SWEEP_ARC}: 16-segment 155° curved 3-band sakura sword ribbon sweeping open with cubic ease-out fade.</li>
 *   <li>{@code CROSS_SLASH}: Sharp intersecting spatial diamond X-cut (Judgement Cut / impact tear).</li>
 *   <li>{@code PHANTOM_BLADE}: Translucent luminous Spirit Odachi plunging from +6.0b into the floor and shattering.</li>
 *   <li>{@code LIGHT_PILLAR}: Tall 8-sided tapered sword-aura pillar flaring upward on Domain activation.</li>
 * </ul>
 */
public class SakuraSlashVfxRenderer extends EntityRenderer<SakuraSlashVfxEntity> {
	private static final ResourceLocation RIBBON_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/sakura_slash_ribbon.png");
	private static final ResourceLocation BEAM_TEX =
		ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

	public SakuraSlashVfxRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(SakuraSlashVfxEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		SakuraSlashVfxEntity entity,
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

		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getVfxYaw()));
		poseStack.mulPose(Axis.XP.rotationDegrees(entity.getVfxPitch()));
		poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getVfxRoll()));

		int variant = entity.getVariant();
		if (variant == SakuraSlashVfxEntity.VARIANT_SWEEP_ARC) {
			renderSweepArc(poseStack, bufferSource, entity.getRadius(), p);
		} else if (variant == SakuraSlashVfxEntity.VARIANT_CROSS_SLASH) {
			renderCrossSlash(poseStack, bufferSource, entity.getRadius(), p);
		} else if (variant == SakuraSlashVfxEntity.VARIANT_PHANTOM_BLADE) {
			renderPhantomBlade(poseStack, bufferSource, entity.getRadius(), p);
		} else if (variant == SakuraSlashVfxEntity.VARIANT_LIGHT_PILLAR) {
			renderLightPillar(poseStack, bufferSource, entity.getRadius(), p);
		}

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void renderSweepArc(PoseStack poseStack, MultiBufferSource bufferSource, float radius, float p) {
		// Rapid dynamic sweep expansion (0..0.34), then cubic ease-out smooth fade (1-p)^3!
		float sweepFrac = Mth.clamp(p / 0.34f, 0.15f, 1.0f);
		float easeSweep = 1.0f - (1.0f - sweepFrac) * (1.0f - sweepFrac);
		float inv = 1.0f - p;
		float alpha = Mth.clamp(inv * inv * (0.45f + 0.55f * inv), 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		float totalArc = 156.0f * Mth.DEG_TO_RAD;
		float startAng = -totalArc * 0.5f;
		float endAng = Mth.lerp(easeSweep, startAng + 24.0f * Mth.DEG_TO_RAD, totalArc * 0.5f);
		float rOuter = radius * (0.86f + 0.16f * easeSweep);
		float chordWidth = Math.max(0.85f, radius * 0.34f) * (1.0f - 0.35f * p);
		float halfY = 0.16f * (1.0f - 0.4f * p);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(RIBBON_TEX));

		int segs = 16;
		int baseAlpha = (int) (245 * alpha);
		for (int i = 0; i < segs; i++) {
			float f0 = (float) i / (float) segs;
			float f1 = (float) (i + 1) / (float) segs;
			float a0 = Mth.lerp(f0, startAng, endAng);
			float a1 = Mth.lerp(f1, startAng, endAng);

			float env0 = Mth.sin(f0 * Mth.PI);
			float env1 = Mth.sin(f1 * Mth.PI);
			float w0 = chordWidth * (0.18f + 0.82f * env0);
			float w1 = chordWidth * (0.18f + 0.82f * env1);
			float y0 = halfY * env0;
			float y1 = halfY * env1;

			// Forward in MC entity space (after YP(-yaw)) is +Z; sweep spans left-to-right around +Z
			float ox0 = Mth.sin(a0) * rOuter;
			float oz0 = Mth.cos(a0) * rOuter;
			float ox1 = Mth.sin(a1) * rOuter;
			float oz1 = Mth.cos(a1) * rOuter;

			float ix0 = Mth.sin(a0) * (rOuter - w0);
			float iz0 = Mth.cos(a0) * (rOuter - w0);
			float ix1 = Mth.sin(a1) * (rOuter - w1);
			float iz1 = Mth.cos(a1) * (rOuter - w1);

			float mx0 = (ox0 + ix0) * 0.5f;
			float mz0 = (oz0 + iz0) * 0.5f;
			float mx1 = (ox1 + ix1) * 0.5f;
			float mz1 = (oz1 + iz1) * 0.5f;

			// Upper sloped bevel & lower sloped bevel give real 3D thickness visible from side & above!
			quadDouble(pose, vc,
				ox0, 0.0f, oz0,  mx0, y0, mz0,  mx1, y1, mz1,  ox1, 0.0f, oz1,
				255, 255, 255, baseAlpha, baseAlpha, f0, f1, 0.0f, 0.45f, 0.0f, 1.0f, 0.0f);
			quadDouble(pose, vc,
				mx0, y0, mz0,  ix0, 0.0f, iz0,  ix1, 0.0f, iz1,  mx1, y1, mz1,
				255, 255, 255, baseAlpha, baseAlpha, f0, f1, 0.45f, 1.0f, 0.0f, 1.0f, 0.0f);
			quadDouble(pose, vc,
				ox0, 0.0f, oz0,  ox1, 0.0f, oz1,  mx1, -y1, mz1,  mx0, -y0, mz0,
				255, 255, 255, baseAlpha, baseAlpha, f0, f1, 0.0f, 0.45f, 0.0f, -1.0f, 0.0f);
		}
	}

	private static void renderCrossSlash(PoseStack poseStack, MultiBufferSource bufferSource, float radius, float p) {
		// Explosive white-pink flash then razor width pinch & dissolve over 8 ticks!
		float lengthScale = 0.65f + 0.55f * (1.0f - (1.0f - p) * (1.0f - p));
		float widthScale = Math.max(0.05f, (1.0f - p) * (1.0f - p));
		float alpha = Mth.clamp((1.0f - p * p) * 1.15f, 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(RIBBON_TEX));
		float halfLen = radius * lengthScale;
		float halfWid = Math.max(0.10f, radius * 0.14f) * widthScale;

		// Two intersecting 3D diamond spatial cuts at crisp X angles (+38° and -42° with 3D yaw twist!)
		float[][] planes = {
			{ 38.0f,  14.0f, 0.0f},
			{-42.0f, -18.0f, 8.0f}
		};
		for (float[] ang : planes) {
			poseStack.pushPose();
			poseStack.mulPose(Axis.ZP.rotationDegrees(ang[0]));
			poseStack.mulPose(Axis.YP.rotationDegrees(ang[1]));
			poseStack.mulPose(Axis.XP.rotationDegrees(ang[2]));
			PoseStack.Pose pose = poseStack.last();

			// Crossed perpendicular diamond planes so it reads razor-sharp from ALL 360° viewpoints!
			drawDiamondCut(pose, vc, halfLen, halfWid, 0.0f, alpha);
			poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
			drawDiamondCut(poseStack.last(), vc, halfLen, halfWid * 0.85f, 0.0f, alpha);
			poseStack.popPose();
		}
	}

	private static void drawDiamondCut(PoseStack.Pose pose, VertexConsumer vc, float halfLen, float halfWid, float zOff, float alpha) {
		int aCore = (int) (255 * alpha);
		int aEdge = (int) (220 * alpha);
		// Left half diamond -> razor tip at -halfLen, wide blazing center at 0 -> razor tip at +halfLen
		quadDouble(pose, vc,
			-halfLen, 0.0f, zOff,  0.0f, halfWid, zOff,  halfLen, 0.0f, zOff,  0.0f, 0.0f, zOff,
			255, 245, 252, aCore, aEdge, 0.0f, 1.0f, 0.0f, 0.42f, 0.0f, 0.0f, 1.0f);
		quadDouble(pose, vc,
			-halfLen, 0.0f, zOff,  0.0f, 0.0f, zOff,  halfLen, 0.0f, zOff,  0.0f, -halfWid, zOff,
			255, 110, 185, aEdge, aCore, 0.0f, 1.0f, 0.42f, 0.92f, 0.0f, 0.0f, 1.0f);
	}

	private static void renderPhantomBlade(PoseStack poseStack, MultiBufferSource bufferSource, float bladeScale, float p) {
		// Plunges rapidly from +6.0b into Y=0.0 (0..0.36), holds embedded with shudder (0.36..0.68), shatters upward (0.68..1.0)!
		float dropFrac = Mth.clamp(p / 0.36f, 0.0f, 1.0f);
		float yOffset = (1.0f - dropFrac * dropFrac) * 6.0f;
		float fadeOut = p < 0.65f ? 1.0f : Mth.clamp(1.0f - (p - 0.65f) / 0.35f, 0.0f, 1.0f);
		float fadeIn = Mth.clamp(p / 0.14f, 0.25f, 1.0f);
		float alpha = fadeIn * fadeOut;
		if (alpha <= 0.02f) {
			return;
		}
		float shatterExpand = p < 0.65f ? 1.0f : (1.0f + (p - 0.65f) * 0.75f);

		poseStack.pushPose();
		poseStack.translate(0.0f, yOffset, 0.0f);
		poseStack.scale(shatterExpand, 1.0f, shatterExpand);
		PoseStack.Pose pose = poseStack.last();

		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEX));
		float bladeLen = Math.max(2.6f, bladeScale);
		float tipY = -0.25f;
		float guardY = tipY + bladeLen;
		float hiltTopY = guardY + 1.15f;

		int aCore = (int) (250 * alpha);
		int aAura = (int) (175 * alpha);
		int aGold = (int) (235 * alpha);

		// Inner luminous white-pink tapered Odachi blade (2 crossed diamond planes -> crisp 3D from any angle!)
		drawBladeCross(pose, vc, tipY, guardY, 0.14f, 255, 245, 250, aCore);
		// Outer sakura pink aura sheath (1.8x wider translucent glow)
		drawBladeCross(pose, vc, tipY - 0.12f, guardY + 0.05f, 0.28f, 255, 77, 166, aAura);
		// Antique-gold translucent Tsuba crossguard & vertical spirit hilt
		drawFlatBoxEmissive(pose, vc, -0.34f, guardY - 0.06f, -0.34f, 0.34f, guardY + 0.06f, 0.34f, 255, 217, 112, aGold);
		drawFlatBoxEmissive(pose, vc, -0.08f, guardY + 0.06f, -0.08f, 0.08f, hiltTopY, 0.08f, 175, 22, 68, aCore);
		drawFlatBoxEmissive(pose, vc, -0.11f, hiltTopY, -0.11f, 0.11f, hiltTopY + 0.14f, 0.11f, 255, 217, 112, aGold);

		poseStack.popPose();
	}

	private static void drawBladeCross(PoseStack.Pose pose, VertexConsumer vc, float yTip, float yBase, float halfW, int r, int g, int b, int a) {
		float yMid = yTip + (yBase - yTip) * 0.22f;
		// Plane XY (Z=0)
		quadDouble(pose, vc,
			0.0f, yTip, 0.0f,  -halfW, yMid, 0.0f,  -halfW, yBase, 0.0f,  0.0f, yBase, 0.0f,
			r, g, b, a, a, 0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 0.0f, 1.0f);
		quadDouble(pose, vc,
			0.0f, yTip, 0.0f,  0.0f, yBase, 0.0f,  halfW, yBase, 0.0f,  halfW, yMid, 0.0f,
			r, g, b, a, a, 0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 0.0f, 1.0f);
		// Plane YZ (X=0)
		quadDouble(pose, vc,
			0.0f, yTip, 0.0f,  0.0f, yMid, -halfW,  0.0f, yBase, -halfW,  0.0f, yBase, 0.0f,
			r, g, b, a, a, 0.0f, 1.0f, 0.0f, 1.0f, 1.0f, 0.0f, 0.0f);
		quadDouble(pose, vc,
			0.0f, yTip, 0.0f,  0.0f, yBase, 0.0f,  0.0f, yBase, halfW,  0.0f, yMid, halfW,
			r, g, b, a, a, 0.0f, 1.0f, 0.0f, 1.0f, 1.0f, 0.0f, 0.0f);
	}

	private static void renderLightPillar(PoseStack poseStack, MultiBufferSource bufferSource, float radius, float p) {
		float height = 11.5f * Mth.clamp(p / 0.20f, 0.2f, 1.0f);
		float shrink = 1.0f - p * 0.72f;
		float alpha = Mth.clamp((1.0f - p * p) * 1.15f, 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}
		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEX));

		drawCylinderPillar(pose, vc, Math.max(0.22f, radius * 0.42f) * shrink, height, 255, 245, 250, (int) (240 * alpha), p);
		drawCylinderPillar(pose, vc, Math.max(0.45f, radius) * shrink, height * 0.92f, 255, 77, 166, (int) (155 * alpha), -p * 1.4f);
	}

	private static void drawCylinderPillar(PoseStack.Pose pose, VertexConsumer vc, float r, float h, int cr, int cg, int cb, int a, float vOff) {
		int sides = 8;
		float rTop = r * 0.55f;
		for (int i = 0; i < sides; i++) {
			float a0 = (i / (float) sides) * Mth.TWO_PI;
			float a1 = ((i + 1) / (float) sides) * Mth.TWO_PI;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quadDouble(pose, vc,
				c0 * r, 0.05f, s0 * r,
				c1 * r, 0.05f, s1 * r,
				c1 * rTop, h, s1 * rTop,
				c0 * rTop, h, s0 * rTop,
				cr, cg, cb, a, Math.max(8, a / 6), 0.0f, 1.0f, vOff, vOff + 3.0f, c0, 0.0f, s0);
		}
	}

	private static void drawFlatBoxEmissive(
		PoseStack.Pose pose, VertexConsumer vc,
		float x0, float y0, float z0, float x1, float y1, float z1,
		int r, int g, int b, int a
	) {
		quadDouble(pose, vc, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, a, a, 0, 1, 0, 1, 0, 0, -1);
		quadDouble(pose, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a, a, 0, 1, 0, 1, 0, 0, 1);
		quadDouble(pose, vc, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a, a, 0, 1, 0, 1, -1, 0, 0);
		quadDouble(pose, vc, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, a, a, 0, 1, 0, 1, 1, 0, 0);
		quadDouble(pose, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, a, a, 0, 1, 0, 1, 0, 1, 0);
		quadDouble(pose, vc, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a, a, 0, 1, 0, 1, 0, -1, 0);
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
	public ResourceLocation getTextureLocation(SakuraSlashVfxEntity entity) {
		return RIBBON_TEX;
	}
}

