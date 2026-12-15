package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.VoidLeviathanRayGeoModel;
import com.chroniclekeeps.entity.VoidLeviathanRayEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Hải Quỷ Tinh Không Thành Trì ({@code chroniclekeeps:void_leviathan_ray}).
 * Applies uniform {@code 2.0f} scale synchronized with wide, flat {@code 5.2f x 2.6f} hitbox, prevents
 * frustum culling across the wide swept wingspan ({@code shouldRender -> true}), renders alpha-cutout
 * starry cosmic nebula wing membranes cleanly ({@code entityCutoutNoCull}), and dims selective Ender
 * emissive glow on death ({@code deathTime >= 16}).
 */
public class VoidLeviathanRayRenderer extends GeoEntityRenderer<VoidLeviathanRayEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/void_leviathan_ray_emissive.png");

	public VoidLeviathanRayRenderer(EntityRendererProvider.Context context) {
		super(context, new VoidLeviathanRayGeoModel());
		this.withScale(2.0f);
		this.shadowRadius = 3.2f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				VoidLeviathanRayEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.deathTime >= 16) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(
		VoidLeviathanRayEntity entity,
		Frustum frustum,
		double camX,
		double camY,
		double camZ
	) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		VoidLeviathanRayEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(VoidLeviathanRayEntity animatable) {
		return 0.0f;
	}
}

