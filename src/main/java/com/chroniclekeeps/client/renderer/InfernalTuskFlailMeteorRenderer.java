package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.InfernalTuskFlailMeteorGeoModel;
import com.chroniclekeeps.entity.InfernalTuskFlailMeteorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only 3D GeckoLib Renderer for {@link InfernalTuskFlailMeteorEntity}:
 * <ul>
 *   <li>Renders the violently spinning 4-tusk volcanic magma sphere centered on entity origin with an
 *       explicit {@link RenderType#eyes} fullbright glowmask pass ({@link LightTexture#FULL_BRIGHT}).</li>
 *   <li>Draws a dynamic 3D crossed-quad forged black-iron &amp; molten-orange chain spanning seamlessly
 *       from the wielder's hand straight into the flying/returning meteor sphere every single frame.</li>
 * </ul>
 */
public class InfernalTuskFlailMeteorRenderer extends GeoEntityRenderer<InfernalTuskFlailMeteorEntity> {
	private static final ResourceLocation CHAIN_LINK_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/infernal_chain_link.png");

	private static final float METEOR_SCALE = 0.92f;
	private static final float CHAIN_HALF_W = 0.085f; // Heavy forged war-flail chain links

	public InfernalTuskFlailMeteorRenderer(EntityRendererProvider.Context context) {
		super(context, new InfernalTuskFlailMeteorGeoModel());
		this.withScale(METEOR_SCALE);
		this.shadowRadius = 0.45f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				InfernalTuskFlailMeteorEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(InfernalTuskFlailMeteorGeoModel.EMISSIVE_TEXTURE);
				this.getRenderer().reRender(
					bakedModel,
					poseStack,
					bufferSource,
					animatable,
					eyesType,
					bufferSource.getBuffer(eyesType),
					partialTick,
					LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY,
					0xFFFFFFFF
				);
			}
		});
	}

	@Override
	public boolean shouldRender(InfernalTuskFlailMeteorEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		// Always render while tethered to owner so the chain never frustum-culls mid-throw
		return true;
	}

	@Override
	public RenderType getRenderType(
		InfernalTuskFlailMeteorEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		InfernalTuskFlailMeteorEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		// Center the flail sphere (modeled around Y = 7.2u = 0.45b) dead-center on the entity origin
		poseStack.translate(0.0f, -0.45f * METEOR_SCALE, 0.0f);
	}

	@Override
	public void render(
		InfernalTuskFlailMeteorEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		// 1. Render the spinning 4-tusk volcanic blackstone meteor sphere + fullbright lava glowmask
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

		// 2. Render dynamic 3D crossed-quad forged iron & molten-core chain from player hand to meteor ball
		Player owner = entity.getOwnerPlayer();
		if (owner == null || !owner.isAlive()) {
			return;
		}

		Vec3 meteorPos = new Vec3(
			Mth.lerp(partialTick, entity.xo, entity.getX()),
			Mth.lerp(partialTick, entity.yo, entity.getY()),
			Mth.lerp(partialTick, entity.zo, entity.getZ())
		);
		Vec3 handLocal = getLerpedPlayerHandPos(owner, entity.isMainHandCast(), partialTick).subtract(meteorPos);
		double len = handLocal.length();
		if (len < 0.25) {
			return;
		}

		Vec3 dir = handLocal.scale(1.0 / len);
		// Anchor chain neatly onto the near surface of the flail sphere (0.35b from center toward hand)
		Vec3 ballAnchor = dir.scale(0.35);
		Vec3 span = handLocal.subtract(ballAnchor);
		double spanLen = span.length();
		if (spanLen < 0.12) {
			return;
		}

		Vec3 refUp = Math.abs(dir.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 sideA = dir.cross(refUp).normalize();
		Vec3 sideB = dir.cross(sideA).normalize();

		poseStack.pushPose();
		PoseStack.Pose pose = poseStack.last();
		VertexConsumer chainVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(CHAIN_LINK_TEX));

		int segs = Math.max(4, Math.min(18, (int) Math.ceil(spanLen * 1.8)));
		// Slight heavy chain droop while flying out, snaps taut during recall!
		float sagMax = (entity.getMeteorState() == InfernalTuskFlailMeteorEntity.STATE_RETURNING)
			? 0.04f
			: (float) Math.min(0.24, spanLen * 0.025);
		float vRepeat = (float) Math.max(1.0, spanLen / 0.34);

		for (int i = 0; i < segs; i++) {
			float f0 = (float) i / (float) segs;
			float f1 = (float) (i + 1) / (float) segs;
			float sag0 = -4.0f * f0 * (1.0f - f0) * sagMax;
			float sag1 = -4.0f * f1 * (1.0f - f1) * sagMax;

			Vec3 p0 = ballAnchor.lerp(handLocal, f0).add(0.0, sag0, 0.0);
			Vec3 p1 = ballAnchor.lerp(handLocal, f1).add(0.0, sag1, 0.0);
			float v0 = f0 * vRepeat;
			float v1 = f1 * vRepeat;

			// Crossed '+' 90° alternating forged iron + molten-orange chain links (fullbright so molten seams glow!)
			drawChainQuad(pose, chainVc, p0, p1, sideA, CHAIN_HALF_W, v0, v1, 255, 255, 255, 255, LightTexture.FULL_BRIGHT);
			drawChainQuad(pose, chainVc, p0, p1, sideB, CHAIN_HALF_W, v0 + 0.5f, v1 + 0.5f, 232, 224, 220, 255, LightTexture.FULL_BRIGHT);
		}

		poseStack.popPose();
	}

	private static Vec3 getLerpedPlayerHandPos(Player owner, boolean mainHand, float partialTick) {
		Vec3 eye = owner.getEyePosition(partialTick);
		Vec3 fwd = owner.getViewVector(partialTick).normalize();
		Vec3 worldUp = Math.abs(fwd.y) > 0.94 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = fwd.cross(worldUp).normalize();
		Vec3 up = right.cross(fwd).normalize();

		double side = mainHand ? 0.34 : -0.34;
		return eye.add(right.scale(side)).add(up.scale(-0.28)).add(fwd.scale(0.55));
	}

	private static void drawChainQuad(
		PoseStack.Pose pose,
		VertexConsumer vc,
		Vec3 p0,
		Vec3 p1,
		Vec3 axis,
		float halfW,
		float v0,
		float v1,
		int r,
		int g,
		int b,
		int a,
		int light
	) {
		float ax = (float) axis.x * halfW;
		float ay = (float) axis.y * halfW;
		float az = (float) axis.z * halfW;

		float x0 = (float) p0.x, y0 = (float) p0.y, z0 = (float) p0.z;
		float x1 = (float) p1.x, y1 = (float) p1.y, z1 = (float) p1.z;

		vc.addVertex(pose, x0 - ax, y0 - ay, z0 - az).setColor(r, g, b, a).setUv(0.0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x0 + ax, y0 + ay, z0 + az).setColor(r, g, b, a).setUv(1.0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x1 + ax, y1 + ay, z1 + az).setColor(r, g, b, a).setUv(1.0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x1 - ax, y1 - ay, z1 - az).setColor(r, g, b, a).setUv(0.0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
	}
}

