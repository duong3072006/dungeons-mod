package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CloudspireGaleArrowGeoModel;
import com.chroniclekeeps.entity.CloudspireGaleArrowEntity;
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
 * Client-only 3D GeckoLib Renderer for {@link CloudspireGaleArrowEntity}.
 * Aligns local {@code +Y} (razor sky-blue crystal arrowhead at {@code Y = 21.6u = 1.35b}) cleanly along
 * exact flight/impale direction via {@code Ry(-yaw) * Rx(pitch + 90)}, scaling up to {@code 1.6f} for
 * full-charge Tempest arrows and placing the crystal apex right at entity position so server burial
 * embeds 35%–40% of the arrowhead cleanly into solid blocks.
 */
public class CloudspireGaleArrowRenderer extends GeoEntityRenderer<CloudspireGaleArrowEntity> {
	private static final float ARROW_TIP_LENGTH_BLOCKS = 1.35f; // 21.6u / 16u

	public CloudspireGaleArrowRenderer(EntityRendererProvider.Context context) {
		super(context, new CloudspireGaleArrowGeoModel());
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				CloudspireGaleArrowEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(CloudspireGaleArrowGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(CloudspireGaleArrowEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		CloudspireGaleArrowEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		CloudspireGaleArrowEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float yaw = animatable.isImpaled()
			? animatable.getLockedYaw()
			: Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
		float pitch = animatable.isImpaled()
			? animatable.getLockedPitch()
			: Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());

		float scale = animatable.isTempest() ? 1.6f : 1.0f;

		// Local +Y (crystal tip) aligns dead-on with exact flight/impale direction!
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch + 90.0f));
		poseStack.scale(scale, scale, scale);
		// Shift local Y by -1.35b so crystal apex (21.6u) sits squarely at entity origin (buries 35-40% on impale!)
		poseStack.translate(0.0f, -ARROW_TIP_LENGTH_BLOCKS, 0.0f);
	}
}

