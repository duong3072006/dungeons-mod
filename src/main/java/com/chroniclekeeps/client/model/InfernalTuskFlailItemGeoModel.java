package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.InfernalTuskFlailItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link InfernalTuskFlailItem}:
 * <ul>
 *   <li>Drives weighty procedural pendulum sway on {@code chain_mid} and {@code flail_head}
 *       while held or moving, while keeping {@code GUI} / {@code FIXED} icons crisp &amp; centered.</li>
 *   <li>Cleanly hides the in-hand chain &amp; sphere ({@code chain_root}) during the brief flight of
 *       {@code InfernalTuskFlailMeteorEntity} in F1/F5 so only the crimson handle stays gripped while
 *       the live 3D chain &amp; spinning meteor fly out seamlessly.</li>
 * </ul>
 */
public class InfernalTuskFlailItemGeoModel extends GeoModel<InfernalTuskFlailItem> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/item/infernal_tusk_flail.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/item/infernal_tusk_flail.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/infernal_tusk_flail_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/item/infernal_tusk_flail.animation.json");

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;
	private boolean activeStackLaunched = false;

	public void setActiveRenderState(ItemDisplayContext ctx, boolean launched) {
		this.activeDisplayContext = ctx;
		this.activeStackLaunched = launched;
	}

	/**
	 * Saves the current rotations of the 4 animated bones plus {@code chain_root} visibility so
	 * synchronous {@code GUI}/{@code FIXED} renders never disturb same-frame F1/F5 poses.
	 */
	public float[] captureAnimatedPose() {
		GeoBone handle = this.getAnimationProcessor().getBone("handle");
		GeoBone chainRoot = this.getAnimationProcessor().getBone("chain_root");
		GeoBone chainMid = this.getAnimationProcessor().getBone("chain_mid");
		GeoBone flailHead = this.getAnimationProcessor().getBone("flail_head");
		GeoBone[] bones = new GeoBone[]{handle, chainRoot, chainMid, flailHead};
		float[] state = new float[13];
		for (int i = 0; i < bones.length; i++) {
			GeoBone b = bones[i];
			if (b != null) {
				state[i * 3] = b.getRotX();
				state[i * 3 + 1] = b.getRotY();
				state[i * 3 + 2] = b.getRotZ();
			}
		}
		state[12] = (chainRoot != null && chainRoot.isHidden()) ? 1.0f : 0.0f;
		return state;
	}

	public void restoreAnimatedPose(float[] state) {
		if (state == null || state.length < 13) {
			return;
		}
		GeoBone handle = this.getAnimationProcessor().getBone("handle");
		GeoBone chainRoot = this.getAnimationProcessor().getBone("chain_root");
		GeoBone chainMid = this.getAnimationProcessor().getBone("chain_mid");
		GeoBone flailHead = this.getAnimationProcessor().getBone("flail_head");
		GeoBone[] bones = new GeoBone[]{handle, chainRoot, chainMid, flailHead};
		for (int i = 0; i < bones.length; i++) {
			GeoBone b = bones[i];
			if (b != null) {
				b.setRotX(state[i * 3]);
				b.setRotY(state[i * 3 + 1]);
				b.setRotZ(state[i * 3 + 2]);
			}
		}
		if (chainRoot != null) {
			chainRoot.setHidden(state[12] > 0.5f);
		}
	}

	private void applyStaticIconPose() {
		GeoBone handle = this.getAnimationProcessor().getBone("handle");
		GeoBone chainRoot = this.getAnimationProcessor().getBone("chain_root");
		GeoBone chainMid = this.getAnimationProcessor().getBone("chain_mid");
		GeoBone flailHead = this.getAnimationProcessor().getBone("flail_head");
		if (chainRoot != null) {
			chainRoot.setHidden(false);
		}
		for (GeoBone bone : new GeoBone[]{handle, chainRoot, chainMid, flailHead}) {
			if (bone != null) {
				bone.setRotX(0.0f);
				bone.setRotY(0.0f);
				bone.setRotZ(0.0f);
			}
		}
	}

	@Override
	public void handleAnimations(
		InfernalTuskFlailItem animatable,
		long instanceId,
		AnimationState<InfernalTuskFlailItem> animationState,
		float partialTick
	) {
		// Bypass GeckoLib's same-frame isReRender cache for GUI/FIXED so hotbar icons NEVER inherit
		// active F1/F5 attack_swing rotations or hidden chain_root states.
		if (this.activeDisplayContext == ItemDisplayContext.GUI
			|| this.activeDisplayContext == ItemDisplayContext.FIXED) {
			this.applyStaticIconPose();
			return;
		}
		super.handleAnimations(animatable, instanceId, animationState, partialTick);
	}

	@Override
	public ResourceLocation getModelResource(InfernalTuskFlailItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(InfernalTuskFlailItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(InfernalTuskFlailItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(InfernalTuskFlailItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void setCustomAnimations(
		InfernalTuskFlailItem animatable,
		long instanceId,
		AnimationState<InfernalTuskFlailItem> animationState
	) {
		super.setCustomAnimations(animatable, instanceId, animationState);

		boolean inHand = this.activeDisplayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
			|| this.activeDisplayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
			|| this.activeDisplayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
			|| this.activeDisplayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;

		GeoBone handle = this.getAnimationProcessor().getBone("handle");
		GeoBone chainRoot = this.getAnimationProcessor().getBone("chain_root");
		GeoBone chainMid = this.getAnimationProcessor().getBone("chain_mid");
		GeoBone flailHead = this.getAnimationProcessor().getBone("flail_head");

		if (chainRoot != null) {
			chainRoot.setHidden(inHand && this.activeStackLaunched);
		}

		// Keep GUI & Item Frame icons crisp, centered, and unaffected by swing animations
		if (this.activeDisplayContext == ItemDisplayContext.GUI
			|| this.activeDisplayContext == ItemDisplayContext.FIXED) {
			for (GeoBone bone : new GeoBone[]{handle, chainRoot, chainMid, flailHead}) {
				if (bone != null) {
					bone.setRotX(0.0f);
					bone.setRotY(0.0f);
					bone.setRotZ(0.0f);
				}
			}
			return;
		}

		// Do not fight active attack_swing or throw_cast keyframes with procedural sway
		AnimatableManager<?> manager = animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
		AnimationController<?> actionCtrl = manager != null ? manager.getAnimationControllers().get("action") : null;
		if (actionCtrl != null && actionCtrl.isPlayingTriggeredAnimation()) {
			return;
		}

		if (chainMid == null && flailHead == null) {
			return;
		}

		// Add subtle extra pendulum inertia strictly while running/moving (base idle sway runs via GeckoLib idle clip)
		Minecraft mc = Minecraft.getInstance();
		float t = (mc.level != null ? (mc.level.getGameTime() % 24000L) : 0L) + animationState.getPartialTick();
		float moveBoost = 0.0f;
		Player player = mc.player;
		if (player != null) {
			double horizSpeed = Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z);
			moveBoost = Mth.clamp((float) horizSpeed * 3.0f, 0.0f, 1.0f);
		}
		if (moveBoost <= 0.02f) {
			return;
		}

		float midAmpZ = (float) Math.toRadians(6.5f * moveBoost);
		float midAmpX = (float) Math.toRadians(5.0f * moveBoost);
		float headAmpZ = (float) Math.toRadians(9.5f * moveBoost);
		float headAmpX = (float) Math.toRadians(7.0f * moveBoost);

		if (chainMid != null) {
			chainMid.setRotZ(chainMid.getRotZ() + Mth.sin(t * 0.14f) * midAmpZ);
			chainMid.setRotX(chainMid.getRotX() + Mth.cos(t * 0.12f) * midAmpX);
		}
		if (flailHead != null) {
			flailHead.setRotZ(flailHead.getRotZ() + Mth.sin(t * 0.14f - 0.55f) * headAmpZ);
			flailHead.setRotX(flailHead.getRotX() + Mth.cos(t * 0.12f - 0.55f) * headAmpX);
		}
	}
}

