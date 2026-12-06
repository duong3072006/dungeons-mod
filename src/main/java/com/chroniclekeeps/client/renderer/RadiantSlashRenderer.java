package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.entity.RadiantSlashEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders RadiantSlashEntity as a blazing 2-layer 3D curved crescent wave mesh:
 * - Inner blazing white-gold core (#FFF8DC) rendered via RenderType.eyes() for full-bright bloom in darkness & shaders.
 * - Outer translucent amber-gold aura (#FFB732) rendered via RenderType.beaconBeam(..., true) with animated UV flow.
 * - Tilted cleanly by entity.getSlashRoll() (+25° / -25° X-cross) and aligned to flight velocity.
 */
public class RadiantSlashRenderer extends EntityRenderer<RadiantSlashEntity> {
	private static final ResourceLocation BEAM_TEXTURE =
		ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
	private static final int ARC_SEGMENTS = 14;

	public RadiantSlashRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public void render(
		RadiantSlashEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		float spawnScale = Mth.clamp(age / 3.0f, 0.25f, 1.0f);
		float fadeAlpha = 1.0f - Mth.clamp((age - (RadiantSlashEntity.MAX_LIFETIME_TICKS - 7.0f)) / 7.0f, 0.0f, 1.0f);
		if (fadeAlpha <= 0.02f) {
			return;
		}

		float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		float roll = entity.getSlashRoll();

		poseStack.pushPose();
		// Align local +Z along flight direction, then tilt by slashRoll (+25° / -25°)
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
		poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
		poseStack.scale(spawnScale, spawnScale, spawnScale);

		PoseStack.Pose pose = poseStack.last();
		float uvScroll = -age * 0.14f;

		// Layer 1: Inner blazing white-gold crescent core (#FFF8DC) using RenderType.eyes()
		VertexConsumer coreVc = bufferSource.getBuffer(RenderType.eyes(BEAM_TEXTURE));
		drawCrescentLayer(
			pose, coreVc,
			2.15f, 0.65f, 0.11f,
			255, 248, 220, (int) (255 * fadeAlpha),
			uvScroll
		);

		// Layer 2: Outer glowing amber-gold radiant aura (#FFB732) using RenderType.beaconBeam(..., true)
		VertexConsumer auraVc = bufferSource.getBuffer(RenderType.beaconBeam(BEAM_TEXTURE, true));
		drawCrescentLayer(
			pose, auraVc,
			2.45f, 1.15f, 0.22f,
			255, 183, 50, (int) (180 * fadeAlpha),
			uvScroll * 0.85f
		);

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	/**
	 * Builds a closed, tapered, double-sided 3D curved crescent arc across ARC_SEGMENTS:
	 * leading sharp razor edge at outer radius, trailing curved spine behind it, and raised center ridge (+/-halfThick).
	 */
	private static void drawCrescentLayer(
		PoseStack.Pose pose,
		VertexConsumer vc,
		float outerRadius,
		float maxChordDepth,
		float halfThick,
		int r, int g, int b, int a,
		float vOffset
	) {
		float maxAngle = 68.0f * Mth.DEG_TO_RAD;

		for (int i = 0; i < ARC_SEGMENTS; i++) {
			float f0 = (float) i / (float) ARC_SEGMENTS;
			float f1 = (float) (i + 1) / (float) ARC_SEGMENTS;

			float ang0 = Mth.lerp(f0, -maxAngle, maxAngle);
			float ang1 = Mth.lerp(f1, -maxAngle, maxAngle);

			// Taper blade width & thickness smoothly to razor-sharp tips at both ends of the crescent!
			float env0 = Mth.sin(f0 * Mth.PI);
			float env1 = Mth.sin(f1 * Mth.PI);
			float depth0 = maxChordDepth * env0 * env0;
			float depth1 = maxChordDepth * env1 * env1;
			float thick0 = halfThick * env0;
			float thick1 = halfThick * env1;

			// Leading curved razor edge (front +Z apex)
			float lx0 = Mth.sin(ang0) * outerRadius;
			float lz0 = Mth.cos(ang0) * outerRadius - outerRadius * 0.42f;
			float lx1 = Mth.sin(ang1) * outerRadius;
			float lz1 = Mth.cos(ang1) * outerRadius - outerRadius * 0.42f;

			// Trailing concave inner arc
			float tx0 = Mth.sin(ang0) * (outerRadius - depth0);
			float tz0 = Mth.cos(ang0) * (outerRadius - depth0) - outerRadius * 0.42f;
			float tx1 = Mth.sin(ang1) * (outerRadius - depth1);
			float tz1 = Mth.cos(ang1) * (outerRadius - depth1) - outerRadius * 0.42f;

			// Mid-ridge spine (+/- Y thickness so the crescent has crisp 3D depth from every camera angle)
			float mx0 = (lx0 + tx0) * 0.5f;
			float mz0 = (lz0 + tz0) * 0.5f;
			float mx1 = (lx1 + tx1) * 0.5f;
			float mz1 = (lz1 + tz1) * 0.5f;

			float v0 = f0 * 2.0f + vOffset;
			float v1 = f1 * 2.0f + vOffset;
			int tipAlpha0 = Math.max(18, (int) (a * (0.25f + 0.75f * env0)));
			int tipAlpha1 = Math.max(18, (int) (a * (0.25f + 0.75f * env1)));

			// Top leading bevel + top trailing bevel (facing +Y)
			quadDouble(pose, vc,
				lx0, 0.0f, lz0,  mx0, thick0, mz0,  mx1, thick1, mz1,  lx1, 0.0f, lz1,
				r, g, b, tipAlpha0, tipAlpha1, 0.0f, 0.5f, v0, v1, 0.0f, 1.0f, 0.0f
			);
			quadDouble(pose, vc,
				mx0, thick0, mz0,  tx0, 0.0f, tz0,  tx1, 0.0f, tz1,  mx1, thick1, mz1,
				r, g, b, tipAlpha0, tipAlpha1, 0.5f, 1.0f, v0, v1, 0.0f, 1.0f, 0.0f
			);

			// Bottom leading bevel + bottom trailing bevel (facing -Y)
			quadDouble(pose, vc,
				lx0, 0.0f, lz0,  lx1, 0.0f, lz1,  mx1, -thick1, mz1,  mx0, -thick0, mz0,
				r, g, b, tipAlpha0, tipAlpha1, 0.0f, 0.5f, v0, v1, 0.0f, -1.0f, 0.0f
			);
			quadDouble(pose, vc,
				mx0, -thick0, mz0,  mx1, -thick1, mz1,  tx1, 0.0f, tz1,  tx0, 0.0f, tz0,
				r, g, b, tipAlpha0, tipAlpha1, 0.5f, 1.0f, v0, v1, 0.0f, -1.0f, 0.0f
			);
		}
	}

	private static void quadDouble(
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
		// Front winding
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a0).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a0).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a1).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
		// Reverse winding (visible from both sides even with CULL enabled!)
		vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a1).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a0).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
		vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a0).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, -nx, -ny, -nz);
	}

	@Override
	public ResourceLocation getTextureLocation(RadiantSlashEntity entity) {
		return BEAM_TEXTURE;
	}
}

