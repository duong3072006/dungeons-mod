package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.GildedScorpionGeoModel;
import com.chroniclekeeps.entity.GildedScorpionEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Bọ Cạp Đế Vương Mỏ Vàng ({@code chroniclekeeps:gilded_scorpion}).
 *
 * <ul>
 *   <li>Uses GeckoLib 4's authoritative {@link #withScale(float)} ({@code 2.0f}) strictly once in constructor
 *       with zero manual {@code poseStack.scale(...)} duplication.</li>
 *   <li>Uses {@link RenderType#entityCutoutNoCull} + {@link AutoGlowingGeoLayer} illuminating ONLY the
 *       amber eyes, dorsal/flank molten gold seams, 6 tail vents, and molten golden stinger.</li>
 *   <li>Hides the mesh cleanly while {@link GildedScorpionEntity#isBurrowed()} is active so subterranean travel
 *       shows pure surface sand/terracotta/flame trails with zero clipping.</li>
 * </ul>
 */
public class GildedScorpionRenderer extends GeoEntityRenderer<GildedScorpionEntity> {
	public GildedScorpionRenderer(EntityRendererProvider.Context context) {
		super(context, new GildedScorpionGeoModel());
		this.withScale(2.0f);
		this.shadowRadius = 2.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override
	public void render(
		GildedScorpionEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (entity.isBurrowed()) {
			return;
		}
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@Override
	public RenderType getRenderType(
		GildedScorpionEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(GildedScorpionEntity animatable) {
		return 0.0f;
	}
}

