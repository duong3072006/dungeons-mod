package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.PoseidonModel;
import com.chroniclekeeps.entity.PoseidonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders Poseidon — Sovereign of Atlantis with authentic 1:1 Minecraft pixel-art shading
 * plus an emissive glow pass illuminating his ocean-teal irises, Prismarine Trident tips,
 * and dynamic pixel water-swirl arcs underwater.
 */
public class PoseidonRenderer extends MobRenderer<PoseidonEntity, PoseidonModel> {
	private static final ResourceLocation BASE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/poseidon/poseidon.png");
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/poseidon/poseidon_emissive.png");
	private static final RenderType EMISSIVE_RENDER_TYPE = RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);

	public PoseidonRenderer(EntityRendererProvider.Context context) {
		super(context, new PoseidonModel(context.bakeLayer(PoseidonModel.LAYER_LOCATION)), 0.95f);
		this.addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return EMISSIVE_RENDER_TYPE;
			}
		});
	}

	@Override
	protected void scale(PoseidonEntity entity, PoseStack poseStack, float partialTickTime) {
		// Exact 1.5x Steve geometry (48 units = 3.0 blocks tall); 1.04x gives commanding ~3.12-block Sea-God Boss height!
		poseStack.scale(1.04f, 1.04f, 1.04f);
	}

	@Override
	public ResourceLocation getTextureLocation(PoseidonEntity entity) {
		return BASE_TEXTURE;
	}
}

