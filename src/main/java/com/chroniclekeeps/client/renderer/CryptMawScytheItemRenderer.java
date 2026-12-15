package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.CryptMawScytheGeoModel;
import com.chroniclekeeps.item.CryptMawScytheItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Client-only GeckoLib 4 Item Renderer for {@link CryptMawScytheItem} with an explicit fullbright
 * {@link RenderType#eyes} emissive pass ({@link LightTexture#FULL_BRIGHT}) so the Soulfire cutting
 * runes, crypt hound eyes, pommel gem, and hanging soul crystal blaze crisply even at pitch-black midnight.
 */
public class CryptMawScytheItemRenderer extends GeoItemRenderer<CryptMawScytheItem> {
	private static CryptMawScytheItemRenderer sharedInstance;
	private final CryptMawScytheGeoModel scytheModel;

	public CryptMawScytheItemRenderer() {
		this(new CryptMawScytheGeoModel());
	}

	private CryptMawScytheItemRenderer(CryptMawScytheGeoModel model) {
		super(model);
		this.scytheModel = model;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				CryptMawScytheItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(CryptMawScytheGeoModel.EMISSIVE_TEXTURE);
				this.getRenderer().reRender(
					bakedModel,
					poseStack,
					bufferSource,
					animatable,
					eyesType,
					bufferSource.getBuffer(eyesType),
					partialTick,
					LightTexture.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY,
					0xFFFFFFFF
				);
			}
		});
	}

	public static CryptMawScytheItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new CryptMawScytheItemRenderer();
		}
		return sharedInstance;
	}

	@Override
	public void renderByItem(
		ItemStack stack,
		ItemDisplayContext displayContext,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		int packedOverlay
	) {
		this.scytheModel.setActiveDisplayContext(displayContext);
		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
	}

	@Override
	public RenderType getRenderType(
		CryptMawScytheItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

