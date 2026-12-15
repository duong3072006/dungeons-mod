package com.chroniclekeeps.entity.sketchfab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.EnumSet;

/**
 * <b>Glyphid Praetorian ({@code chroniclekeeps:glyphid_praetorian})</b> — Faithful recreation of Z3nsiter's
 * Deep Rock Galactic Glyphid Praetorian (from attached {@code Glyphid_Praetorian.usdz}) featuring:
 * <ul>
 *   <li>Authentic DRG rear glowing acid-abdomen weakspot ({@code 1.6x} bonus damage from behind;
 *       {@code 0.75x} armored carapace reduction from front!).</li>
 *   <li>{@code animation.model.new} (2.13s jaw-roar + white tusk flare cycle), heavy shield-foreleg scuttle,
 *       tusk bite, and short-range corrosive Acid Breath Spray!</li>
 * </ul>
 */
public class GlyphidPraetorianEntity extends AbstractSketchfabMob {
	public static final float HITBOX_WIDTH = 1.85f;
	public static final float HITBOX_HEIGHT = 1.42f;
	public static final float HITBOX_EYE_HEIGHT = 0.72f;

	public static final byte ACTION_BITE       = 1; // 16t crushing jaw & white-tusk snap
	public static final byte ACTION_ACID_SPRAY = 2; // 30t 7-block corrosive neon-lime acid breath cone

	private static final DustParticleOptions ACID_MIST =
		new DustParticleOptions(new Vector3f(0.55f, 1.0f, 0.14f), 1.35f);

	private int biteCd = 0;
	private int sprayCd = 70;

	public GlyphidPraetorianEntity(EntityType<? extends Monster> type, Level level) {
		super(type, level, "animation.glyphid_praetorian.base");
		this.xpReward = 22;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, 140.0D)
			.add(Attributes.ATTACK_DAMAGE, 11.0D)
			.add(Attributes.MOVEMENT_SPEED, 0.26D)
			.add(Attributes.ARMOR, 12.0D)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.85D)
			.add(Attributes.FOLLOW_RANGE, 32.0D)
			.add(Attributes.STEP_HEIGHT, 1.2D);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new PraetorianCombatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.78D));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override protected int getCustomDeathDurationTicks() { return 28; }

	@Override
	public boolean hurt(DamageSource source, float amount) {
		// Authentic DRG Weakspot Mechanic: hits from behind strike the glowing neon-lime acid sac (1.6x)!
		// Frontal hits strike heavy dark-green carapace armor (0.75x)!
		Entity attacker = source.getEntity();
		float adjusted = amount;
		boolean weakspot = false;
		if (attacker != null && !this.level().isClientSide) {
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.yBodyRot).normalize();
			Vec3 toAtk = attacker.position().subtract(this.position());
			Vec3 h = new Vec3(toAtk.x, 0.0, toAtk.z);
			if (h.lengthSqr() > 1.0E-4) {
				double dot = fwd.dot(h.normalize());
				if (dot < -0.25) {
					adjusted = amount * 1.60f;
					weakspot = true;
				} else if (dot > 0.35) {
					adjusted = amount * 0.75f;
				}
			}
		}
		boolean ok = super.hurt(source, adjusted);
		if (ok && weakspot && this.level() instanceof ServerLevel sl) {
			this.playSound(SoundEvents.SLIME_SQUISH, 0.9f, 1.45f);
			Vec3 rear = this.position().subtract(Vec3.directionFromRotation(0.0f, this.yBodyRot).scale(1.1)).add(0.0, 1.0, 0.0);
			sl.sendParticles(ACID_MIST, rear.x, rear.y, rear.z, 8, 0.4, 0.35, 0.4, 0.05);
			sl.sendParticles(ParticleTypes.CRIT, rear.x, rear.y, rear.z, 5, 0.3, 0.3, 0.3, 0.06);
		}
		return ok;
	}

	@Override
	public void die(DamageSource cause) {
		super.die(cause);
		if (this.level() instanceof ServerLevel sl) {
			// Iconic DRG Praetorian death acid cloud burst (brief toxic mist, ZERO block breaking!)
			this.playSound(SoundEvents.SPLASH_POTION_BREAK, 1.3f, 0.75f);
			sl.sendParticles(ACID_MIST, this.getX(), this.getY() + 0.9, this.getZ(), 18, 1.8, 0.6, 1.8, 0.08);
			AABB box = this.getBoundingBox().inflate(3.2, 1.8, 3.2);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof GlyphidPraetorianEntity))) {
				v.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			}
		}
	}

	@Override
	protected void onActionStarted(byte type) {
		if (type == ACTION_BITE) {
			this.playSound(SoundEvents.RAVAGER_ROAR, 0.75f, 1.35f);
		} else if (type == ACTION_ACID_SPRAY) {
			this.playSound(SoundEvents.LLAMA_SPIT, 1.25f, 0.60f);
			this.playSound(SoundEvents.LAVA_EXTINGUISH, 0.9f, 1.25f);
		}
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (this.level().isClientSide) {
			if (this.isAlive() && this.tickCount % 10 == 0) {
				Vec3 rear = this.position().subtract(Vec3.directionFromRotation(0.0f, this.yBodyRot).scale(1.0)).add(0.0, 1.05, 0.0);
				this.level().addParticle(ACID_MIST, rear.x, rear.y, rear.z, 0.0, 0.02, 0.0);
			}
			return;
		}

		if (this.biteCd > 0) this.biteCd--;
		if (this.sprayCd > 0) this.sprayCd--;

		byte act = getActionType();
		if (act == ACTION_NONE) return;
		if (!this.isAlive()) { endAction(); return; }

		advanceServerActionTick();
		ServerLevel sl = (ServerLevel) this.level();
		LivingEntity tgt = this.getTarget();

		if (act == ACTION_BITE) tickBite(sl, tgt);
		else if (act == ACTION_ACID_SPRAY) tickAcidSpray(sl, tgt);

		if (this.actionTick >= this.actionDuration) endAction();
	}

	private void tickBite(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 7) this.getLookControl().setLookAt(tgt, 40.0f, 30.0f);
		if (this.actionTick == 9 && !this.hitApplied) {
			this.hitApplied = true;
			this.playSound(SoundEvents.GENERIC_EAT, 1.1f, 0.65f);
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 c = this.position().add(fwd.scale(1.85)).add(0.0, 0.75, 0.0);
			AABB box = AABB.ofSize(c, 2.8, 1.9, 2.8);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && e != this && !(e instanceof GlyphidPraetorianEntity))) {
				if (v.hurt(this.damageSources().mobAttack(this), 12.0f)) {
					v.push(fwd.x * 0.55, 0.22, fwd.z * 0.55);
					v.hurtMarked = true;
				}
			}
		}
	}

	private void tickAcidSpray(ServerLevel sl, LivingEntity tgt) {
		this.getNavigation().stop();
		if (tgt != null && this.actionTick <= 12) this.getLookControl().setLookAt(tgt, 40.0f, 30.0f);
		if (this.actionTick >= 10 && this.actionTick <= 24 && this.actionTick % 3 == 0) {
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot()).normalize();
			Vec3 mouth = this.position().add(fwd.scale(1.4)).add(0.0, 0.85, 0.0);
			for (int step = 1; step <= 6; step++) {
				Vec3 p = mouth.add(fwd.scale(step * 1.05));
				double spread = 0.22 + step * 0.14;
				sl.sendParticles(ACID_MIST, p.x, p.y, p.z, 3, spread, 0.35, spread, 0.03);
			}
			// Cone corrosive damage tick
			AABB cone = this.getBoundingBox().inflate(7.5, 2.0, 7.5);
			for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, cone,
				e -> e.isAlive() && e != this && !(e instanceof GlyphidPraetorianEntity))) {
				Vec3 toV = v.position().subtract(this.position());
				double d = toV.horizontalDistance();
				if (d > 0.4 && d <= 7.2) {
					double align = fwd.dot(new Vec3(toV.x, 0.0, toV.z).normalize());
					if (align >= 0.72) {
						v.hurt(this.damageSources().magic(), 3.5f);
						v.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));
					}
				}
			}
		}
	}

	@Override protected SoundEvent getAmbientSound() { return SoundEvents.SPIDER_AMBIENT; }
	@Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.RAVAGER_HURT; }
	@Override protected SoundEvent getDeathSound() { return SoundEvents.SPIDER_DEATH; }
	@Override protected void playStepSound(BlockPos pos, BlockState state) { this.playSound(SoundEvents.RAVAGER_STEP, 0.35f, 0.85f); }
	@Override public float getVoicePitch() { return 0.62f + (this.random.nextFloat() - 0.5f) * 0.12f; }

	private static final class PraetorianCombatGoal extends Goal {
		private final GlyphidPraetorianEntity mob;
		private int repath = 0;

		PraetorianCombatGoal(GlyphidPraetorianEntity mob) {
			this.mob = mob;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override public boolean canUse() { return mob.getTarget() != null && mob.getTarget().isAlive(); }
		@Override public boolean canContinueToUse() { return canUse() || mob.getActionType() != ACTION_NONE; }

		@Override
		public void tick() {
			LivingEntity tgt = mob.getTarget();
			if (tgt == null || !tgt.isAlive() || mob.getActionType() != ACTION_NONE) return;
			mob.getLookControl().setLookAt(tgt, 34.0f, 30.0f);
			double dist = mob.distanceTo(tgt);

			if (mob.sprayCd <= 0 && dist >= 3.2 && dist <= 7.2 && mob.getSensing().hasLineOfSight(tgt)) {
				mob.sprayCd = 115;
				mob.startAction(ACTION_ACID_SPRAY, 30);
				return;
			}
			if (mob.biteCd <= 0 && dist <= 3.1) {
				mob.biteCd = 24;
				mob.startAction(ACTION_BITE, 16);
				return;
			}
			if (--repath <= 0) {
				repath = 5;
				mob.getNavigation().moveTo(tgt, 1.08D);
			}
		}
	}
}
