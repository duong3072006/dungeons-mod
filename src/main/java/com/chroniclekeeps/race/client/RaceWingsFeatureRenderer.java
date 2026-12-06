package com.chroniclekeeps.race.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.race.ModAttachments;
import com.chroniclekeeps.race.PlayerRaceData;
import com.chroniclekeeps.race.RaceType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Attaches 3D articulated Angel Wings (ANGEL) or Dragon Wings (DRAGONBORN) rigidly to the player's
 * torso (`body`) on both wide & slim PlayerRenderers. Synchronizes seamlessly with standing, walking,
 * sprinting, jumping, falling/gliding, crouching, swimming, and scale modifiers while remaining 100%
 * invisible in first-person view and resetting cleanly on any race switch.
 */
public class RaceWingsFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	private static final ResourceLocation ANGEL_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/wings/angel_wings.png");
	private static final ResourceLocation ANGEL_EMISSIVE =
		ChronicleKeepsMod.id("textures/entity/wings/angel_wings_emissive.png");
	private static final ResourceLocation DRAGON_TEXTURE =
		ChronicleKeepsMod.id("textures/entity/wings/dragon_wings.png");
	private static final ResourceLocation DRAGON_EMISSIVE =
		ChronicleKeepsMod.id("textures/entity/wings/dragon_wings_emissive.png");

	private final AngelWingsModel angelModel;
	private final DragonWingsModel dragonModel;

	public RaceWingsFeatureRenderer(
		RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
		EntityModelSet modelSet
	) {
		super(parent);
		this.angelModel = new AngelWingsModel(modelSet.bakeLayer(AngelWingsModel.LAYER_LOCATION));
		this.dragonModel = new DragonWingsModel(modelSet.bakeLayer(DragonWingsModel.LAYER_LOCATION));
	}

	@Override
	public void render(
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight,
		AbstractClientPlayer player,
		float limbSwing,
		float limbSwingAmount,
		float partialTick,
		float ageInTicks,
		float netHeadYaw,
		float headPitch
	) {
		if (player == null || player.isInvisible() || player.isSpectator()) {
			return;
		}

		PlayerRaceData data = ModAttachments.getData(player);
		RaceType race = data.race();
		if (race == null || !race.hasWings()) {
			// Immediately drop any cached animation state if the player switched to a non-winged race
			RaceWingAnimState.resetPlayer(player.getUUID());
			return;
		}
		if (!data.wingsVisible()) {
			RaceWingAnimState.resetPlayer(player.getUUID());
			return;
		}

		// Hide racial wings cleanly whenever actively gliding with a vanilla Elytra to prevent z-clipping
		ItemStack chestStack = player.getItemBySlot(EquipmentSlot.CHEST);
		if (player.isFallFlying() && chestStack.is(Items.ELYTRA)) {
			return;
		}

		boolean hasChestArmor = !chestStack.isEmpty();
		RaceWingAnimState state = RaceWingAnimState.sampleAndAdvance(
			player, race, true, limbSwingAmount, ageInTicks
		);

		poseStack.pushPose();
		// Rigidly lock wing pivots to the player's torso bone (follows body yaw, crouch tilt, swim pose & race scale!)
		this.getParentModel().body.translateAndRotate(poseStack);

		if (race == RaceType.ANGEL) {
			this.angelModel.animateWings(state, hasChestArmor);
			VertexConsumer baseVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(ANGEL_TEXTURE));
			this.angelModel.renderToBuffer(poseStack, baseVc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
			VertexConsumer glowVc = bufferSource.getBuffer(RenderType.eyes(ANGEL_EMISSIVE));
			this.angelModel.renderToBuffer(poseStack, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
		} else if (race == RaceType.DRAGONBORN) {
			this.dragonModel.animateWings(state, hasChestArmor);
			VertexConsumer baseVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(DRAGON_TEXTURE));
			this.dragonModel.renderToBuffer(poseStack, baseVc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
			VertexConsumer glowVc = bufferSource.getBuffer(RenderType.eyes(DRAGON_EMISSIVE));
			this.dragonModel.renderToBuffer(poseStack, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
		}

		poseStack.popPose();
	}
}
