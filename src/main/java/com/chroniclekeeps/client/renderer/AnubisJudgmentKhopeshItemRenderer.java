package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.AnubisJudgmentKhopeshGeoModel;
import com.chroniclekeeps.item.AnubisJudgmentKhopeshItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Item Renderer for {@link AnubisJudgmentKhopeshItem} with selective Soul-Emerald
 * {@link AutoGlowingGeoLayer} illuminating dual-face hieroglyphs, twin Anubis eyes, and central wing gem.
 */
public class AnubisJudgmentKhopeshItemRenderer extends GeoItemRenderer<AnubisJudgmentKhopeshItem> {
	private static AnubisJudgmentKhopeshItemRenderer sharedInstance;

	public AnubisJudgmentKhopeshItemRenderer() {
		super(new AnubisJudgmentKhopeshGeoModel());
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AnubisJudgmentKhopeshItem animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(AnubisJudgmentKhopeshGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	public static AnubisJudgmentKhopeshItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new AnubisJudgmentKhopeshItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public RenderType getRenderType(
		AnubisJudgmentKhopeshItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

