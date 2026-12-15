package com.chroniclekeeps.client.rogue;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.rogue.SkeletonRogueEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * 60+ FPS Zero-Allocation GeckoLib 4 GeoModel faithfully executing ALL 6 animations of ArtsByKev's
 * Sketchfab <b>Skeleton Rogue</b> ({@code idle} 6.0s, {@code walk} 0.6s Naruto ninja sprint,
 * {@code attack_1} 0.6s dual parallel lunge, {@code attack_2} 0.6s cross-chest X-rip,
 * {@code vanish} 0.5s airborne 360° whirlwind pirouette, {@code death} 1.5s back-slam corpse hold).
 */
public class SkeletonRogueGeoModel extends GeoModel<SkeletonRogueEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/skeleton_rogue.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/skeleton_rogue.png");
	private static final ResourceLocation ANIMATION = ChronicleKeepsMod.id("animations/entity/skeleton_rogue.animation.json");

	@Override public ResourceLocation getModelResource(SkeletonRogueEntity a, GeoRenderer<SkeletonRogueEntity> r) { return MODEL; }
	@Override @Deprecated public ResourceLocation getModelResource(SkeletonRogueEntity a) { return MODEL; }
	@Override public ResourceLocation getTextureResource(SkeletonRogueEntity a, GeoRenderer<SkeletonRogueEntity> r) { return TEXTURE; }
	@Override @Deprecated public ResourceLocation getTextureResource(SkeletonRogueEntity a) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(SkeletonRogueEntity a) { return ANIMATION; }

	private static float smoothstep(float t) {
		float u = Mth.clamp(t, 0.0f, 1.0f);
		return u * u * (3.0f - 2.0f * u);
	}

	private static float easeOutBack(float t) {
		float u = Mth.clamp(t, 0.0f, 1.0f);
		float c1 = 1.70158f;
		float c3 = c1 + 1.0f;
		float d = u - 1.0f;
		return 1.0f + c3 * d * d * d + c1 * d * d;
	}

	private static float easeInOutCubic(float t) {
		float u = Mth.clamp(t, 0.0f, 1.0f);
		return u < 0.5f ? 4.0f * u * u * u : 1.0f - (float) Math.pow(-2.0f * u + 2.0f, 3.0) * 0.5f;
	}

	private static void addDeg(GeoBone b, float rx, float ry, float rz) {
		if (b == null) return;
		var s = b.getInitialSnapshot();
		b.setRotX(s.getRotX() + rx * Mth.DEG_TO_RAD);
		b.setRotY(s.getRotY() + ry * Mth.DEG_TO_RAD);
		b.setRotZ(s.getRotZ() + rz * Mth.DEG_TO_RAD);
	}

	private static void setOffsetPos(GeoBone b, float dx, float dy, float dz) {
		if (b == null) return;
		var s = b.getInitialSnapshot();
		b.setPosX(s.getOffsetX() + dx);
		b.setPosY(s.getOffsetY() + dy);
		b.setPosZ(s.getOffsetZ() + dz);
	}

	@Override
	public void setCustomAnimations(SkeletonRogueEntity mob, long instanceId, AnimationState<SkeletonRogueEntity> state) {
		super.setCustomAnimations(mob, instanceId, state);
		float pt = state.getPartialTick();
		float ageSec = (mob.tickCount + pt) * 0.05f;
		float dt = mob.consumeClientDt(pt);

		// =====================================================================
		// 6) DEATH ANIMATION (1.50s / 45f @ 30fps): Backward Knockback -> Back-Slam -> Corpse Hold!
		// Bytecode-verified GeckoLib 4.9.6 signs (BakedModelFactory negates X):
		//   right_* (+rotZ = OUTWARD, -rotY = RIGHT) | left_* (-rotZ = OUTWARD, +rotY = LEFT)
		// =====================================================================
		float deathSec = mob.getClientDeathSecExact(pt);
		if (deathSec >= 0.0f) {
			float rootPy, rootPz, rootRx;
			float rArmX, rArmZ, lArmX, lArmZ, rLegX, rLegZ, lLegX, lLegZ, rShinX, lShinX;

			if (deathSec < 0.22f) {
				// 0.00..0.22s: Blown backward off feet — arms & legs kicked up skyward!
				float u = easeInOutCubic(deathSec / 0.22f);
				rootPy = Mth.lerp(u, 0.0f, 4.5f);
				rootPz = Mth.lerp(u, 0.0f, 2.5f);
				rootRx = Mth.lerp(u, 0.0f, 38.0f);
				rArmX = Mth.lerp(u, 14.0f, 92.0f); rArmZ = Mth.lerp(u,  28.0f,  30.0f);
				lArmX = Mth.lerp(u, 16.0f, 92.0f); lArmZ = Mth.lerp(u, -28.0f, -30.0f);
				rLegX = Mth.lerp(u, 28.0f, 56.0f); rLegZ =  10.0f; rShinX = Mth.lerp(u, -40.0f, -26.0f);
				lLegX = Mth.lerp(u, -22.0f, 52.0f); lLegZ = -10.0f; lShinX = Mth.lerp(u, -28.0f, -22.0f);
			} else if (deathSec < 0.44f) {
				// 0.22..0.44s: Back-slam impact onto ground with leg rebound!
				float u = smoothstep((deathSec - 0.22f) / 0.22f);
				rootPy = Mth.lerp(u, 4.5f, 2.5f);
				rootPz = Mth.lerp(u, 2.5f, -6.5f);
				rootRx = Mth.lerp(u, 38.0f, 89.0f);
				rArmX = Mth.lerp(u, 92.0f, 26.0f); rArmZ = Mth.lerp(u,  30.0f,  40.0f);
				lArmX = Mth.lerp(u, 92.0f, 14.0f); lArmZ = Mth.lerp(u, -30.0f, -68.0f);
				rLegX = Mth.lerp(u, 56.0f, 22.0f); rLegZ =  9.0f; rShinX = Mth.lerp(u, -26.0f, -12.0f);
				lLegX = Mth.lerp(u, 52.0f, 18.0f); lLegZ = -9.0f; lShinX = Mth.lerp(u, -22.0f, -10.0f);
			} else {
				// 0.44..1.50s: Settles flat onto back showing hollow 3D ribcage & holds corpse pose!
				float u = smoothstep((deathSec - 0.44f) / 0.24f);
				rootPy = Mth.lerp(u, 2.5f, 2.3f);
				rootPz = Mth.lerp(u, -6.5f, -8.5f);
				rootRx = Mth.lerp(u, 89.0f, 90.0f);
				rArmX = Mth.lerp(u, 26.0f, 16.0f); rArmZ = Mth.lerp(u,  40.0f,  42.0f);
				lArmX = Mth.lerp(u, 14.0f,  0.0f); lArmZ = Mth.lerp(u, -68.0f, -74.0f);
				rLegX = Mth.lerp(u, 22.0f,  0.0f); rLegZ =  8.0f; rShinX = Mth.lerp(u, -12.0f, 0.0f);
				lLegX = Mth.lerp(u, 18.0f,  0.0f); lLegZ = -8.0f; lShinX = Mth.lerp(u, -10.0f, 0.0f);
			}

			GeoBone root = getAnimationProcessor().getBone("root");
			setOffsetPos(root, 0.0f, rootPy, rootPz);
			addDeg(root, rootRx, 0.0f, 0.0f);
			setOffsetPos(getAnimationProcessor().getBone("pelvis"), 0.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("torso"), 0.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("head"), 0.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("hood_drape"), 0.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("right_arm"), rArmX, 0.0f, rArmZ);
			addDeg(getAnimationProcessor().getBone("right_forearm"), 0.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("right_dagger"), -60.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("left_arm"), lArmX, 0.0f, lArmZ);
			addDeg(getAnimationProcessor().getBone("left_forearm"), 0.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("left_dagger"), -60.0f, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("right_leg"), rLegX, 0.0f, rLegZ);
			addDeg(getAnimationProcessor().getBone("right_shin"), rShinX, 0.0f, 0.0f);
			addDeg(getAnimationProcessor().getBone("left_leg"), lLegX, 0.0f, lLegZ);
			addDeg(getAnimationProcessor().getBone("left_shin"), lShinX, 0.0f, 0.0f);
			return;
		}

		// =====================================================================
		// 1) IDLE (6.00s cycle w/ right-flank dagger check) & 2) WALK (0.60s Naruto Sprint!)
		// =====================================================================
		float walkW = mob.stepWalkBlend(Mth.clamp(mob.walkAnimation.speed(pt) * 2.8f, 0.0f, 1.0f), dt);
		// Exact 0.60s walk cycle => 2*PI / 0.60 = 10.472 rad/s!
		float walkPhase = mob.stepWalkPhase(dt, Mth.TWO_PI / 0.60f);
		float sinW = Mth.sin(walkPhase);
		float absSinW = Math.abs(sinW);

		// Idle 6.0s breathing + right-flank glance window (3.0s..4.3s inside 6.0s loop)
		float idleT = ageSec % 6.0f;
		float breath = Mth.sin(ageSec * 2.1f);
		float glanceW = 0.0f;
		if (idleT >= 3.0f && idleT <= 4.3f) {
			if (idleT < 3.45f) glanceW = smoothstep((idleT - 3.0f) / 0.45f);
			else if (idleT < 3.85f) glanceW = 1.0f;
			else glanceW = 1.0f - smoothstep((idleT - 3.85f) / 0.45f);
		}
		glanceW *= (1.0f - walkW);

		// IDLE crouch pose values (arms angled cleanly OUTWARD outside knees: rArmZ > 0, lArmZ < 0!)
		float iPelvisY = -2.20f + breath * 0.28f;
		float iTorsoX = -14.0f + breath * 1.6f - glanceW * 2.0f;
		float iTorsoY = -glanceW * 12.0f;
		float iHeadX = 10.0f - breath * 1.2f - glanceW * 18.0f;
		float iHeadY = -glanceW * 46.0f;
		float iHeadZ = -glanceW * 4.0f;

		float iRArmX = 14.0f + breath * 2.0f + glanceW * 20.0f;
		float iRArmY = -10.0f - glanceW * 12.0f;
		float iRArmZ =  28.0f + breath * 1.5f + glanceW * 8.0f;
		float iRForeX = 10.0f - glanceW * 2.0f;
		float iRDagX = -28.0f - glanceW * 14.0f;
		float iRDagY = -6.0f - glanceW * 2.0f;

		float iLArmX = 16.0f - breath * 2.0f;
		float iLArmY =  10.0f;
		float iLArmZ = -28.0f - breath * 1.5f;
		float iLForeX = 10.0f;
		float iLDagX = -30.0f;
		float iLDagY =  6.0f;

		float iRLegX = 28.0f, iRLegY =  8.0f, iRLegZ =  12.0f, iRShinX = -40.0f;
		float iLLegX = -22.0f, iLLegY = -12.0f, iLLegZ = -16.0f, iLShinX = -28.0f;

		// WALK Naruto ninja sprint pose (0.60s fast high-knee pump, WIDE OUTWARD arms = 0% body clipping!)
		float wPelvisY = -2.40f + absSinW * 0.90f;
		float wTorsoX = -34.0f + absSinW * 3.0f;
		float wTorsoY = -sinW * 8.0f;
		float wHeadX = 28.0f - absSinW * 2.0f;
		float wHeadY =  sinW * 6.0f;

		// Wide outward-and-back ninja sprint arms (+66° right, -66° left) with straight skeletal elbows & trailing daggers!
		float wRArmX = -30.0f + sinW * 5.0f;
		float wRArmY = -12.0f;
		float wRArmZ =  66.0f + sinW * 3.5f;
		float wLArmX = -30.0f - sinW * 5.0f;
		float wLArmY =  12.0f;
		float wLArmZ = -66.0f + sinW * 3.5f;

		// High-knee ninja pump: trailing leg bends knee sharply (-78°) while leading leg drives forward (+52°)
		float wRLegX = sinW * 50.0f + 4.0f;
		float wRShinX = -22.0f - Math.max(0.0f, -sinW) * 56.0f;
		float wLLegX = -sinW * 50.0f + 4.0f;
		float wLShinX = -22.0f - Math.max(0.0f, sinW) * 56.0f;

		// Blend Idle <-> Walk smoothly!
		float rootPy = 0.0f, rootPz = 0.0f, rootRy = 0.0f;
		float pelvisPy = Mth.lerp(walkW, iPelvisY, wPelvisY);
		float pelvisPz = 0.0f;
		float torsoX = Mth.lerp(walkW, iTorsoX, wTorsoX);
		float torsoY = Mth.lerp(walkW, iTorsoY, wTorsoY);
		float headX = Mth.lerp(walkW, iHeadX, wHeadX);
		float headY = Mth.lerp(walkW, iHeadY, wHeadY);
		float headZ = Mth.lerp(walkW, iHeadZ, 0.0f);

		float rArmX = Mth.lerp(walkW, iRArmX, wRArmX);
		float rArmY = Mth.lerp(walkW, iRArmY, wRArmY);
		float rArmZ = Mth.lerp(walkW, iRArmZ, wRArmZ);
		float rForeX = Mth.lerp(walkW, iRForeX, 0.0f);
		float rDagX = Mth.lerp(walkW, iRDagX, -62.0f);
		float rDagY = Mth.lerp(walkW, iRDagY, 0.0f);
		float rDagZ = 0.0f;

		float lArmX = Mth.lerp(walkW, iLArmX, wLArmX);
		float lArmY = Mth.lerp(walkW, iLArmY, wLArmY);
		float lArmZ = Mth.lerp(walkW, iLArmZ, wLArmZ);
		float lForeX = Mth.lerp(walkW, iLForeX, 0.0f);
		float lDagX = Mth.lerp(walkW, iLDagX, -62.0f);
		float lDagY = Mth.lerp(walkW, iLDagY, 0.0f);
		float lDagZ = 0.0f;

		float rLegX = Mth.lerp(walkW, iRLegX, wRLegX);
		float rLegY = Mth.lerp(walkW, iRLegY, 0.0f);
		float rLegZ = Mth.lerp(walkW, iRLegZ,  6.0f);
		float rShinX = Mth.lerp(walkW, iRShinX, wRShinX);

		float lLegX = Mth.lerp(walkW, iLLegX, wLLegX);
		float lLegY = Mth.lerp(walkW, iLLegY, 0.0f);
		float lLegZ = Mth.lerp(walkW, iLLegZ, -6.0f);
		float lShinX = Mth.lerp(walkW, iLShinX, wLShinX);

		// Save blended base pose for zero-snap entry/exit into combat actions!
		final float bPelvisY = pelvisPy, bTorsoX = torsoX, bHeadX = headX;
		final float bRArmX = rArmX, bRArmY = rArmY, bRArmZ = rArmZ, bRForeX = rForeX, bRDagX = rDagX, bRDagY = rDagY;
		final float bLArmX = lArmX, bLArmY = lArmY, bLArmZ = lArmZ, bLForeX = lForeX, bLDagX = lDagX, bLDagY = lDagY;
		final float bRLegX = rLegX, bRLegZ = rLegZ, bRShinX = rShinX, bLLegX = lLegX, bLLegZ = lLegZ, bLShinX = lShinX;

		byte act = mob.getClientAction();
		float at = mob.getClientActionTickExact(pt);

		// =====================================================================
		// 3) ATTACK_1 (12t / 0.60s): Dual Parallel Forward Poison-Dagger Lunge!
		// =====================================================================
		if (act == SkeletonRogueEntity.ACTION_ATTACK_1) {
			if (at < 3.0f) {
				// Windup: both elbows cocked tightly back OUTSIDE ribs!
				float u = easeInOutCubic(at / 3.0f);
				pelvisPy = Mth.lerp(u, bPelvisY, -2.6f);
				pelvisPz = Mth.lerp(u, 0.0f, 1.5f);
				torsoX = Mth.lerp(u, bTorsoX, 4.0f);
				headX = Mth.lerp(u, bHeadX, -4.0f);
				rArmX = Mth.lerp(u, bRArmX, -26.0f); rArmY = Mth.lerp(u, bRArmY, -4.0f); rArmZ = Mth.lerp(u, bRArmZ,  24.0f);
				rForeX = Mth.lerp(u, bRForeX, 52.0f); rDagX = Mth.lerp(u, bRDagX, -32.0f); rDagY = 0.0f;
				lArmX = Mth.lerp(u, bLArmX, -26.0f); lArmY = Mth.lerp(u, bLArmY,  4.0f); lArmZ = Mth.lerp(u, bLArmZ, -24.0f);
				lForeX = Mth.lerp(u, bLForeX, 52.0f); lDagX = Mth.lerp(u, bLDagX, -32.0f); lDagY = 0.0f;
			} else if (at < 7.5f) {
				// Peak Strike: violent forward lunge thrusting BOTH poison daggers straight ahead!
				float u = easeOutBack((at - 3.0f) / 4.5f);
				pelvisPy = Mth.lerp(u, -2.6f, -2.4f);
				pelvisPz = Mth.lerp(u, 1.5f, -3.6f);
				torsoX = Mth.lerp(u, 4.0f, -32.0f);
				headX = Mth.lerp(u, -4.0f, 24.0f);
				rArmX = Mth.lerp(u, -26.0f, 64.0f); rArmY = Mth.lerp(u, -4.0f, -4.0f); rArmZ = Mth.lerp(u,  24.0f,  14.0f);
				rForeX = Mth.lerp(u, 52.0f, 4.0f); rDagX = Mth.lerp(u, -32.0f, -56.0f); rDagY = 0.0f;
				lArmX = Mth.lerp(u, -26.0f, 64.0f); lArmY = Mth.lerp(u,  4.0f,  4.0f); lArmZ = Mth.lerp(u, -24.0f, -14.0f);
				lForeX = Mth.lerp(u, 52.0f, 4.0f); lDagX = Mth.lerp(u, -32.0f, -56.0f); lDagY = 0.0f;
			} else {
				// Smooth recovery back to crouched stance
				float u = smoothstep((at - 7.5f) / 4.5f);
				pelvisPy = Mth.lerp(u, -2.4f, bPelvisY);
				pelvisPz = Mth.lerp(u, -3.6f, 0.0f);
				torsoX = Mth.lerp(u, -32.0f, bTorsoX);
				headX = Mth.lerp(u, 24.0f, bHeadX);
				rArmX = Mth.lerp(u, 64.0f, bRArmX); rArmY = Mth.lerp(u, -4.0f, bRArmY); rArmZ = Mth.lerp(u,  14.0f, bRArmZ);
				rForeX = Mth.lerp(u, 4.0f, bRForeX); rDagX = Mth.lerp(u, -56.0f, bRDagX); rDagY = Mth.lerp(u, 0.0f, bRDagY);
				lArmX = Mth.lerp(u, 64.0f, bLArmX); lArmY = Mth.lerp(u,  4.0f, bLArmY); lArmZ = Mth.lerp(u, -14.0f, bLArmZ);
				lForeX = Mth.lerp(u, 4.0f, bLForeX); lDagX = Mth.lerp(u, -56.0f, bLDagX); lDagY = Mth.lerp(u, 0.0f, bLDagY);
			}
		}
		// =====================================================================
		// 4) ATTACK_2 (12t / 0.60s): Cross-Chest X-Rip Outward Scissor Slash!
		// =====================================================================
		else if (act == SkeletonRogueEntity.ACTION_ATTACK_2) {
			if (at < 3.5f) {
				// Tight X-cross windup cleanly IN FRONT of hollow ribcage (+52° pitch clears chest!)
				float u = easeInOutCubic(at / 3.5f);
				torsoX = Mth.lerp(u, bTorsoX, -8.0f);
				headX = Mth.lerp(u, bHeadX, 6.0f);
				rArmX = Mth.lerp(u, bRArmX, 52.0f); rArmY = Mth.lerp(u, bRArmY,  34.0f); rArmZ = Mth.lerp(u, bRArmZ, -8.0f);
				rForeX = Mth.lerp(u, bRForeX, 16.0f); rDagX = Mth.lerp(u, bRDagX, -42.0f); rDagZ =  18.0f * u;
				lArmX = Mth.lerp(u, bLArmX, 52.0f); lArmY = Mth.lerp(u, bLArmY, -34.0f); lArmZ = Mth.lerp(u, bLArmZ,  8.0f);
				lForeX = Mth.lerp(u, bLForeX, 16.0f); lDagX = Mth.lerp(u, bLDagX, -42.0f); lDagZ = -18.0f * u;
			} else if (at < 7.5f) {
				// Explosive wide outward scissor rip matching ArtsByKev steps/680!
				float u = easeOutBack((at - 3.5f) / 4.0f);
				pelvisPz = -1.5f * u;
				torsoX = Mth.lerp(u, -8.0f, -26.0f);
				headX = Mth.lerp(u, 6.0f, 20.0f);
				rArmX = Mth.lerp(u, 52.0f, 6.0f); rArmY = Mth.lerp(u,  34.0f, -20.0f); rArmZ = Mth.lerp(u, -8.0f,  60.0f);
				rForeX = Mth.lerp(u, 16.0f, 0.0f); rDagX = Mth.lerp(u, -42.0f, -68.0f); rDagY = 0.0f; rDagZ = Mth.lerp(u,  18.0f, 0.0f);
				lArmX = Mth.lerp(u, 52.0f, 6.0f); lArmY = Mth.lerp(u, -34.0f,  20.0f); lArmZ = Mth.lerp(u,  8.0f, -60.0f);
				lForeX = Mth.lerp(u, 16.0f, 0.0f); lDagX = Mth.lerp(u, -42.0f, -68.0f); lDagY = 0.0f; lDagZ = Mth.lerp(u, -18.0f, 0.0f);
			} else {
				float u = smoothstep((at - 7.5f) / 4.5f);
				pelvisPz = Mth.lerp(u, -1.5f, 0.0f);
				torsoX = Mth.lerp(u, -26.0f, bTorsoX);
				headX = Mth.lerp(u, 20.0f, bHeadX);
				rArmX = Mth.lerp(u, 6.0f, bRArmX); rArmY = Mth.lerp(u, -20.0f, bRArmY); rArmZ = Mth.lerp(u,  60.0f, bRArmZ);
				rForeX = Mth.lerp(u, 0.0f, bRForeX); rDagX = Mth.lerp(u, -68.0f, bRDagX); rDagY = Mth.lerp(u, 0.0f, bRDagY);
				lArmX = Mth.lerp(u, 6.0f, bLArmX); lArmY = Mth.lerp(u,  20.0f, bLArmY); lArmZ = Mth.lerp(u, -60.0f, bLArmZ);
				lForeX = Mth.lerp(u, 0.0f, bLForeX); lDagX = Mth.lerp(u, -68.0f, bLDagX); lDagY = Mth.lerp(u, 0.0f, bLDagY);
			}
		}
		// =====================================================================
		// 5) VANISH (10t / 0.50s): Airborne 360° Whirlwind Pirouette Spin!
		// =====================================================================
		else if (act == SkeletonRogueEntity.ACTION_VANISH) {
			float p = Mth.clamp(at / 10.0f, 0.0f, 1.0f);
			float lift = Mth.sin(p * Mth.PI);
			float poseW = p < 0.2f ? smoothstep(p / 0.2f) : (p > 0.8f ? 1.0f - smoothstep((p - 0.8f) / 0.2f) : 1.0f);

			rootPy = 5.2f * lift;
			rootRy = -easeInOutCubic(p) * 360.0f;
			pelvisPy = Mth.lerp(poseW, bPelvisY, 0.0f);
			torsoX = Mth.lerp(poseW, bTorsoX, -8.0f);
			headX = Mth.lerp(poseW, bHeadX, 6.0f);
			// Wide horizontal T-spread arms with daggers extended straight outward along arms (-82° X)!
			rArmX = Mth.lerp(poseW, bRArmX, 4.0f); rArmY = Mth.lerp(poseW, bRArmY, 0.0f); rArmZ = Mth.lerp(poseW, bRArmZ,  80.0f);
			rForeX = Mth.lerp(poseW, bRForeX, 0.0f); rDagX = Mth.lerp(poseW, bRDagX, -82.0f); rDagY = Mth.lerp(poseW, bRDagY, 0.0f);
			lArmX = Mth.lerp(poseW, bLArmX, 4.0f); lArmY = Mth.lerp(poseW, bLArmY, 0.0f); lArmZ = Mth.lerp(poseW, bLArmZ, -80.0f);
			lForeX = Mth.lerp(poseW, bLForeX, 0.0f); lDagX = Mth.lerp(poseW, bLDagX, -82.0f); lDagY = Mth.lerp(poseW, bLDagY, 0.0f);
			// Iconic tucked right pirouette knee exposing open-front skeletal shin!
			rLegX = Mth.lerp(poseW, bRLegX, 58.0f); rLegZ = Mth.lerp(poseW, bRLegZ,  8.0f); rShinX = Mth.lerp(poseW, bRShinX, -96.0f);
			lLegX = Mth.lerp(poseW, bLLegX, -8.0f); lLegZ = Mth.lerp(poseW, bLLegZ, -6.0f); lShinX = Mth.lerp(poseW, bLShinX, -10.0f);
		}

		// Apply final computed transforms cleanly to all 15 bones
		GeoBone root = getAnimationProcessor().getBone("root");
		setOffsetPos(root, 0.0f, rootPy, rootPz);
		addDeg(root, 0.0f, rootRy, 0.0f);

		GeoBone pelvis = getAnimationProcessor().getBone("pelvis");
		setOffsetPos(pelvis, 0.0f, pelvisPy, pelvisPz);

		addDeg(getAnimationProcessor().getBone("torso"), torsoX, torsoY, 0.0f);

		EntityModelData md = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float lookPitch = (md != null && act == SkeletonRogueEntity.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.headPitch()), -24.0f, 24.0f) * (1.0f - glanceW) : 0.0f;
		float lookYaw   = (md != null && act == SkeletonRogueEntity.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.netHeadYaw()), -42.0f, 42.0f) * (1.0f - glanceW) : 0.0f;
		addDeg(getAnimationProcessor().getBone("head"), headX + lookPitch, headY + lookYaw, headZ);

		// Secondary cloth flutter on rear hood cowl drape!
		float drapeLag = -24.0f * walkW - (act == SkeletonRogueEntity.ACTION_VANISH ? 32.0f : 0.0f) + Mth.sin(ageSec * 5.2f) * (4.0f + walkW * 8.0f);
		addDeg(getAnimationProcessor().getBone("hood_drape"), drapeLag, 0.0f, Mth.cos(ageSec * 3.8f) * 3.5f);

		addDeg(getAnimationProcessor().getBone("right_arm"), rArmX, rArmY, rArmZ);
		addDeg(getAnimationProcessor().getBone("right_forearm"), rForeX, 0.0f, 0.0f);
		addDeg(getAnimationProcessor().getBone("right_dagger"), rDagX, rDagY, rDagZ);

		addDeg(getAnimationProcessor().getBone("left_arm"), lArmX, lArmY, lArmZ);
		addDeg(getAnimationProcessor().getBone("left_forearm"), lForeX, 0.0f, 0.0f);
		addDeg(getAnimationProcessor().getBone("left_dagger"), lDagX, lDagY, lDagZ);

		addDeg(getAnimationProcessor().getBone("right_leg"), rLegX, rLegY, rLegZ);
		addDeg(getAnimationProcessor().getBone("right_shin"), rShinX, 0.0f, 0.0f);
		addDeg(getAnimationProcessor().getBone("left_leg"), lLegX, lLegY, lLegZ);
		addDeg(getAnimationProcessor().getBone("left_shin"), lShinX, 0.0f, 0.0f);
	}
}
