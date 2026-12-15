package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.CryptMawScytheItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link CryptMawScytheItem} featuring smooth procedural
 * pendulum sway on the hanging {@code soul_pendant} chain-and-lantern bone.
 */
public class CryptMawScytheGeoModel extends GeoModel<CryptMawScytheItem> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/item/crypt_maw_scythe.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/item/crypt_maw_scythe.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/crypt_maw_scythe_emissive.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/item/crypt_maw_scythe.animation.json");

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;

	public void setActiveDisplayContext(ItemDisplayContext ctx) {
		this.activeDisplayContext = ctx;
	}

	@Override
	public ResourceLocation getModelResource(CryptMawScytheItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(CryptMawScytheItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(CryptMawScytheItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(CryptMawScytheItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		CryptMawScytheItem animatable,
		long instanceId,
		AnimationState<CryptMawScytheItem> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);

		GeoBone pendant = this.getAnimationProcessor().getBone("soul_pendant");
		if (pendant == null) {
			return;
		}

		// Keep GUI icon clean and centered; animate organic pendulum sway in-hand & on-ground
		if (this.activeDisplayContext == ItemDisplayContext.GUI
			|| this.activeDisplayContext == ItemDisplayContext.FIXED) {
			pendant.setRotX(0.0f);
			pendant.setRotZ(0.0f);
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		float t = (mc.level != null ? (mc.level.getGameTime() % 24000L) : 0L) + animationState.getPartialTick();
		float moveBoost = 0.0f;
		Player player = mc.player;
		if (player != null) {
			double horizSpeed = Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z);
			moveBoost = Mth.clamp((float) horizSpeed * 2.8f, 0.0f, 1.0f);
		}

		// Gentle rhythmic chain swing (+ extra motion swing while sprinting/moving)
		float ampZ = (float) Math.toRadians(5.5f + 11.5f * moveBoost);
		float ampX = (float) Math.toRadians(3.0f + 7.5f * moveBoost);
		pendant.setRotZ(Mth.sin(t * 0.13f) * ampZ);
		pendant.setRotX(Mth.cos(t * 0.10f) * ampX);
	}
}

