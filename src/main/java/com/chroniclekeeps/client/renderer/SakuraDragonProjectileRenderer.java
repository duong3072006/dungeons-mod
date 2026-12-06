package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.SakuraDragonGeoModel;
import com.chroniclekeeps.entity.SakuraDragonProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * GeckoLib 4 full-bright translucent emissive renderer for the 3D Eastern Sakura Spirit Dragon Head
 * ({@link SakuraDragonProjectileEntity}), aligned strictly along flight velocity ({@code yaw} and {@code pitch}).
 */
public class SakuraDragonProjectileRenderer extends GeoEntityRenderer<SakuraDragonProjectileEntity> {
	public SakuraDragonProjectileRenderer(EntityRendererProvider.Context context) {
		super(context, new SakuraDragonGeoModel());
		this.withScale(1.15f);
		this.shadowRadius = 0.0f;
	}

	@Override
	public boolean shouldRender(SakuraDragonProjectileEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		SakuraDragonProjectileEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityTranslucentEmissive(texture);
	}

	@Override
	protected int getBlockLightLevel(SakuraDragonProjectileEntity entity, BlockPos pos) {
		return 15;
	}

	@Override
	protected void applyRotations(
		SakuraDragonProjectileEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
		float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
		// Model faces -Z: YP(yaw - 180°) + XP(pitch) maps -Z snout directly onto flight velocity vector!
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 180.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
	}

	@Override
	public void preRender(
		PoseStack poseStack,
		SakuraDragonProjectileEntity animatable,
		BakedGeoModel model,
		@Nullable MultiBufferSource bufferSource,
		@Nullable com.mojang.blaze3d.vertex.VertexConsumer buffer,
		boolean isReRender,
		float partialTick,
		int packedLight,
		int packedOverlay,
		int colour
	) {
		float spawnScale = Mth.clamp((animatable.tickCount + partialTick) / 3.0f, 0.35f, 1.0f);
		poseStack.translate(0.0f, -0.30f, 0.0f);
		poseStack.scale(spawnScale, spawnScale, spawnScale);
		super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, LightTexture.FULL_BRIGHT, packedOverlay, colour);
	}
}
