package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.FoundryMagmaWyrmGeoModel;
import com.chroniclekeeps.entity.FoundryMagmaWyrmEntity;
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
 * GeckoLib 4 Client Renderer for Hỏa Long Trùng Bazan ({@code chroniclekeeps:foundry_magma_wyrm}).
 * Applies uniform {@code 3.6f} scale (2x colossal upgrade) synchronized with {@code 5.4f x 6.8f} hitbox,
 * disables premature frustum pop-out for the elongated tail, hides cleanly during Skill 3 burrow,
 * and dims emissive magma on death ({@code deathTime >= 16}).
 */
public class FoundryMagmaWyrmRenderer extends GeoEntityRenderer<FoundryMagmaWyrmEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/foundry_magma_wyrm_emissive.png");

	public FoundryMagmaWyrmRenderer(EntityRendererProvider.Context context) {
		super(context, new FoundryMagmaWyrmGeoModel());
		this.withScale(3.6f);
		this.shadowRadius = 4.6f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				FoundryMagmaWyrmEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.isSubmerged() || animatable.isInvisible() || animatable.deathTime >= 16) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(
		FoundryMagmaWyrmEntity entity,
		Frustum frustum,
		double camX,
		double camY,
		double camZ
	) {
		if (entity.isSubmerged()) {
			return false;
		}
		return true;
	}

	@Override
	public void render(
		FoundryMagmaWyrmEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		if (entity.isSubmerged()) {
			this.shadowRadius = 0.0f;
			return;
		}
		this.shadowRadius = 4.6f;
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
	}

	@Override
	public RenderType getRenderType(
		FoundryMagmaWyrmEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(FoundryMagmaWyrmEntity animatable) {
		return 0.0f;
	}
}

