package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.AbyssalAnchorColossusGeoModel;
import com.chroniclekeeps.entity.AbyssalAnchorColossusEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Khôi Lỗi Mỏ Neo Biển Sâu ({@code chroniclekeeps:abyssal_anchor_colossus}).
 *
 * <ul>
 *   <li>Applies uniform scale strictly ONCE via {@link #withScale(float)} ({@code 1.65f}) with zero manual
 *       {@code poseStack.scale(...)} duplication.</li>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} + full-bright {@link AutoGlowingGeoLayer} backed directly by
 *       {@link RenderType#entityTranslucentEmissive} on {@code abyssal_anchor_colossus_emissive.png} so the 3×3
 *       lighthouse grate, 2×2 side portholes, and 5 fine anchor runes blaze at full brightness in rain &amp; night.</li>
 * </ul>
 */
public class AbyssalAnchorColossusRenderer extends GeoEntityRenderer<AbyssalAnchorColossusEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/abyssal_anchor_colossus/abyssal_anchor_colossus_emissive.png");

	public AbyssalAnchorColossusRenderer(EntityRendererProvider.Context context) {
		super(context, new AbyssalAnchorColossusGeoModel());
		this.withScale(1.65f);
		this.shadowRadius = 1.45f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AbyssalAnchorColossusEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		AbyssalAnchorColossusEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(AbyssalAnchorColossusEntity animatable) {
		return 0.0f;
	}
}
