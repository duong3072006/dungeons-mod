package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CherryShogunGeoModel;
import com.chroniclekeeps.entity.CherryShogunEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Tướng Quân Anh Đào Cổ Tự ({@code chroniclekeeps:cherry_shogun}).
 *
 * <ul>
 *   <li>Uses GeckoLib 4's authoritative {@link #withScale(float)} ({@code 1.75f}) strictly once in constructor
 *       with zero manual {@code poseStack.scale(...)} duplication.</li>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} + {@link AutoGlowingGeoLayer} illuminating ONLY the
 *       razor-thin glowing pink eyes and Spirit Odachi blade edge.</li>
 * </ul>
 */
public class CherryShogunRenderer extends GeoEntityRenderer<CherryShogunEntity> {
	public CherryShogunRenderer(EntityRendererProvider.Context context) {
		super(context, new CherryShogunGeoModel());
		this.withScale(1.75f);
		this.shadowRadius = 1.25f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public RenderType getRenderType(
		CherryShogunEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(CherryShogunEntity animatable) {
		return 0.0f;
	}
}

