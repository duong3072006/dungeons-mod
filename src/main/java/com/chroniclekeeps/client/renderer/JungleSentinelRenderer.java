package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.JungleSentinelGeoModel;
import com.chroniclekeeps.entity.JungleSentinelEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Thạch Thần Rừng Già ({@code chroniclekeeps:jungle_sentinel}).
 *
 * <ul>
 *   <li>Scales the 1:1 6-view Ancient Mayan Golem geometry by {@code 1.6f} anchored strictly at ground level
 *       ({@code Y = 0.0}), matching the {@code 2.8f x 3.6f} hitbox and {@code 2.9f} eye height.</li>
 *   <li>Attaches {@link AutoGlowingGeoLayer} so {@code jungle_sentinel_glowmask.png} makes strictly the
 *       two emerald eyes and central chest rune core glow blazing {@code #00FF88} in dark ziggurat chambers.</li>
 * </ul>
 */
public class JungleSentinelRenderer extends GeoEntityRenderer<JungleSentinelEntity> {
	private static final float COLOSSUS_SCALE = 1.6f;

	public JungleSentinelRenderer(EntityRendererProvider.Context context) {
		super(context, new JungleSentinelGeoModel());
		this.shadowRadius = 1.85f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public void preRender(
		PoseStack poseStack,
		JungleSentinelEntity animatable,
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
		// Guard with !isReRender so AutoGlowingGeoLayer inherits the exact 1.6x PoseStack without double-scaling
		if (!isReRender) {
			poseStack.scale(COLOSSUS_SCALE, COLOSSUS_SCALE, COLOSSUS_SCALE);
		}
	}

	@Override
	protected float getDeathMaxRotation(JungleSentinelEntity animatable) {
		return 0.0f;
	}
}

