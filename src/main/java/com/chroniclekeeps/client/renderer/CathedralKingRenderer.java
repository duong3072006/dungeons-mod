package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.CathedralKingModel;
import com.chroniclekeeps.entity.CathedralKingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * Renders The Ashen King — Grand Cathedral Sovereign Boss (~3.3-3.5 blocks tall at MODEL_SCALE = 0.70F):
 * - Main pass: RenderType.entityCutoutNoCull(BASE_TEXTURE) for bright forged-bronze helm/crown & smoke cutout.
 * - Emissive pass: EyesLayer backed by RenderType.eyes(EMISSIVE_TEXTURE) illuminating eyes, luminous central
 *   crown spire ridge, chest cross/arc, gauntlet slits, sword edges & embers.
 * - Skill 4 3D VFX:
 *     (A) RadiantLightGreatswordLayer (scale-compensated via invScale = 1 / MODEL_SCALE):
 *         Exact 18.0-block world-space length, 1.8-block broad flat-diamond 3D Radiant Light Greatsword
 *         (core #FFFDE8 alpha 0.95 + outer aura #FFA928 alpha 0.42), rigidly locked via applyGreatswordTransform.
 *     (B) True Unscaled Entity World-Space 220-deg Dual-Ring Arc Slash Wave rendered directly in render():
 *         - Outer 36-segment curved blade wave: radius 15.0 -> 19.5 blocks (4.5-block broad wave!)
 *         - Inner 36-segment shock wave: radius 9.5 -> 12.5 blocks
 *         - Placed at exact player chest level (y + 1.35 blocks), tilted 10 deg, aligned to LOCKED_YAW!
 */
public class CathedralKingRenderer extends MobRenderer<CathedralKingEntity, CathedralKingModel> {
	public static final float MODEL_SCALE = 0.70f;

	// Exact verified world-space Skill 4 dimensions (in Minecraft blocks)
	public static final float LIGHT_BLADE_WORLD_LENGTH = 18.0f;
	public static final float LIGHT_BLADE_WORLD_WIDTH  =  1.8f;
	public static final float ARC_OUTER_WORLD_RADIUS   = 19.5f;
	public static final float ARC_OUTER_INNER_RADIUS   = 15.0f;
	public static final float ARC_SECOND_WORLD_RADIUS  = 12.5f;
	public static final float ARC_SECOND_INNER_RADIUS  =  9.5f;

	private static final int ARC_SEGMENTS = 36;

	private static final ResourceLocation BASE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/cathedral_king/cathedral_king.png");
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/cathedral_king/cathedral_king_emissive.png");
	private static final ResourceLocation LIGHT_BLADE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/cathedral_king/light_blade.png");
	private static final RenderType EMISSIVE_RENDER_TYPE = RenderType.eyes(EMISSIVE_TEXTURE);

	public CathedralKingRenderer(EntityRendererProvider.Context context) {
		super(context, new CathedralKingModel(context.bakeLayer(CathedralKingModel.LAYER_LOCATION)), 1.10f);
		this.addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return EMISSIVE_RENDER_TYPE;
			}
		});
		this.addLayer(new RadiantLightGreatswordLayer(this));
	}

	@Override
	public void render(
		CathedralKingEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

		// Render Skill 4's colossal 220-deg Dual-Ring Arc Slash Wave in 100% UNSCALED TRUE ENTITY WORLD-SPACE!
		if (entity.getAttackState() == CathedralKingEntity.ATTACK_LIGHT_PILLAR_CLEAVE) {
			float exactTick = (entity.tickCount + partialTick) - entity.getAttackStartAge();
			if (exactTick >= 38.0f && exactTick <= 54.0f) {
				this.renderWorldSpaceArcWave(entity, exactTick, poseStack, bufferSource);
			}
		}
	}

	/**
	 * Renders the colossal 220-deg (-110 right -> +110 left) Dual-Ring Curved Arc Slash Wave
	 * in pure unscaled world coordinates (1.0F == 1.000 real block) at player chest height (y + 1.35)!
	 */
	private void renderWorldSpaceArcWave(
		CathedralKingEntity entity,
		float exactTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource
	) {
		float sweepOuter = CathedralKingModel.easeOutExpo(CathedralKingModel.seg(exactTick, 38.0f, 47.0f));
		float sweepInner = CathedralKingModel.easeOutExpo(CathedralKingModel.seg(exactTick, 39.2f, 48.5f));
		float fade = 1.0f - CathedralKingModel.easeInOutCubic(CathedralKingModel.seg(exactTick, 42.0f, 54.0f));
		if (sweepOuter <= 0.02f || fade <= 0.02f) {
			return;
		}

		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(LIGHT_BLADE_TEXTURE));

		poseStack.pushPose();
		// Player chest level (y + 1.35 blocks above boss feet)
		poseStack.translate(0.0, 1.35, 0.0);
		// Align local +Z exactly along LOCKED_YAW forward (-sin(yaw), 0, cos(yaw))!
		// In this frame: -X is boss RIGHT (-110 deg), +Z is FORWARD (0 deg), +X is boss LEFT (+110 deg)!
		poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getLockedYaw()));
		// Slight 10-deg diagonal cleave plane slicing dramatically across player chest height
		poseStack.mulPose(Axis.ZP.rotationDegrees(10.0f));

		PoseStack.Pose arcPose = poseStack.last();

		// 1. OUTER COLOSSAL WAVE RING (radius 15.0 -> 19.5 blocks, width 4.5 blocks, 220 deg, 36 segments)
		drawWorldArcRing(
			arcPose, vc,
			ARC_OUTER_WORLD_RADIUS, ARC_OUTER_INNER_RADIUS + 2.1f, 0.22f,
			sweepOuter, 255, 253, 232, (int) (242 * fade)
		);
		drawWorldArcRing(
			arcPose, vc,
			ARC_OUTER_WORLD_RADIUS + 0.35f, ARC_OUTER_INNER_RADIUS, 0.42f,
			sweepOuter, 255, 169, 40, (int) (135 * fade)
		);

		// 2. INNER SECOND ENERGY WAVE RING (radius 9.5 -> 12.5 blocks, 220 deg, 36 segments)
		if (sweepInner > 0.02f) {
			drawWorldArcRing(
				arcPose, vc,
				ARC_SECOND_WORLD_RADIUS, ARC_SECOND_INNER_RADIUS + 1.3f, 0.16f,
				sweepInner, 255, 253, 232, (int) (210 * fade)
			);
			drawWorldArcRing(
				arcPose, vc,
				ARC_SECOND_WORLD_RADIUS + 0.25f, ARC_SECOND_INNER_RADIUS, 0.32f,
				sweepInner, 255, 169, 40, (int) (115 * fade)
			);
		}

		poseStack.popPose();
	}

	private static void drawWorldArcRing(
		PoseStack.Pose pose,
		VertexConsumer vc,
		float outerRadius,
		float innerRadius,
		float halfThick,
		float sweepProg,
		int r, int g, int b, int baseAlpha
	) {
		float startDeg = -110.0f; // Boss RIGHT
		float endDeg = Mth.lerp(sweepProg, -110.0f, 110.0f); // Sweeps full 220 deg to Boss LEFT!
		if (endDeg - startDeg < 2.0f) {
			return;
		}

		for (int i = 0; i < ARC_SEGMENTS; i++) {
			float f0 = (float) i / (float) ARC_SEGMENTS;
			float f1 = (float) (i + 1) / (float) ARC_SEGMENTS;
			float ang0 = Mth.lerp(f0, startDeg, endDeg) * Mth.DEG_TO_RAD;
			float ang1 = Mth.lerp(f1, startDeg, endDeg) * Mth.DEG_TO_RAD;

			float env0 = Mth.sin(f0 * Mth.PI * 0.90f);
			float env1 = Mth.sin(f1 * Mth.PI * 0.90f);
			float rIn0 = Mth.lerp(env0, outerRadius * 0.97f, innerRadius);
			float rIn1 = Mth.lerp(env1, outerRadius * 0.97f, innerRadius);
			float th0 = halfThick * env0;
			float th1 = halfThick * env1;

			float s0 = Mth.sin(ang0), c0 = Mth.cos(ang0);
			float s1 = Mth.sin(ang1), c1 = Mth.cos(ang1);

			// True world space: +Z is forward along LOCKED_YAW, -X is right (-110 deg), +X is left (+110 deg)
			float ox0 = s0 * outerRadius, oz0 = c0 * outerRadius;
			float ox1 = s1 * outerRadius, oz1 = c1 * outerRadius;
			float ix0 = s0 * rIn0,        iz0 = c0 * rIn0;
			float ix1 = s1 * rIn1,        iz1 = c1 * rIn1;
			float mx0 = (ox0 + ix0) * 0.5f, mz0 = (oz0 + iz0) * 0.5f;
			float mx1 = (ox1 + ix1) * 0.5f, mz1 = (oz1 + iz1) * 0.5f;

			int a0 = Math.max(6, (int) (baseAlpha * (0.14f + 0.86f * f0 * env0)));
			int a1 = Math.max(6, (int) (baseAlpha * (0.14f + 0.86f * f1 * env1)));

			// 3D beveled curved crescent ribbon (upper & lower facets, visible from above, below, and eye level)
			emitArcQuad(pose, vc,
				ox0, 0.0f, oz0,   mx0, th0, mz0,   mx1, th1, mz1,   ox1, 0.0f, oz1,
				r, g, b, a0, a1, 0.50f, 0.82f, f0, f1, 0.0f, 1.0f, 0.0f
			);
			emitArcQuad(pose, vc,
				mx0, th0, mz0,    ix0, 0.0f, iz0,  ix1, 0.0f, iz1,  mx1, th1, mz1,
				r, g, b, a0, a1, 0.82f, 1.00f, f0, f1, 0.0f, 1.0f, 0.0f
			);
			emitArcQuad(pose, vc,
				ox0, 0.0f, oz0,   ox1, 0.0f, oz1,  mx1, -th1, mz1,  mx0, -th0, mz0,
				r, g, b, a0, a1, 0.50f, 0.82f, f0, f1, 0.0f, -1.0f, 0.0f
			);
			emitArcQuad(pose, vc,
				mx0, -th0, mz0,   mx1, -th1, mz1,  ix1, 0.0f, iz1,  ix0, 0.0f, iz0,
				r, g, b, a0, a1, 0.82f, 1.00f, f0, f1, 0.0f, -1.0f, 0.0f
			);
		}
	}

	@Nullable
	@Override
	protected RenderType getRenderType(CathedralKingEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
		ResourceLocation texture = this.getTextureLocation(entity);
		if (translucent) {
			return RenderType.itemEntityTranslucentCull(texture);
		}
		if (bodyVisible) {
			return RenderType.entityCutoutNoCull(texture);
		}
		return glowing ? RenderType.outline(texture) : null;
	}

	@Override
	protected void scale(CathedralKingEntity entity, PoseStack poseStack, float partialTickTime) {
		poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
	}

	@Override
	public ResourceLocation getTextureLocation(CathedralKingEntity entity) {
		return BASE_TEXTURE;
	}

	// =========================================================================
	// SKILL 4: SCALE-COMPENSATED 18.0-BLOCK 3D RADIANT LIGHT GREATSWORD MESH
	//          (Locked 1:1 via applyGreatswordTransform, exact 18.0L x 1.8W world blocks!)
	// =========================================================================
	private static final class RadiantLightGreatswordLayer extends RenderLayer<CathedralKingEntity, CathedralKingModel> {
		RadiantLightGreatswordLayer(RenderLayerParent<CathedralKingEntity, CathedralKingModel> parent) {
			super(parent);
		}

		@Override
		public void render(
			PoseStack poseStack,
			MultiBufferSource bufferSource,
			int packedLight,
			CathedralKingEntity entity,
			float limbSwing,
			float limbSwingAmount,
			float partialTick,
			float ageInTicks,
			float netHeadYaw,
			float headPitch
		) {
			if (entity.getAttackState() != CathedralKingEntity.ATTACK_LIGHT_PILLAR_CLEAVE) {
				return;
			}

			float t = ageInTicks - entity.getAttackStartAge();
			if (t < 1.0f || t > 56.0f) {
				return;
			}

			float bladeLenWorld;
			float bladeFade;
			float chargeVib = 0.0f;

			if (t < 28.0f) {
				float grow = CathedralKingModel.easeOutCubic(CathedralKingModel.seg(t, 1.0f, 28.0f));
				bladeLenWorld = LIGHT_BLADE_WORLD_LENGTH * grow;
				bladeFade = Mth.clamp(CathedralKingModel.seg(t, 1.0f, 6.0f), 0.25f, 1.0f);
				chargeVib = Mth.sin(t * 2.8f) * 0.06f * grow;
			} else if (t < 48.0f) {
				bladeLenWorld = LIGHT_BLADE_WORLD_LENGTH;
				bladeFade = 1.0f;
				chargeVib = Mth.sin(t * 3.4f) * 0.05f;
			} else {
				float dissolve = CathedralKingModel.easeInOutCubic(CathedralKingModel.seg(t, 48.0f, 56.0f));
				bladeLenWorld = LIGHT_BLADE_WORLD_LENGTH * (1.0f - 0.18f * dissolve);
				bladeFade = 1.0f - dissolve;
			}

			if (bladeLenWorld <= 0.08f || bladeFade <= 0.02f) {
				return;
			}

			// Exact inverse compensation for MODEL_SCALE (0.70F): local * 0.70 == exact world blocks!
			float invScale = 1.0f / MODEL_SCALE;
			float localLen = bladeLenWorld * invScale;
			float halfWidthCore = (LIGHT_BLADE_WORLD_WIDTH * 0.5f) * invScale; // exact 1.8 world blocks wide!
			float halfThickCore = 0.16f * invScale;                            // sharp flat-diamond spine

			VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(LIGHT_BLADE_TEXTURE));

			poseStack.pushPose();
			this.getParentModel().applyGreatswordTransform(poseStack);
			// Grow cleanly from the front of the crossguard (z = -5.0 model units) along -Z
			poseStack.translate(0.0f, 0.0f, -5.0f / 16.0f);

			PoseStack.Pose bladePose = poseStack.last();

			// Layer 1: Blazing white-gold inner core blade (#FFFDE8, alpha 0.95)
			drawDiamondGreatswordMesh(
				bladePose, vc,
				localLen, halfWidthCore, halfThickCore,
				255, 253, 232, (int) (242 * bladeFade)
			);

			// Layer 2: Outer radiant golden-orange aura (+35% larger, #FFA928, alpha 0.42)
			float auraScale = 1.35f + chargeVib;
			drawDiamondGreatswordMesh(
				bladePose, vc,
				localLen * 1.035f, halfWidthCore * auraScale, halfThickCore * (auraScale * 1.25f),
				255, 169, 40, (int) (107 * bladeFade)
			);

			poseStack.popPose();
		}

		private static void drawDiamondGreatswordMesh(
			PoseStack.Pose pose,
			VertexConsumer vc,
			float length,
			float halfW,
			float halfT,
			int r, int g, int b, int a
		) {
			// Broad flat-diamond blade body + elongated razor-pointed greatsword tip (72%..100%)
			float[] zs = { 0.0f, -length * 0.09f, -length * 0.48f, -length * 0.72f, -length * 0.89f, -length };
			float[] ws = { halfW * 0.70f, halfW * 0.96f, halfW * 1.04f, halfW * 0.90f, halfW * 0.40f, 0.0f };
			float[] ts = { halfT * 0.95f, halfT * 1.05f, halfT * 1.00f, halfT * 0.78f, halfT * 0.35f, 0.0f };
			float[] vs = { 1.0f, 0.90f, 0.52f, 0.28f, 0.11f, 0.0f };

			for (int i = 0; i < zs.length - 1; i++) {
				float z0 = zs[i], z1 = zs[i + 1];
				float w0 = ws[i], w1 = ws[i + 1];
				float t0 = ts[i], t1 = ts[i + 1];
				float v0 = vs[i], v1 = vs[i + 1];

				emitFacet(pose, vc,
					 t0, 0.0f, z0,   0.0f,  w0, z0,   0.0f,  w1, z1,    t1, 0.0f, z1,
					r, g, b, a, 0.50f, 1.00f, v0, v1, 0.7f, 0.7f, 0.0f
				);
				emitFacet(pose, vc,
					0.0f,  w0, z0,   -t0, 0.0f, z0,   -t1, 0.0f, z1,   0.0f,  w1, z1,
					r, g, b, a, 0.00f, 0.50f, v0, v1, -0.7f, 0.7f, 0.0f
				);
				emitFacet(pose, vc,
					-t0, 0.0f, z0,   0.0f, -w0, z0,   0.0f, -w1, z1,   -t1, 0.0f, z1,
					r, g, b, a, 0.50f, 0.00f, v0, v1, -0.7f, -0.7f, 0.0f
				);
				emitFacet(pose, vc,
					0.0f, -w0, z0,    t0, 0.0f, z0,    t1, 0.0f, z1,   0.0f, -w1, z1,
					r, g, b, a, 1.00f, 0.50f, v0, v1, 0.7f, -0.7f, 0.0f
				);
			}
		}

		private static void emitFacet(
			PoseStack.Pose pose,
			VertexConsumer vc,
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
		}
	}

	private static void emitArcQuad(
		PoseStack.Pose pose,
		VertexConsumer vc,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		int r, int g, int b, int a0, int a1,
		float u0, float u1, float v0, float v1,
		float nx, float ny, float nz
	) {
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a0).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a0).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a1).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
	}
}
