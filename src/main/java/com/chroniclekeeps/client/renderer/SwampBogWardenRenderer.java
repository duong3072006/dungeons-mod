package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.SwampBogWardenGeoModel;
import com.chroniclekeeps.entity.SwampBogWardenEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Lĩnh Chúa Đầm Lầy ({@code chroniclekeeps:swamp_bog_warden}).
 *
 * <ul>
 *   <li>Scales uniformly by {@code 2.0f} once per base pass ({@code !isReRender}) so {@link AutoGlowingGeoLayer}
 *       inherits the exact same {@link PoseStack} with zero double-scaling drift on eyes &amp; glowing mushrooms.</li>
 *   <li>GeckoLib {@link AutoGlowingGeoLayer} resolves {@code swamp_bog_warden_glowmask.png} (kept byte-identical
 *       with {@code swamp_bog_warden_emissive.png}) at {@code FULL_BRIGHT} so eyes and emerald caps gleam in dark arenas.</li>
 * </ul>
 */
public class SwampBogWardenRenderer extends GeoEntityRenderer<SwampBogWardenEntity> {
	private static final float HYDRA_SCALE = 2.0f;

	public SwampBogWardenRenderer(EntityRendererProvider.Context context) {
		super(context, new SwampBogWardenGeoModel());
		this.shadowRadius = 2.6f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public void preRender(
		PoseStack poseStack,
		SwampBogWardenEntity animatable,
		BakedGeoModel model,
		@Nullable MultiBufferSource bufferSource,
		@Nullable VertexConsumer buffer,
		boolean isReRender,
		float partialTick,
		int packedLight,
		int packedOverlay,
		int colour
	) {
		super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
		if (!isReRender) {
			poseStack.scale(HYDRA_SCALE, HYDRA_SCALE, HYDRA_SCALE);
		}
	}

	@Override
	protected float getDeathMaxRotation(SwampBogWardenEntity animatable) {
		return 0.0f;
	}
}

