package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.MiniWytherModel;
import com.chroniclekeeps.entity.MiniWytherEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders the summoned miniature 3-headed Wither ("Wither Con") with true-color glowing pastel eyes.
 */
public class MiniWytherRenderer extends MobRenderer<MiniWytherEntity, MiniWytherModel> {
	private static final ResourceLocation BASE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/wyther_boss/mini_wyther.png");
	private static final ResourceLocation EYES_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/wyther_boss/mini_wyther_eyes.png");
	private static final RenderType EYES_RENDER_TYPE = RenderType.entityTranslucentEmissive(EYES_TEXTURE);

	public MiniWytherRenderer(EntityRendererProvider.Context context) {
		super(context, new MiniWytherModel(context.bakeLayer(MiniWytherModel.LAYER_LOCATION)), 0.45f);
		this.addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return EYES_RENDER_TYPE;
			}
		});
	}

	@Override
	protected void scale(MiniWytherEntity entity, PoseStack poseStack, float partialTickTime) {
		poseStack.scale(0.95f, 0.95f, 0.95f);
	}

	@Override
	public ResourceLocation getTextureLocation(MiniWytherEntity entity) {
		return BASE_TEXTURE;
	}
}

