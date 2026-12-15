package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.AmethystArchonGeoModel;
import com.chroniclekeeps.entity.AmethystArchonEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Vệ Thần Lăng Kính ({@code chroniclekeeps:amethyst_archon}).
 * Renders crisp non-blurred pixel-art Basalt/Calcite/Amethyst geometry with a full-bright
 * {@link AutoGlowingGeoLayer} backed by {@code amethyst_archon_emissive.png} (alpha=0 on all stone!).
 */
public class AmethystArchonRenderer extends GeoEntityRenderer<AmethystArchonEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/amethyst_archon/amethyst_archon_emissive.png");

	public AmethystArchonRenderer(EntityRendererProvider.Context context) {
		super(context, new AmethystArchonGeoModel());
		this.withScale(2.0f);
		this.shadowRadius = 1.65f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AmethystArchonEntity animatable,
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
		AmethystArchonEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(AmethystArchonEntity animatable) {
		return 0.0f;
	}
}

