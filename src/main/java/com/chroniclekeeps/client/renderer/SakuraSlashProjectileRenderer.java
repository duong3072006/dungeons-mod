package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SakuraSlashProjectileEntity;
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
 * Overhauled Cataclysm-tier 2-layer deeply curved 3D crescent wave renderer for {@link SakuraSlashProjectileEntity}:
 * <ul>
 *   <li>Layer 1 (Inner Core): Blazing white-sakura razor blade ({@code #FFF5FA}) with sculpted diamond thickness +
 *       vertical spine keel so the crescent stays crisp from every angle (front, side profile, and top-down).</li>
 *   <li>Layer 2 (Outer Halo, 1.35× wider): Vivid cherry-blossom pink to deep blood-crimson translucent emissive wave
 *       rendered with {@link RenderType#entityTranslucentEmissive} and double-sided quads.</li>
 * </ul>
 */
public class SakuraSlashProjectileRenderer extends EntityRenderer<SakuraSlashProjectileEntity> {
	private static final ResourceLocation RIBBON_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/sakura_slash_ribbon.png");
	private static final int ARC_SEGMENTS = 16;

	public SakuraSlashProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(SakuraSlashProjectileEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		SakuraSlashProjectileEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		float spawnScale = Mth.clamp(age / 2.2f, 0.30f, 1.0f);
		float fadeAlpha = 1.0f - Mth.clamp((age - (SakuraSlashProjectileEntity.MAX_LIFETIME_TICKS - 7.0f)) / 7.0f, 0.0f, 1.0f);
		if (fadeAlpha <= 0.02f) {
			return;
		}

		float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		float roll = entity.getSlashRoll();

		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
		poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
		poseStack.scale(spawnScale, spawnScale, spawnScale);

		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(RIBBON_TEX));

		// Layer 1: Inner sharp blazing sakura-white core (#FFF5FA -> #FFA6D2) + vertical side-view keel!
		drawDeepCrescentLayer(
			pose, vc,
			2.25f, 0.76f, 0.16f, true,
			255, 250, 254, (int) (255 * fadeAlpha)
		);

		// Layer 2: Outer 1.35x wider cherry-pink to deep blood-crimson translucent halo!
		drawDeepCrescentLayer(
			pose, vc,
			2.78f, 1.48f, 0.30f, false,
			255, 100, 178, (int) (185 * fadeAlpha)
		);

		poseStack.popPose();
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	private static void drawDeepCrescentLayer(
		PoseStack.Pose pose,
		VertexConsumer vc,
		float outerRadius,
		float maxChordDepth,
		float halfThick,
		boolean addVerticalKeel,
		int r, int g, int b, int a
	) {
		float maxAngle = 76.0f * Mth.DEG_TO_RAD;

		for (int i = 0; i < ARC_SEGMENTS; i++) {
			float f0 = (float) i / (float) ARC_SEGMENTS;
			float f1 = (float) (i + 1) / (float) ARC_SEGMENTS;

			float ang0 = Mth.lerp(f0, -maxAngle, maxAngle);
			float ang1 = Mth.lerp(f1, -maxAngle, maxAngle);

			float env0 = Mth.sin(f0 * Mth.PI);
			float env1 = Mth.sin(f1 * Mth.PI);
			float depth0 = maxChordDepth * (0.14f + 0.86f * env0 * env0);
			float depth1 = maxChordDepth * (0.14f + 0.86f * env1 * env1);
			float thick0 = halfThick * env0;
			float thick1 = halfThick * env1;

			float lx0 = Mth.sin(ang0) * outerRadius;
			float lz0 = Mth.cos(ang0) * outerRadius - outerRadius * 0.45f;
			float lx1 = Mth.sin(ang1) * outerRadius;
			float lz1 = Mth.cos(ang1) * outerRadius - outerRadius * 0.45f;

			float tx0 = Mth.sin(ang0) * (outerRadius - depth0);
			float tz0 = Mth.cos(ang0) * (outerRadius - depth0) - outerRadius * 0.45f;
			float tx1 = Mth.sin(ang1) * (outerRadius - depth1);
			float tz1 = Mth.cos(ang1) * (outerRadius - depth1) - outerRadius * 0.45f;

			float mx0 = (lx0 + tx0) * 0.5f;
			float mz0 = (lz0 + tz0) * 0.5f;
			float mx1 = (lx1 + tx1) * 0.5f;
			float mz1 = (lz1 + tz1) * 0.5f;

			int a0 = Math.max(20, (int) (a * (0.28f + 0.72f * env0)));
			int a1 = Math.max(20, (int) (a * (0.28f + 0.72f * env1)));

			// Sculpted upper & lower diamond-ridge faces
			quadDouble(pose, vc,
				lx0, 0.0f, lz0,  mx0, thick0, mz0,  mx1, thick1, mz1,  lx1, 0.0f, lz1,
				r, g, b, a0, a1, f0, f1, 0.0f, 0.42f, 0.0f, 1.0f, 0.0f);
			quadDouble(pose, vc,
				mx0, thick0, mz0,  tx0, 0.0f, tz0,  tx1, 0.0f, tz1,  mx1, thick1, mz1,
				r, g, b, a0, a1, f0, f1, 0.42f, 1.0f, 0.0f, 1.0f, 0.0f);
			quadDouble(pose, vc,
				lx0, 0.0f, lz0,  lx1, 0.0f, lz1,  mx1, -thick1, mz1,  mx0, -thick0, mz0,
				r, g, b, a0, a1, f0, f1, 0.0f, 0.42f, 0.0f, -1.0f, 0.0f);
			quadDouble(pose, vc,
				mx0, -thick0, mz0,  mx1, -thick1, mz1,  tx1, 0.0f, tz1,  tx0, 0.0f, tz0,
				r, g, b, a0, a1, f0, f1, 0.42f, 1.0f, 0.0f, -1.0f, 0.0f);

			// Vertical curved keel along the leading ridge so dead-side 90° views NEVER flatten out!
			if (addVerticalKeel) {
				float keel0 = thick0 * 1.45f;
				float keel1 = thick1 * 1.45f;
				quadDouble(pose, vc,
					mx0, -keel0, mz0,  mx0, keel0, mz0,  mx1, keel1, mz1,  mx1, -keel1, mz1,
					255, 235, 246, a0, a1, f0, f1, 0.05f, 0.35f, 0.0f, 0.0f, 1.0f);
			}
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
	public ResourceLocation getTextureLocation(SakuraSlashProjectileEntity entity) {
		return RIBBON_TEX;
	}
}
