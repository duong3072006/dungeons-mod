package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.IceTigerGeoModel;
import com.chroniclekeeps.entity.IceTigerBossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Bạch Hổ Băng Giá ({@code chroniclekeeps:ice_tiger_boss}).
 *
 * <ul>
 *   <li>Renders the 1:1 4-view Bedrock geometry enlarged by {@code 1.4x} (matching the {@code 3.08 x 2.66} Sovereign
 *       hitbox and {@code 2.1f} eye height) with paws anchored cleanly at floor level {@code Y = 0.0}.</li>
 *   <li>Attaches {@link AutoGlowingGeoLayer}, illuminating {@code ice_tiger_boss_glowmask.png} (cyan eyes,
 *       3-tier dorsal &amp; shoulder ice crystals, tail spikes, and razor fangs) at full light in pitch-black arenas.</li>
 *   <li>Suppresses vanilla side-tipping death rotation ({@code getDeathMaxRotation = 0}) so GeckoLib's crystal-shatter
 *       collapse animation plays cleanly.</li>
 * </ul>
 */
public class IceTigerBossRenderer extends GeoEntityRenderer<IceTigerBossEntity> {
	private static final float BASE_MODEL_SCALE = 1.18f;
	private static final float SOVEREIGN_ENLARGE_FACTOR = 1.4f;

	public IceTigerBossRenderer(EntityRendererProvider.Context context) {
		super(context, new IceTigerGeoModel<>());
		this.shadowRadius = 1.35f * SOVEREIGN_ENLARGE_FACTOR;
		this.withScale(BASE_MODEL_SCALE);
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public void preRender(
		PoseStack poseStack,
		IceTigerBossEntity animatable,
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
		// CRITICAL: Guard with !isReRender so AutoGlowingGeoLayer (which invokes reRender() inside
		// the already-scaled PoseStack) inherits the exact main transform and NEVER double-scales
		// emissive eyes, fangs, claws, dorsal crystals, or tail spikes by 1.4x a second time!
		if (!isReRender) {
			poseStack.scale(SOVEREIGN_ENLARGE_FACTOR, SOVEREIGN_ENLARGE_FACTOR, SOVEREIGN_ENLARGE_FACTOR);
		}
	}

	@Override
	protected float getDeathMaxRotation(IceTigerBossEntity animatable) {
		return 0.0f;
	}
}
