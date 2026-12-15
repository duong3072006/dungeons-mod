package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.BastionCentaurGeoModel;
import com.chroniclekeeps.entity.BastionCentaurEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4 Client Renderer for Chiến Thần Nhân Mã Hỏa Ngục ({@code chroniclekeeps:bastion_centaur}).
 * Applies uniform {@code 3.6f} scale (2x colossal upgrade) synchronized with {@code 6.0f x 8.8f} hitbox,
 * disables premature frustum culling for the elongated colossal silhouette, renders alpha-cutout
 * tattered crimson cape and barding drapes cleanly ({@code entityCutoutNoCull}), and dims selective
 * hellfire emissive glow cleanly on death ({@code deathTime >= 16}).
 */
public class BastionCentaurRenderer extends GeoEntityRenderer<BastionCentaurEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/bastion_centaur_emissive.png");

	public BastionCentaurRenderer(EntityRendererProvider.Context context) {
		super(context, new BastionCentaurGeoModel());
		this.withScale(3.6f);
		this.shadowRadius = 4.2f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				BastionCentaurEntity animatable,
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
		BastionCentaurEntity entity,
		Frustum frustum,
		double camX,
		double camY,
		double camZ
	) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		BastionCentaurEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected float getDeathMaxRotation(BastionCentaurEntity animatable) {
		return 0.0f;
	}
}

