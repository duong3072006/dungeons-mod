package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.AbyssalAnchorProjectileGeoModel;
import com.chroniclekeeps.entity.AbyssalAnchorColossusEntity;
import com.chroniclekeeps.entity.AbyssalAnchorProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Client Renderer for {@link AbyssalAnchorProjectileEntity}:
 * <ul>
 *   <li>Renders the exact 1:1 3D Runed Anchor Greataxe ({@code withScale(1.65f)}) + {@link AutoGlowingGeoLayer}
 *       for blazing cyan ocean runes, oriented straight along the harpoon flight path.</li>
 *   <li>Renders a continuous 3D crossed-quad rusted-iron chain ({@code abyssal_chain_link.png}) stretching cleanly
 *       from the owner Boss's right hand straight to the flying anchor's rear shackle ring!</li>
 * </ul>
 */
public class AbyssalAnchorProjectileRenderer extends GeoEntityRenderer<AbyssalAnchorProjectileEntity> {
	private static final ResourceLocation CHAIN_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/abyssal_chain_link.png");
	private static final ResourceLocation EMISSIVE_TEX =
		ChronicleKeepsMod.id("textures/entity/abyssal_anchor_colossus/abyssal_anchor_colossus_emissive.png");

	public AbyssalAnchorProjectileRenderer(EntityRendererProvider.Context context) {
		super(context, new AbyssalAnchorProjectileGeoModel());
		this.withScale(1.65f);
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AbyssalAnchorProjectileEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEX);
			}
		});
	}

	@Override
	public boolean shouldRender(AbyssalAnchorProjectileEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		// Always render while tethered so the 3D iron chain never pops out at frustum edges!
		return true;
	}

	@Override
	public RenderType getRenderType(
		AbyssalAnchorProjectileEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		AbyssalAnchorProjectileEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot());
		float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
		// Align model's -Z anchor nose cleanly with flight direction!
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw + 180.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
	}

	@Override
	public void render(
		AbyssalAnchorProjectileEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		// 1. Render the spinning 3D Runed Anchor Greataxe + glowing cyan runes
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

		// 2. Render continuous 3D crossed-quad rusted-iron chain from Boss's right gauntlet to anchor pommel!
		AbyssalAnchorColossusEntity boss = entity.getColossusOwner();
		if (boss == null || !boss.isAlive()) {
			return;
		}
		Vec3 anchorPos = new Vec3(
			Mth.lerp(partialTick, entity.xo, entity.getX()),
			Mth.lerp(partialTick, entity.yo, entity.getY()),
			Mth.lerp(partialTick, entity.zo, entity.getZ())
		);
		Vec3 handPos = boss.getRightHandAnchorPos(partialTick);
		Vec3 delta = handPos.subtract(anchorPos);
		double len = delta.length();
		if (len < 0.15) {
			return;
		}

		Vec3 dir = delta.scale(1.0 / len);
		Vec3 worldUp = Math.abs(dir.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 sideA = dir.cross(worldUp).normalize();
		Vec3 sideB = dir.cross(sideA).normalize();

		poseStack.pushPose();
		PoseStack.Pose pose = poseStack.last();
		VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(CHAIN_TEX));

		// Start slightly behind anchor pivot (+0.65b along chain vector toward Boss)
		Vec3 start = dir.scale(Math.min(0.65, len * 0.25));
		Vec3 end = delta;
		double chainLen = end.subtract(start).length();
		float vRepeat = (float) Math.max(1.0, chainLen / 0.72);
		float halfW = 0.23f;

		// Two perpendicular crossed 3D chain ribbons with gentle gravity sag at mid-span!
		int segs = Math.max(4, Math.min(20, (int) Math.ceil(chainLen * 1.4)));
		float sagMax = (float) Math.min(0.55, chainLen * 0.032) * (entity.isReturning() ? 0.35f : 1.0f);

		for (int i = 0; i < segs; i++) {
			float f0 = (float) i / (float) segs;
			float f1 = (float) (i + 1) / (float) segs;
			float sag0 = -4.0f * f0 * (1.0f - f0) * sagMax;
			float sag1 = -4.0f * f1 * (1.0f - f1) * sagMax;

			Vec3 p0 = start.lerp(end, f0).add(0.0, sag0, 0.0);
			Vec3 p1 = start.lerp(end, f1).add(0.0, sag1, 0.0);
			float v0 = f0 * vRepeat;
			float v1 = f1 * vRepeat;

			drawChainQuad(pose, vc, p0, p1, sideA, halfW, v0, v1, packedLight);
			drawChainQuad(pose, vc, p0, p1, sideB, halfW, v0 + 0.5f, v1 + 0.5f, packedLight);
		}
		poseStack.popPose();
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
		int packedLight
	) {
		float ax = (float) axis.x * halfW;
		float ay = (float) axis.y * halfW;
		float az = (float) axis.z * halfW;

		float x0 = (float) p0.x, y0 = (float) p0.y, z0 = (float) p0.z;
		float x1 = (float) p1.x, y1 = (float) p1.y, z1 = (float) p1.z;

		vc.addVertex(pose, x0 - ax, y0 - ay, z0 - az).setColor(255, 255, 255, 255).setUv(0.0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x0 + ax, y0 + ay, z0 + az).setColor(255, 255, 255, 255).setUv(1.0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x1 + ax, y1 + ay, z1 + az).setColor(255, 255, 255, 255).setUv(1.0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x1 - ax, y1 - ay, z1 - az).setColor(255, 255, 255, 255).setUv(0.0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(pose, 0.0f, 1.0f, 0.0f);
	}
}

