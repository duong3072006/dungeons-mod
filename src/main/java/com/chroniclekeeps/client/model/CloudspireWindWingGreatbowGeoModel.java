package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.CloudspireWindWingGreatbowItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link CloudspireWindWingGreatbowItem} with mathematically exact
 * 3D V-pull bowstring convergence (rigidly anchored to both wingtips at {@code [5.15, 34.25, 0]} and
 * {@code [5.15, 1.75, 0]}), collision-free side-shelf {@code nocked_arrow} pullback synchronized to the exact
 * bowstring V-vertex, and glowing wind-crystal charge surge.
 */
public class CloudspireWindWingGreatbowGeoModel extends GeoModel<CloudspireWindWingGreatbowItem> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/item/cloudspire_wind_wing_greatbow.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/item/cloudspire_wind_wing_greatbow.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/cloudspire_wind_wing_greatbow_emissive.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/item/cloudspire_wind_wing_greatbow.animation.json");

	// Exact bone pivots from cloudspire_wind_wing_greatbow.geo.json (GL space: x_gl = -x_geo)
	private static final float UPPER_LIMB_PIV_Y   = 21.4669f;
	private static final float LOWER_LIMB_PIV_Y   = 15.3731f;
	private static final float STRING_TIP_X_GL    = -3.7723f; // geo X = +3.7723
	private static final float UPPER_TIP_Y        = 34.6700f;
	private static final float LOWER_TIP_Y        =  2.1700f;
	private static final float NOCK_Y             = 21.1700f;
	private static final float UPPER_STRING_LEN_U = 13.5000f; // 34.67 - 21.17
	private static final float LOWER_STRING_LEN_U = 19.0000f; // 21.17 -  2.17

	private static final float MAX_LIMB_FLEX_DEG  =  9.50f;
	private static final float MAX_PULL_BACK_U    =  7.50f;
	private static final float ARROW_SHELF_Z_U    =  1.28f;
	private static final float VISUAL_DRAW_TICKS  = 18.0f;
	private static final long  RELEASE_SNAP_MS    = 200L;

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;
	private boolean wasDrawingLastFrame = false;
	private long releaseSnapStartMs = 0L;

	public void setActiveDisplayContext(ItemDisplayContext ctx) {
		this.activeDisplayContext = ctx;
	}

	@Override
	public ResourceLocation getModelResource(CloudspireWindWingGreatbowItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(CloudspireWindWingGreatbowItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(CloudspireWindWingGreatbowItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(CloudspireWindWingGreatbowItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void handleAnimations(
		CloudspireWindWingGreatbowItem animatable,
		long instanceId,
		AnimationState<CloudspireWindWingGreatbowItem> animationState,
		float partialTick
	) {
		super.handleAnimations(animatable, instanceId, animationState, partialTick);
		// ALWAYS re-apply live per-perspective bowstring V-pull, limb flex & arrow nock!
		// Prevents GeoModel's (isReRender && instanceId == lastRenderedInstance) early-return from
		// leaking hotbar GUI bone state into FIRST_PERSON_* / THIRD_PERSON_* on the same frame!
		this.applyLiveBowPose(partialTick);
	}

	private void applyLiveBowPose(float partialTick) {
		GeoBone upperString = this.getAnimationProcessor().getBone("bowstring_upper");
		GeoBone lowerString = this.getAnimationProcessor().getBone("bowstring_lower");
		GeoBone nockedArrow = this.getAnimationProcessor().getBone("nocked_arrow");
		GeoBone upperLimb   = this.getAnimationProcessor().getBone("upper_limb");
		GeoBone lowerLimb   = this.getAnimationProcessor().getBone("lower_limb");
		GeoBone windCrystal = this.getAnimationProcessor().getBone("wind_crystal");

		boolean handCtx  = isHandContext(this.activeDisplayContext);
		boolean leftHand = isLeftHandContext(this.activeDisplayContext);
		boolean drawing  = handCtx && isActivelyDrawingContext(this.activeDisplayContext);

		long nowMs = System.currentTimeMillis();
		if (handCtx) {
			if (this.wasDrawingLastFrame && !drawing) {
				this.releaseSnapStartMs = nowMs;
			}
			this.wasDrawingLastFrame = drawing;
		}

		float limbFlexRad = 0.0f;
		float pullDist    = 0.0f;
		float zNock       = 0.0f;

		if (drawing) {
			float rawPull = computeClientDrawProgress(partialTick);
			float eased   = 1.0f - (1.0f - rawPull) * (1.0f - rawPull);
			limbFlexRad   = (float) Math.toRadians(MAX_LIMB_FLEX_DEG * eased);
			pullDist      = MAX_PULL_BACK_U * eased;
			// Place arrow & V-vertex on inner camera-facing side (-Z in right hand, +Z in left hand)
			zNock         = leftHand ? ARROW_SHELF_Z_U : -ARROW_SHELF_Z_U;

			if (windCrystal != null) {
				float pulse = (rawPull >= 0.99f)
					? (1.22f + 0.08f * Mth.sin((Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getGameTime() : 0) * 0.45f))
					: Mth.lerp(eased, 1.0f, 1.20f);
				windCrystal.setScaleX(pulse);
				windCrystal.setScaleY(pulse);
				windCrystal.setScaleZ(pulse);
			}
		} else if (handCtx) {
			long snapElapsed = nowMs - this.releaseSnapStartMs;
			if (snapElapsed >= 0L && snapElapsed < RELEASE_SNAP_MS) {
				float t = snapElapsed / (float) RELEASE_SNAP_MS;
				float damp = (float) Math.exp(-t * 4.5f);
				float osc = (float) Math.cos(t * Math.PI * 2.5f);
				limbFlexRad = (float) Math.toRadians(6.5f * damp * osc);
				pullDist    = Math.max(-1.0f, 2.4f * damp * osc);
			}
		}

		// 1. Apply smooth backward limb flex (+alpha bends upper wing backward, -alpha bends lower wing backward)
		if (upperLimb != null) {
			upperLimb.setRotX(0.0f);
			upperLimb.setRotY(0.0f);
			upperLimb.setRotZ(limbFlexRad);
		}
		if (lowerLimb != null) {
			lowerLimb.setRotX(0.0f);
			lowerLimb.setRotY(0.0f);
			lowerLimb.setRotZ(-limbFlexRad);
		}

		// 2. Show & pull nocked_arrow back along +X_geo (-X_gl) when actively drawing; hide otherwise
		if (nockedArrow != null) {
			nockedArrow.setHidden(!drawing);
			if (drawing) {
				nockedArrow.setPosX(pullDist);
				nockedArrow.setPosY(0.0f);
				// Bind pose sits at Z = -1.28; shift +2.56 for left hand so it sits cleanly at Z = +1.28!
				nockedArrow.setPosZ(leftHand ? (2.0f * ARROW_SHELF_Z_U) : 0.0f);
				nockedArrow.setScaleX(1.0f);
				nockedArrow.setScaleY(1.0f);
				nockedArrow.setScaleZ(1.0f);
			} else {
				nockedArrow.setPosX(0.0f);
				nockedArrow.setPosY(0.0f);
				nockedArrow.setPosZ(0.0f);
				nockedArrow.setScaleX(0.0f);
				nockedArrow.setScaleY(0.0f);
				nockedArrow.setScaleZ(0.0f);
			}
		}

		// 3. Exact 3D V-string solver tracking the moving golden wingtips (bowstring_upper/lower are children of root)
		double cosA = Math.cos(limbFlexRad);
		double sinA = Math.sin(limbFlexRad);
		double nockX = STRING_TIP_X_GL - pullDist;
		double nockY = NOCK_Y;
		double nockZ = zNock;

		if (upperString != null) {
			double dux = STRING_TIP_X_GL;
			double duy = UPPER_TIP_Y - UPPER_LIMB_PIV_Y;
			double tipX = dux * cosA - duy * sinA;
			double tipY = UPPER_LIMB_PIV_Y + (dux * sinA + duy * cosA);
			double dTipXGl = tipX - STRING_TIP_X_GL;
			double dTipYGl = tipY - UPPER_TIP_Y;

			double vx = nockX - tipX;
			double vy = nockY - tipY;
			double vz = nockZ;
			double lenU = Math.max(0.1, Math.sqrt(vx * vx + vy * vy + vz * vz));
			float rxU = (float) Math.asin(Mth.clamp(-vz / lenU, -1.0, 1.0));
			float rzU = (float) Math.atan2(vx, -vy);

			// GeckoLib translateMatrixToBone uses (-posX/16, +posY/16, +posZ/16)
			upperString.setPosX((float) (-dTipXGl));
			upperString.setPosY((float) dTipYGl);
			upperString.setPosZ(0.0f);
			upperString.setRotX(rxU);
			upperString.setRotY(0.0f);
			upperString.setRotZ(rzU);
			upperString.setScaleY((float) (lenU / UPPER_STRING_LEN_U));
		}

		if (lowerString != null) {
			double dlx = STRING_TIP_X_GL;
			double dly = LOWER_TIP_Y - LOWER_LIMB_PIV_Y;
			double tipX = dlx * cosA + dly * sinA;
			double tipY = LOWER_LIMB_PIV_Y + (-dlx * sinA + dly * cosA);
			double dTipXGl = tipX - STRING_TIP_X_GL;
			double dTipYGl = tipY - LOWER_TIP_Y;

			double vx = nockX - tipX;
			double vy = nockY - tipY;
			double vz = nockZ;
			double lenL = Math.max(0.1, Math.sqrt(vx * vx + vy * vy + vz * vz));
			float rxL = (float) Math.asin(Mth.clamp(vz / lenL, -1.0, 1.0));
			float rzL = (float) Math.atan2(-vx, vy);

			lowerString.setPosX((float) (-dTipXGl));
			lowerString.setPosY((float) dTipYGl);
			lowerString.setPosZ(0.0f);
			lowerString.setRotX(rxL);
			lowerString.setRotY(0.0f);
			lowerString.setRotZ(rzL);
			lowerString.setScaleY((float) (lenL / LOWER_STRING_LEN_U));
		}
	}

	/**
	 * Returns true ONLY when the local player is actively drawing this greatbow in the exact arm
	 * matching {@code ctx} (never affects GUI, ground, fixed frames, or an idle offhand bow).
	 */
	public static boolean isActivelyDrawingContext(ItemDisplayContext ctx) {
		if (!isHandContext(ctx)) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;
		if (player == null || !player.isUsingItem()) {
			return false;
		}
		if (!(player.getUseItem().getItem() instanceof CloudspireWindWingGreatbowItem)) {
			return false;
		}
		HumanoidArm mainArm = player.getMainArm();
		HumanoidArm useArm = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
			? mainArm
			: mainArm.getOpposite();
		boolean ctxLeft = isLeftHandContext(ctx);
		return (useArm == HumanoidArm.LEFT) == ctxLeft;
	}

	public static float computeClientDrawProgress(float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;
		if (player == null || !player.isUsingItem()) {
			return 0.0f;
		}
		if (!(player.getUseItem().getItem() instanceof CloudspireWindWingGreatbowItem)) {
			return 0.0f;
		}
		int maxDuration = player.getUseItem().getUseDuration(player);
		float smoothTicks = Math.max(0.0f, (float) maxDuration - ((float) player.getUseItemRemainingTicks() - partialTick + 1.0f));
		return Mth.clamp(smoothTicks / VISUAL_DRAW_TICKS, 0.0f, 1.0f);
	}

	private static boolean isHandContext(ItemDisplayContext ctx) {
		return ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
			|| ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
			|| ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
			|| ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
	}

	private static boolean isLeftHandContext(ItemDisplayContext ctx) {
		return ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
			|| ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
	}
}

