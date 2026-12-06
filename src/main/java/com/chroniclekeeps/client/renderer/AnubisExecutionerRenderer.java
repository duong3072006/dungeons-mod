package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.AnubisExecutionerGeoModel;
import com.chroniclekeeps.entity.AnubisExecutionerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Thần Khuyển Cổ Mộ - Anubis ({@code chroniclekeeps:anubis_executioner}).
 *
 * <ul>
 *   <li>Applies uniform scale strictly ONCE via {@link #withScale(float)} ({@code 1.70f}) with zero duplicate
 *       {@code poseStack.scale(...)} calls.</li>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} + full-bright {@link AutoGlowingGeoLayer} backed directly by
 *       {@link RenderType#entityTranslucentEmissive} on {@code anubis_executioner_emissive.png} so the slanted cyan
 *       jackal eyes, Khopesh hieroglyphs, crossguard gem, and solar halo tips blaze crisply inside dark desert tombs.</li>
 * </ul>
 */
public class AnubisExecutionerRenderer extends GeoEntityRenderer<AnubisExecutionerEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/anubis_executioner/anubis_executioner_emissive.png");

	public AnubisExecutionerRenderer(EntityRendererProvider.Context context) {
		super(context, new AnubisExecutionerGeoModel());
		this.withScale(1.70f);
		this.shadowRadius = 1.20f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AnubisExecutionerEntity animatable,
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
		AnubisExecutionerEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(AnubisExecutionerEntity animatable) {
		return 0.0f;
	}
}

