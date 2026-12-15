package com.chroniclekeeps.client.rogue;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.rogue.SkeletonRogueEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * Zero-Allocation 60+ FPS GeckoLib 4 Renderer for {@link SkeletonRogueEntity}:
 * <ul>
 *   <li>Double-sided {@link RenderType#entityCutoutNoCull} so the hollow ribcage, back hood drape,
 *       and razor-thin dual poison dagger blades render crisply from every camera angle.</li>
 *   <li>Selective {@link LightTexture#FULL_BRIGHT} glowmask lighting ONLY the 2 glowing crimson eyes
 *       and the dripping neon-green poison blade edges.</li>
 *   <li>Overrides {@link #getDeathMaxRotation} to {@code 0.0f} so ArtsByKev's exact backward flat-slam
 *       death animation plays cleanly without vanilla sideways roll!</li>
 * </ul>
 */
public class SkeletonRogueRenderer extends GeoEntityRenderer<SkeletonRogueEntity> {
	private static final ResourceLocation BASE_TEX =
		ChronicleKeepsMod.id("textures/entity/skeleton_rogue.png");
	private static final ResourceLocation GLOW_TEX =
		ChronicleKeepsMod.id("textures/entity/skeleton_rogue_glowmask.png");

	private static final RenderType BASE_TYPE = RenderType.entityCutoutNoCull(BASE_TEX);
	private static final RenderType GLOW_TYPE = RenderType.entityTranslucentEmissive(GLOW_TEX);

	public SkeletonRogueRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new SkeletonRogueGeoModel());
		this.shadowRadius = 0.42f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(
				PoseStack ps, SkeletonRogueEntity animatable, BakedGeoModel bakedModel,
				@Nullable RenderType rt, MultiBufferSource buffers, @Nullable VertexConsumer vc,
				float pt, int light, int overlay
			) {
				if (animatable.isInvisible()) return;
				getRenderer().reRender(
					bakedModel, ps, buffers, animatable,
					GLOW_TYPE, buffers.getBuffer(GLOW_TYPE),
					pt, LightTexture.FULL_BRIGHT, overlay, 0xFFFFFFFF
				);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		SkeletonRogueEntity animatable, ResourceLocation texture,
		@Nullable MultiBufferSource buffers, float partialTick
	) {
		return BASE_TEX.equals(texture) ? BASE_TYPE : RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(SkeletonRogueEntity animatable) {
		// Suppress vanilla 90° sideways roll so our custom backward back-slam death animation shines!
		return 0.0f;
	}
}
