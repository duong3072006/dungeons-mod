package com.chroniclekeeps.client.creeper;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.creeper.JadeCrownCreeperEntity;
import com.chroniclekeeps.entity.creeper.SmoothCreeperMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * GeckoLib 4 GeoModel + Zero-Allocation 60+ FPS Sub-Tick Procedural Animation for Jade Crown Creeper
 * ({@code chroniclekeeps:jade_crown_creeper}).
 *
 * <p>Verified GeckoLib 4 GL bone rotation rules (entity faces {@code -Z}, left {@code +X_json}, up {@code +Y}):</p>
 * <ul>
 *   <li>{@code setRotX}: {@code +deg} leans top backward ({@code +Z}); {@code -deg} leans top forward ({@code -Z}).
 *       For downward legs ({@code -Y}), {@code +deg} swings forward ({@code -Z}).</li>
 *   <li>{@code setRotY}: for {@code left_tendril} ({@code +X_json}), {@code +deg} sweeps backward ({@code +Z});
 *       for {@code right_tendril} ({@code -X_json}), {@code -deg} sweeps backward ({@code +Z}).</li>
 *   <li>{@code setRotZ}: for upward petals ({@code +Y}), {@code +deg} fans toward mob's LEFT ({@code +X_json});
 *       {@code -deg} fans toward mob's RIGHT ({@code -X_json}). For tendrils, {@code right} lifts with {@code +deg}
 *       and {@code left} lifts with {@code -deg}.</li>
 * </ul>
 */
public final class JadeCrownCreeperGeoModel extends GeoModel<JadeCrownCreeperEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/jade_crown_creeper.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/jade_crown_creeper.png");
	private static final ResourceLocation ANIMATION = ChronicleKeepsMod.id("animations/entity/jade_crown_creeper.animation.json");

	private static final String[] PETAL_BONES = {"petal_1", "petal_2", "petal_3", "petal_4", "petal_5"};
	private static final float[] PETAL_BASE_FAN_DEG = {-56.0f, -28.0f, 0.0f, 28.0f, 56.0f};
	private static final float[] PETAL_BASE_TILT_DEG = {11.0f, 10.5f, 10.0f, 10.5f, 11.0f};
	private static final float[] PETAL_RADIAL_DELAY = {0.90f, 0.45f, 0.0f, 0.45f, 0.90f};
	private static final float[] PETAL_FLARE_MULT = {-1.0f, -0.52f, 0.0f, 0.52f, 1.0f};

	private static final String[] RIGHT_TENDRILS = {"right_tendril_1", "right_tendril_2", "right_tendril_3"};
	private static final String[] LEFT_TENDRILS = {"left_tendril_1", "left_tendril_2", "left_tendril_3"};
	private static final float[] TENDRIL_BASE_SWEEP_DEG = {12.0f, 10.0f, 8.0f};
	private static final float[] TENDRIL_BASE_LIFT_DEG = {5.0f, 0.0f, -6.0f};

	@Override
	public ResourceLocation getModelResource(JadeCrownCreeperEntity animatable, GeoRenderer<JadeCrownCreeperEntity> renderer) {
		return MODEL;
	}

	@Override
	@Deprecated
	public ResourceLocation getModelResource(JadeCrownCreeperEntity animatable) {
		return MODEL;
	}

	@Override
	public ResourceLocation getTextureResource(JadeCrownCreeperEntity animatable, GeoRenderer<JadeCrownCreeperEntity> renderer) {
		return TEXTURE;
	}

	@Override
	@Deprecated
	public ResourceLocation getTextureResource(JadeCrownCreeperEntity animatable) {
		return TEXTURE;
	}

	@Override
	public ResourceLocation getAnimationResource(JadeCrownCreeperEntity animatable) {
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
		JadeCrownCreeperEntity creeper,
		long instanceId,
		AnimationState<JadeCrownCreeperEntity> state
	) {
		super.setCustomAnimations(creeper, instanceId, state);

		float partialTick = state.getPartialTick();
		double exactTicks = SmoothCreeperMath.exactTime(creeper.tickCount, partialTick);
		float ageSec = (float) (exactTicks * 0.05);
		float dtSec = creeper.consumeClientDtSec(partialTick);

		// =====================================================================
		// 1. SMOOTH LOCOMOTION & SWELL PROGRESS (60+ FPS SUB-TICK)
		// =====================================================================
		float rawSpeed = creeper.walkAnimation.speed(partialTick);
		float walkTarget = Mth.clamp(rawSpeed * 1.95f, 0.0f, 1.0f);
		float walkW = creeper.stepClientWalkBlend(walkTarget, dtSec);
		float idleW = 1.0f - walkW * 0.75f;
		float walkPhase = creeper.stepClientWalkPhase(partialTick, 0.56f);

		float swellRaw = Mth.clamp(creeper.getSwelling(partialTick), 0.0f, 1.0f);
		float swellEase = SmoothCreeperMath.smoothstep(swellRaw);

		// Classic Creeper swell expansion + high-frequency pre-detonation vibration on root
		GeoBone root = getAnimationProcessor().getBone("root");
		if (root != null) {
			float pulse = 1.0f + Mth.sin(swellRaw * 100.0f) * swellRaw * 0.016f;
			float s4 = swellRaw * swellRaw * swellRaw * swellRaw;
			float scaleH = (1.0f + s4 * 0.42f) * pulse;
			float scaleV = (1.0f + s4 * 0.10f) / pulse;
			root.setScaleX(scaleH);
			root.setScaleY(scaleV);
			root.setScaleZ(scaleH);
		}

		// =====================================================================
		// 2. BODY (NATURAL ~4° FORWARD LEAN + BREATH + WALK SWAY + FUSE TREMOR)
		// =====================================================================
		float breath = Mth.sin(ageSec * 2.2f);
		float walkSin = Mth.sin(walkPhase);
		float walkBob = Math.abs(walkSin);
		float swellTremorX = Mth.sin(ageSec * 46.0f) * 2.4f * swellEase;
		float swellTremorZ = Mth.cos(ageSec * 52.0f) * 2.8f * swellEase;

		// -4° in GL rotX leans the body gently forward ~4° for lifelike posture
		float bodyRotX = -4.0f + 1.1f * breath * idleW - 2.2f * walkW + swellTremorX;
		float bodyRotY = walkSin * 4.5f * walkW;
		float bodyRotZ = Mth.cos(walkPhase) * 3.0f * walkW + swellTremorZ;

		GeoBone body = getAnimationProcessor().getBone("body");
		if (body != null) {
			body.setPosY(0.14f * breath * idleW + 0.42f * walkBob * walkW);
			setDeg(body, bodyRotX, bodyRotY, bodyRotZ);
		}

		// =====================================================================
		// 3. 4 CREEPER LEGS (CRISP DIAGONAL PAIR GAIT, COUNTER-ROTATED FLAT!)
		// =====================================================================
		float legAmp = 34.0f * walkW;
		float swingA = walkSin * legAmp;
		float swingB = -swingA;
		float counterBodyX = -bodyRotX;
		float counterBodyZ = -bodyRotZ * 0.65f;

		setDeg(getAnimationProcessor().getBone("leg_fl"), counterBodyX + swingA, 0.0f, counterBodyZ);
		setDeg(getAnimationProcessor().getBone("leg_br"), counterBodyX + swingA, 0.0f, counterBodyZ);
		setDeg(getAnimationProcessor().getBone("leg_fr"), counterBodyX + swingB, 0.0f, counterBodyZ);
		setDeg(getAnimationProcessor().getBone("leg_bl"), counterBodyX + swingB, 0.0f, counterBodyZ);

		// =====================================================================
		// 4. HEAD (SLIGHT FORWARD NOD + SMOOTH LOOK + SWELL SHUDDER)
		// =====================================================================
		EntityModelData modelData = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float targetYaw = modelData != null ? Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -48.0f, 48.0f) : 0.0f;
		float targetPitch = modelData != null ? Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -35.0f, 35.0f) : 0.0f;
		creeper.stepClientHeadLook(targetYaw, targetPitch, dtSec);

		GeoBone head = getAnimationProcessor().getBone("head");
		float headRotX = -2.0f - 1.0f * breath * idleW + creeper.getClientHeadPitchDeg() + Mth.sin(ageSec * 56.0f) * 2.2f * swellEase;
		float headRotY = creeper.getClientHeadYawDeg() + Mth.cos(ageSec * 44.0f) * 2.4f * swellEase;
		float headRotZ = -bodyRotZ * 0.45f;
		setDeg(head, headRotX, headRotY, headRotZ);

		// =====================================================================
		// 5. 5 FAN-SPREAD CROWN PETALS (HIDDEN ON CROWNLESS SPLIT CLONES!)
		// =====================================================================
		boolean hideCrown = creeper.isCrownless();
		for (int i = 0; i < PETAL_BONES.length; i++) {
			GeoBone petal = getAnimationProcessor().getBone(PETAL_BONES[i]);
			if (petal == null) {
				continue;
			}
			petal.setHidden(hideCrown);
			if (hideCrown) {
				continue;
			}
			float delay = PETAL_RADIAL_DELAY[i];
			float idleBreathWave = Mth.sin(ageSec * 2.3f - delay);
			float walkFlutter = Mth.sin(walkPhase * 2.0f - delay) * 2.6f * walkW;

			// Swelling: petals flare wide outward & tremble intensely before splitting into 5 Creepers!
			float swellVib = Mth.sin(ageSec * 52.0f + i * 1.15f) * 5.8f * swellEase;
			float swellBackTilt = (12.0f + Math.abs(PETAL_FLARE_MULT[i]) * 8.0f) * swellEase;
			float swellFanSpread = PETAL_FLARE_MULT[i] * 21.0f * swellEase;

			float rotX = PETAL_BASE_TILT_DEG[i] + 3.0f * idleBreathWave * idleW + walkFlutter + swellBackTilt + swellVib * 0.55f;
			float rotY = PETAL_FLARE_MULT[i] * (-8.5f * swellEase + 2.2f * idleBreathWave * idleW);
			float rotZ = PETAL_BASE_FAN_DEG[i] + PETAL_FLARE_MULT[i] * (3.6f * idleBreathWave * idleW) + swellFanSpread + swellVib;

			setDeg(petal, rotX, rotY, rotZ);
		}

		// =====================================================================
		// 6. 6 ASYMMETRIC S-CURVED TENDRILS (SILK BREEZE -> WALK TRAIL -> SWELL TAUT!)
		// =====================================================================
		for (int i = 0; i < 3; i++) {
			float phaseDelay = i * 0.78f;
			float silkWindY = Mth.sin(ageSec * 2.5f - phaseDelay) * (6.5f - i * 1.0f) * idleW;
			float silkWindZ = Mth.cos(ageSec * 2.1f - phaseDelay) * (4.8f - i * 0.7f) * idleW;

			float walkTrail = (18.0f - i * 2.5f) * walkW + Mth.sin(walkPhase - phaseDelay) * 5.5f * walkW;
			float walkLift = Mth.cos(walkPhase - phaseDelay) * 3.5f * walkW;

			// Swelling: tendrils stiffen outward/upward taut & vibrate sharply!
			float swellTightenBack = -10.0f * swellEase;
			float swellLiftUp = (16.0f + i * 3.0f) * swellEase;
			float swellJitter = Mth.sin(ageSec * 58.0f + i * 1.6f) * 5.5f * swellEase;

			float totalSweepBack = TENDRIL_BASE_SWEEP_DEG[i] + walkTrail + swellTightenBack;
			float totalLift = TENDRIL_BASE_LIFT_DEG[i] + silkWindZ + walkLift + swellLiftUp;

			// Right tendrils (-X_json = viewer's LEFT, silver-gray): -rotY sweeps back, +rotZ lifts UP
			GeoBone rTendril = getAnimationProcessor().getBone(RIGHT_TENDRILS[i]);
			setDeg(rTendril,
				swellJitter * 0.45f,
				-(totalSweepBack + silkWindY) + swellJitter * 0.5f,
				totalLift + swellJitter);

			// Left tendrils (+X_json = viewer's RIGHT, emerald jade): +rotY sweeps back, -rotZ lifts UP
			GeoBone lTendril = getAnimationProcessor().getBone(LEFT_TENDRILS[i]);
			setDeg(lTendril,
				-swellJitter * 0.45f,
				(totalSweepBack - silkWindY * 0.85f) - swellJitter * 0.5f,
				-(totalLift - swellJitter));
		}
	}
}
