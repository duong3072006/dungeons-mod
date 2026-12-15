package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.VoidLeviathanRayBowGeoModel;
import com.chroniclekeeps.item.VoidLeviathanRayBowItem;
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
 * Client-only GeckoLib 4 Item Renderer for {@link VoidLeviathanRayBowItem} ({@code void_leviathan_ray_bow}):
 * <ul>
 *   <li>Explicit fullbright {@link RenderType#eyes} glowmask pass ({@link LightTexture#FULL_BRIGHT}) using
 *       {@code void_leviathan_ray_bow_glowmask.png} so ONLY the astral-cyan limb edges, starry nebula specks,
 *       floating Void Star-Core orb, glowing bowstring, and crystal spearhead shine vividly in pitch darkness.</li>
 *   <li>Normalizes {@code bow_grip} ({@code Y = 18.0u} in {@code .geo.json}) directly to exact item-local
 *       {@code [0, 0, 0]} across F1, F5, and GUI so Vanilla {@code UseAnim.BOW} seamlessly frames both Idle
 *       and Full-Draw 1:1 like Vanilla Bow with zero sideways offset or mid-screen shrink.</li>
 * </ul>
 */
public class VoidLeviathanRayBowItemRenderer extends GeoItemRenderer<VoidLeviathanRayBowItem> {
	// Locks bow_grip (Y = 18.0u) + cancels GeoItemRenderer's +0.01f Y offset -> exact [0, 0, 0] grip origin!
	private static final float GRIP_NORMALIZE_Y = -(VoidLeviathanRayBowGeoModel.GRIP_Y_UNITS / 16.0f) - 0.01f;

	private static VoidLeviathanRayBowItemRenderer sharedInstance;
	private final VoidLeviathanRayBowGeoModel bowModel;

	public VoidLeviathanRayBowItemRenderer() {
		this(new VoidLeviathanRayBowGeoModel());
	}

	private VoidLeviathanRayBowItemRenderer(VoidLeviathanRayBowGeoModel model) {
		super(model);
		this.bowModel = model;
		this.addRenderLayer(new GeoRenderLayer<>(this) {
			@Override
			public void render(
				PoseStack poseStack,
				VoidLeviathanRayBowItem animatable,
				BakedGeoModel bakedModel,
				@Nullable RenderType renderType,
				MultiBufferSource bufferSource,
				@Nullable VertexConsumer buffer,
				float partialTick,
				int packedLight,
				int packedOverlay
			) {
				RenderType eyesType = RenderType.eyes(VoidLeviathanRayBowGeoModel.EMISSIVE_TEXTURE);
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

	public static VoidLeviathanRayBowItemRenderer getShared() {
		if (sharedInstance == null) {
			sharedInstance = new VoidLeviathanRayBowItemRenderer();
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
		this.bowModel.setActiveDisplayContext(displayContext);

		poseStack.pushPose();
		// Cancel ItemRenderer's (-0.5, -0.5, -0.5), normalize bow_grip (Y = 18.0u) to [0, 0, 0], then restore
		poseStack.translate(0.5f, 0.5f, 0.5f);
		poseStack.translate(0.0f, GRIP_NORMALIZE_Y, 0.0f);
		poseStack.translate(-0.5f, -0.5f, -0.5f);

		super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
		poseStack.popPose();
	}

	@Override
	public RenderType getRenderType(
		VoidLeviathanRayBowItem animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

