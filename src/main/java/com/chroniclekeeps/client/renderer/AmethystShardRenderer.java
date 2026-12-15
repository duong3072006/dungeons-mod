package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.AmethystShardGeoModel;
import com.chroniclekeeps.entity.AmethystShardProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * 3D GeckoLib Renderer for spinning {@link AmethystShardProjectileEntity} crystal projectiles
 * with full-bright emissive facet glow, aligned strictly along flight velocity.
 */
public class AmethystShardRenderer extends GeoEntityRenderer<AmethystShardProjectileEntity> {
	public AmethystShardRenderer(EntityRendererProvider.Context context) {
		super(context, new AmethystShardGeoModel());
		this.withScale(1.05f);
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AmethystShardProjectileEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(AmethystShardGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(AmethystShardProjectileEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		AmethystShardProjectileEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		AmethystShardProjectileEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
		float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 180.0f));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
	}
}

