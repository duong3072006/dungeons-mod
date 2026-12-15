package com.chroniclekeeps.client.elite.kitsune;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.elite.kitsune.SilverKitsuneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for the Elite Boss Silver Nine-Tailed Kitsune
 * ({@code chroniclekeeps:silver_kitsune}):
 * <ul>
 *   <li>Cached {@link RenderType#entityCutoutNoCull} so all double-sided alpha-cutout fur fins,
 *       cheek tufts, and the ground magic seal render razor-sharp with zero render-loop allocations.</li>
 *   <li>Selective {@link KitsuneGlowLayer} at {@link LightTexture#FULL_BRIGHT} illuminating STRICTLY:
 *       (1) fierce amber-gold eyes, (2) faceted edges &amp; crystal cores of the 4 amethyst orbs, and
 *       (3) the white-lavender ground magic circle (intensifying brightly during skills!).</li>
 *   <li>Disables vanilla 90° death tipping ({@code getDeathMaxRotation -> 0.0f}) in favor of smooth collapse.</li>
 * </ul>
 */
public final class SilverKitsuneRenderer extends GeoEntityRenderer<SilverKitsuneEntity> {
	private static final ResourceLocation BASE_TEX =
		ChronicleKeepsMod.id("textures/entity/silver_kitsune.png");
	private static final ResourceLocation GLOW_TEX =
		ChronicleKeepsMod.id("textures/entity/silver_kitsune_glowmask.png");

	private static final RenderType BASE_RENDER_TYPE = RenderType.entityCutoutNoCull(BASE_TEX);
	private static final RenderType GLOW_RENDER_TYPE = RenderType.entityTranslucentEmissive(GLOW_TEX);

	public SilverKitsuneRenderer(EntityRendererProvider.Context context) {
		super(context, new SilverKitsuneGeoModel());
		this.withScale(SilverKitsuneEntity.RENDER_SCALE);
		this.shadowRadius = 1.75f;
		this.addRenderLayer(new KitsuneGlowLayer(this));
	}

	@Override
	public RenderType getRenderType(
		SilverKitsuneEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return BASE_TEX.equals(texture) ? BASE_RENDER_TYPE : RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(SilverKitsuneEntity animatable) {
		return 0.0f;
	}

	private static final class KitsuneGlowLayer extends AutoGlowingGeoLayer<SilverKitsuneEntity> {
		KitsuneGlowLayer(SilverKitsuneRenderer renderer) {
			super(renderer);
		}

		@Override
		public void render(
			PoseStack poseStack,
			SilverKitsuneEntity animatable,
			BakedGeoModel bakedModel,
			@Nullable RenderType renderType,
			MultiBufferSource bufferSource,
			@Nullable VertexConsumer buffer,
			float partialTick,
			int packedLight,
			int packedOverlay
		) {
			if (animatable.isInvisible()) {
				return;
			}
			int action = animatable.getActionType();
			int packedColor;
			if (animatable.isDeadOrDying()) {
				packedColor = 0x44FFFFFF;
			} else if (action == SilverKitsuneEntity.ACTION_ORB_BARRAGE
				|| action == SilverKitsuneEntity.ACTION_SIGIL_ERUPTION
				|| action == SilverKitsuneEntity.ACTION_PHANTOM_DASH
				|| action == SilverKitsuneEntity.ACTION_SAKURA_TEMPEST) {
				float pulse = 0.88f + 0.12f * Mth.sin((animatable.tickCount + partialTick) * 0.75f);
				int alpha = Mth.clamp((int) (pulse * 255.0f), 220, 255);
				packedColor = (alpha << 24) | 0x00FFFFFF;
			} else {
				packedColor = 0xEEFFFFFF;
			}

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
