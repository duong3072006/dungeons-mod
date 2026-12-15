package com.chroniclekeeps.weapon.frostdragon.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Shared Zero-Snap 60–240 FPS Exponential &amp; Quaternion-SLERP Pose Blender for the Frost Dragon weapon suite
 * ({@code frost_dragon_blade} &amp; {@code eclipse_frost_greatsword}).
 *
 * <ul>
 *   <li><b>Zero-Snap Crossfading (4–6 ticks):</b> Every transition between
 *       {@code Idle <-> Walk/Sprint <-> Guard <-> Parry <-> Combo 1..N <-> Skill R/G/V}
 *       smoothly damps ALL humanoid bones ({@code body}, {@code rightArm}, {@code leftArm},
 *       {@code rightLeg}, {@code leftLeg}, {@code pelvisDropY}), palm grip offsets,
 *       2-hand coupling weight ({@code twoHandBlend}), First-Person transforms, and the weapon's
 *       3D {@link Quaternionf} orientation via SLERP (zero gimbal wobble, zero instant angle snaps!).</li>
 *   <li><b>Frame-Locked Sync:</b> Stepped ONCE per frame inside {@code HumanoidModel.setupAnim} and
 *       read verbatim inside {@code ItemInHandLayer.renderArmWithItem} so the arm, analytical
 *       Left-Hand Grip Coupling, and rendered 3D GeckoLib weapon never desync by even 1 sub-frame!</li>
 *   <li><b>Enforces all 5 {@code minecraft-weapon-craft} §4 Lock Rules:</b> 5.0F shoulder pivot sync,
 *       {@code copyFrom} outer layers, {@code head.yRot} compensation, {@code pelvisDropY} + wide V-stance,
 *       and 65%/35% moving-combat footwork blending.</li>
 * </ul>
 */
public final class WeaponPoseBlender {
	public static final float ARM_LENGTH_PX = 9.5f;
	public static final float LOWER_GRIP_OFFSET_PX = 4.2f;

	/** Smooth stance crossfade (~5.0 ticks to 90% settle). */
	public static final float SPEED_STANCE   = 0.44f;
	/** Crisp Skill -> Sprint arm/spine clear (~3.2 ticks to 90% settle, prevents sticky raised leftArm!). */
	public static final float SPEED_SPRINT_CLEAR = 0.74f;
	/** Smooth Zero-Snap recovery back to Idle (~5.5 ticks). */
	public static final float SPEED_RECOVERY = 0.38f;
	/** Snappy combat windup / anticipation (~2.4 ticks smooth entry from any stance). */
	public static final float SPEED_WINDUP   = 0.92f;
	/** Razor-fast slash execution (continuous 60-240 FPS tracking on exact hit tick). */
	public static final float SPEED_SLASH    = 1.95f;
	/** Heavy greatsword slash tracking (silky continuous momentum with zero jitter). */
	public static final float SPEED_HEAVY_SLASH = 1.65f;
	/** Smooth First-Person stance transition (~4.5 ticks). */
	public static final float SPEED_FP_STANCE = 0.48f;
	/** Snappy First-Person active swing tracking. */
	public static final float SPEED_FP_COMBAT = 1.45f;

	private static final Map<Integer, ThirdPersonState> TP_STATES = new HashMap<>();
	private static final FirstPersonState FP_STATE = new FirstPersonState();

	private WeaponPoseBlender() {}

	public static void clearAll() {
		TP_STATES.clear();
		FP_STATE.initialized = false;
	}

	/**
	 * Restores vanilla {@code rightLeg.x / leftLeg.x / body.x,z / head.x,z} ONCE when a player unequips
	 * a Frost Dragon weapon (vanilla {@code HumanoidModel.setupAnim} does not reset {@code rightLeg.x/leftLeg.x}!).
	 * Touches ZERO entities that were not previously animated by {@code WeaponPoseBlender}.
	 */
	public static void restoreDefaultsIfNeeded(HumanoidModel<?> model, int entityId) {
		if (TP_STATES.remove(entityId) != null) {
			model.rightLeg.x = -1.9f;
			model.leftLeg.x  =  1.9f;
			model.body.x = 0.0f;
			model.body.z = 0.0f;
			model.head.x = 0.0f;
			model.head.z = 0.0f;
		}
	}

	/**
	 * Builds the canonical forward-grip weapon quaternion:
	 * {@code YP(yaw) * ZP(roll) * XP(-90° + pitch) * YP(180° + spin)}.
	 */
	public static Quaternionf buildWeaponQuaternion(
		float yawDeg, float rollDeg, float pitchDeg, float spinDeg, Quaternionf out
	) {
		return out.identity()
			.rotateY(yawDeg * Mth.DEG_TO_RAD)
			.rotateZ(rollDeg * Mth.DEG_TO_RAD)
			.rotateX((-90.0f + pitchDeg) * Mth.DEG_TO_RAD)
			.rotateY((180.0f + spinDeg) * Mth.DEG_TO_RAD);
	}

	/**
	 * Steps and returns the smoothed Third-Person {@link PoseSnapshot} for {@code entityId}.
	 * Called ONCE per frame inside {@code HumanoidModel.setupAnim}.
	 */
	public static PoseSnapshot stepThirdPerson(
		int entityId,
		int weaponTag,
		float exactTimeTicks,
		PoseSnapshot target
	) {
		if (TP_STATES.size() > 128) {
			TP_STATES.clear();
		}
		ThirdPersonState st = TP_STATES.computeIfAbsent(entityId, k -> new ThirdPersonState());
		if (!st.initialized || st.weaponTag != weaponTag || exactTimeTicks < st.lastExactTime - 5.0f) {
			st.current.copyFrom(target);
			st.weaponTag = weaponTag;
			st.lastExactTime = exactTimeTicks;
			st.initialized = true;
			return st.current;
		}

		float dt = exactTimeTicks - st.lastExactTime;
		if (dt <= 0.0001f) {
			return st.current;
		}
		dt = Math.min(dt, 1.5f);
		st.lastExactTime = exactTimeTicks;

		// Frame-rate independent exponential damping: alpha = 1 - exp(-speed * dt)
		float alpha = 1.0f - (float) Math.exp(-target.blendSpeed * dt);
		float rotAlpha = 1.0f - (float) Math.exp(-(target.blendSpeed * 1.12f) * dt);
		// Weighty 2-hand coupling attach (~4.5t), fast release into Sprint (~3.0t) so leftArm never sticks up!
		float handSpeed = (target.twoHandBlend <= 0.01f && target.isSprint) ? 0.78f : 0.52f;
		float handAlpha = 1.0f - (float) Math.exp(-handSpeed * dt);

		PoseSnapshot c = st.current;
		c.bodyX = Mth.lerp(alpha, c.bodyX, target.bodyX);
		c.bodyY = lerpAngle(alpha, c.bodyY, target.bodyY);
		c.bodyZ = Mth.lerp(alpha, c.bodyZ, target.bodyZ);
		c.pelvisDropY = Mth.lerp(alpha, c.pelvisDropY, target.pelvisDropY);

		c.rightArmX = Mth.lerp(alpha, c.rightArmX, target.rightArmX);
		c.rightArmY = Mth.lerp(alpha, c.rightArmY, target.rightArmY);
		c.rightArmZ = Mth.lerp(alpha, c.rightArmZ, target.rightArmZ);

		c.leftArmX = Mth.lerp(alpha, c.leftArmX, target.leftArmX);
		c.leftArmY = Mth.lerp(alpha, c.leftArmY, target.leftArmY);
		c.leftArmZ = Mth.lerp(alpha, c.leftArmZ, target.leftArmZ);

		c.stanceRightLegX = Mth.lerp(alpha, c.stanceRightLegX, target.stanceRightLegX);
		c.stanceLeftLegX  = Mth.lerp(alpha, c.stanceLeftLegX,  target.stanceLeftLegX);
		c.rightLegZ = Mth.lerp(alpha, c.rightLegZ, target.rightLegZ);
		c.leftLegZ  = Mth.lerp(alpha, c.leftLegZ,  target.leftLegZ);

		c.handOffX = Mth.lerp(alpha, c.handOffX, target.handOffX);
		c.handOffY = Mth.lerp(alpha, c.handOffY, target.handOffY);
		c.handOffZ = Mth.lerp(alpha, c.handOffZ, target.handOffZ);

		c.twoHandBlend = Mth.lerp(handAlpha, c.twoHandBlend, target.twoHandBlend);
		c.footworkLockBlend = Mth.lerp(alpha, c.footworkLockBlend, target.lockFullFootwork ? 1.0f : 0.0f);
		c.combatFootBlend   = Mth.lerp(alpha, c.combatFootBlend,   target.isCombatAction ? 1.0f : 0.0f);
		c.lockFullFootwork  = target.lockFullFootwork;
		c.isCombatAction    = target.isCombatAction;
		c.isSprint          = target.isSprint;
		c.isGuardStance     = target.isGuardStance;
		c.keepSprintBodyYaw = target.keepSprintBodyYaw;
		c.keepSprintLeftArm = target.keepSprintLeftArm;

		// Shortest-path 3D geodesic quaternion SLERP — ZERO gimbal wobble across any pose switch!
		c.swordRot.slerp(target.swordRot, Mth.clamp(rotAlpha, 0.0f, 1.0f));
		return c;
	}

	@Nullable
	public static PoseSnapshot getCurrentThirdPerson(int entityId, int weaponTag) {
		ThirdPersonState st = TP_STATES.get(entityId);
		if (st == null || !st.initialized || st.weaponTag != weaponTag) {
			return null;
		}
		return st.current;
	}

	/**
	 * Returns the frame-locked Third-Person pose ONLY if it was stepped within the last 1.5 ticks
	 * (prevents stale F5 poses from being reused after the player switches back to First-Person).
	 */
	@Nullable
	public static PoseSnapshot getFreshThirdPerson(int entityId, int weaponTag, float exactTimeTicks) {
		ThirdPersonState st = TP_STATES.get(entityId);
		if (st == null || !st.initialized || st.weaponTag != weaponTag) {
			return null;
		}
		if (Math.abs(exactTimeTicks - st.lastExactTime) > 1.5f) {
			return null;
		}
		return st.current;
	}

	/**
	 * Steps and returns the smoothed First-Person {@link FpSnapshot} (Zero-Snap F1 transitions!).
	 */
	public static FpSnapshot stepFirstPerson(int weaponTag, float exactTimeTicks, FpSnapshot target) {
		if (!FP_STATE.initialized || FP_STATE.weaponTag != weaponTag || exactTimeTicks < FP_STATE.lastExactTime - 5.0f) {
			FP_STATE.current.copyFrom(target);
			FP_STATE.weaponTag = weaponTag;
			FP_STATE.lastExactTime = exactTimeTicks;
			FP_STATE.initialized = true;
			return FP_STATE.current;
		}

		float dt = exactTimeTicks - FP_STATE.lastExactTime;
		if (dt <= 0.0001f) {
			return FP_STATE.current;
		}
		dt = Math.min(dt, 1.5f);
		FP_STATE.lastExactTime = exactTimeTicks;

		float alpha = 1.0f - (float) Math.exp(-target.blendSpeed * dt);
		FpSnapshot c = FP_STATE.current;
		c.tx = Mth.lerp(alpha, c.tx, target.tx);
		c.ty = Mth.lerp(alpha, c.ty, target.ty);
		c.tz = Mth.lerp(alpha, c.tz, target.tz);
		c.rx = Mth.lerp(alpha, c.rx, target.rx);
		c.ry = Mth.lerp(alpha, c.ry, target.ry);
		c.rz = Mth.lerp(alpha, c.rz, target.rz);
		float handAlpha = 1.0f - (float) Math.exp(-0.62f * dt);
		c.leftHandWeight = Mth.lerp(handAlpha, c.leftHandWeight, target.leftHandWeight);
		return c;
	}

	/**
	 * Applies a blended {@link PoseSnapshot} onto {@link HumanoidModel} obeying ALL 5
	 * {@code minecraft-weapon-craft} §4 kinematic lock rules plus the global Upright Spine Clamp
	 * ({@code body.xRot} strictly within {@code [-4°..+8°]} across EVERY state!).
	 */
	public static void applyToHumanoidModel(
		HumanoidModel<?> model,
		PoseSnapshot pose,
		float netHeadYaw,
		float headPitch,
		float vanillaRightLegX,
		float vanillaLeftLegX,
		float limbSwing,
		float limbSwingAmount
	) {
		// Prevent vanilla crouch/swim posture stacking on top of custom weapon stances
		model.crouching = false;

		// Exact horizontal movement blend for smooth Walk / Strafe (A/D) / Sprint transition
		float moveBlend = Mth.clamp(limbSwingAmount * 2.5f, 0.0f, 1.0f);
		float lockFactor       = Mth.clamp(pose.footworkLockBlend, 0.0f, 1.0f);
		float combatOnlyFactor = (1.0f - lockFactor) * Mth.clamp(pose.combatFootBlend, 0.0f, 1.0f);
		float idleFactor       = (1.0f - lockFactor) * (1.0f - Mth.clamp(pose.combatFootBlend, 0.0f, 1.0f));

		// Hard global anatomical clamps:
		//   - body.yRot STRICTLY within [-55°..+55°] (360° spins live on PoseStack in FrostWeaponPlayerRendererMixin!)
		//   - body.xRot STRICTLY within [-4°..+8°] across EVERY state (Idle/Walk/Sprint/Guard/Combo/Skill R,G,V)
		//     because HumanoidModel body pivots at neck y=0 so any tilt > +8° reads as hunched forward!
		float maxBodyYRad = 55.0f * Mth.DEG_TO_RAD;
		float minBodyXRad = -4.0f * Mth.DEG_TO_RAD;
		float maxBodyXRad =  8.0f * Mth.DEG_TO_RAD;

		// During Idle / Walk / Sprint (idleFactor -> 1), damp standing body.yRot smoothly -> 0 when moving
		// UNLESS keepSprintBodyYaw or isGuardStance is enabled!
		float bodyYawMoveScale = (pose.keepSprintBodyYaw || pose.isGuardStance)
			? 1.0f
			: Mth.lerp(idleFactor, 1.0f, 1.0f - moveBlend);
		float clampedBodyY = Mth.clamp(pose.bodyY * bodyYawMoveScale, -maxBodyYRad, maxBodyYRad);

		// Sprint upright spine lock: STRICTLY [0°..+2°] (NEVER > 3°!), body.zRot = 0, pelvisDropY = 0!
		float clampedBodyX = pose.isSprint
			? Mth.clamp(pose.bodyX, 0.0f, 2.0f * Mth.DEG_TO_RAD)
			: Mth.clamp(pose.bodyX, minBodyXRad, maxBodyXRad);
		float clampedBodyZ = pose.isSprint ? 0.0f : pose.bodyZ;
		// Walk & Sprint strictly zero out pelvisDropY; Guard stance keeps grounded drop even while sidestepping!
		float dropMoveScale = pose.isSprint
			? 0.0f
			: (pose.isGuardStance ? 1.0f : Mth.lerp(idleFactor, 1.0f, 1.0f - moveBlend));
		float clampedDropY = Mth.clamp(pose.pelvisDropY * dropMoveScale, 0.0f, 2.2f);

		// 1. Torso + pelvisDropY (body pivots at neck y=0 so head & shoulders stay anchored cleanly at z=0!)
		model.body.xRot = clampedBodyX;
		model.body.yRot = clampedBodyY;
		model.body.zRot = clampedBodyZ;
		model.body.x = 0.0f;
		model.body.y = clampedDropY;
		model.body.z = 0.0f;

		// 2. Head yaw compensation (always locked straight onto player crosshair!)
		model.head.x = 0.0f;
		model.head.y = clampedDropY;
		model.head.z = 0.0f;
		model.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
		model.head.xRot = headPitch * Mth.DEG_TO_RAD;
		model.head.zRot = 0.0f;

		// 3. Exact 5.0F shoulder radius sync around clampedBodyY
		float cosB = Mth.cos(clampedBodyY);
		float sinB = Mth.sin(clampedBodyY);

		model.rightArm.x = -5.0f * cosB;
		model.rightArm.z =  5.0f * sinB;
		model.rightArm.y =  2.0f + clampedDropY;

		model.leftArm.x =  5.0f * cosB;
		model.leftArm.z = -5.0f * sinB;
		model.leftArm.y =  2.0f + clampedDropY;

		model.rightArm.xRot = pose.rightArmX;
		model.rightArm.yRot = pose.rightArmY;
		model.rightArm.zRot = pose.rightArmZ;

		// 4. Left Arm:
		//    - During Walk / Sprint (idleFactor -> 1 & moving), override with damped natural limbSwing arm pump
		//      (eliminates any stuck-forward zombie leftArm during run or jump!)
		//    - During 2-Handed Combat (twoHandBlend > 0), blend smoothly into analytical Left-Hand Grip Coupling!
		float runSwing = Mth.cos(limbSwing * 0.6662f) * 0.45f * limbSwingAmount;
		float naturalRunLeftX = Mth.clamp(runSwing + (4.0f * Mth.DEG_TO_RAD), -18.0f * Mth.DEG_TO_RAD, 22.0f * Mth.DEG_TO_RAD);
		float naturalRunLeftY = 0.0f;
		float naturalRunLeftZ = -6.0f * Mth.DEG_TO_RAD;

		float leftRunWeight = (pose.keepSprintLeftArm || pose.isGuardStance)
			? 0.0f
			: (pose.isSprint ? idleFactor : (idleFactor * moveBlend));
		// When holding left-hip hilt during Sprint (Frost Dragon Blade), HARD-LOCK leftArm onto hilt with
		// zero limbSwing detachment — only a tiny +-1.5 deg bob strictly IN-PHASE with FrostDragonBladeHipLayer!
		float hipSyncBobRad = Mth.sin(limbSwing * 0.6662f) * (1.5f * Mth.DEG_TO_RAD) * Mth.clamp(limbSwingAmount, 0.0f, 1.0f);
		float baseLeftX = pose.keepSprintLeftArm
			? (pose.leftArmX + hipSyncBobRad)
			: Mth.lerp(leftRunWeight, pose.leftArmX, naturalRunLeftX);
		float baseLeftY = pose.keepSprintLeftArm
			? pose.leftArmY
			: Mth.lerp(leftRunWeight, pose.leftArmY, naturalRunLeftY);
		float baseLeftZ = pose.keepSprintLeftArm
			? pose.leftArmZ
			: Mth.lerp(leftRunWeight, pose.leftArmZ, naturalRunLeftZ);

		if (pose.twoHandBlend > 0.01f) {
			float[] coupled = solveLeftHandGripCoupling(model, pose, cosB, sinB);
			float w = easeInOutCubic(Mth.clamp(pose.twoHandBlend, 0.0f, 1.0f));
			model.leftArm.xRot = Mth.lerp(w, baseLeftX, coupled[0]);
			model.leftArm.yRot = Mth.lerp(w, baseLeftY, coupled[1]);
			model.leftArm.zRot = Mth.lerp(w, baseLeftZ, coupled[2]);
		} else {
			model.leftArm.xRot = baseLeftX;
			model.leftArm.yRot = baseLeftY;
			model.leftArm.zRot = baseLeftZ;
		}

		// 5. Exact 0px hip-socket welding to rotated bottom edge of torso (body bottom = (±1.9, 12*cosX, 12*sinX))
		float hipY = 12.0f * Mth.cos(clampedBodyX) + clampedDropY;
		float hipZ = 12.0f * Mth.sin(clampedBodyX);
		model.rightLeg.x = -1.9f * cosB + hipZ * sinB;
		model.rightLeg.y =  hipY;
		model.rightLeg.z =  1.9f * sinB + hipZ * cosB;

		model.leftLeg.x  =  1.9f * cosB + hipZ * sinB;
		model.leftLeg.y  =  hipY;
		model.leftLeg.z  = -1.9f * sinB + hipZ * cosB;

		// 6. Anti-conical-spin & anti-inward-knee leg kinematics:
		//    - rightLeg.yRot strictly >= 0 (toes point forward/out-right, NEVER knock-kneed inward!)
		//    - leftLeg.yRot  strictly <= 0 (toes point forward/out-left,  NEVER knock-kneed inward!)
		// (a) Idle / Walk / Strafe / Sprint: multiply standing leg yRot/zRot by (1 - moveBlend) -> pure vanilla stride!
		//     During Sprint, explicitly enforce leg.yRot = 0 and leg.zRot = 0 so running legs never spin conically!
		float idleKeep   = pose.isSprint ? 0.0f : (1.0f - moveBlend);
		float idleRightX = pose.isSprint ? vanillaRightLegX : Mth.lerp(moveBlend, pose.stanceRightLegX, vanillaRightLegX);
		float idleLeftX  = pose.isSprint ? vanillaLeftLegX  : Mth.lerp(moveBlend, pose.stanceLeftLegX,  vanillaLeftLegX);
		float idleRightZ = Math.max(0.0f, pose.rightLegZ) * idleKeep;
		float idleLeftZ  = Math.min(0.0f, pose.leftLegZ)  * idleKeep;
		float idleRightY = 0.08f * idleKeep;
		float idleLeftY  = -0.08f * idleKeep;

		// (b) Normal Combat while moving: when moveBlend >= 0.10F, leg.yRot == 0, |leg.zRot| <= 4°, light xRot bias only!
		float movingAttackFade = Mth.clamp(moveBlend / 0.10f, 0.0f, 1.0f);
		float maxMovingLegZ    = 4.0f * Mth.DEG_TO_RAD;
		float combatRightX = Mth.lerp(moveBlend * 0.65f, pose.stanceRightLegX, vanillaRightLegX + pose.stanceRightLegX * 0.22f);
		float combatLeftX  = Mth.lerp(moveBlend * 0.65f, pose.stanceLeftLegX,  vanillaLeftLegX  + pose.stanceLeftLegX  * 0.22f);
		float combatRightZ = Mth.lerp(movingAttackFade, Math.max(0.0f, pose.rightLegZ), Mth.clamp(pose.rightLegZ, 0.0f, maxMovingLegZ));
		float combatLeftZ  = Mth.lerp(movingAttackFade, Math.min(0.0f, pose.leftLegZ),  Mth.clamp(pose.leftLegZ,  -maxMovingLegZ, 0.0f));
		float combatRightY = 0.10f * (1.0f - movingAttackFade);
		float combatLeftY  = -0.10f * (1.0f - movingAttackFade);

		// (c) Locked stationary stance (Guard / Parry / Skill R,G,V / Combo 4): full wide athletic V-stance!
		float lockRightX = pose.stanceRightLegX;
		float lockLeftX  = pose.stanceLeftLegX;
		float lockRightZ = Math.max(0.0f, pose.rightLegZ);
		float lockLeftZ  = Math.min(0.0f, pose.leftLegZ);
		float lockRightY = 0.10f * (1.0f - moveBlend);
		float lockLeftY  = -0.10f * (1.0f - moveBlend);

		if (pose.isGuardStance) {
			// Wide V-Stance Guard when standing (moveBlend -> 0), smoothly fading out fixed xRot/zRot into
			// clean vanilla footwork while walking/strafing with Guard held (leg.yRot = 0 always!).
			float standW = 1.0f - moveBlend;
			model.rightLeg.xRot = Mth.lerp(moveBlend, pose.stanceRightLegX, vanillaRightLegX);
			model.leftLeg.xRot  = Mth.lerp(moveBlend, pose.stanceLeftLegX,  vanillaLeftLegX);
			model.rightLeg.zRot = Math.max(0.0f, pose.rightLegZ) * standW;
			model.leftLeg.zRot  = Math.min(0.0f, pose.leftLegZ)  * standW;
			model.rightLeg.yRot = 0.0f;
			model.leftLeg.yRot  = 0.0f;
		} else if (pose.isSprint) {
			// Hard-lock pure vanilla running legs during Sprint & Sprint+Jump (zero conical spin!)
			model.rightLeg.xRot = idleFactor * idleRightX + combatOnlyFactor * combatRightX + lockFactor * lockRightX;
			model.leftLeg.xRot  = idleFactor * idleLeftX  + combatOnlyFactor * combatLeftX  + lockFactor * lockLeftX;
			model.rightLeg.yRot = 0.0f;
			model.leftLeg.yRot  = 0.0f;
			model.rightLeg.zRot = 0.0f;
			model.leftLeg.zRot  = 0.0f;
		} else {
			model.rightLeg.xRot = idleFactor * idleRightX + combatOnlyFactor * combatRightX + lockFactor * lockRightX;
			model.leftLeg.xRot  = idleFactor * idleLeftX  + combatOnlyFactor * combatLeftX  + lockFactor * lockLeftX;
			model.rightLeg.zRot = idleFactor * idleRightZ + combatOnlyFactor * combatRightZ + lockFactor * lockRightZ;
			model.leftLeg.zRot  = idleFactor * idleLeftZ  + combatOnlyFactor * combatLeftZ  + lockFactor * lockLeftZ;
			model.rightLeg.yRot = Math.max(0.0f, idleFactor * idleRightY + combatOnlyFactor * combatRightY + lockFactor * lockRightY);
			model.leftLeg.yRot  = Math.min(0.0f, idleFactor * idleLeftY  + combatOnlyFactor * combatLeftY  + lockFactor * lockLeftY);
		}

		// 7. Mandatory outer-layer copyFrom sync (zero floating sleeves / jacket / pants / hat!)
		model.hat.copyFrom(model.head);
		if (model instanceof PlayerModel<?> pm) {
			pm.jacket.copyFrom(pm.body);
			pm.rightSleeve.copyFrom(pm.rightArm);
			pm.leftSleeve.copyFrom(pm.leftArm);
			pm.rightPants.copyFrom(pm.rightLeg);
			pm.leftPants.copyFrom(pm.leftLeg);
		}
	}

	/**
	 * Exact quaternion-driven analytical Left-Hand Grip Coupling:
	 * transforms lower handle point {@code (0, -4.2px, 0)} through {@code pose.swordRot} and
	 * {@code rightArm} to aim {@code leftArm} squarely onto the lower hilt across wide horizontal/diagonal reaches!
	 * Uses torso-local chest clearance (respecting {@code body.yRot}) so the left hand stays glued to the hilt
	 * during deep right-side windups without ever detaching or clipping through the chest!
	 */
	private static float[] solveLeftHandGripCoupling(HumanoidModel<?> model, PoseSnapshot pose, float cosB, float sinB) {
		float[] handPos = transformByModelPart(
			model.rightArm.x, model.rightArm.y, model.rightArm.z,
			model.rightArm.xRot, model.rightArm.yRot, model.rightArm.zRot,
			pose.handOffX, pose.handOffY, pose.handOffZ
		);

		Vector3f lowerLocal = new Vector3f(0.0f, -LOWER_GRIP_OFFSET_PX, 0.0f);
		pose.swordRot.transform(lowerLocal);

		float[] gripWorld = transformByModelPart(
			handPos[0], handPos[1], handPos[2],
			model.rightArm.xRot, model.rightArm.yRot, model.rightArm.zRot,
			lowerLocal.x, lowerLocal.y, lowerLocal.z
		);

		// Keep grip cleanly in front of rotated torso chest plane (z_torso <= -2.4px) without pulling off hilt on right windups!
		float torsoLocalZ = gripWorld[0] * sinB + gripWorld[2] * cosB;
		if (torsoLocalZ > -2.4f) {
			float push = torsoLocalZ + 2.4f;
			gripWorld[0] -= push * sinB;
			gripWorld[2] -= push * cosB;
		}

		float dx = gripWorld[0] - model.leftArm.x;
		float dy = gripWorld[1] - model.leftArm.y;
		float dz = gripWorld[2] - model.leftArm.z;

		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 0.001f) {
			return new float[]{pose.leftArmX, pose.leftArmY, pose.leftArmZ};
		}
		float ux = dx / len;
		float uy = Mth.clamp(dy / len, -0.999f, 0.999f);
		float uz = dz / len;

		float xRot = -(float) Math.acos(uy);
		float horiz = Mth.sqrt(ux * ux + uz * uz);
		float yRot = horiz > 0.002f ? (float) Mth.atan2(-ux, -uz) : 0.0f;
		return new float[]{xRot, yRot, 0.0f};
	}

	private static float[] transformByModelPart(
		float ox, float oy, float oz,
		float rx, float ry, float rz,
		float lx, float ly, float lz
	) {
		float cx = Mth.cos(rx), sx = Mth.sin(rx);
		float cy = Mth.cos(ry), sy = Mth.sin(ry);
		float cz = Mth.cos(rz), sz = Mth.sin(rz);

		float x1 = lx;
		float y1 = ly * cx - lz * sx;
		float z1 = ly * sx + lz * cx;

		float x2 = x1 * cy + z1 * sy;
		float y2 = y1;
		float z2 = -x1 * sy + z1 * cy;

		float x3 = x2 * cz - y2 * sz;
		float y3 = x2 * sz + y2 * cz;
		float z3 = z2;

		return new float[]{ox + x3, oy + y3, oz + z3};
	}

	private static float lerpAngle(float alpha, float currentRad, float targetRad) {
		float diff = Mth.wrapDegrees((targetRad - currentRad) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
		return currentRad + diff * alpha;
	}

	// =========================================================================
	// SHARED SMOOTH EASING CURVES
	// =========================================================================

	public static float easeOutQuad(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - (1.0f - c) * (1.0f - c);
	}

	public static float easeOutCubic(float t) {
		float c = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - c * c * c;
	}

	public static float easeInExpo(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		if (c <= 0.001f) return 0.0f;
		return (float) Math.pow(2.0, 8.0 * (c - 1.0));
	}

	public static float easeInOutCubic(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c < 0.5f ? (4.0f * c * c * c) : (1.0f - (float) Math.pow(-2.0f * c + 2.0f, 3.0) * 0.5f);
	}

	public static float easeInOutQuint(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		if (c < 0.5f) {
			return 16.0f * c * c * c * c * c;
		}
		float f = -2.0f * c + 2.0f;
		return 1.0f - (f * f * f * f * f) * 0.5f;
	}

	public static float smoothstep(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}

	public static float windupWeight(float p, float endWind) {
		if (endWind <= 0.001f) return 0.0f;
		if (p < endWind) return easeOutQuad(p / endWind);
		return Math.max(0.0f, 1.0f - (p - endWind) / 0.12f);
	}

	public static float windupCubicWeight(float p, float endWind) {
		if (endWind <= 0.001f) return 0.0f;
		if (p < endWind) return easeOutCubic(p / endWind);
		return Math.max(0.0f, 1.0f - easeOutQuad((p - endWind) / 0.15f));
	}

	public static float fourBeatCurve(float p, float cutStart, float cutEnd, float overEnd) {
		if (p < cutStart) return 0.0f;
		if (p < cutEnd) return easeInExpo((p - cutStart) / Math.max(0.01f, cutEnd - cutStart));
		if (p < overEnd) {
			float u = (p - cutEnd) / Math.max(0.01f, overEnd - cutEnd);
			return 1.0f + 0.08f * Mth.sin(u * Mth.PI);
		}
		return 1.0f - easeInOutCubic((p - overEnd) / Math.max(0.01f, 1.0f - overEnd));
	}

	/**
	 * Katana-smooth heavy greatsword curve:
	 * {@code easeInOutQuint} continuous full-body cut -&gt; soft damped 7% overshoot -&gt; smooth cubic recovery.
	 */
	public static float fourBeatHeavyCurve(float p, float cutStart, float cutEnd, float overEnd) {
		if (p < cutStart) return 0.0f;
		if (p < cutEnd) return easeInOutQuint((p - cutStart) / Math.max(0.01f, cutEnd - cutStart));
		if (p < overEnd) {
			float u = (p - cutEnd) / Math.max(0.01f, overEnd - cutEnd);
			return 1.0f + 0.07f * Mth.sin(u * Mth.PI);
		}
		return 1.0f - easeInOutCubic((p - overEnd) / Math.max(0.01f, 1.0f - overEnd));
	}

	// =========================================================================
	// ZERO-ALLOCATION POSE SNAPSHOTS
	// =========================================================================

	public static final class PoseSnapshot {
		public float bodyX, bodyY, bodyZ;
		public float pelvisDropY;
		public float rightArmX, rightArmY, rightArmZ;
		public float leftArmX, leftArmY, leftArmZ;
		public float stanceRightLegX, stanceLeftLegX;
		public float rightLegZ, leftLegZ;
		public float handOffX = -0.5f, handOffY = ARM_LENGTH_PX, handOffZ = -0.6f;
		public final Quaternionf swordRot = new Quaternionf();
		public float twoHandBlend = 0.0f;
		public boolean lockFullFootwork = false;
		public boolean isCombatAction = false;
		public boolean isSprint = false;
		public boolean isGuardStance = false;
		public boolean keepSprintBodyYaw = false;
		public boolean keepSprintLeftArm = false;
		public float blendSpeed = SPEED_STANCE;

		// Smoothed internal weights
		float footworkLockBlend = 0.0f;
		float combatFootBlend = 0.0f;

		public void setSymmetricVStance(float deg) {
			this.rightLegZ =  deg * Mth.DEG_TO_RAD;
			this.leftLegZ  = -deg * Mth.DEG_TO_RAD;
		}

		public void setWeaponAngles(float yawDeg, float rollDeg, float pitchDeg, float spinDeg) {
			buildWeaponQuaternion(yawDeg, rollDeg, pitchDeg, spinDeg, this.swordRot);
		}

		public void reset() {
			bodyX = bodyY = bodyZ = 0.0f;
			pelvisDropY = 0.0f;
			rightArmX = rightArmY = rightArmZ = 0.0f;
			leftArmX = leftArmY = leftArmZ = 0.0f;
			stanceRightLegX = stanceLeftLegX = 0.0f;
			setSymmetricVStance(10.0f);
			handOffX = -0.5f;
			handOffY = ARM_LENGTH_PX;
			handOffZ = -0.6f;
			swordRot.identity();
			twoHandBlend = 0.0f;
			lockFullFootwork = false;
			isCombatAction = false;
			isSprint = false;
			isGuardStance = false;
			keepSprintBodyYaw = false;
			keepSprintLeftArm = false;
			blendSpeed = SPEED_STANCE;
			footworkLockBlend = 0.0f;
			combatFootBlend = 0.0f;
		}

		public void copyFrom(PoseSnapshot other) {
			this.bodyX = other.bodyX; this.bodyY = other.bodyY; this.bodyZ = other.bodyZ;
			this.pelvisDropY = other.pelvisDropY;
			this.rightArmX = other.rightArmX; this.rightArmY = other.rightArmY; this.rightArmZ = other.rightArmZ;
			this.leftArmX  = other.leftArmX;  this.leftArmY  = other.leftArmY;  this.leftArmZ  = other.leftArmZ;
			this.stanceRightLegX = other.stanceRightLegX; this.stanceLeftLegX = other.stanceLeftLegX;
			this.rightLegZ = other.rightLegZ; this.leftLegZ = other.leftLegZ;
			this.handOffX = other.handOffX; this.handOffY = other.handOffY; this.handOffZ = other.handOffZ;
			this.swordRot.set(other.swordRot);
			this.twoHandBlend = other.twoHandBlend;
			this.lockFullFootwork = other.lockFullFootwork;
			this.isCombatAction = other.isCombatAction;
			this.isSprint = other.isSprint;
			this.isGuardStance = other.isGuardStance;
			this.keepSprintBodyYaw = other.keepSprintBodyYaw;
			this.keepSprintLeftArm = other.keepSprintLeftArm;
			this.blendSpeed = other.blendSpeed;
			this.footworkLockBlend = other.lockFullFootwork ? 1.0f : 0.0f;
			this.combatFootBlend   = other.isCombatAction ? 1.0f : 0.0f;
		}
	}

	public static final class FpSnapshot {
		public float tx, ty, tz;
		public float rx, ry, rz;
		public float leftHandWeight = 0.0f;
		public float blendSpeed = SPEED_FP_STANCE;

		public void set(float tx, float ty, float tz, float rx, float ry, float rz, float blendSpeed) {
			set(tx, ty, tz, rx, ry, rz, 0.0f, blendSpeed);
		}

		public void set(float tx, float ty, float tz, float rx, float ry, float rz, float leftHandWeight, float blendSpeed) {
			this.tx = tx; this.ty = ty; this.tz = tz;
			this.rx = rx; this.ry = ry; this.rz = rz;
			this.leftHandWeight = leftHandWeight;
			this.blendSpeed = blendSpeed;
		}

		public void copyFrom(FpSnapshot other) {
			this.tx = other.tx; this.ty = other.ty; this.tz = other.tz;
			this.rx = other.rx; this.ry = other.ry; this.rz = other.rz;
			this.leftHandWeight = other.leftHandWeight;
			this.blendSpeed = other.blendSpeed;
		}
	}

	private static final class ThirdPersonState {
		final PoseSnapshot current = new PoseSnapshot();
		int weaponTag = 0;
		float lastExactTime = -999.0f;
		boolean initialized = false;
	}

	private static final class FirstPersonState {
		final FpSnapshot current = new FpSnapshot();
		int weaponTag = 0;
		float lastExactTime = -999.0f;
		boolean initialized = false;
	}
}
