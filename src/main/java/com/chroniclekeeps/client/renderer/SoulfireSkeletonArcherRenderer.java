package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.SoulfireSkeletonArcherGeoModel;
import com.chroniclekeeps.entity.SoulfireSkeletonArcherEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Cung Thủ Xương Hồn Hỏa ({@code chroniclekeeps:soulfire_skeleton_archer}).
 * Uses {@code entityCutoutNoCull} for jagged frayed dark-slate cloth edges and illuminates ONLY the
 * Soulfire cyan eyes, bowstring, and arrow fletchings via {@link AutoGlowingGeoLayer} (dims on death collapse).
 */
public class SoulfireSkeletonArcherRenderer extends GeoEntityRenderer<SoulfireSkeletonArcherEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/soulfire_skeleton_archer_emissive.png");

	public SoulfireSkeletonArcherRenderer(EntityRendererProvider.Context context) {
		super(context, new SoulfireSkeletonArcherGeoModel());
		this.shadowRadius = 0.45f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				SoulfireSkeletonArcherEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.deathTime >= 10) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public RenderType getRenderType(
		SoulfireSkeletonArcherEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(SoulfireSkeletonArcherEntity animatable) {
		return 0.0f;
	}
}

