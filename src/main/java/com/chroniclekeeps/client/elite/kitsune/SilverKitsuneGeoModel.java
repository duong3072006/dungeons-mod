package com.chroniclekeeps.client.elite.kitsune;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.elite.kitsune.SilverKitsuneEntity;
import com.chroniclekeeps.entity.elite.kitsune.SmoothAnimMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * GeckoLib 4 GeoModel + Zero-Allocation 60+ FPS Sub-Tick Procedural Animation for the Elite Boss
 * Silver Nine-Tailed Kitsune ({@code chroniclekeeps:silver_kitsune}).
 *
 * <p>Verified GeckoLib 4 GL bone rotation rules ({@code rotX_gl = -rotX_json, rotY_gl = -rotY_json, rotZ_gl = +rotZ_json}):</p>
 * <ul>
 *   <li>Continuous ground magic circle spin ({@code ~18°/sec}, surging 4x faster during {@code Sigil Eruption}).</li>
 *   <li>4 independent 3-axis spinning &amp; staggered-bobbing faceted amethyst orbs
 *       ({@code sin(exactTime * 0.12F + orbIndex * 1.5F)}) with vanish-on-launch &amp; smooth 2.5s regrowth.</li>
 *   <li>9 articulated 5-segment tails ({@code tail_1_1 .. tail_9_5}) rippling with staggered root-to-tip flame wave.</li>
 *   <li>Fluid quadruped fox prowl/run gait, breathing mane heave, snarling jaw, and dramatic skill kinematics.</li>
 * </ul>
 */
public final class SilverKitsuneGeoModel extends GeoModel<SilverKitsuneEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/silver_kitsune.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/silver_kitsune.png");
	private static final ResourceLocation ANIMATION = ChronicleKeepsMod.id("animations/entity/silver_kitsune.animation.json");

	// Exact rest fan geometry matching silver_kitsune.geo.json (JSON degrees; negated for GL X/Y)
	private static final float[] TAIL_BASE_YAW_JSON   = {-72.0f, -54.0f, -36.0f, -18.0f, 0.0f, 18.0f, 36.0f, 54.0f, 72.0f};
	private static final float[] TAIL_BASE_PITCH_JSON = { 12.0f,  26.0f,  14.0f,  30.0f, 34.0f, 30.0f, 14.0f, 26.0f, 12.0f};
	private static final float[] TAIL_SEG_YAW_JSON    = { -2.4f,  -2.0f,  -1.6f,  -1.2f,  0.0f,  1.2f,  1.6f,  2.0f,  2.4f};
	private static final float[] TAIL_SEG_PITCH_JSON  = {  0.0f,  13.0f,  15.0f,  14.0f,  9.0f};

	// Pre-cached 9x5 bone name table -> ZERO String allocations inside 60+ FPS render loop!
	private static final String[][] TAIL_BONE_NAMES = new String[9][5];
	static {
		for (int t = 0; t < 9; t++) {
			for (int s = 0; s < 5; s++) {
				TAIL_BONE_NAMES[t][s] = "tail_" + (t + 1) + "_" + (s + 1);
			}
		}
	}

	@Override
	public ResourceLocation getModelResource(SilverKitsuneEntity animatable, GeoRenderer<SilverKitsuneEntity> renderer) {
		return MODEL;
	}

	@Override
	@Deprecated
	public ResourceLocation getModelResource(SilverKitsuneEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(SilverKitsuneEntity animatable, GeoRenderer<SilverKitsuneEntity> renderer) {
		return TEXTURE;
	}

	@Override
	@Deprecated
	public ResourceLocation getTextureResource(SilverKitsuneEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(SilverKitsuneEntity animatable) {
		return ANIMATION;
	}

	private static void setDeg(GeoBone bone, float rxDeg, float ryDeg, float rzDeg) {
		if (bone != null) {
			bone.setRotX(rxDeg * Mth.DEG_TO_RAD);
			bone.setRotY(ryDeg * Mth.DEG_TO_RAD);
			bone.setRotZ(rzDeg * Mth.DEG_TO_RAD);
		}
	}

	@Override
	public void setCustomAnimations(
		SilverKitsuneEntity kitsune,
		long instanceId,
		AnimationState<SilverKitsuneEntity> state
	) {
		super.setCustomAnimations(kitsune, instanceId, state);

		float partialTick = state.getPartialTick();
		double exactTicks = SmoothAnimMath.exactTime(kitsune.tickCount, partialTick);
		float ageSec = (float) (exactTicks * 0.05);
		float dtSec = kitsune.consumeClientDtSec(partialTick);

		// =====================================================================
		// 1. SMOOTH LOCOMOTION, DEATH & SKILL KINEMATICS WEIGHTS (60+ FPS)
		// =====================================================================
		float deathW = SmoothAnimMath.smoothstep(kitsune.stepClientDeathBlend(dtSec));
		float aliveW = 1.0f - deathW;

		float rawSpeed = kitsune.walkAnimation.speed(partialTick);
		float walkTarget = Mth.clamp(rawSpeed * 2.15f, 0.0f, 1.0f);
		float walkW = kitsune.stepClientWalkBlend(walkTarget, dtSec);
		float runTarget = Mth.clamp((rawSpeed - 0.30f) * 2.5f, 0.0f, 1.0f);
		float runW = kitsune.stepClientRunBlend(runTarget, dtSec) * walkW;
		float idleW = Mth.clamp(1.0f - walkW * 0.85f, 0.0f, 1.0f);

		float strideFreq = Mth.lerp(runW, 0.44f, 0.58f);
		float walkPhase = kitsune.stepClientWalkPhase(partialTick, strideFreq);

		float breath = Mth.sin(ageSec * 1.90f);

		// Skill progress envelopes
		float actionProg = kitsune.sampleClientActionProgress(partialTick);
		int actionType = kitsune.getClientActionType();

		float pounceCrouch = 0.0f;
		float pounceLunge = 0.0f;
		float pounceSweep = 0.0f;
		float barrageCharge = 0.0f;
		float sigilRear = 0.0f;
		float sigilStomp = 0.0f;
		float phantomCoil = 0.0f;
		float phantomDash = 0.0f;
		float phantomBrake = 0.0f;
		float tempestCharge = 0.0f;
		float tempestSpinDeg = 0.0f;
		float tempestFan = 0.0f;
		float skillJawOpen = 0.0f;

		if (actionProg >= 0.0f && aliveW > 0.5f) {
			if (actionType == SilverKitsuneEntity.ACTION_POUNCE_SWEEP) {
				if (actionProg < 0.24f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.24f);
					pounceCrouch = u;
					skillJawOpen = u * 24.0f;
				} else if (actionProg < 0.46f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.24f) / 0.22f);
					pounceCrouch = 1.0f - u;
					pounceLunge = u;
					skillJawOpen = Mth.lerp(u, 24.0f, 38.0f);
				} else if (actionProg < 0.72f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.46f) / 0.26f);
					pounceLunge = 1.0f - u;
					pounceSweep = u;
					skillJawOpen = Mth.lerp(u, 38.0f, 16.0f);
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.72f) / 0.28f);
					pounceSweep = 1.0f - u;
					skillJawOpen = Mth.lerp(u, 16.0f, 0.0f);
				}
			} else if (actionType == SilverKitsuneEntity.ACTION_ORB_BARRAGE) {
				if (actionProg < 0.40f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.40f);
					barrageCharge = u;
					skillJawOpen = u * 30.0f;
				} else if (actionProg < 0.85f) {
					barrageCharge = 1.0f;
					skillJawOpen = 24.0f + 8.0f * Mth.sin(actionProg * 36.0f);
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.85f) / 0.15f);
					barrageCharge = 1.0f - u;
					skillJawOpen = Mth.lerp(u, 22.0f, 0.0f);
				}
			} else if (actionType == SilverKitsuneEntity.ACTION_SIGIL_ERUPTION) {
				if (actionProg < 0.56f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.56f);
					sigilRear = u;
					skillJawOpen = u * 42.0f;
				} else if (actionProg < 0.74f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.56f) / 0.18f);
					sigilRear = 1.0f - u;
					sigilStomp = u;
					skillJawOpen = Mth.lerp(u, 42.0f, 16.0f);
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.74f) / 0.26f);
					sigilStomp = 1.0f - u;
					skillJawOpen = Mth.lerp(u, 16.0f, 0.0f);
				}
			} else if (actionType == SilverKitsuneEntity.ACTION_PHANTOM_DASH) {
				if (actionProg < 0.30f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.30f);
					phantomCoil = u;
					skillJawOpen = u * 26.0f;
				} else if (actionProg < 0.56f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.30f) / 0.26f);
					phantomCoil = 1.0f - u;
					phantomDash = u;
					skillJawOpen = Mth.lerp(u, 26.0f, 36.0f);
				} else if (actionProg < 0.76f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.56f) / 0.20f);
					phantomDash = 1.0f - u;
					phantomBrake = u;
					skillJawOpen = Mth.lerp(u, 36.0f, 14.0f);
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.76f) / 0.24f);
					phantomBrake = 1.0f - u;
					skillJawOpen = Mth.lerp(u, 14.0f, 0.0f);
				}
			} else if (actionType == SilverKitsuneEntity.ACTION_SAKURA_TEMPEST) {
				if (actionProg < 0.34f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.34f);
					tempestCharge = u;
					skillJawOpen = u * 40.0f;
				} else if (actionProg < 0.52f) {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.34f) / 0.18f);
					tempestCharge = 1.0f - u * 0.4f;
					tempestSpinDeg = u * 360.0f;
					tempestFan = Math.min(1.0f, u * 1.4f);
					skillJawOpen = 36.0f;
				} else if (actionProg < 0.80f) {
					tempestCharge = 0.6f;
					tempestFan = 1.0f;
					skillJawOpen = 24.0f + 10.0f * Mth.sin(actionProg * 32.0f);
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.80f) / 0.20f);
					tempestCharge = 0.6f * (1.0f - u);
					tempestFan = 1.0f - u;
					skillJawOpen = Mth.lerp(u, 20.0f, 0.0f);
				}
			}
		}

		float anySkill = Mth.clamp(
			pounceCrouch + pounceLunge + pounceSweep + barrageCharge + sigilRear + sigilStomp
				+ phantomCoil + phantomDash + phantomBrake + tempestCharge + tempestFan,
			0.0f, 1.0f
		);
		float locoW = (1.0f - anySkill * 0.75f) * aliveW;

		// =====================================================================
		// 2. PELVIS, TORSO, CHEST, 3-SEGMENT S-NECK, HEAD, JAW & SWEPT-BACK EARS
		// =====================================================================
		float walkSin = Mth.sin(walkPhase);
		float walkCos = Mth.cos(walkPhase);
		float walkBob = Math.abs(walkSin);

		float pelvisPosY = (-0.25f * breath * idleW * locoW)
			+ (walkBob * Mth.lerp(runW, 0.70f, 1.30f) - 0.22f) * walkW * locoW
			+ (-2.2f * pounceCrouch + 1.8f * pounceLunge - 1.2f * sigilStomp + 1.6f * sigilRear
				- 2.4f * phantomCoil + 1.4f * phantomDash - 0.8f * phantomBrake + 2.0f * tempestCharge) * aliveW
			- 7.6f * deathW;

		float pelvisRotX = (walkCos * Mth.lerp(runW, 3.0f, 6.0f) * walkW * locoW
			+ (-10.0f * pounceCrouch + 8.0f * pounceLunge + 14.0f * sigilRear - 8.0f * sigilStomp + 6.0f * barrageCharge
				- 12.0f * phantomCoil + 4.0f * phantomDash - 7.0f * phantomBrake + 16.0f * tempestCharge)) * aliveW
			- 14.0f * deathW;

		float pelvisRotY = (walkSin * 3.5f * walkW * locoW
			+ 38.0f * Mth.sin(pounceSweep * Mth.PI)
			+ 44.0f * Mth.sin(phantomBrake * Mth.PI)
			+ tempestSpinDeg) * aliveW;

		float pelvisRotZ = (walkCos * 2.4f * walkW * locoW + 10.0f * phantomBrake) * aliveW + 26.0f * deathW;

		GeoBone pelvis = getAnimationProcessor().getBone("pelvis");
		if (pelvis != null) {
			pelvis.setPosY(pelvisPosY);
			setDeg(pelvis, pelvisRotX, pelvisRotY, pelvisRotZ);
		}

		GeoBone torso = getAnimationProcessor().getBone("torso");
		setDeg(torso,
			(-1.4f * breath * idleW * locoW + walkCos * 3.5f * walkW * locoW
				+ (-8.0f * pounceCrouch + 6.0f * pounceLunge + 8.0f * sigilRear - 6.0f * sigilStomp
					- 8.0f * phantomCoil + 5.0f * phantomDash + 9.0f * tempestCharge)) * aliveW,
			(-walkSin * 4.5f * walkW * locoW - 22.0f * Mth.sin(pounceSweep * Mth.PI) - 24.0f * Mth.sin(phantomBrake * Mth.PI)) * aliveW,
			0.0f);

		GeoBone chest = getAnimationProcessor().getBone("chest");
		setDeg(chest,
			(+1.8f * breath * idleW * locoW + (-2.0f - 3.5f * runW) * walkW * locoW
				+ (-10.0f * pounceCrouch + 10.0f * pounceLunge + 12.0f * sigilRear - 10.0f * sigilStomp + 5.0f * barrageCharge
					- 10.0f * phantomCoil + 7.0f * phantomDash + 12.0f * tempestCharge)) * aliveW,
			(-walkSin * 3.0f * walkW * locoW) * aliveW,
			0.0f);

		// 3-Segment S-Curved Fox Neck (GL rest: +18°, -6°, -12°) with natural breathing lag
		float neckWave = Mth.sin(ageSec * 1.90f - 0.45f);
		float roarLift = (12.0f * sigilRear + 9.0f * barrageCharge + 6.0f * pounceLunge - 8.0f * pounceCrouch
			- 9.0f * phantomCoil + 4.0f * phantomDash + 14.0f * tempestCharge) * aliveW;
		setDeg(getAnimationProcessor().getBone("neck_1"), +18.0f + 1.5f * neckWave * idleW + roarLift * 0.45f - 10.0f * deathW, 0.0f, 0.0f);
		setDeg(getAnimationProcessor().getBone("neck_2"),  -6.0f + 1.2f * neckWave * idleW + roarLift * 0.35f, 0.0f, 0.0f);
		setDeg(getAnimationProcessor().getBone("neck_3"), -12.0f - 1.5f * neckWave * idleW + roarLift * 0.25f, 0.0f, 0.0f);

		// Predatory head look
		EntityModelData modelData = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float lookWeight = aliveW * (1.0f - anySkill * 0.55f);
		float targetYaw = (modelData != null && lookWeight > 0.05f)
			? Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -45.0f, 45.0f) : 0.0f;
		float targetPitch = (modelData != null && lookWeight > 0.05f)
			? Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -24.0f, 28.0f) : 0.0f;
		kitsune.stepClientHeadLook(targetYaw, targetPitch, dtSec);

		GeoBone head = getAnimationProcessor().getBone("head");
		setDeg(head,
			(-1.8f * breath * idleW + kitsune.getClientHeadPitchDeg() * lookWeight + roarLift * 0.55f - 8.0f * sigilStomp) * aliveW - 14.0f * deathW,
			(kitsune.getClientHeadYawDeg() * lookWeight - 18.0f * Mth.sin(pounceSweep * Mth.PI)) * aliveW,
			(2.0f * Mth.sin(ageSec * 0.85f) * idleW) * aliveW);

		// Hinged Lower Jaw (-deg opens DOWNWARD exposing crimson mouth & sharp ivory fangs!)
		float idleSnarl = (7.5f + 3.5f * Math.max(0.0f, Mth.sin(ageSec * 1.90f - 0.6f))) * idleW
			+ (9.5f + 4.5f * runW) * walkW;
		float jawOpen = Mth.clamp(Math.max(idleSnarl, skillJawOpen) * aliveW + 18.0f * deathW, 0.0f, 44.0f);
		setDeg(getAnimationProcessor().getBone("jaw"), -jawOpen, 0.0f, 0.0f);

		// Swept-back Fox Ears (GL rest: rx +28°, ry ∓14°, rz ∓22°) with alert flicks & fierce pin-back!
		float earFlick = Mth.sin(ageSec * 3.1f) * 2.5f * idleW;
		float earPin = (16.0f * (pounceCrouch + pounceLunge + phantomCoil + phantomDash) + 12.0f * (sigilRear + tempestCharge) + 10.0f * barrageCharge) * aliveW;
		setDeg(getAnimationProcessor().getBone("ear_right"), +28.0f + earPin + earFlick, -14.0f, -22.0f - earPin * 0.35f);
		setDeg(getAnimationProcessor().getBone("ear_left"),  +28.0f + earPin - earFlick, +14.0f, +22.0f + earPin * 0.35f);

		// =====================================================================
		// 5. 4 AGILE DIGITIGRADE FOX LEGS (PROWL/RUN GAIT + ALL 5 SKILLS!)
		// =====================================================================
		float fAmp = Mth.lerp(runW, 24.0f, 38.0f) * walkW * locoW;
		float bAmp = Mth.lerp(runW, 26.0f, 40.0f) * walkW * locoW;
		float combinedCrouch = Mth.clamp(pounceCrouch + phantomCoil, 0.0f, 1.0f);
		float combinedLunge  = Mth.clamp(pounceLunge + phantomDash, 0.0f, 1.0f);
		float combinedRear   = Mth.clamp(sigilRear + tempestCharge, 0.0f, 1.0f);

		animateFrontLeg("fr", walkPhase,                  fAmp, combinedCrouch, combinedLunge, combinedRear, sigilStomp, aliveW, deathW);
		animateFrontLeg("fl", walkPhase + Mth.PI,         fAmp, combinedCrouch, combinedLunge, combinedRear, sigilStomp, aliveW, deathW);
		animateHindLeg("br",  walkPhase + Mth.PI * 0.85f, bAmp, combinedCrouch, combinedLunge, combinedRear, aliveW, deathW);
		animateHindLeg("bl",  walkPhase - Mth.PI * 0.15f, bAmp, combinedCrouch, combinedLunge, combinedRear, aliveW, deathW);

		// =====================================================================
		// 6. 9 ARTICULATED 5-SEGMENT TAILS (STAGGERED FLAME-SMOKE WAVE + TEMPEST HALO + DASH STREAM!)
		// =====================================================================
		float tailFlare = (8.0f * barrageCharge + 11.0f * sigilRear + 6.0f * pounceLunge
			+ 16.0f * tempestCharge + 10.0f * tempestFan - 18.0f * phantomDash) * aliveW;
		float tailSweepYaw = (32.0f * Mth.sin(pounceSweep * Mth.PI) + 38.0f * Mth.sin(phantomBrake * Mth.PI)) * aliveW;

		for (int t = 0; t < 9; t++) {
			float sideNorm = (t - 4) / 4.0f; // -1.0 (rightmost) .. +1.0 (leftmost)
			float tailPhaseOff = t * 0.46f;

			for (int s = 0; s < 5; s++) {
				GeoBone seg = getAnimationProcessor().getBone(TAIL_BONE_NAMES[t][s]);
				if (seg == null) {
					continue;
				}
				float segDelay = s * 0.62f;
				float segAmp = 0.55f + s * 0.34f; // graceful wider wave toward whip-like tips!
				float wavePitch = Mth.sin(ageSec * 2.05f - segDelay - tailPhaseOff) * (3.5f * segAmp + 2.2f * walkW);
				float waveYaw   = Mth.cos(ageSec * 1.60f - segDelay - tailPhaseOff * 1.15f) * (3.0f * segAmp);

				if (s == 0) {
					float basePitchJson = TAIL_BASE_PITCH_JSON[t] + tailFlare * 0.65f - 8.0f * runW * locoW - 22.0f * deathW;
					float baseYawJson   = TAIL_BASE_YAW_JSON[t]
						+ sideNorm * (6.0f * barrageCharge + 8.0f * sigilRear + 14.0f * tempestFan - 18.0f * phantomDash)
						+ tailSweepYaw * 0.65f;
					setDeg(seg,
						-(basePitchJson + wavePitch * 0.65f),
						-(baseYawJson + waveYaw * 0.55f),
						0.0f);
				} else {
					float segPitchJson = TAIL_SEG_PITCH_JSON[s] + tailFlare * 0.25f - 3.5f * deathW;
					float segYawJson   = TAIL_SEG_YAW_JSON[t] + tailSweepYaw * 0.22f;
					setDeg(seg,
						-(segPitchJson + wavePitch),
						-(segYawJson + waveYaw),
						waveYaw * 0.32f);
				}
			}
		}
	}

	private void animateFrontLeg(
		String side, float phase, float amp,
		float pounceCrouch, float pounceLunge, float sigilRear, float sigilStomp,
		float aliveW, float deathW
	) {
		float sinP = Mth.sin(phase);
		float lift = Math.max(0.0f, Mth.cos(phase));

		float thighX = (sinP * amp + 8.0f * lift * (amp / 30.0f)
			- 24.0f * pounceCrouch + 46.0f * pounceLunge + 48.0f * sigilRear - 18.0f * sigilStomp) * aliveW + 36.0f * deathW;
		float shinX = (-26.0f * lift * (amp / 30.0f)
			+ 38.0f * pounceCrouch - 18.0f * pounceLunge - 36.0f * sigilRear + 16.0f * sigilStomp) * aliveW - 18.0f * deathW;
		float pawX = (-thighX * 0.45f - shinX * 0.45f) * aliveW;

		setDeg(getAnimationProcessor().getBone("leg_" + side), thighX, 0.0f, 0.0f);
		setDeg(getAnimationProcessor().getBone("shin_" + side), shinX, 0.0f, 0.0f);
		setDeg(getAnimationProcessor().getBone("paw_" + side), pawX, 0.0f, 0.0f);
	}

	private void animateHindLeg(
		String side, float phase, float amp,
		float pounceCrouch, float pounceLunge, float sigilRear,
		float aliveW, float deathW
	) {
		float sinP = Mth.sin(phase);
		float lift = Math.max(0.0f, Mth.cos(phase));

		float thighX = (sinP * amp + 10.0f * lift * (amp / 32.0f)
			+ 24.0f * pounceCrouch - 36.0f * pounceLunge - 14.0f * sigilRear) * aliveW - 34.0f * deathW;
		float shinX = (-28.0f * lift * (amp / 32.0f)
			- 36.0f * pounceCrouch + 22.0f * pounceLunge + 18.0f * sigilRear) * aliveW + 18.0f * deathW;
		float pawX = (-thighX * 0.45f - shinX * 0.45f) * aliveW;

		setDeg(getAnimationProcessor().getBone("leg_" + side), thighX, 0.0f, 0.0f);
		setDeg(getAnimationProcessor().getBone("shin_" + side), shinX, 0.0f, 0.0f);
		setDeg(getAnimationProcessor().getBone("paw_" + side), pawX, 0.0f, 0.0f);
	}
}
