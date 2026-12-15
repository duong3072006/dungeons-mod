package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.VoidLeviathanRayBowItem;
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
 * Client-only GeckoLib 4 {@link GeoModel} for {@link VoidLeviathanRayBowItem} ({@code void_leviathan_ray_bow}).
 *
 * <ul>
 *   <li>Real-time draw flex ({@code pullProgress 0.0f -> 1.0f} over {@code 18} ticks): smoothly bends
 *       {@code upper_limb} and {@code lower_limb} up to {@code ±14°}, pulls {@code arrow_nock} back smoothly
 *       alongside the grip, and solves exact 3D local-frame trigonometry for child bones {@code string_top}
 *       and {@code string_bottom} so both string halves remain 100% welded to the bending wingtips AND
 *       converge cleanly at the exact arrow nock!</li>
 *   <li>Triggers a crisp {@code 0.22s} damped spring {@code release_snap} recoil on limbs &amp; string the
 *       instant the player releases the bowstring.</li>
 *   <li>Displays {@code arrow_nock} during active drawing and in {@code GUI}/{@code FIXED}/{@code GROUND}
 *       showcase contexts (with taut V-string presentation), and cleanly hides {@code arrow_nock} when held
 *       idle in hand for a sleek silhouette.</li>
 * </ul>
 */
public class VoidLeviathanRayBowGeoModel extends GeoModel<VoidLeviathanRayBowItem> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/item/void_leviathan_ray_bow.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/item/void_leviathan_ray_bow.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/void_leviathan_ray_bow_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/item/void_leviathan_ray_bow.animation.json");

	// Exact geometry constants from void_leviathan_ray_bow.geo.json (GL space: x_gl = -x_geo)
	public static final float GRIP_Y_UNITS           = 18.0f;
	private static final float LIMB_PIV_X_GL         =  1.00f;  // geo X = -1.00
	private static final float UPPER_LIMB_PIV_Y      = 20.60f;
	private static final float LOWER_LIMB_PIV_Y      = 15.40f;
	private static final float STRING_TIP_X_GL       = -6.80f;  // geo X = +6.80
	private static final float UPPER_TIP_Y           = 33.60f;
	private static final float LOWER_TIP_Y           =  2.40f;
	private static final float REST_STRING_LEN_U     = 15.60f;

	private static final float MAX_LIMB_FLEX_DEG     = 10.5f;
	private static final float MAX_PULL_BACK_U       =  6.80f;
	private static final float ARROW_SHELF_Z_U       =  0.76f;
	private static final float VISUAL_DRAW_TICKS     = (float) VoidLeviathanRayBowItem.FULL_DRAW_TICKS; // 18.0t = 0.9s
	private static final long  RELEASE_SNAP_MS       = 220L;

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;
	private boolean wasDrawingLastFrame = false;
	private long releaseSnapStartMs = 0L;

	public void setActiveDisplayContext(ItemDisplayContext ctx) {
		this.activeDisplayContext = ctx;
	}

	@Override
	public ResourceLocation getModelResource(VoidLeviathanRayBowItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(VoidLeviathanRayBowItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(VoidLeviathanRayBowItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(VoidLeviathanRayBowItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	public void handleAnimations(
		VoidLeviathanRayBowItem animatable,
		long instanceId,
		AnimationState<VoidLeviathanRayBowItem> animationState,
		float partialTick
	) {
		super.handleAnimations(animatable, instanceId, animationState, partialTick);
		// ALWAYS re-apply live per-perspective bowstring V-pull, limb flex & arrow nock!
		// Prevents GeoModel's (isReRender && instanceId == lastRenderedInstance) early-return from
		// leaking hotbar GUI bone state into FIRST_PERSON_* / THIRD_PERSON_* on the same frame!
		this.applyLiveBowPose(partialTick);
	}

	private void applyLiveBowPose(float partialTick) {
		GeoBone crestCore    = this.getAnimationProcessor().getBone("crest_core");
		GeoBone upperLimb    = this.getAnimationProcessor().getBone("upper_limb");
		GeoBone lowerLimb    = this.getAnimationProcessor().getBone("lower_limb");
		GeoBone stringTop    = this.getAnimationProcessor().getBone("string_top");
		GeoBone stringBottom = this.getAnimationProcessor().getBone("string_bottom");
		GeoBone arrowNock    = this.getAnimationProcessor().getBone("arrow_nock");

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

		float limbFlexRad;
		float pullBackU;
		float zNock;
		boolean showArrow;
		float coreScale = 1.0f;
		float coreSpinRad = 0.0f;

		double timeSec = (nowMs % 100000L) / 1000.0;
		float idleBreath = (float) Math.sin(timeSec * (2.0 * Math.PI / 2.6));

		if (!handCtx) {
			// GUI / Fixed / Ground showcase: sleek taut V-string & visible Void-Lance arrow (1:1 reference!)
			showArrow   = true;
			limbFlexRad = (float) Math.toRadians(3.2f);
			pullBackU   = 2.10f;
			zNock       = 0.0f;
			coreScale   = 1.03f;
		} else if (drawing) {
			// Active real-time draw across F1 & F5 synced directly to smooth sub-tick pullProgress (0.0 -> 1.0)
			float rawPull = computeClientDrawProgress(partialTick);
			float eased   = 1.0f - (1.0f - rawPull) * (1.0f - rawPull);
			showArrow     = true;
			limbFlexRad   = (float) Math.toRadians(MAX_LIMB_FLEX_DEG * eased);
			pullBackU     = MAX_PULL_BACK_U * eased;
			zNock         = leftHand ? ARROW_SHELF_Z_U : -ARROW_SHELF_Z_U;
			coreScale     = (rawPull >= 0.99f)
				? (1.16f + 0.06f * (float) Math.sin(timeSec * 16.0))
				: Mth.lerp(eased, 1.0f, 1.15f);
			coreSpinRad   = (float) Math.toRadians(eased * 18.0f);
		} else {
			// Idle held in hand: hide arrow cleanly, gentle ±1.5° wing breathing + 0.22s damped release snap!
			showArrow = false;
			zNock     = 0.0f;
			long snapElapsed = nowMs - this.releaseSnapStartMs;
			if (snapElapsed >= 0L && snapElapsed < RELEASE_SNAP_MS) {
				float t = snapElapsed / (float) RELEASE_SNAP_MS; // 0..1
				float damp = (float) Math.exp(-t * 4.2f);
				float osc = (float) Math.cos(t * Math.PI * 2.5f);
				limbFlexRad = (float) Math.toRadians(8.0f * damp * osc);
				pullBackU   = Math.max(-1.2f, 2.8f * damp * osc);
			} else {
				limbFlexRad = (float) Math.toRadians(1.5f * idleBreath);
				pullBackU   = 0.0f;
			}
			coreScale   = 1.0f + 0.05f * idleBreath;
			coreSpinRad = (float) Math.toRadians(10.0f * idleBreath);
		}

		// 1. Apply exact symmetric limb flex (+alpha upper bends backward, -alpha lower bends backward)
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

		// 2. Pulse & shimmer Void Star-Core crest
		if (crestCore != null) {
			crestCore.setRotZ(coreSpinRad);
			crestCore.setScaleX(coreScale);
			crestCore.setScaleY(coreScale);
			crestCore.setScaleZ(coreScale);
		}

		// 3. Synchronize arrow_nock visibility & exact pullback position
		if (arrowNock != null) {
			arrowNock.setHidden(!showArrow);
			if (showArrow) {
				arrowNock.setPosX(pullBackU); // +posX moves along +X_geo (-X_gl) = backward toward archer!
				arrowNock.setPosY(0.0f);
				arrowNock.setPosZ(zNock);
				arrowNock.setScaleX(1.0f);
				arrowNock.setScaleY(1.0f);
				arrowNock.setScaleZ(1.0f);
			} else {
				arrowNock.setPosX(0.0f);
				arrowNock.setPosY(0.0f);
				arrowNock.setPosZ(0.0f);
			}
		}

		// 4. Exact 3D local-frame string solver: keeps string_top & string_bottom 100% locked to moving wingtips
		//    and converging dead-on to the exact arrow nock vertex N = (STRING_TIP_X_GL - pullBackU, GRIP_Y_UNITS, zNock)!
		double nockX = STRING_TIP_X_GL - pullBackU;
		double nockY = GRIP_Y_UNITS;
		double nockZ = zNock;

		double cosA = Math.cos(limbFlexRad);
		double sinA = Math.sin(limbFlexRad);

		if (stringTop != null) {
			double dux = STRING_TIP_X_GL - LIMB_PIV_X_GL;
			double duy = UPPER_TIP_Y - UPPER_LIMB_PIV_Y;
			// Upper wingtip world GL position after Rz(+alpha)
			double tipX = LIMB_PIV_X_GL + (dux * cosA - duy * sinA);
			double tipY = UPPER_LIMB_PIV_Y + (dux * sinA + duy * cosA);
			// World vector from tip -> nock
			double vx = nockX - tipX;
			double vy = nockY - tipY;
			double vz = nockZ;
			// Transform into upper_limb local frame via Rz(-alpha)
			double lx =  vx * cosA + vy * sinA;
			double ly = -vx * sinA + vy * cosA;
			double lz =  vz;
			double len = Math.max(0.1, Math.sqrt(lx * lx + ly * ly + lz * lz));
			float rx = (float) Math.asin(Mth.clamp(-lz / len, -1.0, 1.0));
			float rz = (float) Math.atan2(lx, -ly);
			stringTop.setPosX(0.0f);
			stringTop.setPosY(0.0f);
			stringTop.setPosZ(0.0f);
			stringTop.setRotX(rx);
			stringTop.setRotY(0.0f);
			stringTop.setRotZ(rz);
			stringTop.setScaleY((float) (len / REST_STRING_LEN_U));
		}

		if (stringBottom != null) {
			double dlx = STRING_TIP_X_GL - LIMB_PIV_X_GL;
			double dly = LOWER_TIP_Y - LOWER_LIMB_PIV_Y;
			// Lower wingtip world GL position after Rz(-alpha)
			double tipX = LIMB_PIV_X_GL + (dlx * cosA + dly * sinA);
			double tipY = LOWER_LIMB_PIV_Y + (-dlx * sinA + dly * cosA);
			// World vector from tip -> nock
			double vx = nockX - tipX;
			double vy = nockY - tipY;
			double vz = nockZ;
			// Transform into lower_limb local frame via Rz(+alpha)
			double lx =  vx * cosA - vy * sinA;
			double ly =  vx * sinA + vy * cosA;
			double lz =  vz;
			double len = Math.max(0.1, Math.sqrt(lx * lx + ly * ly + lz * lz));
			float rx = (float) Math.asin(Mth.clamp(lz / len, -1.0, 1.0));
			float rz = (float) Math.atan2(-lx, ly);
			stringBottom.setPosX(0.0f);
			stringBottom.setPosY(0.0f);
			stringBottom.setPosZ(0.0f);
			stringBottom.setRotX(rx);
			stringBottom.setRotY(0.0f);
			stringBottom.setRotZ(rz);
			stringBottom.setScaleY((float) (len / REST_STRING_LEN_U));
		}
	}

	public static boolean isActivelyDrawingContext(ItemDisplayContext ctx) {
		if (!isHandContext(ctx)) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;
		if (player == null || !player.isUsingItem()) {
			return false;
		}
		if (!(player.getUseItem().getItem() instanceof VoidLeviathanRayBowItem)) {
			return false;
		}
		HumanoidArm mainArm = player.getMainArm();
		HumanoidArm useArm = (player.getUsedItemHand() == InteractionHand.MAIN_HAND)
			? mainArm
			: mainArm.getOpposite();
		return (useArm == HumanoidArm.LEFT) == isLeftHandContext(ctx);
	}

	public static float computeClientDrawProgress(float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;
		if (player == null || !player.isUsingItem()) {
			return 0.0f;
		}
		if (!(player.getUseItem().getItem() instanceof VoidLeviathanRayBowItem)) {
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

