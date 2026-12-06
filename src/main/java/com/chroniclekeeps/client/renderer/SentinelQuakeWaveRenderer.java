package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SentinelQuakeWaveEntity;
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
 * Full-bright expanding Mayan emerald floor shockwave rune renderer for {@link SentinelQuakeWaveEntity}.
 */
public class SentinelQuakeWaveRenderer extends EntityRenderer<SentinelQuakeWaveEntity> {
	private static final ResourceLocation RUNE_TEX =
		ChronicleKeepsMod.id("textures/entity/sentinel_quake_rune.png");

	public SentinelQuakeWaveRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(SentinelQuakeWaveEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public void render(
		SentinelQuakeWaveEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		float maxAge = Math.max(6.0f, entity.getMaxAge());
		float p = Mth.clamp(age / maxAge, 0.0f, 1.0f);
		if (p >= 1.0f) {
			return;
		}

		// Explosive Cubic Ease-Out pop in first 25%, clean hold, then smooth fade out
		float inv = 1.0f - Mth.clamp(p / 0.35f, 0.0f, 1.0f);
		float pop = 1.0f - inv * inv * inv;
		float r = Mth.lerp(pop, 0.55f, entity.getMaxRadius());
		float alpha = (p <= 0.55f) ? 1.0f : Mth.clamp((1.0f - p) / 0.45f, 0.0f, 1.0f);
		int a = (int) (242 * alpha * alpha);
		if (a <= 4) {
			return;
		}

		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(RUNE_TEX));

		// Outer rotating Mayan shockwave rune ring (Y + 0.07 anti-Z-fighting)
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.07f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(age * 4.5f));
		drawQuad(poseStack.last(), vc, r, a);
		poseStack.popPose();

		// Inner counter-rotating burst ring (Y + 0.10)
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.10f, 0.0f);
		poseStack.mulPose(Axis.YP.rotationDegrees(-age * 7.5f));
		drawQuad(poseStack.last(), vc, r * 0.62f, (int) (a * 0.85f));
		poseStack.popPose();
	}

	private static void drawQuad(PoseStack.Pose pose, VertexConsumer vc, float r, int a) {
		vc.addVertex(pose, -r, 0, -r).setColor(255, 255, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
		vc.addVertex(pose, -r, 0,  r).setColor(255, 255, 255, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
		vc.addVertex(pose,  r, 0,  r).setColor(255, 255, 255, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
		vc.addVertex(pose,  r, 0, -r).setColor(255, 255, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);

		vc.addVertex(pose,  r, 0, -r).setColor(255, 255, 255, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
		vc.addVertex(pose,  r, 0,  r).setColor(255, 255, 255, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
		vc.addVertex(pose, -r, 0,  r).setColor(255, 255, 255, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
		vc.addVertex(pose, -r, 0, -r).setColor(255, 255, 255, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, -1, 0);
	}

	@Override
	public ResourceLocation getTextureLocation(SentinelQuakeWaveEntity entity) {
		return RUNE_TEX;
	}
}

