package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.CryptMawBehemothGeoModel;
import com.chroniclekeeps.entity.CryptMawBehemothEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Hắc Khuyển Cổ Mộ ({@code chroniclekeeps:crypt_maw_behemoth}).
 * Applies uniform {@code 4.0f} scale ({@code withScale(4.0f)}, 2x previous size, zero Y-axis stretch)
 * synchronized with {@code 6.2f x 6.4f} hitbox and selective {@link AutoGlowingGeoLayer}.
 */
public class CryptMawBehemothRenderer extends GeoEntityRenderer<CryptMawBehemothEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/crypt_maw_behemoth_emissive.png");

	public CryptMawBehemothRenderer(EntityRendererProvider.Context context) {
		super(context, new CryptMawBehemothGeoModel());
		this.withScale(4.0f);
		this.shadowRadius = 4.6f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				CryptMawBehemothEntity animatable,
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
		CryptMawBehemothEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(CryptMawBehemothEntity animatable) {
		return 0.0f;
	}
}

