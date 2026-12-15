package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.InfernalCentaurTridentItemGeoModel;
import com.chroniclekeeps.client.model.InfernalCentaurTridentProjectileGeoModel;
import com.chroniclekeeps.entity.InfernalCentaurTridentProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only 3D GeckoLib Renderer for {@link InfernalCentaurTridentProjectileEntity}:
 * aligns the 3 blazing prongs ({@code +Y}) strictly nose-first along velocity on both outbound pierce and
 * homing return flights, with an explicit fullbright {@link RenderType#eyes} glowmask pass.
 */
public class InfernalCentaurTridentProjectileRenderer extends GeoEntityRenderer<InfernalCentaurTridentProjectileEntity> {
	private static final float FLIGHT_SCALE = 0.85f;
	private static final float CENTER_OFFSET_Y = -(25.35f / 16.0f);

	public InfernalCentaurTridentProjectileRenderer(EntityRendererProvider.Context context) {
		super(context, new InfernalCentaurTridentProjectileGeoModel());
		this.withScale(FLIGHT_SCALE);
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				InfernalCentaurTridentProjectileEntity animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(InfernalCentaurTridentItemGeoModel.EMISSIVE_TEXTURE);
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
	public boolean shouldRender(InfernalCentaurTridentProjectileEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		InfernalCentaurTridentProjectileEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		InfernalCentaurTridentProjectileEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
		float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());

		// Map local +Y (trident center spearhead tip) straight along the flight velocity vector
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch + 90.0f));
		poseStack.translate(0.0f, CENTER_OFFSET_Y, 0.0f);
	}
}

