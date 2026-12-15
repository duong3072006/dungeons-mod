package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.CatacombSoulWeaverGeoModel;
import com.chroniclekeeps.entity.CatacombSoulWeaverEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Nhện Lồng Hồn Cổ Mộ ({@code chroniclekeeps:catacomb_soul_weaver}).
 * Applies uniform {@code 1.8f} scale synchronized with {@code 3.6f x 2.6f} hitbox and selective
 * {@link AutoGlowingGeoLayer} (glows ONLY on 6 cyan eyes &amp; inner abdomen {@code soul_core},
 * extinguishing cleanly as the lantern collapses on death).
 */
public class CatacombSoulWeaverRenderer extends GeoEntityRenderer<CatacombSoulWeaverEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/catacomb_soul_weaver_emissive.png");

	public CatacombSoulWeaverRenderer(EntityRendererProvider.Context context) {
		super(context, new CatacombSoulWeaverGeoModel());
		this.withScale(1.8f);
		this.shadowRadius = 2.4f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				CatacombSoulWeaverEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.isInvisible() || animatable.deathTime >= 16) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		CatacombSoulWeaverEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(CatacombSoulWeaverEntity animatable) {
		return 0.0f;
	}
}

