package com.chroniclekeeps.client.ape;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.ape.SmoothAnimMath;
import com.chroniclekeeps.entity.ape.StonebackApeEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * GeckoLib 4 GeoModel + Zero-Allocation 60+ FPS Sub-Tick Procedural Animation for Stoneback Ape
 * ({@code chroniclekeeps:stoneback_ape}).
 *
 * <p>Verified GeckoLib 4 right-hand bone sign rules (entity faces {@code -Z}, left {@code +X}, up {@code +Y}):</p>
 * <ul>
 *   <li>Torso / Pelvis / Head ({@code setRotX}): {@code +deg} = rear/tilt UP; {@code -deg} = hunch/slam DOWN.</li>
 *   <li>Jaw ({@code setRotX}): {@code -deg} = open jaw DOWNWARD ({@code 0°} snarling closed, {@code -44°} wide roar).</li>
 *   <li>Front Arms &amp; Hind Legs ({@code -Y} limb axis): {@code +rotX} = swing FORWARD/UP ({@code -Z});
 *       {@code -rotX} = push BACKWARD ({@code +Z}); {@code setRotZ(s * +deg)} = splay OUTWARD;
 *       {@code setRotY(s * +deg)} = sweep INWARD across chest ({@code s = +1} Left, {@code s = -1} Right).</li>
 *   <li>5-Segment Tail ({@code +Z} axis): {@code -rotX} = lift UP ({@code +Y}); {@code +rotX} = droop DOWN ({@code -Y}).</li>
 * </ul>
 */
public class StonebackApeGeoModel extends GeoModel<StonebackApeEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/stoneback_ape.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/stoneback_ape.png");
	private static final ResourceLocation ANIMATION = ChronicleKeepsMod.id("animations/entity/stoneback_ape.animation.json");

	private static final String[] TAIL_BONES = {"tail_1", "tail_2", "tail_3", "tail_4", "tail_5"};

	@Override
	public ResourceLocation getModelResource(StonebackApeEntity animatable, GeoRenderer<StonebackApeEntity> renderer) {
		return MODEL;
	}

	@Override
	@Deprecated
	public ResourceLocation getModelResource(StonebackApeEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(StonebackApeEntity animatable, GeoRenderer<StonebackApeEntity> renderer) {
		return TEXTURE;
	}

	@Override
	@Deprecated
	public ResourceLocation getTextureResource(StonebackApeEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(StonebackApeEntity animatable) {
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
		StonebackApeEntity ape,
		long instanceId,
		AnimationState<StonebackApeEntity> state
	) {
		super.setCustomAnimations(ape, instanceId, state);

		float partialTick = state.getPartialTick();
		float ageTicks = ape.tickCount + partialTick;
		float ageSec = ageTicks * 0.05f;
		float dtSec = ape.consumeClientDtSec(partialTick);

		// =====================================================================
		// 1. SMOOTH LOCOMOTION, TREE-CLIMBING & DEATH BLEND WEIGHTS (60+ FPS)
		// =====================================================================
		float deathW = SmoothAnimMath.smoothstep(ape.stepClientDeathBlend(dtSec));
		float aliveW = 1.0f - deathW;

		boolean isClimbing = ape.isClimbingTree() && ape.isAlive();
		// Smooth ~3-tick exponential cross-fade between Walk/Idle <-> Tree Climbing
		float climbW = ape.stepClientClimbBlend(isClimbing, dtSec) * aliveW;
		float exactClimbCycle = ape.stepClientClimbPhase(partialTick, dtSec, isClimbing);
		float groundW = 1.0f - climbW;

		float rawSpeed = ape.walkAnimation.speed(partialTick);
		float walkTarget = groundW * Mth.clamp(rawSpeed * 2.25f, 0.0f, 1.0f);
		float walkW = ape.stepClientWalkBlend(walkTarget, dtSec);
		float runTarget = groundW * Mth.clamp((rawSpeed - 0.34f) * 2.4f, 0.0f, 1.0f);
		float runW = ape.stepClientRunBlend(runTarget, dtSec) * walkW;
		float idleW = Mth.clamp(groundW * (1.0f - walkW * 0.88f), 0.0f, 1.0f);

		float strideFreq = Mth.lerp(runW, 0.34f, 0.45f);
		float walkPhase = ape.stepClientWalkPhase(partialTick, strideFreq);

		float breath = Mth.sin(ageSec * 1.25f);
		float breathShift = Mth.sin(ageSec * 1.25f - 0.55f);

		// =====================================================================
		// 2. ATTACK KINEMATICS (KNUCKLE SLAM & ALTERNATING HEAVY ARM SWIPE)
		// =====================================================================
		float actionProg = ape.sampleClientActionProgress(partialTick);
		int actionType = ape.getClientActionType();

		float slamRaise = 0.0f;
		float slamStrike = 0.0f;
		float slamJaw = 0.0f;

		float swipeCoil = 0.0f;
		float swipeSweep = 0.0f;
		float swipeJaw = 0.0f;
		float swipeSide = 0.0f;

		if (actionProg >= 0.0f && aliveW > 0.5f) {
			if (actionType == StonebackApeEntity.ACTION_KNUCKLE_SLAM) {
				if (actionProg < 0.41f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.41f);
					slamRaise = u;
					slamJaw = u * 44.0f;
				} else if (actionProg < 0.55f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.41f) / 0.14f);
					slamRaise = 1.0f - u;
					slamStrike = u;
					slamJaw = Mth.lerp(u, 44.0f, 12.0f);
				} else if (actionProg < 0.64f) {
					slamStrike = 1.0f;
					slamJaw = 10.0f;
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.64f) / 0.36f);
					slamStrike = 1.0f - u;
					slamJaw = Mth.lerp(u, 10.0f, 0.0f);
				}
			} else if (actionType == StonebackApeEntity.ACTION_ARM_SWIPE_LEFT
				|| actionType == StonebackApeEntity.ACTION_ARM_SWIPE_RIGHT) {
				swipeSide = (actionType == StonebackApeEntity.ACTION_ARM_SWIPE_LEFT) ? 1.0f : -1.0f;
				if (actionProg < 0.38f) {
					float u = SmoothAnimMath.easeInOutCubic(actionProg / 0.38f);
					swipeCoil = u;
					swipeJaw = u * 28.0f;
				} else if (actionProg < 0.58f) {
					float u = SmoothAnimMath.easeOutQuart((actionProg - 0.38f) / 0.20f);
					swipeCoil = 1.0f - u;
					swipeSweep = u;
					swipeJaw = Mth.lerp(u, 28.0f, 8.0f);
				} else {
					float u = SmoothAnimMath.easeInOutCubic((actionProg - 0.58f) / 0.42f);
					swipeSweep = 1.0f - u;
					swipeJaw = Mth.lerp(u, 8.0f, 0.0f);
				}
			}
		}
		float slamActive = Mth.clamp(slamRaise + slamStrike, 0.0f, 1.0f);
		float swipeActive = Mth.clamp(swipeCoil + swipeSweep, 0.0f, 1.0f);
		float anyAttack = Mth.clamp(slamActive + swipeActive, 0.0f, 1.0f);
		float climbEffective = climbW * (1.0f - anyAttack);

		// =====================================================================
		// 3. PELVIS, TORSO, CHEST_BELLY & UPPER_BACK_MANE
		//    Climbing straightens the 28° hunched spine upright (+27° total rotX)
		//    and hugs the bronze chest close against the vertical tree trunk!
		// =====================================================================
		GeoBone pelvis = getAnimationProcessor().getBone("pelvis");
		GeoBone torso = getAnimationProcessor().getBone("torso");
		GeoBone chestBelly = getAnimationProcessor().getBone("chest_belly");
		GeoBone mane = getAnimationProcessor().getBone("upper_back_mane");

		float walkBob = Math.abs(Mth.sin(walkPhase));
		float walkSway = Mth.sin(walkPhase);
		float walkCos = Mth.cos(walkPhase);
		float climbSin = Mth.sin(exactClimbCycle);
		float climbCos = Mth.cos(exactClimbCycle);

		float pelvisPosY = (-0.22f * breath * idleW) * (1.0f - anyAttack)
			+ (walkBob * Mth.lerp(runW, 1.15f, 1.85f) - 0.35f) * walkW * (1.0f - anyAttack)
			+ (0.55f * Math.abs(climbSin) + 0.65f) * climbEffective
			+ (2.10f * slamRaise - 1.45f * slamStrike) * aliveW
			- (0.45f * swipeCoil) * aliveW
			- 9.20f * deathW;

		float pelvisPosZ = (-1.35f * climbEffective
			- 0.85f * slamStrike + 0.70f * slamRaise - 0.65f * swipeSweep) * aliveW;

		float pelvisRotX = ((+1.2f * breath) * idleW
			+ (-3.5f - 4.5f * runW + 3.2f * walkBob) * walkW * (1.0f - anyAttack)
			+ (+10.5f + 2.2f * Math.abs(climbSin)) * climbEffective
			+ (+14.0f * slamRaise - 10.0f * slamStrike)
			+ (+4.0f * swipeCoil - 4.0f * swipeSweep)) * aliveW
			- 24.0f * deathW;

		float pelvisRotY = (walkCos * Mth.lerp(runW, 5.5f, 7.5f) * walkW * (1.0f - anyAttack)
			+ (6.5f * climbCos) * climbEffective
			+ swipeSide * (-14.0f * swipeCoil + 18.0f * swipeSweep)) * aliveW;

		float pelvisRotZ = (walkSway * Mth.lerp(runW, 4.2f, 5.8f) * walkW * (1.0f - anyAttack)
			+ (4.5f * climbSin) * climbEffective
			+ swipeSide * (-4.5f * swipeCoil + 5.0f * swipeSweep)) * aliveW
			+ 14.0f * deathW;

		if (pelvis != null) {
			pelvis.setPosY(pelvisPosY);
			pelvis.setPosZ(pelvisPosZ);
			setDeg(pelvis, pelvisRotX, pelvisRotY, pelvisRotZ);
		}

		float torsoRotX = ((+2.4f * breath) * idleW * (1.0f - anyAttack)
			+ (-2.5f + 3.5f * walkBob) * walkW * (1.0f - anyAttack)
			+ (+16.5f + 2.5f * Math.abs(climbCos)) * climbEffective
			+ (+24.0f * slamRaise - 18.0f * slamStrike)
			+ (+5.0f * swipeCoil - 6.0f * swipeSweep)) * aliveW
			- 18.0f * deathW;

		float torsoRotY = (-walkCos * Mth.lerp(runW, 8.5f, 11.5f) * walkW * (1.0f - anyAttack)
			+ (-11.0f * climbCos) * climbEffective
			+ swipeSide * (-26.0f * swipeCoil + 34.0f * swipeSweep)) * aliveW;

		float torsoRotZ = (-walkSway * Mth.lerp(runW, 5.8f, 8.2f) * walkW * (1.0f - anyAttack)
			+ (-6.5f * climbSin) * climbEffective
			+ swipeSide * (-6.0f * swipeCoil + 7.5f * swipeSweep)) * aliveW;

		setDeg(torso, torsoRotX, torsoRotY, torsoRotZ);

		if (chestBelly != null) {
			float heave = (0.5f + 0.5f * breath) * aliveW;
			chestBelly.setPosZ(-0.22f * heave * idleW);
			chestBelly.setScaleX(1.0f + 0.025f * breath * aliveW);
			chestBelly.setScaleZ(1.0f + 0.035f * breath * aliveW);
		}

		if (mane != null) {
			setDeg(mane, (1.8f * breathShift + 5.0f * slamRaise - 4.0f * climbEffective) * aliveW, 0.0f, 0.0f);
		}

		// =====================================================================
		// 4. HEAD & HINGED ROARING JAW (HEAD TILTS UPWARD LOOKING UP THE TRUNK!)
		// =====================================================================
		GeoBone head = getAnimationProcessor().getBone("head");
		GeoBone jaw = getAnimationProcessor().getBone("jaw");

		float headIdleSway = Mth.sin(ageSec * 0.52f);
		float headBaseX = ((-1.6f * breathShift) * idleW
			+ (4.5f + 3.5f * runW) * walkW * (1.0f - anyAttack)
			+ (+20.0f + 3.0f * climbSin) * climbEffective
			+ (+16.0f * slamRaise - 14.0f * slamStrike)
			+ (+4.0f * swipeCoil - 4.0f * swipeSweep)) * aliveW
			- 18.0f * deathW;

		float headBaseY = (5.5f * headIdleSway * idleW * (1.0f - anyAttack)
			+ (4.5f * climbCos) * climbEffective
			+ swipeSide * (12.0f * swipeCoil - 16.0f * swipeSweep)) * aliveW;

		float headBaseZ = (2.8f * Mth.cos(ageSec * 0.52f) * idleW * (1.0f - anyAttack)) * aliveW;

		EntityModelData modelData = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float lookWeight = aliveW * (1.0f - anyAttack * 0.65f) * (1.0f - climbEffective * 0.55f);
		float targetYaw = (modelData != null && lookWeight > 0.05f)
			? Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -42.0f, 42.0f) : 0.0f;
		float targetPitch = (modelData != null && lookWeight > 0.05f)
			? Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -18.0f, 22.0f) : 0.0f;
		ape.stepClientHeadLook(targetYaw, targetPitch, dtSec);

		setDeg(head,
			headBaseX + ape.getClientHeadPitchDeg() * lookWeight,
			headBaseY + ape.getClientHeadYawDeg() * lookWeight,
			headBaseZ);

		float idleSnarl = (3.2f + 2.6f * Math.max(0.0f, Mth.sin(ageSec * 1.25f - 0.8f))) * idleW
			+ (5.5f + 4.0f * runW) * walkW
			+ 7.0f * climbEffective;
		float finalJawOpen = Mth.clamp(
			Math.max(idleSnarl, Math.max(slamJaw, swipeJaw)) * aliveW + 22.0f * deathW,
			0.0f,
			54.0f
		);
		setDeg(jaw, -finalJawOpen, 0.0f, 0.0f);

		// =====================================================================
		// 5. MASSIVE FRONT ARMS (IDLE / KNUCKLE-WALK / ALTERNATING TREE CLIMB!)
		// =====================================================================
		animateFrontArm("left",  +1.0f, walkPhase,          exactClimbCycle,          idleW, walkW, runW, climbEffective, breath,
			slamRaise, slamStrike, swipeSide, swipeCoil, swipeSweep, anyAttack, deathW, aliveW);
		animateFrontArm("right", -1.0f, walkPhase + Mth.PI, exactClimbCycle + Mth.PI, idleW, walkW, runW, climbEffective, breath,
			slamRaise, slamStrike, swipeSide, swipeCoil, swipeSweep, anyAttack, deathW, aliveW);

		// =====================================================================
		// 6. POWERFUL HIND LEGS (COUNTER-PHASE PUSHING UP TRUNK WHEN CLIMBING!)
		// =====================================================================
		animateHindLeg("left",  +1.0f, walkPhase + Mth.PI, exactClimbCycle + Mth.PI, idleW, walkW, runW, climbEffective, breath,
			slamRaise, slamStrike, anyAttack, deathW, aliveW);
		animateHindLeg("right", -1.0f, walkPhase,          exactClimbCycle,          idleW, walkW, runW, climbEffective, breath,
			slamRaise, slamStrike, anyAttack, deathW, aliveW);

		// =====================================================================
		// 7. 5-SEGMENT TAIL (DROOPS BEHIND WITH GENTLE BALANCE SWAY ON CLIMB!)
		// =====================================================================
		for (int i = 0; i < TAIL_BONES.length; i++) {
			GeoBone tb = getAnimationProcessor().getBone(TAIL_BONES[i]);
			if (tb == null) {
				continue;
			}
			float amp = 1.0f + i * 0.26f;
			float delay = i * 0.58f;

			float idlePitch = 3.2f * amp * Mth.sin(ageSec * 1.15f - delay);
			float idleYaw = 7.2f * amp * Mth.sin(ageSec * 0.88f - delay);

			float walkPitch = (-2.6f - 2.2f * runW) + 2.8f * amp * Mth.sin(walkPhase * 2.0f - delay);
			float walkYaw = -10.5f * amp * Mth.sin(walkPhase - i * 0.45f);

			// Climbing: relax tail downward behind (+deg droops +Z tail) with light side-to-side balance wave
			float climbPitch = (14.5f - i * 1.5f) + 2.5f * amp * Mth.sin(exactClimbCycle * 2.0f - delay);
			float climbYaw = -8.5f * amp * Mth.sin(exactClimbCycle - i * 0.50f);

			float atkPitch = (-5.5f * slamRaise + 4.5f * slamStrike) * (0.7f + i * 0.15f);
			float atkYaw = -swipeSide * (-6.0f * swipeCoil + 8.0f * swipeSweep) * (0.6f + i * 0.15f);

			float rx = (idlePitch * idleW + walkPitch * walkW + climbPitch * climbEffective + atkPitch) * aliveW + (7.5f * deathW);
			float ry = (idleYaw * idleW + walkYaw * walkW + climbYaw * climbEffective + atkYaw) * aliveW + (4.0f * deathW);
			setDeg(tb, rx, ry, 0.0f);
		}
	}

	private void animateFrontArm(
		String side, float s, float phase, float climbPhase,
		float idleW, float walkW, float runW, float climbW, float breath,
		float slamRaise, float slamStrike,
		float swipeSide, float swipeCoil, float swipeSweep,
		float anyAttack, float deathW, float aliveW
	) {
		GeoBone arm = getAnimationProcessor().getBone(side + "_arm");
		GeoBone fore = getAnimationProcessor().getBone(side + "_forearm");
		GeoBone hand = getAnimationProcessor().getBone(side + "_hand");

		// --- IDLE ---
		float iArmX = -2.2f * breath;
		float iArmZ = s * (1.5f + 1.0f * breath);
		float iForeX = +1.8f * breath;
		float iHandX = +0.4f * breath;

		// --- KNUCKLE-WALK / RUN ---
		float sinP = Mth.sin(phase);
		float lift = Math.max(0.0f, Mth.cos(phase));
		float strideAmp = Mth.lerp(runW, 25.0f, 36.0f);

		float wArmX = strideAmp * sinP + Mth.lerp(runW, 8.0f, 14.0f) * lift;
		float wArmZ = s * (3.5f + 5.5f * lift);
		float wForeX = Mth.lerp(runW, 22.0f, 30.0f) * lift - 8.5f * Math.max(0.0f, -sinP);
		float wHandX = -wArmX * 0.42f - wForeX * 0.55f;

		// --- TREE CLIMBING (ALTERNATING HIGH REACH & POWERFUL PULL UP TRUNK!) ---
		float cSin = Mth.sin(climbPhase);
		float cCos = Mth.cos(climbPhase);
		float cReachOut = Math.max(0.0f, cCos);
		float cArmX = +92.0f + 36.0f * cSin;
		float cArmY = s * (-14.0f + 10.0f * cCos);
		float cArmZ = s * (16.0f + 9.0f * cReachOut);
		float cForeX = +22.0f - 18.0f * cSin;
		float cHandX = -26.0f - 8.0f * cSin;

		float locoW = 1.0f - anyAttack;
		float baseArmX = (iArmX * idleW + wArmX * walkW) * locoW + cArmX * climbW;
		float baseArmY = cArmY * climbW;
		float baseArmZ = (iArmZ * idleW + wArmZ * walkW) * locoW + cArmZ * climbW;
		float baseForeX = (iForeX * idleW + wForeX * walkW) * locoW + cForeX * climbW;
		float baseHandX = (iHandX * idleW + wHandX * walkW) * locoW + cHandX * climbW;

		// --- ATTACK 1: DUAL KNUCKLE SLAM ---
		float sArmX = +108.0f * slamRaise - 12.0f * slamStrike;
		float sArmY = s * (-14.0f * slamRaise + 10.0f * slamStrike);
		float sArmZ = s * (+18.0f * slamRaise + 4.0f * slamStrike);
		float sForeX = -26.0f * slamRaise + 16.0f * slamStrike;
		float sHandX = -22.0f * slamRaise - 6.0f * slamStrike;

		// --- ATTACK 2: HEAVY ARM SWIPE ---
		float swArmX = 0.0f, swArmY = 0.0f, swArmZ = 0.0f, swForeX = 0.0f, swHandX = 0.0f;
		if (swipeSide != 0.0f) {
			boolean isSwinging = (s * swipeSide) > 0.0f;
			if (isSwinging) {
				swArmX = +28.0f * swipeCoil + 64.0f * swipeSweep;
				swArmY = s * (-24.0f * swipeCoil + 46.0f * swipeSweep);
				swArmZ = s * (+42.0f * swipeCoil - 12.0f * swipeSweep);
				swForeX = +16.0f * swipeCoil + 28.0f * swipeSweep;
				swHandX = -18.0f * (swipeCoil + swipeSweep);
			} else {
				swArmX = -8.0f * swipeCoil + 6.0f * swipeSweep;
				swArmZ = s * (8.0f * (swipeCoil + swipeSweep));
				swForeX = +6.0f * swipeCoil - 4.0f * swipeSweep;
			}
		}

		setDeg(arm,
			(baseArmX + sArmX + swArmX) * aliveW + 58.0f * deathW,
			(baseArmY + sArmY + swArmY) * aliveW + s * (-12.0f * deathW),
			(baseArmZ + sArmZ + swArmZ) * aliveW + s * (34.0f * deathW));

		setDeg(fore,
			(baseForeX + sForeX + swForeX) * aliveW - 18.0f * deathW,
			0.0f,
			0.0f);

		setDeg(hand,
			(baseHandX + sHandX + swHandX) * aliveW - 22.0f * deathW,
			0.0f,
			0.0f);
	}

	private void animateHindLeg(
		String side, float s, float phase, float climbPhase,
		float idleW, float walkW, float runW, float climbW, float breath,
		float slamRaise, float slamStrike,
		float anyAttack, float deathW, float aliveW
	) {
		GeoBone thigh = getAnimationProcessor().getBone(side + "_leg");
		GeoBone shin = getAnimationProcessor().getBone(side + "_shin");
		GeoBone foot = getAnimationProcessor().getBone(side + "_foot");

		float sinP = Mth.sin(phase);
		float lift = Math.max(0.0f, Mth.cos(phase));

		// --- IDLE ---
		float iThigh = +1.8f * breath;
		float iShin = -3.6f * breath;
		float iFoot = +1.8f * breath;

		// --- WALK / RUN ---
		float legAmp = Mth.lerp(runW, 24.0f, 34.0f);
		float wThigh = legAmp * sinP + Mth.lerp(runW, 10.0f, 15.0f) * lift;
		float wShin = -Mth.lerp(runW, 28.0f, 38.0f) * lift - 8.0f * Math.max(0.0f, -sinP);
		float wFoot = -wThigh * 0.58f - wShin * 0.48f;

		// --- TREE CLIMBING (COUNTER-PHASE PUSHING UP TRUNK!) ---
		float cSin = Mth.sin(climbPhase);
		float cLift = Math.max(0.0f, Mth.cos(climbPhase));
		float cThigh = +34.0f + 26.0f * cSin + 10.0f * cLift;
		float cShin = -36.0f - 24.0f * cLift;
		float cFoot = -14.0f + 16.0f * cSin;

		// --- ATTACK BRACE ---
		float atkThigh = -8.0f * slamRaise + 12.0f * slamStrike;
		float atkShin = +14.0f * slamRaise - 22.0f * slamStrike;
		float atkFoot = -6.0f * slamRaise + 10.0f * slamStrike;

		float locoW = 1.0f - anyAttack;
		float rxThigh = ((iThigh * idleW + wThigh * walkW) * locoW + cThigh * climbW + atkThigh) * aliveW - 32.0f * deathW;
		float rxShin = ((iShin * idleW + wShin * walkW) * locoW + cShin * climbW + atkShin) * aliveW - 24.0f * deathW;
		float rxFoot = ((iFoot * idleW + wFoot * walkW) * locoW + cFoot * climbW + atkFoot) * aliveW - 18.0f * deathW;

		setDeg(thigh, rxThigh, s * (-3.5f * idleW - 6.0f * climbW), s * (3.0f * idleW + 12.0f * climbW + 18.0f * deathW));
		setDeg(shin, rxShin, 0.0f, 0.0f);
		setDeg(foot, rxFoot, s * (3.0f * idleW), 0.0f);
	}
}
