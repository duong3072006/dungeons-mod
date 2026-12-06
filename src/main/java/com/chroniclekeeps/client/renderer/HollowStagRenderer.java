package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.HollowStagGeoModel;
import com.chroniclekeeps.entity.HollowStagEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Quái Thú Sừng Hươu Nguyền Rủa ({@code chroniclekeeps:hollow_stag}).
 *
 * <ul>
 *   <li>Uses GeckoLib 4's authoritative {@link #withScale(float)} ({@code 2.0f}) exclusively in the
 *       constructor — zero manual {@code poseStack.scale(...)} duplication in {@code preRender()} —
 *       so both base pass and {@link AutoGlowingGeoLayer} render at exact {@code 2.0x} (~5.2 blocks tall).</li>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} for crisp double-sided crossed alpha-cutout
 *       iron chains and serrated gothic V-cloak edges.</li>
 *   <li>Illuminates {@code hollow_stag_glowmask.png} (byte-identical to {@code hollow_stag_emissive.png})
 *       strictly on the 2 recessed skull eyes, center chest heart crystal, and 2 antler lantern flames.</li>
 * </ul>
 */
public class HollowStagRenderer extends GeoEntityRenderer<HollowStagEntity> {
	public HollowStagRenderer(EntityRendererProvider.Context context) {
		super(context, new HollowStagGeoModel());
		this.withScale(2.0f);
		this.shadowRadius = 1.6f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public RenderType getRenderType(
		HollowStagEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(HollowStagEntity animatable) {
		return 0.0f;
	}
}
