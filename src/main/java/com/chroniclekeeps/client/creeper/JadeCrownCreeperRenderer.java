package com.chroniclekeeps.client.creeper;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.creeper.JadeCrownCreeperEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Jade Crown Creeper ({@code chroniclekeeps:jade_crown_creeper}):
 * <ul>
 *   <li>Uses cached {@link RenderType#entityCutoutNoCull} so the 5 thin crown petals and 6 S-curved
 *       side tendrils render crisp and double-sided from every angle with zero backface culling.</li>
 *   <li>Overlays classic vanilla Creeper white-flash pulse during swelling via {@link #getPackedOverlay}.</li>
 *   <li>Emissive {@link CrownGlowLayer} illuminates the emerald-jade eyes, 5 crown {@code +} sigils,
 *       and 5 petal tip dots at {@link LightTexture#FULL_BRIGHT}, surging in a bright jade-white flash
 *       synchronized with the fuse beat during swelling.</li>
 * </ul>
 */
public final class JadeCrownCreeperRenderer extends GeoEntityRenderer<JadeCrownCreeperEntity> {
	private static final ResourceLocation BASE_TEX =
		ChronicleKeepsMod.id("textures/entity/jade_crown_creeper.png");
	private static final ResourceLocation GLOW_TEX =
		ChronicleKeepsMod.id("textures/entity/jade_crown_creeper_glowmask.png");

	private static final RenderType BASE_RENDER_TYPE = RenderType.entityCutoutNoCull(BASE_TEX);
	private static final RenderType GLOW_RENDER_TYPE = RenderType.entityTranslucentEmissive(GLOW_TEX);

	public JadeCrownCreeperRenderer(EntityRendererProvider.Context context) {
		super(context, new JadeCrownCreeperGeoModel());
		this.shadowRadius = 0.50f;
		this.addRenderLayer(new CrownGlowLayer(this));
	}

	@Override
	public RenderType getRenderType(
		JadeCrownCreeperEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return BASE_TEX.equals(texture) ? BASE_RENDER_TYPE : RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public int getPackedOverlay(JadeCrownCreeperEntity animatable, float u, float partialTick) {
		float swell = Mth.clamp(animatable.getSwelling(partialTick), 0.0f, 1.0f);
		float flash = ((int) (swell * 10.0f) % 2 == 0) ? 0.0f : Mth.clamp(swell, 0.5f, 1.0f);
		float combinedU = Math.max(u, flash);
		boolean hurtOrDead = animatable.hurtTime > 0 || animatable.deathTime > 0;
		return OverlayTexture.pack(OverlayTexture.u(combinedU), OverlayTexture.v(hurtOrDead));
	}

	private static final class CrownGlowLayer extends AutoGlowingGeoLayer<JadeCrownCreeperEntity> {
		CrownGlowLayer(JadeCrownCreeperRenderer renderer) {
			super(renderer);
		}

		@Override
		public void render(
			PoseStack poseStack,
			JadeCrownCreeperEntity animatable,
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
			float swell = Mth.clamp(animatable.getSwelling(partialTick), 0.0f, 1.0f);
			int packedColor;
			if (animatable.isDeadOrDying()) {
				packedColor = 0x55FFFFFF;
			} else if (swell > 0.02f) {
				// Smooth white-jade glow surge pulsing with Creeper fuse cadence
				boolean flashBeat = ((int) (swell * 10.0f) % 2) != 0;
				float intensity = flashBeat ? 1.0f : (0.78f + 0.22f * swell);
				int alpha = Mth.clamp((int) (intensity * 255.0f), 185, 255);
				int r = flashBeat ? 255 : Mth.clamp((int) Mth.lerp(swell, 185.0f, 245.0f), 185, 255);
				int g = 255;
				int b = flashBeat ? 255 : Mth.clamp((int) Mth.lerp(swell, 225.0f, 255.0f), 225, 255);
				packedColor = (alpha << 24) | (r << 16) | (g << 8) | b;
			} else {
				// Calm, crisp nocturnal glow (eyes + 5 '+' + 5 petal tips)
				packedColor = 0xD8FFFFFF;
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
