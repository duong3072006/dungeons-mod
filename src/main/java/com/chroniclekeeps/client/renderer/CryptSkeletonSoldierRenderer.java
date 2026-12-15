package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.CryptSkeletonSoldierGeoModel;
import com.chroniclekeeps.entity.CryptSkeletonSoldierEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Lính Xương Cổ Mộ ({@code chroniclekeeps:crypt_skeleton_soldier}).
 * Renders alpha-cutout ragged cloth cleanly via {@code entityCutoutNoCull} and illuminates ONLY the pale-teal
 * eye sockets via {@link AutoGlowingGeoLayer} (dims on death collapse).
 */
public class CryptSkeletonSoldierRenderer extends GeoEntityRenderer<CryptSkeletonSoldierEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/crypt_skeleton_soldier_emissive.png");

	public CryptSkeletonSoldierRenderer(EntityRendererProvider.Context context) {
		super(context, new CryptSkeletonSoldierGeoModel());
		this.shadowRadius = 0.45f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				CryptSkeletonSoldierEntity animatable,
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
		CryptSkeletonSoldierEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(CryptSkeletonSoldierEntity animatable) {
		return 0.0f;
	}
}

