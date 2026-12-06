package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SakuraDomainVfxEntity;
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
 * Emissive floor rune-circle &amp; shockwave renderer for {@link SakuraDomainVfxEntity}:
 * <ul>
 *   <li>{@code DOMAIN_CIRCLE}: Renders at {@code Y + 0.08} with dual counter-rotating 256×256 sakura temple seals
 *       (9.5b outer clockwise + 5.2b inner counter-clockwise), 12t ease-out open and 10t shrink/fade close.</li>
 *   <li>{@code SHOCKWAVE_RING}: Rapidly expanding floor shockwave ring + flared 3D conical energy lip.</li>
 *   <li>{@code STRIKE_WARNING}: Crisp 1.8b fast-spinning crimson-pink floor target seal for falling Phantom Blades.</li>
 * </ul>
 */
public class SakuraDomainVfxRenderer extends EntityRenderer<SakuraDomainVfxEntity> {
	private static final ResourceLocation DOMAIN_OUTER_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/sakura_domain_outer.png");
	private static final ResourceLocation DOMAIN_INNER_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/sakura_domain_inner.png");
	private static final ResourceLocation SHOCKWAVE_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/sakura_shockwave_ring.png");

	public SakuraDomainVfxRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(SakuraDomainVfxEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		SakuraDomainVfxEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		float maxAge = Math.max(6.0f, entity.getMaxAge());
		if (age >= maxAge) {
			return;
		}
		int variant = entity.getVariant();
		float maxR = entity.getMaxRadius();
		int style = entity.getStyle();

		poseStack.pushPose();
		if (variant == SakuraDomainVfxEntity.VARIANT_DOMAIN_CIRCLE) {
			renderDomainCircle(poseStack, bufferSource, age, maxAge, maxR);
		} else if (variant == SakuraDomainVfxEntity.VARIANT_SHOCKWAVE_RING) {
			renderShockwaveRing(poseStack, bufferSource, age, maxAge, maxR, style);
		} else if (variant == SakuraDomainVfxEntity.VARIANT_STRIKE_WARNING) {
			renderStrikeWarning(poseStack, bufferSource, age, maxAge, maxR);
		} else if (variant == SakuraDomainVfxEntity.VARIANT_VERTICAL_RING) {
			renderVerticalSonicRing(poseStack, bufferSource, age, maxAge, maxR, entity.getVfxYaw(), entity.getVfxPitch());
		}
		poseStack.popPose();

		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void renderDomainCircle(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float maxAge, float outerMaxR
	) {
		// Ease-out cubic scale 0.1 -> 1.0 over first 12 ticks; smooth ease-in shrink & fade over final 10 ticks!
		float scale;
		float alpha;
		if (age < 12.0f) {
			float t = age / 12.0f;
			float ease = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
			scale = Mth.lerp(ease, 0.10f, 1.0f);
			alpha = Mth.clamp(t * 1.25f, 0.15f, 1.0f);
		} else if (age > maxAge - 10.0f) {
			float t = Mth.clamp((maxAge - age) / 10.0f, 0.0f, 1.0f);
			scale = Mth.lerp(t * t, 0.72f, 1.0f);
			alpha = t * t;
		} else {
			scale = 1.0f;
			alpha = 1.0f;
		}
		if (alpha <= 0.02f) {
			return;
		}

		float outerR = outerMaxR * scale;
		float innerR = (outerMaxR * (5.2f / 9.5f)) * scale;
		int aOut = (int) (238 * alpha);
		int aIn  = (int) (248 * alpha);

		// Layer 1 (Outer 9.5b temple circle @ Y + 0.08, rotating clockwise!)
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.08f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 0.90f));
		VertexConsumer vcOut = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(DOMAIN_OUTER_TEX));
		drawHorizontalQuad(poseStack.last(), vcOut, outerR, 255, 255, 255, aOut);
		poseStack.popPose();

		// Layer 2 (Inner 5.2b ancient sakura & sword seal @ Y + 0.11, rotating counter-clockwise!)
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.11f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 1.65f));
		VertexConsumer vcIn = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(DOMAIN_INNER_TEX));
		drawHorizontalQuad(poseStack.last(), vcIn, innerR, 255, 255, 255, aIn);
		poseStack.popPose();
	}

	private static void renderShockwaveRing(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float maxAge, float maxR, int style
	) {
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);
		// Rapid ease-out expansion from 0.5 -> maxR!
		float ease = 1.0f - (1.0f - p) * (1.0f - p) * (1.0f - p);
		float radius = Mth.lerp(ease, 0.5f, maxR);
		float alpha = Mth.clamp((1.0f - p) * (1.0f - p * 0.65f), 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}

		int rCol = 255;
		int gCol = (style == SakuraDomainVfxEntity.STYLE_GOLD) ? 235 : (style == SakuraDomainVfxEntity.STYLE_CRIMSON ? 170 : 255);
		int bCol = (style == SakuraDomainVfxEntity.STYLE_GOLD) ? 185 : (style == SakuraDomainVfxEntity.STYLE_CRIMSON ? 195 : 255);
		int aFloor = (int) (245 * alpha);
		int aDome  = (int) (175 * alpha);

		// Flat razor shockwave ring @ Y + 0.10
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.10f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 4.5f));
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(SHOCKWAVE_TEX));
		drawHorizontalQuad(poseStack.last(), vc, radius, rCol, gCol, bCol, aFloor);
		poseStack.popPose();

		// Flared 3D conical energy lip rising cleanly around perimeter and thinning as it expands!
		float lipHeight = Math.max(0.18f, 0.95f * (1.0f - p * 0.78f));
		float rInner = Math.max(0.25f, radius * 0.84f);
		PoseStack.Pose pose = poseStack.last();
		int segs = 16;
		for (int i = 0; i < segs; i++) {
			float a0 = (i / (float) segs) * Mth.TWO_PI;
			float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quadDouble(pose, vc,
				c0 * radius, 0.09f, s0 * radius,
				c1 * radius, 0.09f, s1 * radius,
				c1 * rInner, 0.09f + lipHeight, s1 * rInner,
				c0 * rInner, 0.09f + lipHeight, s0 * rInner,
				rCol, gCol, bCol, aDome, 12,
				0.5f, 0.5f, 0.04f, 0.22f,
				c0, 0.5f, s0);
		}
	}

	private static void renderStrikeWarning(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float maxAge, float maxR
	) {
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);
		float alpha = Mth.clamp(0.45f + 0.55f * p, 0.0f, 1.0f);
		int aOut = (int) (245 * alpha);
		int aIn  = (int) (230 * alpha);

		// Fast-spinning crimson-pink outer telegraph rune ring (`radius = 1.8b`)
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.12f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 9.0f));
		VertexConsumer vcOut = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(DOMAIN_OUTER_TEX));
		drawHorizontalQuad(poseStack.last(), vcOut, maxR, 255, 115, 165, aOut);
		poseStack.popPose();

		// Tightening inner lock-on shockwave converging smoothly toward center before Phantom Blade slam!
		float lockR = Mth.lerp(p, maxR * 0.92f, 0.22f);
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.14f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 12.0f));
		VertexConsumer vcIn = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(SHOCKWAVE_TEX));
		drawHorizontalQuad(poseStack.last(), vcIn, lockR, 255, 220, 235, aIn);
		poseStack.popPose();
	}

	private static void renderVerticalSonicRing(
		PoseStack poseStack, MultiBufferSource bufferSource, float age, float maxAge, float maxR, float yawDeg, float pitchDeg
	) {
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);
		float ease = 1.0f - (1.0f - p) * (1.0f - p);
		float radius = Mth.lerp(ease, 0.55f, maxR);
		float alpha = Mth.clamp((1.0f - p) * (1.0f - p * 0.5f), 0.0f, 1.0f);
		if (alpha <= 0.02f) {
			return;
		}
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));
		poseStack.mulPose(Axis.XP.rotationDegrees(-pitchDeg));
		poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 8.0f));
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(SHOCKWAVE_TEX));
		drawHorizontalQuad(poseStack.last(), vc, radius, 255, 225, 242, (int) (220 * alpha));
		poseStack.popPose();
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
	public ResourceLocation getTextureLocation(SakuraDomainVfxEntity entity) {
		return DOMAIN_OUTER_TEX;
	}
}

