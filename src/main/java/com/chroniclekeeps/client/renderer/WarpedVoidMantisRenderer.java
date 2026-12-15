package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.WarpedVoidMantisGeoModel;
import com.chroniclekeeps.entity.WarpedVoidMantisEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Bọ Ngựa Hư Không Quỷ Dị ({@code chroniclekeeps:warped_void_mantis}).
 * Applies uniform {@code 1.8f} scale synchronized with {@code 2.6f x 4.2f} hitbox, renders alpha-cutout
 * tattered spore wings cleanly ({@code entityCutoutNoCull}), hides completely during Skill 3 phantom
 * invisibility, and dims emissive Ender energy cleanly on death ({@code deathTime >= 16}).
 */
public class WarpedVoidMantisRenderer extends GeoEntityRenderer<WarpedVoidMantisEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/warped_void_mantis_emissive.png");

	public WarpedVoidMantisRenderer(EntityRendererProvider.Context context) {
		super(context, new WarpedVoidMantisGeoModel());
		this.withScale(1.8f);
		this.shadowRadius = 1.6f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				WarpedVoidMantisEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.isPhasedOut() || animatable.isInvisible() || animatable.deathTime >= 16) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(
		WarpedVoidMantisEntity entity,
		Frustum frustum,
		double camX,
		double camY,
		double camZ
	) {
		if (entity.isPhasedOut()) {
			return false;
		}
		return super.shouldRender(entity, frustum, camX, camY, camZ);
	}

	@Override
	public void render(
		WarpedVoidMantisEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (entity.isPhasedOut()) {
			this.shadowRadius = 0.0f;
			return;
		}
		this.shadowRadius = 1.6f;
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@Override
	public RenderType getRenderType(
		WarpedVoidMantisEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(WarpedVoidMantisEntity animatable) {
		return 0.0f;
	}
}

