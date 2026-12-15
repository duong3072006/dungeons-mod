package com.chroniclekeeps.client.sketchfab;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.sketchfab.AbstractSketchfabMob;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Shared Zero-Allocation 60+ FPS GeckoLib 4 Renderer for all 5 Sketchfab entities:
 * double-sided {@link RenderType#entityCutoutNoCull}, selective {@link LightTexture#FULL_BRIGHT}
 * glowmask layer, custom death animation support (suppressing vanilla 90° sideways flop),
 * and dynamic visual scale support (used e.g. by Crystal Spider 0.2/0.4/0.6/1.0 states).
 */
public class AbstractSketchfabRenderer<T extends AbstractSketchfabMob> extends GeoEntityRenderer<T> {
	private final ResourceLocation baseTex;
	private final RenderType baseType;
	private final RenderType glowType;

	public AbstractSketchfabRenderer(EntityRendererProvider.Context ctx, GeoModel<T> model, String slug, float shadowRadius) {
		super(ctx, model);
		this.shadowRadius = shadowRadius;
		this.baseTex = ChronicleKeepsMod.id("textures/entity/" + slug + ".png");
		ResourceLocation glowTex = ChronicleKeepsMod.id("textures/entity/" + slug + "_glowmask.png");
		this.baseType = RenderType.entityCutoutNoCull(this.baseTex);
		this.glowType = RenderType.entityTranslucentEmissive(glowTex);

		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			public void render(
				PoseStack ps, T animatable, BakedGeoModel bakedModel,
				@Nullable RenderType rt, MultiBufferSource buffers, @Nullable VertexConsumer vc,
				float pt, int light, int overlay
			) {
				if (animatable.isInvisible()) return;
				getRenderer().reRender(
					bakedModel, ps, buffers, animatable,
					glowType, buffers.getBuffer(glowType),
					pt, LightTexture.FULL_BRIGHT, overlay, 0xFFFFFFFF
				);
			}
		});
	}

	@Override
	public void scaleModelForRender(
		float widthScale, float heightScale, PoseStack poseStack, T animatable,
		BakedGeoModel model, boolean isReRender, float partialTick, int packedLight, int packedOverlay
	) {
		float s = animatable.getModelVisualScale();
		super.scaleModelForRender(widthScale * s, heightScale * s, poseStack, animatable, model, isReRender, partialTick, packedLight, packedOverlay);
	}

	@Override
	public RenderType getRenderType(
		T animatable, ResourceLocation texture,
		@Nullable MultiBufferSource buffers, float partialTick
	) {
		return this.baseTex.equals(texture) ? this.baseType : RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(T animatable) {
		return 0.0f;
	}
}
