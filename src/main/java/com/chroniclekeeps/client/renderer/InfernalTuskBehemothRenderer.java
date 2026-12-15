package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.InfernalTuskBehemothGeoModel;
import com.chroniclekeeps.entity.InfernalTuskBehemothEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Hỏa Ngục Hoglin Chiến Thú ({@code chroniclekeeps:infernal_tusk_behemoth}).
 * Applies uniform {@code 2.0f} scale synchronized with {@code 3.6f x 3.0f} hitbox and selective
 * {@link AutoGlowingGeoLayer} (glows ONLY on eyes, molten tusks, Shroomlight cubes, magma seams &amp; mace spikes,
 * extinguishing cleanly as the beast collapses on death).
 */
public class InfernalTuskBehemothRenderer extends GeoEntityRenderer<InfernalTuskBehemothEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/infernal_tusk_behemoth_emissive.png");

	public InfernalTuskBehemothRenderer(EntityRendererProvider.Context context) {
		super(context, new InfernalTuskBehemothGeoModel());
		this.withScale(2.0f);
		this.shadowRadius = 2.4f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				InfernalTuskBehemothEntity animatable,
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
		InfernalTuskBehemothEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(InfernalTuskBehemothEntity animatable) {
		return 0.0f;
	}
}

