package com.chroniclekeeps.client.sketchfab;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.sketchfab.AbstractSketchfabMob;
import com.chroniclekeeps.entity.sketchfab.CrystalSpiderEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

import static com.chroniclekeeps.client.sketchfab.GeoAnimUtil.addDeg;
import static com.chroniclekeeps.client.sketchfab.GeoAnimUtil.setPos;

/**
 * 60+ FPS GeckoLib 4 GeoModel for {@link CrystalSpiderEntity} (结晶蜘蛛) with full 8-leg tetrapod gait,
 * airborne rear-up pounce ({@code attack}), and crystal detonation pulse ({@code boom}).
 */
public class CrystalSpiderGeoModel extends GeoModel<CrystalSpiderEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/crystal_spider.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/crystal_spider.png");
	private static final ResourceLocation ANIM = ChronicleKeepsMod.id("animations/entity/crystal_spider.animation.json");

	private static final float[] BASE_YAWS = {60.0f, 24.0f, -14.0f, -48.0f};
	private static final String[] R_HIP  = {"leg_r1_hip",  "leg_r2_hip",  "leg_r3_hip",  "leg_r4_hip"};
	private static final String[] R_KNEE = {"leg_r1_knee", "leg_r2_knee", "leg_r3_knee", "leg_r4_knee"};
	private static final String[] R_FOOT = {"leg_r1_foot", "leg_r2_foot", "leg_r3_foot", "leg_r4_foot"};
	private static final String[] L_HIP  = {"leg_l1_hip",  "leg_l2_hip",  "leg_l3_hip",  "leg_l4_hip"};
	private static final String[] L_KNEE = {"leg_l1_knee", "leg_l2_knee", "leg_l3_knee", "leg_l4_knee"};
	private static final String[] L_FOOT = {"leg_l1_foot", "leg_l2_foot", "leg_l3_foot", "leg_l4_foot"};

	@Override public ResourceLocation getModelResource(CrystalSpiderEntity a, GeoRenderer<CrystalSpiderEntity> r) { return MODEL; }
	@Override @Deprecated public ResourceLocation getModelResource(CrystalSpiderEntity a) { return MODEL; }
	@Override public ResourceLocation getTextureResource(CrystalSpiderEntity a, GeoRenderer<CrystalSpiderEntity> r) { return TEXTURE; }
	@Override @Deprecated public ResourceLocation getTextureResource(CrystalSpiderEntity a) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(CrystalSpiderEntity a) { return ANIM; }

	@Override
	public void setCustomAnimations(CrystalSpiderEntity mob, long instanceId, AnimationState<CrystalSpiderEntity> state) {
		super.setCustomAnimations(mob, instanceId, state);
		float pt = state.getPartialTick();
		float ageSec = (mob.tickCount + pt) * 0.05f;
		float dt = mob.consumeClientDt(pt);
		var p = getAnimationProcessor();

		// DEATH (1.2s): Collapses flat to floor while 8 legs curl inward
		float deathSec = mob.getClientDeathSecExact(pt);
		if (deathSec >= 0.0f) {
			float u = AbstractSketchfabMob.easeInOutCubic(deathSec / 0.55f);
			setPos(p.getBone("body"), 0.0f, -5.0f * u, 0.0f);
			addDeg(p.getBone("body"), -10.0f * u, 0.0f, 14.0f * u);
			addDeg(p.getBone("abdomen"), -16.0f * u, 0.0f, 0.0f);
			for (int i = 0; i < 4; i++) {
				addDeg(p.getBone(R_HIP[i]),  0.0f,  BASE_YAWS[i],  26.0f * u);
				addDeg(p.getBone(R_KNEE[i]), 0.0f,  0.0f,         -48.0f * u);
				addDeg(p.getBone(L_HIP[i]),  0.0f, -BASE_YAWS[i], -26.0f * u);
				addDeg(p.getBone(L_KNEE[i]), 0.0f,  0.0f,          48.0f * u);
			}
			return;
		}

		// Exact 0.80s idle & 0.80s walk cycle (matching Sketchfab 24f @ 30fps!)
		float walkW = mob.stepWalkBlend(Mth.clamp(mob.walkAnimation.speed(pt) * 2.8f, 0.0f, 1.0f), dt);
		float walkPhase = mob.stepWalkPhase(dt, Mth.TWO_PI / 0.80f);
		float breath = Mth.sin(ageSec * (Mth.TWO_PI / 0.80f));

		float bodyY = breath * 0.55f * (1.0f - walkW) + Math.abs(Mth.sin(walkPhase)) * 0.65f * walkW;
		float bodyZ = 0.0f;
		float bodyRx = breath * 1.8f;
		float abdoRx = -breath * 3.0f;
		float mandOpen = 6.0f + Math.abs(breath) * 8.0f;

		float frontRearUp = 0.0f;
		float hunkerLift = 0.0f;
		byte act = mob.getClientAction();
		float at = mob.getClientActionTickExact(pt);

		// ATTACK (12t / 0.60s): Airborne rear-up threat -> violent forward lunge (steps/315 -> 316)!
		if (act == CrystalSpiderEntity.ACTION_ATTACK) {
			if (at < 5.0f) {
				float u = AbstractSketchfabMob.easeInOutCubic(at / 5.0f);
				bodyY += 6.2f * u;
				bodyRx = Mth.lerp(u, bodyRx, 20.0f);
				frontRearUp = 44.0f * u;
				mandOpen = 24.0f * u;
			} else if (at < 8.5f) {
				float u = AbstractSketchfabMob.easeOutBack((at - 5.0f) / 3.5f);
				bodyY += Mth.lerp(u, 6.2f, 1.0f);
				bodyZ = -4.2f * u;
				bodyRx = Mth.lerp(u, 20.0f, -14.0f);
				frontRearUp = Mth.lerp(u, 44.0f, -12.0f);
				mandOpen = Mth.lerp(u, 24.0f, 4.0f);
			} else {
				float u = AbstractSketchfabMob.smoothstep((at - 8.5f) / 3.5f);
				bodyY += Mth.lerp(u, 1.0f, 0.0f);
				bodyZ = Mth.lerp(u, -4.2f, 0.0f);
				bodyRx = Mth.lerp(u, -14.0f, 0.0f);
				frontRearUp = Mth.lerp(u, -12.0f, 0.0f);
			}
		}
		// BOOM (15t / 0.73s): Hunkers low compressing all 8 legs + abdomen swells before crystal burst (steps/325)!
		else if (act == CrystalSpiderEntity.ACTION_BOOM) {
			float pulse = Mth.sin(at * 2.5f) * 2.4f;
			if (at < 11.0f) {
				float u = AbstractSketchfabMob.easeInOutCubic(at / 11.0f);
				bodyY = -4.2f * u + pulse * 0.25f;
				abdoRx = -20.0f * u + pulse;
				hunkerLift = 18.0f * u;
				mandOpen = 20.0f * u;
			} else {
				float u = AbstractSketchfabMob.smoothstep((at - 11.0f) / 4.0f);
				bodyY = Mth.lerp(u, -4.2f, 0.0f);
				abdoRx = Mth.lerp(u, -20.0f, 0.0f);
				hunkerLift = Mth.lerp(u, 18.0f, 0.0f);
			}
		}

		setPos(p.getBone("body"), 0.0f, bodyY, bodyZ);
		addDeg(p.getBone("body"), bodyRx, 0.0f, 0.0f);
		addDeg(p.getBone("abdomen"), abdoRx, 0.0f, 0.0f);

		EntityModelData md = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float lookP = (md != null && act == AbstractSketchfabMob.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.headPitch()), -18.0f, 18.0f) : 0.0f;
		float lookY = (md != null && act == AbstractSketchfabMob.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.netHeadYaw()), -28.0f, 28.0f) : 0.0f;
		addDeg(p.getBone("head"), lookP, lookY, 0.0f);
		addDeg(p.getBone("mandible_r"), mandOpen * 0.6f, -mandOpen, 0.0f);
		addDeg(p.getBone("mandible_l"), mandOpen * 0.6f,  mandOpen, 0.0f);

		// Alternating tetrapod 8-leg spider gait (right legs +X_gl: +rz = UP, +ry = FORWARD!)
		for (int i = 0; i < 4; i++) {
			float phaseR = walkPhase + ((i % 2 == 0) ? 0.0f : Mth.PI);
			float phaseL = walkPhase + ((i % 2 == 0) ? Mth.PI : 0.0f);

			float rSwing = Mth.sin(phaseR) * 18.0f * walkW;
			float rLift  = Math.max(0.0f, Mth.cos(phaseR)) * 18.0f * walkW + hunkerLift - breath * 2.2f * (1.0f - walkW);
			float lSwing = Mth.sin(phaseL) * 18.0f * walkW;
			float lLift  = Math.max(0.0f, Mth.cos(phaseL)) * 18.0f * walkW + hunkerLift - breath * 2.2f * (1.0f - walkW);

			float extraFront = (i == 0) ? frontRearUp : 0.0f;

			addDeg(p.getBone(R_HIP[i]),  0.0f,  BASE_YAWS[i] + rSwing + extraFront * 0.35f,  rLift + extraFront);
			addDeg(p.getBone(R_KNEE[i]), 0.0f,  0.0f, -(rLift * 0.55f) - extraFront * 0.35f);
			addDeg(p.getBone(R_FOOT[i]), 0.0f,  0.0f, -(rLift * 0.25f));

			addDeg(p.getBone(L_HIP[i]),  0.0f, -BASE_YAWS[i] - lSwing - extraFront * 0.35f, -lLift - extraFront);
			addDeg(p.getBone(L_KNEE[i]), 0.0f,  0.0f,  (lLift * 0.55f) + extraFront * 0.35f);
			addDeg(p.getBone(L_FOOT[i]), 0.0f,  0.0f,  (lLift * 0.25f));
		}
	}
}
