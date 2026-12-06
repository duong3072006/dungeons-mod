package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.MegalodonModel;
import com.chroniclekeeps.entity.MegalodonEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Renders the Atlantis Megalodon with its crisp Blockbench pixel-art texture,
 * pure-white orbiting emissive abyssal motes, and Sketchfab-faithful 180-degree belly-up death roll.
 */
public class MegalodonRenderer extends MobRenderer<MegalodonEntity, MegalodonModel> {
	private static final ResourceLocation BASE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/megalodon/megalodon.png");
	private static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/megalodon/megalodon_emissive.png");
	private static final RenderType EMISSIVE_RENDER_TYPE = RenderType.entityTranslucentEmissive(EMISSIVE_TEXTURE);

	public MegalodonRenderer(EntityRendererProvider.Context context) {
		super(context, new MegalodonModel(context.bakeLayer(MegalodonModel.LAYER_LOCATION)), 3.60f);
		this.addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return EMISSIVE_RENDER_TYPE;
			}
		});
	}

	@Override
	protected void scale(MegalodonEntity entity, PoseStack poseStack, float partialTickTime) {
		// Colossal prehistoric Megalodon (~17 blocks long nose-to-tail, ~7 blocks tall with dorsal fin, ~14 block wingspan!)
		poseStack.scale(3.15f, 3.15f, 3.15f);
	}

	@Override
	protected void setupRotations(MegalodonEntity entity, PoseStack poseStack, float bob, float yBodyRot, float partialTick, float scale) {
		if (entity.deathTime > 0) {
			// Match Maks-Art's Sketchfab death animation: roll 180 degrees completely belly-up!
			poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yBodyRot));
			float progress = ((float) entity.deathTime + partialTick - 1.0f) / 20.0f * 1.6f;
			progress = Mth.sqrt(Mth.clamp(progress, 0.0f, 1.0f));
			poseStack.translate(0.0f, 1.05f * progress, 0.0f);
			poseStack.mulPose(Axis.ZP.rotationDegrees(progress * 180.0f));
			return;
		}
		super.setupRotations(entity, poseStack, bob, yBodyRot, partialTick, scale);
	}

	@Override
	public ResourceLocation getTextureLocation(MegalodonEntity entity) {
		return BASE_TEXTURE;
	}
}

