package com.chroniclekeeps.client.ape;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.ape.StonebackApeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Stoneback Ape ({@code chroniclekeeps:stoneback_ape}):
 * <ul>
 *   <li>Uses cached {@link RenderType#entityCutoutNoCull} so zero-thickness dorsal mane fur tufts,
 *       forearm fringes, and chin beard tufts render sharp from every angle with crisp alpha cutout.</li>
 *   <li>Subtle {@link AutoGlowingGeoLayer} using {@code stoneback_ape_glowmask.png} at
 *       {@link LightTexture#FULL_BRIGHT}, illuminating <b>STRICTLY the amber-gold eyes only</b>.</li>
 *   <li>Suppresses vanilla 90° death tipping ({@code getDeathMaxRotation -> 0.0f}) in favor of smooth
 *       procedural collapse in {@link StonebackApeGeoModel}.</li>
 * </ul>
 */
public final class StonebackApeRenderer extends GeoEntityRenderer<StonebackApeEntity> {
	private static final ResourceLocation BASE_TEX =
		ChronicleKeepsMod.id("textures/entity/stoneback_ape.png");
	private static final ResourceLocation GLOW_TEX =
		ChronicleKeepsMod.id("textures/entity/stoneback_ape_glowmask.png");

	private static final RenderType BASE_RENDER_TYPE = RenderType.entityCutoutNoCull(BASE_TEX);
	private static final RenderType GLOW_RENDER_TYPE = RenderType.entityTranslucentEmissive(GLOW_TEX);

	public StonebackApeRenderer(EntityRendererProvider.Context context) {
		super(context, new StonebackApeGeoModel());
		this.withScale(StonebackApeEntity.RENDER_SCALE);
		this.shadowRadius = 1.05f;
		this.addRenderLayer(new EyeGlowLayer(this));
	}

	@Override
	public RenderType getRenderType(
		StonebackApeEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return BASE_TEX.equals(texture) ? BASE_RENDER_TYPE : RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(StonebackApeEntity animatable) {
		return 0.0f;
	}

	private static final class EyeGlowLayer extends AutoGlowingGeoLayer<StonebackApeEntity> {
		EyeGlowLayer(StonebackApeRenderer renderer) {
			super(renderer);
		}

		@Override
		public void render(
			PoseStack poseStack,
			StonebackApeEntity animatable,
			BakedGeoModel bakedModel,
			@Nullable RenderType renderType,
			MultiBufferSource bufferSource,
			@Nullable com.mojang.blaze3d.vertex.VertexConsumer buffer,
			float partialTick,
			int packedLight,
			int packedOverlay
		) {
			if (animatable.isInvisible()) {
				return;
			}
			int packedColor = animatable.isDeadOrDying() ? 0x55FFFFFF : 0xFFFFFFFF;
			getRenderer().reRender(
				bakedModel,
				poseStack,
				bufferSource,
				animatable,
				GLOW_RENDER_TYPE,
				bufferSource.getBuffer(GLOW_RENDER_TYPE),
				partialTick,
				LightTexture.FULL_BRIGHT,
				packedOverlay,
				packedColor
			);
		}
	}
}
