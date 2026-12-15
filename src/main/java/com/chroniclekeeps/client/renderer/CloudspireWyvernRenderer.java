package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.CloudspireWyvernGeoModel;
import com.chroniclekeeps.entity.CloudspireWyvernEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Cự Long Bạch Vân ({@code chroniclekeeps:cloudspire_wyvern}).
 * Applies exact {@code 1.6f} scale ({@code withScale(1.6f)}) matching the {@code 2.8f x 3.8f}
 * hitbox and layers a high-contrast {@link AutoGlowingGeoLayer} backed by {@code cloudspire_wyvern_emissive.png}.
 */
public class CloudspireWyvernRenderer extends GeoEntityRenderer<CloudspireWyvernEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/cloudspire_wyvern/cloudspire_wyvern_emissive.png");

	public CloudspireWyvernRenderer(EntityRendererProvider.Context context) {
		super(context, new CloudspireWyvernGeoModel());
		this.withScale(3.2f);
		this.shadowRadius = 3.8f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				CloudspireWyvernEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.isInvisible()) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		CloudspireWyvernEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(CloudspireWyvernEntity animatable) {
		return 0.0f;
	}
}
