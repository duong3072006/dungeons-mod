package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.AstralRodGeoModel;
import com.chroniclekeeps.entity.AstralRodProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class AstralRodRenderer extends GeoEntityRenderer<AstralRodProjectileEntity> {
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/astral_rod_emissive.png");

	public AstralRodRenderer(EntityRendererProvider.Context context) {
		super(context, new AstralRodGeoModel());
		this.withScale(1.35f);
		this.shadowRadius = 0.28f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				AstralRodProjectileEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				if (animatable.isInvisible()) {
					return null;
				}
				return RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	protected void applyRotations(
		AstralRodProjectileEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		// Align -Z Astral End-Rod spearhead directly along live flight velocity!
		poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - animatable.getFlightYaw()));
		poseStack.mulPose(Axis.XP.rotationDegrees(-animatable.getFlightPitch()));
	}

	@Override
	public RenderType getRenderType(
		AstralRodProjectileEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

