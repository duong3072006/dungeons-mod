package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.KusarigamaDualWieldClient;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for
 * {@link WarpedVoidMantisKusarigamaItem}:
 * <ul>
 *   <li>Keeps {@code GUI} / {@code FIXED} icons 100% static and isolated from live F1/F5 poses.</li>
 *   <li>Snapshots raw post-clip bone rotations per animation frame so Dual-Wield Main Hand + Offhand renders
 *       of the same {@code ItemStack} evaluate cleanly without stacking transforms:
 *       the actively swinging hand gets the full {@code attack_swing} + chain whip inertia, while the resting
 *       opposite hand stays smoothly in natural pendulum {@code idle} sway!</li>
 *   <li>Applies gravity-true outward-cleared chain drape in F5 for both Right and Left hands so neither chain
 *       ever clips into the player's torso, legs, or cape.</li>
 * </ul>
 */
public class WarpedVoidMantisKusarigamaItemGeoModel extends GeoModel<WarpedVoidMantisKusarigamaItem> {
	public static final ResourceLocation MODEL_LOCATION = ChronicleKeepsMod
			.id("geo/item/warped_void_mantis_kusarigama.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION = ChronicleKeepsMod
			.id("textures/item/warped_void_mantis_kusarigama.png");
	public static final ResourceLocation EMISSIVE_TEXTURE = ChronicleKeepsMod
			.id("textures/item/warped_void_mantis_kusarigama_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION = ChronicleKeepsMod
			.id("animations/item/warped_void_mantis_kusarigama.animation.json");

	private static final String[] ANIMATED_BONES = {
			"handle", "sickle_head", "pommel_ring", "chain_1", "chain_2", "chain_3", "flail_weight"
	};

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;
	private boolean activeStackLaunched = false;
	private double lastClipEvalTick = -1.0;
	private long lastClipEvalId = Long.MIN_VALUE;
	private float[] cachedClipPose = null;

	public void setActiveRenderState(ItemDisplayContext ctx, boolean launched) {
		this.activeDisplayContext = ctx;
		this.activeStackLaunched = launched;
	}

	public float[] captureAnimatedPose() {
		float[] state = new float[ANIMATED_BONES.length * 3 + 1];
		for (int i = 0; i < ANIMATED_BONES.length; i++) {
			GeoBone b = this.getAnimationProcessor().getBone(ANIMATED_BONES[i]);
			if (b != null) {
				state[i * 3] = b.getRotX();
				state[i * 3 + 1] = b.getRotY();
				state[i * 3 + 2] = b.getRotZ();
			}
		}
		GeoBone c1 = this.getAnimationProcessor().getBone("chain_1");
		state[ANIMATED_BONES.length * 3] = (c1 != null && c1.isHidden()) ? 1.0f : 0.0f;
		return state;
	}

	public void restoreAnimatedPose(float[] state) {
		if (state == null || state.length < ANIMATED_BONES.length * 3 + 1) {
			return;
		}
		for (int i = 0; i < ANIMATED_BONES.length; i++) {
			GeoBone b = this.getAnimationProcessor().getBone(ANIMATED_BONES[i]);
			if (b != null) {
				b.setRotX(state[i * 3]);
				b.setRotY(state[i * 3 + 1]);
				b.setRotZ(state[i * 3 + 2]);
			}
		}
		GeoBone c1 = this.getAnimationProcessor().getBone("chain_1");
		if (c1 != null) {
			c1.setHidden(state[ANIMATED_BONES.length * 3] > 0.5f);
		}
	}

	private void applyStaticIconPose() {
		for (String name : ANIMATED_BONES) {
			GeoBone b = this.getAnimationProcessor().getBone(name);
			if (b != null) {
				b.setRotX(0.0f);
				b.setRotY(0.0f);
				b.setRotZ(0.0f);
				if ("chain_1".equals(name)) {
					b.setHidden(false);
				}
			}
		}
	}

	@Override
	public void handleAnimations(
			WarpedVoidMantisKusarigamaItem animatable,
			long instanceId,
			AnimationState<WarpedVoidMantisKusarigamaItem> animationState,
			float partialTick) {
		if (this.activeDisplayContext == ItemDisplayContext.GUI
				|| this.activeDisplayContext == ItemDisplayContext.FIXED) {
			this.applyStaticIconPose();
			return;
		}

		double evalTick = animationState.animationTick;
		boolean sameFrameSameInstance = (this.cachedClipPose != null)
				&& (instanceId == this.lastClipEvalId)
				&& (Math.abs(evalTick - this.lastClipEvalTick) < 1.0E-4);

		if (!sameFrameSameInstance) {
			super.handleAnimations(animatable, instanceId, animationState, partialTick);
			this.cachedClipPose = this.captureAnimatedPose();
			this.lastClipEvalTick = evalTick;
			this.lastClipEvalId = instanceId;
		} else {
			this.restoreAnimatedPose(this.cachedClipPose);
		}

		this.applyPerHandProceduralPose(animatable, instanceId, animationState);
	}

	private void applyPerHandProceduralPose(
			WarpedVoidMantisKusarigamaItem animatable,
			long instanceId,
			AnimationState<WarpedVoidMantisKusarigamaItem> animationState) {
		boolean isThirdRight = this.activeDisplayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
		boolean isThirdLeft = this.activeDisplayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
		boolean isFirstRight = this.activeDisplayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
		boolean isFirstLeft = this.activeDisplayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
		boolean inHand = isThirdRight || isThirdLeft || isFirstRight || isFirstLeft;

		GeoBone handle = this.getAnimationProcessor().getBone("handle");
		GeoBone c1     = this.getAnimationProcessor().getBone("chain_1");
		GeoBone c2     = this.getAnimationProcessor().getBone("chain_2");
		GeoBone c3     = this.getAnimationProcessor().getBone("chain_3");
		GeoBone weight = this.getAnimationProcessor().getBone("flail_weight");

		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;

		boolean isRightSideRender = isThirdRight || isFirstRight;
		boolean mainIsRight = (player == null) || (player.getMainArm() == HumanoidArm.RIGHT);
		boolean isMainHandRender = (isRightSideRender == mainIsRight);

		// Hide hanging chain + flail_weight ONLY on the Main Hand that actually
		// launched the 3D chain weight!
		boolean hideChain = inHand && this.activeStackLaunched && isMainHandRender;
		if (c1 != null) {
			c1.setHidden(hideChain);
		}
		if (!inHand) {
			return;
		}

		float partialTick = animationState.getPartialTick();
		float worldTime = (mc.level != null ? (mc.level.getGameTime() % 24000L) : 0L) + partialTick;

		AnimatableManager<?> manager = animatable.getAnimatableInstanceCache().getManagerForId(instanceId);
		AnimationController<?> actionCtrl = manager != null
			? manager.getAnimationControllers().get(WarpedVoidMantisKusarigamaItem.CTRL_ACTION)
			: null;
		boolean actionPlaying = (actionCtrl != null && actionCtrl.isPlayingTriggeredAnimation());

		boolean dualActive = (player != null) && KusarigamaDualWieldClient.isDualWielding(player);
		boolean leftSwingActive = (player != null) && KusarigamaDualWieldClient.isSwingLeftActive(player);
		boolean thisHandSwinging = leftSwingActive ? !isMainHandRender : isMainHandRender;

		// In Dual-Wield mode, when an action clip (attack_swing or chain_throw) is playing on the shared
		// ItemStack instance, isolate the RESTING opposite hand cleanly back into natural pendulum idle sway
		// so ONLY the swinging/throwing hand whips while the other kusarigama breathes smoothly in idle!
		if (dualActive && !thisHandSwinging && (actionPlaying || (player != null && player.getAttackAnim(partialTick) > 0.01f))) {
			if (handle != null) {
				handle.setRotX(0.0f);
				handle.setRotY(0.0f);
				handle.setRotZ(0.0f);
			}
			float phase = worldTime * (Mth.TWO_PI / 48.0f) + (isRightSideRender ? 0.0f : 1.45f); // 2.4s smooth sine cycle
			if (c1 != null) {
				c1.setRotX(Mth.sin(phase) * 0.038f);
				c1.setRotY(0.0f);
				c1.setRotZ(-0.12f + Mth.sin(phase) * 0.085f);
			}
			if (c2 != null) {
				c2.setRotX(Mth.sin(phase - 0.55f) * 0.048f);
				c2.setRotY(0.0f);
				c2.setRotZ(-0.06f + Mth.sin(phase - 0.55f) * 0.11f);
			}
			if (c3 != null) {
				c3.setRotX(Mth.sin(phase - 1.10f) * 0.056f);
				c3.setRotY(0.0f);
				c3.setRotZ(-0.02f + Mth.sin(phase - 1.10f) * 0.13f);
			}
			if (weight != null) {
				weight.setRotX(Mth.sin(phase - 1.50f) * 0.06f);
				weight.setRotY((worldTime * 0.13f) % Mth.TWO_PI);
				weight.setRotZ(Mth.sin(phase - 1.50f) * 0.14f);
			}
		}

		if (hideChain) {
			return;
		}

		// Gravity-true outward-cleared chain drape in Third-Person (F5):
		// Tilts gently outward away from player hip/torso + downward-forward so chain
		// NEVER clips into cape/legs!
		if (isThirdRight || isThirdLeft) {
			float outwardRad = isThirdRight ? 0.22f : -0.22f; // ~12.5° outward away from torso
			float forwardGravityRad = 0.14f; // ~8° gravity compensation
			if (c1 != null) {
				c1.setRotX(c1.getRotX() + outwardRad);
				c1.setRotZ(c1.getRotZ() + forwardGravityRad);
			}
			if (c2 != null) {
				c2.setRotX(c2.getRotX() - outwardRad * 0.45f);
				c2.setRotZ(c2.getRotZ() + forwardGravityRad * 0.40f);
			}
			if (c3 != null) {
				c3.setRotX(c3.getRotX() - outwardRad * 0.35f);
			}
		}

		if (player == null) {
			return;
		}

		float swingProg = player.getAttackAnim(partialTick);
		if (swingProg > 0.01f && swingProg < 0.99f && thisHandSwinging) {
			float whipWave = Mth.sin(swingProg * Mth.TWO_PI) * 0.24f;
			float sideWhip = Mth.sin(swingProg * Mth.PI) * (isRightSideRender ? 0.16f : -0.16f);
			if (c1 != null) {
				c1.setRotX(c1.getRotX() - whipWave * 0.65f);
				c1.setRotZ(c1.getRotZ() + sideWhip * 0.60f);
			}
			if (c2 != null) {
				c2.setRotX(c2.getRotX() - whipWave * 0.95f);
				c2.setRotZ(c2.getRotZ() + sideWhip * 0.85f);
			}
			if (c3 != null) {
				c3.setRotX(c3.getRotX() - whipWave * 1.15f);
				c3.setRotZ(c3.getRotZ() + sideWhip * 1.05f);
			}
			if (weight != null) {
				weight.setRotX(weight.getRotX() - whipWave * 1.25f);
				weight.setRotY(weight.getRotY() + swingProg * 1.4f);
			}
			return;
		}

		if (actionPlaying && thisHandSwinging) {
			return;
		}

		// Subtle delayed-phase trailing pendulum sway while sprinting / strafing (stays
		// outward & clear!)
		double horizSpeed = Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z);
		float moveBoost = Mth.clamp((float) horizSpeed * 3.0f, 0.0f, 1.0f);
		if (moveBoost > 0.03f) {
			float phaseOffset = isRightSideRender ? 0.0f : 1.35f;
			float t = worldTime * 0.24f + phaseOffset;
			float sideSwaySign = isRightSideRender ? 1.0f : -1.0f;
			if (c1 != null) {
				c1.setRotX(c1.getRotX() + sideSwaySign * moveBoost * 0.12f);
				c1.setRotZ(c1.getRotZ() + Mth.sin(t) * moveBoost * 0.10f);
			}
			if (c2 != null) {
				c2.setRotZ(c2.getRotZ() + Mth.sin(t - 0.55f) * moveBoost * 0.14f);
			}
			if (c3 != null) {
				c3.setRotZ(c3.getRotZ() + Mth.sin(t - 1.10f) * moveBoost * 0.17f);
			}
			if (weight != null) {
				weight.setRotZ(weight.getRotZ() + Mth.sin(t - 1.55f) * moveBoost * 0.20f);
			}
		}
	}

	@Override
	public ResourceLocation getModelResource(WarpedVoidMantisKusarigamaItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(WarpedVoidMantisKusarigamaItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(WarpedVoidMantisKusarigamaItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(WarpedVoidMantisKusarigamaItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}
