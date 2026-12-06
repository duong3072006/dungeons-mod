package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.HollowStagCloneGeoModel;
import com.chroniclekeeps.entity.HollowStagCloneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Translucent shadow renderer for {@code chroniclekeeps:hollow_stag_clone}.
 *
 * <ul>
 *   <li>Reuses 100% of the main Hollow Stag geometry, animations, base texture, and emissive glowmask
 *       at identical {@code withScale(2.0f)}.</li>
 *   <li>Renders the base pass with {@link RenderType#entityTranslucent} tinted to dark ghostly shadow
 *       ({@code RGB 0.15, 0.12, 0.18}, {@code alpha 0.42}).</li>
 *   <li>Keeps {@link AutoGlowingGeoLayer} at full opaque brightness ({@code 0xFFFFFFFF}) so the crimson
 *       skull eyes, chest cursed heart, and 2 antler lanterns blaze eerily through Blindness darkness.</li>
 * </ul>
 */
public class HollowStagCloneRenderer extends GeoEntityRenderer<HollowStagCloneEntity> {
	// Dark ghostly shadow tint: RGB(0.15f, 0.12f, 0.18f), alpha 0.42f -> ARGB(107, 38, 31, 46)
	private static final int SHADOW_BODY_COLOR = FastColor.ARGB32.color(107, 38, 31, 46);
	private static final int FULL_BRIGHT_EMISSIVE = 0xFFFFFFFF;

	public HollowStagCloneRenderer(EntityRendererProvider.Context context) {
		super(context, new HollowStagCloneGeoModel());
		this.withScale(2.0f);
		this.shadowRadius = 0.9f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public RenderType getRenderType(
		HollowStagCloneEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityTranslucent(texture);
	}

	@Override
	public void actuallyRender(
		PoseStack poseStack,
		HollowStagCloneEntity animatable,
		BakedGeoModel model,
		@Nullable RenderType renderType,
		MultiBufferSource bufferSource,
		@Nullable VertexConsumer buffer,
		boolean isReRender,
		float partialTick,
		int packedLight,
		int packedOverlay,
		int colour
	) {
		int effectiveColour = isReRender ? FULL_BRIGHT_EMISSIVE : SHADOW_BODY_COLOR;
		super.actuallyRender(
			poseStack,
			animatable,
			model,
			renderType,
			bufferSource,
			buffer,
			isReRender,
			partialTick,
			packedLight,
			packedOverlay,
			effectiveColour
		);
	}

	@Override
	protected float getDeathMaxRotation(HollowStagCloneEntity animatable) {
		return 0.0f;
	}
}

