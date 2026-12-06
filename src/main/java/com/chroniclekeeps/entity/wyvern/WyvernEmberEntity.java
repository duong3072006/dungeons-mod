package com.chroniclekeeps.entity.wyvern;

import com.chroniclekeeps.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Cầu lửa nhỏ phóng từ chiêu Phun Tia Lửa Ngắn (`Ember Spit`) của Magma Wyvern:
 * - Độc lập hoàn toàn, KHÔNG phụ thuộc hệ thống VFX Boss.
 * - Chỉ gây sát thương lửa & đốt cháy nhẹ, TUYỆT ĐỐI không phá hủy hay đặt lửa lên block địa hình.
 */
public class WyvernEmberEntity extends Entity {
    private static final EntityDataAccessor<Float> DATA_SCALE =
            SynchedEntityData.defineId(WyvernEmberEntity.class, EntityDataSerializers.FLOAT);

    private Vec3 velocity = Vec3.ZERO;
    private float damage = 8.5f;
    private int maxLifeTicks = 60;
    @Nullable
    private UUID ownerUuid;

    public WyvernEmberEntity(EntityType<? extends WyvernEmberEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static WyvernEmberEntity spawn(ServerLevel level, LivingEntity owner, Vec3 origin, Vec3 velocity, float damage) {
        WyvernEmberEntity ember = new WyvernEmberEntity(ModEntities.WYVERN_EMBER, level);
        ember.setPos(origin.x, origin.y, origin.z);
        ember.velocity = velocity;
        ember.setDeltaMovement(velocity);
        ember.damage = damage;
        ember.ownerUuid = owner.getUUID();
        ember.entityData.set(DATA_SCALE, 0.55f);
        level.addFreshEntity(ember);
        return ember;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SCALE, 0.55f);
    }

    public float getEmberScale() {
        return this.entityData.get(DATA_SCALE);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            Vec3 dm = this.getDeltaMovement();
            this.setPos(this.getX() + dm.x, this.getY() + dm.y, this.getZ() + dm.z);
            this.level().addParticle(ParticleTypes.FLAME, this.getX(), this.getY(), this.getZ(), 0.0, 0.015, 0.0);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(ParticleTypes.SMOKE, this.getX(), this.getY(), this.getZ(), 0.0, 0.01, 0.0);
            }
            return;
        }

        // Quỹ đạo cầu lửa nhẹ có trọng lực nhỏ
        this.velocity = this.velocity.add(0.0, -0.012, 0.0);
        this.setDeltaMovement(this.velocity);
        Vec3 next = this.position().add(this.velocity);
        this.setPos(next.x, next.y, next.z);

        ServerLevel serverLevel = (ServerLevel) this.level();
        Entity owner = ownerUuid != null ? serverLevel.getEntity(ownerUuid) : null;

        boolean hitSolid = !serverLevel.getBlockState(this.blockPosition()).getCollisionShape(serverLevel, this.blockPosition()).isEmpty();
        AABB hitBox = this.getBoundingBox().inflate(0.45);
        List<LivingEntity> directHits = serverLevel.getEntitiesOfClass(LivingEntity.class, hitBox,
                e -> e.isAlive() && e != owner && !e.isSpectator());

        if (hitSolid || !directHits.isEmpty() || this.tickCount >= maxLifeTicks) {
            impact(serverLevel, owner, directHits);
            this.discard();
        }
    }

    private void impact(ServerLevel level, @Nullable Entity owner, List<LivingEntity> directHits) {
        level.playSound(null, this.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 0.95f, 1.15f);
        level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY(), this.getZ(), 14, 0.35, 0.35, 0.35, 0.06);
        level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY(), this.getZ(), 4, 0.25, 0.25, 0.25, 0.04);

        // Sát thương trong bán kính nhỏ 1.5 block (không phá khối, không tạo lửa mặt đất)
        AABB splashBox = this.getBoundingBox().inflate(1.45);
        List<LivingEntity> victims = directHits.isEmpty()
                ? level.getEntitiesOfClass(LivingEntity.class, splashBox,
                e -> e.isAlive() && e != owner && !e.isSpectator())
                : directHits;

        for (LivingEntity victim : victims) {
            if (owner instanceof LivingEntity livingOwner) {
                victim.hurt(level.damageSources().mobAttack(livingOwner), damage);
            } else {
                victim.hurt(level.damageSources().onFire(), damage);
            }
            victim.igniteForSeconds(4);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
