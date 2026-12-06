package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.WytherBossModel;
import com.chroniclekeeps.entity.WytherBossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders Wyther Evolution Stage 2 with cutout tattered shrouds and true-color emissive pastel-pink eyes.
 */
public class WytherBossRenderer extends MobRenderer<WytherBossEntity, WytherBossModel> {
	private static final ResourceLocation BASE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/wyther_boss/wyther_boss.png");
	private static final ResourceLocation EYES_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/wyther_boss/wyther_boss_eyes.png");
	// entityTranslucentEmissive preserves exact pastel-pink & warm peach colors without additive white blowout
	private static final RenderType EYES_RENDER_TYPE = RenderType.entityTranslucentEmissive(EYES_TEXTURE);

	public WytherBossRenderer(EntityRendererProvider.Context context) {
		super(context, new WytherBossModel(context.bakeLayer(WytherBossModel.LAYER_LOCATION)), 0.95f);
		this.addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return EYES_RENDER_TYPE;
			}
		});
	}

	@Override
	protected void scale(WytherBossEntity entity, PoseStack poseStack, float partialTickTime) {
		// Align model cleanly inside the hovering hitbox (~3.55 blocks tall, +6% in Phase 2)
		float s = entity.isPhaseTwo() ? 1.06f : 1.0f;
		poseStack.scale(s, s, s);
	}

	@Override
	public ResourceLocation getTextureLocation(WytherBossEntity entity) {
		return BASE_TEXTURE;
	}
}
