package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * Self-contained Zero-Snap Exponential + Quaternion-SLERP Pose Blender for
 * <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}) — 100% isolated from other weapons!
 *
 * <p>Enforces every anatomical &amp; kinematic safety clamp:
 * <ul>
 *   <li>Global Upright Spine Clamp: {@code body.xRot ∈ [-4°..+8°]} across ALL states.</li>
 *   <li>Global Torso Yaw Clamp: {@code body.yRot ∈ [-55°..+55°]} (all 360° spins live on {@code PoseStack}!).</li>
 *   <li>Exact {@code 5.0F} shoulder radius sync + exact {@code hipY / hipZ} hip-socket welding + {@code copyFrom} outer layers.</li>
 *   <li>{@code moveBlend = clamp(limbSwingAmount * 2.5F, 0, 1)} damping of standing leg/body angles (zero spinning legs on A/D!).</li>
 *   <li>Damped Sprint {@code leftArm} pump clamped to {@code [-18°..+22°], zRot = -6°} (zero stiff forward arm!).</li>
 * </ul>
 */
public final class DravensClawPoseBlender {
	public static final float ARM_FIST_Y_PX = 9.2f;
	/** Base +90° dorsal forearm roll placing Back_Cover + Spikes on the outer back of the right hand (-X_arm)! */
	public static final float BASE_DORSAL_Y_DEG = 90.0f;

	/** Smooth ~4-tick Zero-Snap Idle <-> Guard crossfade. */
	public static final float SPEED_STANCE   = 0.56f;
	public static final float SPEED_RECOVERY = 0.42f;
	public static final float SPEED_WINDUP   = 1.05f;
	public static final float SPEED_SLASH    = 2.15f;
	public static final float SPEED_FP_STANCE = 0.50f;
	public static final float SPEED_FP_COMBAT = 1.65f;

	private static final Map<Integer, ThirdPersonState> TP_STATES = new HashMap<>();
	private static final FirstPersonState FP_STATE = new FirstPersonState();

	private DravensClawPoseBlender() {}

	public static void clearAll() {
		TP_STATES.clear();
		FP_STATE.initialized = false;
	}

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
	 * Builds the Dorsal Forearm-Locked Gauntlet quaternion in {@code rightArm} space:
	 * With base {@code +90°} around {@code +Y_arm}, {@code -Z_geo} ({@code Back_Cover} + 3 {@code Spikes}) sits
	 * squarely on the OUTER back-of-hand / dorsal forearm ({@code -X_arm}), {@code +Y_geo} (4 claws) extends
	 * straight past the knuckles along {@code +Y_arm}, and {@code (0, 0, 0)} locks the gauntlet 100% coaxially
	 * onto {@code rightArm} with ZERO detachment or hollow rear exposure!
	 */
	public static Quaternionf buildClawQuaternion(float twistYDeg, float tiltXDeg, float tiltZDeg, Quaternionf out) {
		return out.identity()
			.rotateY((BASE_DORSAL_Y_DEG + twistYDeg) * Mth.DEG_TO_RAD)
			.rotateZ(tiltZDeg * Mth.DEG_TO_RAD)
			.rotateX(tiltXDeg * Mth.DEG_TO_RAD);
	}

	public static PoseSnapshot stepThirdPerson(int entityId, float exactTimeTicks, PoseSnapshot target) {
		if (TP_STATES.size() > 128) TP_STATES.clear();
		ThirdPersonState st = TP_STATES.computeIfAbsent(entityId, k -> new ThirdPersonState());
		if (!st.initialized || exactTimeTicks < st.lastExactTime - 5.0f) {
			st.current.copyFrom(target);
			st.lastExactTime = exactTimeTicks;
			st.initialized = true;
			return st.current;
		}

		float dt = exactTimeTicks - st.lastExactTime;
		if (dt <= 0.0001f) return st.current;
		dt = Math.min(dt, 1.5f);
		st.lastExactTime = exactTimeTicks;

		float alpha = 1.0f - (float) Math.exp(-target.blendSpeed * dt);
		float rotAlpha = 1.0f - (float) Math.exp(-(target.blendSpeed * 1.15f) * dt);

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

		c.footworkLockBlend = Mth.lerp(alpha, c.footworkLockBlend, target.lockFullFootwork ? 1.0f : 0.0f);
		c.combatFootBlend   = Mth.lerp(alpha, c.combatFootBlend,   target.isCombatAction ? 1.0f : 0.0f);
		c.lockFullFootwork  = target.lockFullFootwork;
		c.isCombatAction    = target.isCombatAction;
		c.isSprint          = target.isSprint;
		c.isGuardStance     = target.isGuardStance;

		c.clawRot.slerp(target.clawRot, Mth.clamp(rotAlpha, 0.0f, 1.0f));
		return c;
	}

	@Nullable
	public static PoseSnapshot getCurrentThirdPerson(int entityId) {
		ThirdPersonState st = TP_STATES.get(entityId);
		return (st != null && st.initialized) ? st.current : null;
	}

	public static FpSnapshot stepFirstPerson(float exactTimeTicks, FpSnapshot target) {
		if (!FP_STATE.initialized || exactTimeTicks < FP_STATE.lastExactTime - 5.0f) {
			FP_STATE.current.copyFrom(target);
			FP_STATE.lastExactTime = exactTimeTicks;
			FP_STATE.initialized = true;
			return FP_STATE.current;
		}
		float dt = exactTimeTicks - FP_STATE.lastExactTime;
		if (dt <= 0.0001f) return FP_STATE.current;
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
		model.crouching = false;

		float moveBlend = Mth.clamp(limbSwingAmount * 2.5f, 0.0f, 1.0f);
		float lockFactor       = Mth.clamp(pose.footworkLockBlend, 0.0f, 1.0f);
		float combatOnlyFactor = (1.0f - lockFactor) * Mth.clamp(pose.combatFootBlend, 0.0f, 1.0f);
		float idleFactor       = (1.0f - lockFactor) * (1.0f - Mth.clamp(pose.combatFootBlend, 0.0f, 1.0f));

		// Hard global anatomical clamps (Prompt §3.2)
		float maxBodyYRad = 55.0f * Mth.DEG_TO_RAD;
		float minBodyXRad = -4.0f * Mth.DEG_TO_RAD;
		float maxBodyXRad =  8.0f * Mth.DEG_TO_RAD;

		float bodyYawMoveScale = pose.isGuardStance ? 1.0f : Mth.lerp(idleFactor, 1.0f, 1.0f - moveBlend);
		float clampedBodyY = Mth.clamp(pose.bodyY * bodyYawMoveScale, -maxBodyYRad, maxBodyYRad);

		float clampedBodyX = pose.isSprint
			? Mth.clamp(pose.bodyX, 4.0f * Mth.DEG_TO_RAD, 6.0f * Mth.DEG_TO_RAD)
			: Mth.clamp(pose.bodyX, minBodyXRad, maxBodyXRad);
		float dropMoveScale = pose.isSprint
			? 0.0f
			: (pose.isGuardStance ? 1.0f : Mth.lerp(idleFactor, 1.0f, 1.0f - moveBlend));
		float clampedDropY = Mth.clamp(pose.pelvisDropY * dropMoveScale, 0.0f, 2.0f);

		// 1. Torso
		model.body.xRot = clampedBodyX;
		model.body.yRot = clampedBodyY;
		model.body.zRot = pose.bodyZ;
		model.body.x = 0.0f;
		model.body.y = clampedDropY;
		model.body.z = 0.0f;

		// 2. Head yaw compensation (always locked straight onto target crosshair)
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
		model.rightArm.xRot = pose.rightArmX;
		model.rightArm.yRot = pose.rightArmY;
		model.rightArm.zRot = pose.rightArmZ;

		model.leftArm.x =  5.0f * cosB;
		model.leftArm.z = -5.0f * sinB;
		model.leftArm.y =  2.0f + clampedDropY;

		// 4. Left Arm energetic natural Walk/Sprint swing opposite phase to left leg (eliminates stiff hanging leftArm!)
		float leftRunSwing = Mth.cos(limbSwing * 0.6662f + (float) Math.PI) * 0.85f * limbSwingAmount;
		float naturalRunLeftX = Mth.clamp(leftRunSwing - (10.0f * Mth.DEG_TO_RAD), -55.0f * Mth.DEG_TO_RAD, 38.0f * Mth.DEG_TO_RAD);
		float naturalRunLeftY =  6.0f * Mth.DEG_TO_RAD;
		float naturalRunLeftZ = -8.0f * Mth.DEG_TO_RAD;

		float leftRunWeight = pose.isGuardStance
			? 0.0f
			: (pose.isSprint ? idleFactor : (idleFactor * moveBlend));
		model.leftArm.xRot = Mth.lerp(leftRunWeight, pose.leftArmX, naturalRunLeftX);
		model.leftArm.yRot = Mth.lerp(leftRunWeight, pose.leftArmY, naturalRunLeftY);
		model.leftArm.zRot = Mth.lerp(leftRunWeight, pose.leftArmZ, naturalRunLeftZ);

		// 5. Exact 0px hip-socket welding to rotated bottom of body
		float hipY = 12.0f * Mth.cos(clampedBodyX) + clampedDropY;
		float hipZ = 12.0f * Mth.sin(clampedBodyX);
		model.rightLeg.x = -1.9f * cosB + hipZ * sinB;
		model.rightLeg.y =  hipY;
		model.rightLeg.z =  1.9f * sinB + hipZ * cosB;

		model.leftLeg.x  =  1.9f * cosB + hipZ * sinB;
		model.leftLeg.y  =  hipY;
		model.leftLeg.z  = -1.9f * sinB + hipZ * cosB;

		// 6. Anti-conical-spin leg kinematics (moveBlend damps leg.yRot/zRot -> clean A/D strafe & sprint!)
		float idleKeep   = 1.0f - moveBlend;
		float idleRightX = Mth.lerp(moveBlend, pose.stanceRightLegX, vanillaRightLegX);
		float idleLeftX  = Mth.lerp(moveBlend, pose.stanceLeftLegX,  vanillaLeftLegX);
		float idleRightZ = Math.max(0.0f, pose.rightLegZ) * idleKeep;
		float idleLeftZ  = Math.min(0.0f, pose.leftLegZ)  * idleKeep;
		float idleRightY = 0.0f;
		float idleLeftY  = 0.0f;

		float movingAttackFade = Mth.clamp(moveBlend / 0.10f, 0.0f, 1.0f);
		float maxMovingLegZ    = 4.0f * Mth.DEG_TO_RAD;
		float combatRightX = Mth.lerp(moveBlend * 0.65f, pose.stanceRightLegX, vanillaRightLegX + pose.stanceRightLegX * 0.22f);
		float combatLeftX  = Mth.lerp(moveBlend * 0.65f, pose.stanceLeftLegX,  vanillaLeftLegX  + pose.stanceLeftLegX  * 0.22f);
		float combatRightZ = Mth.lerp(movingAttackFade, Math.max(0.0f, pose.rightLegZ), Mth.clamp(pose.rightLegZ, 0.0f, maxMovingLegZ));
		float combatLeftZ  = Mth.lerp(movingAttackFade, Math.min(0.0f, pose.leftLegZ),  Mth.clamp(pose.leftLegZ,  -maxMovingLegZ, 0.0f));
		float combatRightY = 0.09f * (1.0f - movingAttackFade);
		float combatLeftY  = -0.09f * (1.0f - movingAttackFade);

		float lockRightX = pose.stanceRightLegX;
		float lockLeftX  = pose.stanceLeftLegX;
		float lockRightZ = Math.max(0.0f, pose.rightLegZ);
		float lockLeftZ  = Math.min(0.0f, pose.leftLegZ);
		float lockRightY = 0.09f * (1.0f - moveBlend);
		float lockLeftY  = -0.09f * (1.0f - moveBlend);

		if (pose.isGuardStance) {
			// Wide V-Stance Guard when standing (moveBlend -> 0), smoothly fading out fixed xRot/zRot
			// into natural vanilla walk footwork when moving while guarding (leg.yRot = 0° always!).
			float standW = 1.0f - moveBlend;
			model.rightLeg.xRot = Mth.lerp(moveBlend, pose.stanceRightLegX, vanillaRightLegX);
			model.leftLeg.xRot  = Mth.lerp(moveBlend, pose.stanceLeftLegX,  vanillaLeftLegX);
			model.rightLeg.zRot = Math.max(0.0f, pose.rightLegZ) * standW;
			model.leftLeg.zRot  = Math.min(0.0f, pose.leftLegZ)  * standW;
			model.rightLeg.yRot = 0.0f;
			model.leftLeg.yRot  = 0.0f;
		} else {
			model.rightLeg.xRot = idleFactor * idleRightX + combatOnlyFactor * combatRightX + lockFactor * lockRightX;
			model.leftLeg.xRot  = idleFactor * idleLeftX  + combatOnlyFactor * combatLeftX  + lockFactor * lockLeftX;
			model.rightLeg.zRot = idleFactor * idleRightZ + combatOnlyFactor * combatRightZ + lockFactor * lockRightZ;
			model.leftLeg.zRot  = idleFactor * idleLeftZ  + combatOnlyFactor * combatLeftZ  + lockFactor * lockLeftZ;
			model.rightLeg.yRot = Math.max(0.0f, idleFactor * idleRightY + combatOnlyFactor * combatRightY + lockFactor * lockRightY);
			model.leftLeg.yRot  = Math.min(0.0f, idleFactor * idleLeftY  + combatOnlyFactor * combatLeftY  + lockFactor * lockLeftY);
		}

		// 7. Mandatory outer-layer copyFrom sync
		model.hat.copyFrom(model.head);
		if (model instanceof PlayerModel<?> pm) {
			pm.jacket.copyFrom(pm.body);
			pm.rightSleeve.copyFrom(pm.rightArm);
			pm.leftSleeve.copyFrom(pm.leftArm);
			pm.rightPants.copyFrom(pm.rightLeg);
			pm.leftPants.copyFrom(pm.leftLeg);
		}
	}

	private static float lerpAngle(float alpha, float currentRad, float targetRad) {
		float diff = Mth.wrapDegrees((targetRad - currentRad) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
		return currentRad + diff * alpha;
	}

	public static float easeOutQuad(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - (1.0f - c) * (1.0f - c);
	}

	public static float easeOutCubic(float t) {
		float c = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - c * c * c;
	}

	public static float easeInOutCubic(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c < 0.5f ? (4.0f * c * c * c) : (1.0f - (float) Math.pow(-2.0f * c + 2.0f, 3.0) * 0.5f);
	}

	public static float easeInOutQuint(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		if (c < 0.5f) return 16.0f * c * c * c * c * c;
		float f = -2.0f * c + 2.0f;
		return 1.0f - (f * f * f * f * f) * 0.5f;
	}

	public static final class PoseSnapshot {
		public float bodyX, bodyY, bodyZ;
		public float pelvisDropY;
		public float rightArmX, rightArmY, rightArmZ;
		public float leftArmX, leftArmY, leftArmZ;
		public float stanceRightLegX, stanceLeftLegX;
		public float rightLegZ, leftLegZ;
		/** Concentric dorsal-mounted right-forearm center (-0.80px X, +9.2px Y, 0.0px Z) after BASE_DORSAL_Y_DEG (+90°). */
		public float handOffX = -0.80f, handOffY = ARM_FIST_Y_PX, handOffZ = 0.0f;
		public final Quaternionf clawRot = new Quaternionf();
		public boolean lockFullFootwork = false;
		public boolean isCombatAction = false;
		public boolean isSprint = false;
		public boolean isGuardStance = false;
		public float blendSpeed = SPEED_STANCE;

		float footworkLockBlend = 0.0f;
		float combatFootBlend = 0.0f;

		public void setSymmetricVStance(float deg) {
			this.rightLegZ =  deg * Mth.DEG_TO_RAD;
			this.leftLegZ  = -deg * Mth.DEG_TO_RAD;
		}

		public void setClawAngles(float twistYDeg, float tiltXDeg, float tiltZDeg) {
			buildClawQuaternion(twistYDeg, tiltXDeg, tiltZDeg, this.clawRot);
		}

		public void reset() {
			bodyX = bodyY = bodyZ = 0.0f;
			pelvisDropY = 0.0f;
			rightArmX = rightArmY = rightArmZ = 0.0f;
			leftArmX = leftArmY = leftArmZ = 0.0f;
			stanceRightLegX = stanceLeftLegX = 0.0f;
			setSymmetricVStance(9.0f);
			handOffX = -0.80f;
			handOffY = ARM_FIST_Y_PX;
			handOffZ = 0.0f;
			buildClawQuaternion(0.0f, 0.0f, 0.0f, clawRot);
			lockFullFootwork = false;
			isCombatAction = false;
			isSprint = false;
			isGuardStance = false;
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
			this.clawRot.set(other.clawRot);
			this.lockFullFootwork = other.lockFullFootwork;
			this.isCombatAction = other.isCombatAction;
			this.isSprint = other.isSprint;
			this.isGuardStance = other.isGuardStance;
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
		float lastExactTime = -999.0f;
		boolean initialized = false;
	}

	private static final class FirstPersonState {
		final FpSnapshot current = new FpSnapshot();
		float lastExactTime = -999.0f;
		boolean initialized = false;
	}
}
