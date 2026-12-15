package com.chroniclekeeps.entity.wyvern;

import com.chroniclekeeps.entity.wyvern.WyvernAnimMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.SpawnGroupData;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;

/**
 * SINH VẬT THƯỜNG (MOB — KHÔNG PHẢI BOSS): Hỏa Diệm Long Wyvern (`chroniclekeeps:magma_wyvern`).
 * - Kế thừa trực tiếp `Monster` + `GeoEntity`, tách biệt 100% khỏi toàn bộ hệ thống Boss & vũ khí hiện có.
 * - KHÔNG có `ServerBossEvent`, KHÔNG có BossBar, KHÔNG có Phase/Arena/Music.
 * - Chỉ số sinh vật mạnh thông thường: 120 HP, 10 sát thương, miễn lửa & sát thương rơi.
 * - Hành vi tự nhiên: đi bộ 2 chân trên đất (`Walk`), cất cánh bay/lượn (`Fly` / `Glide`),
 *   đớp cắn cận chiến (`Bite`) và phun 1 cầu lửa nhỏ không phá khối (`Ember Spit`).
 */
public class MagmaWyvernEntity extends Monster implements GeoEntity {
    public static final float RENDER_SCALE = 1.15f;
    public static final float HITBOX_WIDTH = 1.85f;
    public static final float HITBOX_HEIGHT = 2.45f;
    public static final float HITBOX_EYE_HEIGHT = 2.05f;

    // --- Trạng thái bay ---
    public static final int FLIGHT_GROUND = 0;
    public static final int FLIGHT_FLY = 1;
    public static final int FLIGHT_GLIDE = 2;

    // --- Hành động tấn công cơ bản (Mob thường) ---
    public static final int ACTION_NONE = 0;
    public static final int ACTION_BITE = 1;
    public static final int ACTION_EMBER_SPIT = 2;

    public static final int BITE_DURATION_TICKS = 16;       // 0.80s
    public static final int EMBER_SPIT_DURATION_TICKS = 22; // 1.10s

    // --- Kỹ năng Khạc Lửa (Magma Breath) ---
    public static final int BREATH_NONE = 0;
    public static final int BREATH_CHARGE = 1;
    public static final int BREATH_FIRING = 2;
    public static final int BREATH_RECOVER = 3;

    public static final int BREATH_CHARGE_TICKS = 14;         // 0.70s
    public static final int BREATH_FIRING_TICKS = 20;         // 1.00s
    public static final int BREATH_RECOVER_TICKS = 10;        // 0.50s
    public static final int BREATH_COOLDOWN_MIN_TICKS = 360;  // 18.0s
    public static final int BREATH_COOLDOWN_EXTRA_TICKS = 101; // +0..100 => 360..460 ticks (18.0s - 23.0s)
    public static final double BREATH_MIN_RANGE = 5.0;
    public static final double BREATH_MAX_RANGE = 18.0;
    public static final float BREATH_MAX_TURN_DEG_PER_TICK = 2.8f;

    @FunctionalInterface
    public interface ClientDistSqProvider {
        double getLocalPlayerDistSq(MagmaWyvernEntity entity);
    }

    private static volatile @Nullable ClientDistSqProvider clientDistSqProvider = null;

    public static void setClientDistSqProvider(@Nullable ClientDistSqProvider provider) {
        clientDistSqProvider = provider;
    }

    private static final RawAnimation BASE_ANIM = RawAnimation.begin().thenLoop("animation.magma_wyvern.base");

    private static final EntityDataAccessor<Integer> DATA_FLIGHT_MODE =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_TYPE =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION_NONCE =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_MOUTH_GLOW =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.FLOAT);

    // SynchedEntityData cho kỹ năng Khạc Lửa (đồng bộ pha, tick & điểm va chạm impactPos)
    private static final EntityDataAccessor<Integer> DATA_BREATH_PHASE =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BREATH_TICKS =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_BREATH_TARGET_X =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_BREATH_TARGET_Y =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_BREATH_TARGET_Z =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_BREATH_IMPACTED =
            SynchedEntityData.defineId(MagmaWyvernEntity.class, EntityDataSerializers.BOOLEAN);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    // Server cooldowns
    private int biteCooldown = 0;
    private int spitCooldown = 40;
    private int breathCooldown = 50;
    private int breathStaggerDelay = 0;
    private int flightCooldown = 90;
    private int flightDurationTicks = 0;
    private int flapSoundTimer = 0;

    // Điểm neo trung tâm trên không của bầy sinh tự nhiên vùng núi (null nếu sinh bằng Spawn Egg / /summon)
    @Nullable
    private BlockPos flockHomePos = null;

    // =========================================================================
    // TRẠNG THÁI CLIENT 60+ FPS (ZERO-ALLOCATION PRIMITIVE FIELDS)
    // =========================================================================
    private double clientLastTimeSec = Double.NaN;
    private float clientLastDtSec = 0.0f;
    private float clientFlyBlend = 0.0f;
    private float clientGlideBlend = 0.0f;
    private float clientWalkBlend = 0.0f;
    private float clientBankDeg = 0.0f;
    private float clientHeadYawDeg = 0.0f;
    private float clientHeadPitchDeg = 0.0f;
    private float clientMouthGlow = 0.0f;
    private float clientDeathBlend = 0.0f;
    private float clientBreathAimYawDeg = 0.0f;
    private float clientBreathAimPitchDeg = 0.0f;
    private int clientObservedActionNonce = -1;
    private double clientActionStartTick = -100.0;
    private double clientMouthX = Double.NaN;
    private double clientMouthY = Double.NaN;
    private double clientMouthZ = Double.NaN;
    private int clientMouthUpdateTick = -100;

    public MagmaWyvernEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 24;
        // Khởi tạo độ trễ ngẫu nhiên 40–120 ticks khi sinh ra để bầy không đồng loạt mở màn khạc lửa ngay giây đầu
        this.breathCooldown = 40 + this.random.nextInt(81);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        LivingEntity prev = this.getTarget();
        super.setTarget(target);
        // Khi vừa phát hiện mục tiêu mới -> đảm bảo trễ ngẫu nhiên 40–120 ticks trước lần khạc lửa mở màn
        if (!this.level().isClientSide && prev == null && target != null && target.isAlive()) {
            this.breathCooldown = Math.max(this.breathCooldown, 40 + this.random.nextInt(81));
        }
    }

    public static AttributeSupplier.Builder createWyvernAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 120.0)
                .add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.ARMOR_TOUGHNESS, 2.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.FLYING_SPEED, 0.44)
                .add(Attributes.FOLLOW_RANGE, 36.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FLIGHT_MODE, FLIGHT_GROUND);
        builder.define(DATA_ACTION_TYPE, ACTION_NONE);
        builder.define(DATA_ACTION_NONCE, 0);
        builder.define(DATA_MOUTH_GLOW, 0.0f);
        builder.define(DATA_BREATH_PHASE, BREATH_NONE);
        builder.define(DATA_BREATH_TICKS, 0);
        builder.define(DATA_BREATH_TARGET_X, 0.0f);
        builder.define(DATA_BREATH_TARGET_Y, 0.0f);
        builder.define(DATA_BREATH_TARGET_Z, 0.0f);
        builder.define(DATA_BREATH_IMPACTED, false);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(7.5, 4.0, 7.5);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WyvernBiteGoal(this));
        this.goalSelector.addGoal(2, new MagmaBreathGoal(this));
        this.goalSelector.addGoal(3, new WyvernEmberSpitGoal(this));
        this.goalSelector.addGoal(4, new WyvernHybridCombatMoveGoal(this));
        this.goalSelector.addGoal(5, new FlockSkySoarGoal(this));
        this.goalSelector.addGoal(6, new WyvernGroundStrollGoal(this, 0.85));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0f));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // =========================================================================
    // SPAWN TỰ NHIÊN THEO BẦY 3–4 CON TRÊN BẦU TRỜI VÙNG NÚI & CHỐNG LAG
    // =========================================================================

    /** Dữ liệu dùng chung cho cả bầy 3–4 con khi Vanilla NaturalSpawner sinh theo cụm. */
    public static final class FlockSpawnGroupData implements SpawnGroupData {
        public final BlockPos homePos;
        public final double baseAngle;
        private int memberCount = 0;

        public FlockSpawnGroupData(BlockPos homePos, double baseAngle) {
            this.homePos = homePos.immutable();
            this.baseAngle = baseAngle;
        }

        public int nextMemberIndex() {
            return memberCount++;
        }
    }

    @Nullable
    public BlockPos getFlockHomePos() {
        return this.flockHomePos;
    }

    public boolean hasFlockHome() {
        return this.flockHomePos != null;
    }

    public void setFlockHomePos(@Nullable BlockPos pos) {
        this.flockHomePos = pos != null ? pos.immutable() : null;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel serverLevel) {
            WyvernSpawning.recordKillCooldown(serverLevel, this.blockPosition(), this.flockHomePos);
        }
    }

    @Override
    public int getMaxSpawnClusterSize() {
        return WyvernSpawning.MAX_GROUP_SIZE;
    }

    /**
     * Cho phép xuất hiện cả ban ngày lẫn ban đêm trên đỉnh núi
     * (Monster mặc định trả giá trị âm dưới ánh sáng mặt trời khiến PathfinderMob.checkSpawnRules từ chối).
     */
    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        return 0.0f;
    }

    /**
     * Xác thực một tọa độ mặt đất có phải ĐỊA HÌNH CAO TỰ NHIÊN hợp lệ để sinh bầy Wyvern hay không:
     * <ul>
     *   <li>Bắt buộc thuộc Overworld (không sinh bừa ở Nether/End nếu có mod can thiệp).</li>
     *   <li>Độ cao bề mặt {@code surfaceY >= WyvernSpawning.MIN_HIGH_TERRAIN_Y (92)} và lộ thiên ({@code canSeeSky}).</li>
     *   <li>Bề mặt bên dưới là khối rắn tự nhiên (không phải nước/dung nham/không khí).</li>
     *   <li>Chống trụ 1x1 / skybase nhân tạo: lấy mẫu 4 điểm địa hình lân cận (±8 block theo N/S/E/W),
     *       yêu cầu ít nhất 3/4 điểm đã load có độ cao trung bình {@code >= 84} và ít nhất 1 điểm {@code >= 88}.</li>
     *   <li>Khoảng không trên trời {@code +14..+28} block sạch vật cản để bầy cất cánh thoáng.</li>
     *   <li>Giãn cách mật độ vùng 160 block (tối đa 1 bầy / vùng).</li>
     * </ul>
     */
    public static boolean isValidHighTerrainSpawnSpot(
            ServerLevelAccessor level,
            BlockPos surfacePos,
            boolean requireEmptyRegion
    ) {
        if (level.getLevel().dimension() != Level.OVERWORLD) {
            return false;
        }
        if (WyvernSpawning.isInKillRespawnCooldown(level.getLevel(), surfacePos)) {
            return false;
        }
        int x = surfacePos.getX();
        int z = surfacePos.getZ();
        int surfaceY = surfacePos.getY();

        if (surfaceY < WyvernSpawning.MIN_HIGH_TERRAIN_Y) {
            return false;
        }
        if (surfaceY + 28 >= level.getMaxBuildHeight() - 4) {
            return false;
        }
        if (!level.canSeeSky(surfacePos)) {
            return false;
        }
        if (!level.getFluidState(surfacePos).isEmpty()) {
            return false;
        }

        // Bề mặt ngay dưới chân điểm mẫu phải là khối rắn (hoặc tuyết núi tự nhiên, không sinh trên mặt nước/dung nham)
        BlockPos groundPos = surfacePos.below();
        var groundState = level.getBlockState(groundPos);
        if (groundState.isAir() || !groundState.getFluidState().isEmpty()
                || (groundState.getCollisionShape(level, groundPos).isEmpty() && !groundState.is(BlockTags.SNOW))) {
            return false;
        }

        // Kiểm tra hình thái địa hình cao xung quanh (±8 block) — loại trừ trụ đất 1x1 hay công trình bay giữa đồng bằng
        int loadedSamples = 0;
        int sumY = 0;
        boolean hasHighNeighbor = false;
        int[][] offsets = {{8, 0}, {-8, 0}, {0, 8}, {0, -8}};
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int[] off : offsets) {
            int nx = x + off[0];
            int nz = z + off[1];
            probe.set(nx, surfaceY, nz);
            if (!level.hasChunkAt(probe)) {
                continue;
            }
            int ny = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, nx, nz);
            sumY += ny;
            loadedSamples++;
            if (ny >= WyvernSpawning.MIN_NEIGHBOR_AVG_Y + 4) {
                hasHighNeighbor = true;
            }
        }
        if (loadedSamples < 3 || !hasHighNeighbor || (sumY / (double) loadedSamples) < WyvernSpawning.MIN_NEIGHBOR_AVG_Y) {
            return false;
        }

        // Khoảng không trên bầu trời (+14 đến +28 block trên mặt đất cao) phải hoàn toàn sạch block
        for (int dy = 14; dy <= 28; dy++) {
            probe.set(x, surfaceY + dy, z);
            if (!level.isEmptyBlock(probe)) {
                return false;
            }
        }

        // Kiểm tra mật độ vùng 160 block (chống spawn chồng bầy gây lag)
        double expectedSkyY = surfaceY + 24.0;
        AABB ringBox = new AABB(
                x + 0.5 - WyvernSpawning.FLOCK_EXCLUSION_RADIUS,
                expectedSkyY - 80.0,
                z + 0.5 - WyvernSpawning.FLOCK_EXCLUSION_RADIUS,
                x + 0.5 + WyvernSpawning.FLOCK_EXCLUSION_RADIUS,
                expectedSkyY + 80.0,
                z + 0.5 + WyvernSpawning.FLOCK_EXCLUSION_RADIUS
        );
        var nearby = level.getEntitiesOfClass(MagmaWyvernEntity.class, ringBox, MagmaWyvernEntity::isAlive);
        if (requireEmptyRegion) {
            return nearby.isEmpty();
        }
        if (nearby.size() >= WyvernSpawning.MAX_GROUP_SIZE) {
            return false;
        }
        double cx = x + 0.5;
        double cz = z + 0.5;
        for (MagmaWyvernEntity other : nearby) {
            double hdx = other.getX() - cx;
            double hdz = other.getZ() - cz;
            double vdy = Math.abs(other.getY() - expectedSkyY);
            // Cho phép các thành viên cùng 1 bầy đang hình thành sinh cạnh nhau (<= 36b ngang / <= 42b dọc)
            // nhưng chặn hoàn toàn bầy mới nếu đã có bầy khác trong bán kính 160 block
            if (hdx * hdx + hdz * hdz > 36.0 * 36.0 || vdy > 42.0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Điều kiện sinh sản trên bầu trời các khu vực địa hình cao ({@code SpawnPlacements}):
     * - Cho phép SPAWN_EGG / COMMAND / SPAWNER bỏ qua kiểm tra địa hình để tiện test.
     * - Với sinh tự nhiên ({@code NATURAL} / {@code CHUNK_GENERATION}): dùng trực tiếp cao độ bề mặt thực
     *   {@code MOTION_BLOCKING_NO_LEAVES} tại cột {@code (x, z)} để không bị rớt thành viên trên sườn núi dốc,
     *   đồng thời chặn tuyệt đối hang động ({@code !canSeeSky(pos)}) và vùng đất thấp ({@code surfaceY < 92}).
     */
    public static boolean checkDragonSkySpawnRules(
            EntityType<MagmaWyvernEntity> type,
            ServerLevelAccessor level,
            MobSpawnType spawnType,
            BlockPos pos,
            RandomSource random
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (spawnType == MobSpawnType.SPAWN_EGG || spawnType == MobSpawnType.COMMAND || spawnType == MobSpawnType.SPAWNER) {
            return true;
        }
        // Bắt buộc lộ thiên (cấm spawn trong hang động dưới lòng đất)
        if (!level.canSeeSky(pos)) {
            return false;
        }
        // Đọc đúng độ cao bề mặt thực tại (x, z) — tránh lỗi trượt Y trên vách đá / sườn núi dốc khi spawn cụm
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
        if (surfaceY < WyvernSpawning.MIN_HIGH_TERRAIN_Y) {
            return false;
        }
        // Tránh gọi trùng khi NaturalSpawner chọn điểm quá xa mặt đất
        if (Math.abs(pos.getY() - surfaceY) > 16) {
            return false;
        }

        BlockPos surfacePos = new BlockPos(pos.getX(), surfaceY, pos.getZ());
        return isValidHighTerrainSpawnSpot(level, surfacePos, false);
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(
            ServerLevelAccessor level,
            DifficultyInstance difficulty,
            MobSpawnType spawnType,
            @Nullable SpawnGroupData spawnGroupData
    ) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        this.breathCooldown = 40 + this.random.nextInt(81); // 40 - 120 ticks trễ mở màn

        // CHỈ nâng bầy lên bầu trời khi sinh tự nhiên; trứng SPAWN_EGG và lệnh /summon giữ nguyên tại chỗ để tiện test.
        if (spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION) {
            FlockSpawnGroupData flockData;
            if (spawnGroupData instanceof FlockSpawnGroupData existing) {
                flockData = existing;
            } else {
                BlockPos basePos = this.blockPosition();
                int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, basePos.getX(), basePos.getZ());
                int groundY = Math.max(surfaceY, basePos.getY());
                int skyLift = 18 + this.random.nextInt(10); // +18..+27 block (nằm gọn trong cột trời sạch +14..+28 đã xác thực)
                int homeY = Mth.clamp(groundY + skyLift, level.getMinBuildHeight() + 32, level.getMaxBuildHeight() - 10);
                flockData = new FlockSpawnGroupData(
                        new BlockPos(basePos.getX(), homeY, basePos.getZ()),
                        this.random.nextDouble() * Mth.TWO_PI
                );
            }

            int memberIdx = flockData.nextMemberIndex();
            this.setFlockHomePos(flockData.homePos);

            // Dàn đội hình 3–4 con thật thoáng trên không: lệch ngang ±6.0..±10.0 block, lệch Y ±3.0 block
            double angle = flockData.baseAngle + memberIdx * (Math.PI * 0.5)
                    + (this.random.nextDouble() - 0.5) * 0.50;
            double horizOffset = 6.0 + this.random.nextDouble() * 4.0;
            double offsetX = Math.cos(angle) * horizOffset;
            double offsetZ = Math.sin(angle) * horizOffset;
            double offsetY = (this.random.nextDouble() * 6.0) - 3.0;

            double targetX = flockData.homePos.getX() + 0.5 + offsetX;
            double targetY = Mth.clamp(flockData.homePos.getY() + offsetY,
                    level.getMinBuildHeight() + 32, level.getMaxBuildHeight() - 6);
            double targetZ = flockData.homePos.getZ() + 0.5 + offsetZ;

            // Đảm bảo túi không khí đích sạch block (tránh vách đá lồi bất ngờ)
            if (!isAirPocketClear(level, BlockPos.containing(targetX, targetY, targetZ))) {
                targetX = flockData.homePos.getX() + 0.5;
                targetY = flockData.homePos.getY();
                targetZ = flockData.homePos.getZ() + 0.5;
            }

            float initialYaw = this.random.nextFloat() * 360.0f;
            this.moveTo(targetX, targetY, targetZ, initialYaw, 0.0f);
            this.yBodyRot = initialYaw;
            this.yHeadRot = initialYaw;

            // Kích hoạt ngay trạng thái bay trên tick đầu tiên & tắt vận tốc rơi tự do
            this.setFlightMode(FLIGHT_FLY);
            this.setDeltaMovement(Vec3.ZERO);
            this.fallDistance = 0.0f;
            this.flightDurationTicks = 200;
            return flockData;
        }

        return result;
    }

    private static boolean isAirPocketClear(ServerLevelAccessor level, BlockPos center) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= 2; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    p.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.isEmptyBlock(p)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    // =========================================================================
    // TRẠNG THÁI ĐỒNG BỘ
    // =========================================================================
    public int getFlightMode() {
        return this.entityData.get(DATA_FLIGHT_MODE);
    }

    public boolean isFlying() {
        return getFlightMode() != FLIGHT_GROUND;
    }

    public void setFlightMode(int mode) {
        int clamped = Mth.clamp(mode, FLIGHT_GROUND, FLIGHT_GLIDE);
        this.entityData.set(DATA_FLIGHT_MODE, clamped);
        boolean air = clamped != FLIGHT_GROUND;
        this.setNoGravity(air);
        if (air) {
            this.getNavigation().stop();
        }
    }

    public int getActionType() {
        return this.entityData.get(DATA_ACTION_TYPE);
    }

    public int getActionNonce() {
        return this.entityData.get(DATA_ACTION_NONCE);
    }

    public float getMouthGlow() {
        return this.entityData.get(DATA_MOUTH_GLOW);
    }

    public void setMouthGlow(float glow) {
        this.entityData.set(DATA_MOUTH_GLOW, Mth.clamp(glow, 0.0f, 1.0f));
    }

    public void startAction(int actionType) {
        this.entityData.set(DATA_ACTION_TYPE, actionType);
        this.entityData.set(DATA_ACTION_NONCE, this.entityData.get(DATA_ACTION_NONCE) + 1);
    }

    public void clearAction() {
        this.entityData.set(DATA_ACTION_TYPE, ACTION_NONE);
        this.setMouthGlow(0.0f);
    }

    // --- Trạng thái đồng bộ Khạc Lửa (Magma Breath) ---
    public int getBreathPhase() {
        return this.entityData.get(DATA_BREATH_PHASE);
    }

    public int getBreathTicks() {
        return this.entityData.get(DATA_BREATH_TICKS);
    }

    public boolean isBreathing() {
        return getBreathPhase() != BREATH_NONE;
    }

    public boolean isActivelyBreathing() {
        int p = getBreathPhase();
        return p == BREATH_CHARGE || p == BREATH_FIRING;
    }

    public void setBreathState(int phase, int ticks) {
        this.entityData.set(DATA_BREATH_PHASE, phase);
        this.entityData.set(DATA_BREATH_TICKS, ticks);
    }

    public void setBreathTargetPos(Vec3 pos, boolean hitBlock) {
        this.entityData.set(DATA_BREATH_TARGET_X, (float) pos.x);
        this.entityData.set(DATA_BREATH_TARGET_Y, (float) pos.y);
        this.entityData.set(DATA_BREATH_TARGET_Z, (float) pos.z);
        this.entityData.set(DATA_BREATH_IMPACTED, hitBlock);
    }

    public Vec3 getBreathTargetPos() {
        return new Vec3(
                this.entityData.get(DATA_BREATH_TARGET_X),
                this.entityData.get(DATA_BREATH_TARGET_Y),
                this.entityData.get(DATA_BREATH_TARGET_Z)
        );
    }

    public boolean isBreathImpacted() {
        return this.entityData.get(DATA_BREATH_IMPACTED);
    }

    /**
     * Tọa độ giữa 2 hàm răng (`muzzlePos`):
     * - Client: ưu tiên xương `mouth_origin` live từ `MagmaWyvernRenderer` nếu còn tươi (<= 3 ticks)
     *   và nằm gần entity -> luồng hạt luôn xuất phát chuẩn xác ngay giữa miệng đang mở!
     * - Server & Fallback: tính hình học chuẩn từ vị trí entity, góc nhìn `yHeadRot` / `xRot` và độ nhô cổ
     *   khớp đúng kích thước `magma_wyvern.geo.json` (`RENDER_SCALE = 1.15f`).
     */
    public Vec3 getBreathMuzzlePos() {
        if (this.level().isClientSide
                && Double.isFinite(clientMouthX)
                && (this.tickCount - clientMouthUpdateTick) <= 3) {
            double dx = clientMouthX - this.getX();
            double dy = clientMouthY - this.getY();
            double dz = clientMouthZ - this.getZ();
            if (dx * dx + dy * dy + dz * dz <= 36.0) {
                return new Vec3(clientMouthX, clientMouthY, clientMouthZ);
            }
        }
        return computeGeometricMuzzlePos(this.yHeadRot, this.getXRot());
    }

    public Vec3 computeGeometricMuzzlePos(float headYawDeg, float headPitchDeg) {
        double bodyRad = this.yBodyRot * Mth.DEG_TO_RAD;
        double bodyFwdX = -Math.sin(bodyRad);
        double bodyFwdZ = Math.cos(bodyRad);

        boolean air = isFlying();
        double baseFwd = (air ? 1.15 : 0.72) * RENDER_SCALE;
        double baseY = (air ? 1.85 : 2.38) * RENDER_SCALE;

        Vec3 look = Vec3.directionFromRotation(Mth.clamp(headPitchDeg, -45.0f, 75.0f), headYawDeg);
        double neckStretch = (air ? 1.75 : 1.50) * RENDER_SCALE;
        double headHeightBias = air ? 0.15 * RENDER_SCALE : 0.45 * RENDER_SCALE;

        return new Vec3(
                this.getX() + bodyFwdX * baseFwd + look.x * neckStretch,
                this.getY() + baseY + headHeightBias + look.y * neckStretch,
                this.getZ() + bodyFwdZ * baseFwd + look.z * neckStretch
        );
    }

    public Vec3 estimateMouthWorldPos() {
        return getBreathMuzzlePos();
    }

    public double findGroundY(double x, double hintY, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int surface = this.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        if (hintY >= surface - 6.0 || Math.abs(surface - hintY) <= 14.0) {
            return surface;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, Mth.floor(hintY), bz);
        for (int dy = 0; dy <= 14; dy++) {
            p.setY(Mth.floor(hintY) - dy);
            if (!this.level().getBlockState(p).getCollisionShape(this.level(), p).isEmpty()) {
                return p.getY() + 1.0;
            }
        }
        return hintY;
    }

    protected void smoothFaceTarget(Vec3 diff, float maxTurnDeg) {
        if (diff.horizontalDistanceSqr() < 1e-4) return;
        float targetYaw = Mth.wrapDegrees((float) (Mth.atan2(diff.z, diff.x) * Mth.RAD_TO_DEG) - 90.0f);
        float delta = Mth.clamp(Mth.wrapDegrees(targetYaw - this.getYRot()), -maxTurnDeg, maxTurnDeg);
        float nextYaw = Mth.wrapDegrees(this.getYRot() + delta);
        this.setYRot(nextYaw);
        this.yBodyRot = Mth.rotLerp(0.45f, this.yBodyRot, nextYaw);
        this.yHeadRot = nextYaw;
    }

    // =========================================================================
    // VÒNG ĐỜI & VẬT LÝ BAY / ĐI BỘ
    // =========================================================================
    @Override
    public void aiStep() {
        super.aiStep();

        if (this.level().isClientSide) {
            spawnClientAmbientSparks();
            spawnClientBreathParticles();
            return;
        }

        if (biteCooldown > 0) biteCooldown--;
        if (spitCooldown > 0) spitCooldown--;
        if (breathCooldown > 0 && !isBreathing()) breathCooldown--;
        if (breathStaggerDelay > 0) breathStaggerDelay--;
        if (flightCooldown > 0 && !isFlying()) flightCooldown--;
        if (flightDurationTicks > 0 && isFlying()) flightDurationTicks--;

        if (!this.isAlive() && isBreathing()) {
            setBreathState(BREATH_NONE, 0);
            setMouthGlow(0.0f);
        }

        // Nếu không còn mục tiêu mà vẫn đang bay:
        // - Rồng sinh dưới đất (trứng / lệnh, không có flockHomePos) -> tự hạ cánh êm ái xuống mặt đất.
        // - Rồng thuộc bầy tự nhiên vùng núi (hasFlockHome()) -> tiếp tục giữ trạng thái bay để FlockSkySoarGoal lượn theo đàn!
        LivingEntity target = this.getTarget();
        if (isFlying() && !hasFlockHome() && !isBreathing() && (target == null || !target.isAlive())) {
            double gy = findGroundY(this.getX(), this.getY(), this.getZ());
            if (this.getY() <= gy + 1.1 || this.onGround()) {
                setFlightMode(FLIGHT_GROUND);
            } else {
                setFlightMode(FLIGHT_GLIDE);
                Vec3 dm = this.getDeltaMovement();
                this.setDeltaMovement(dm.x * 0.86, -0.26, dm.z * 0.86);
            }
        }

        // Tiếng vỗ cánh khi đang bay chủ động
        if (isFlying() && this.isAlive()) {
            flapSoundTimer++;
            int interval = getFlightMode() == FLIGHT_GLIDE ? 34 : 18;
            if (flapSoundTimer >= interval) {
                flapSoundTimer = 0;
                float flapVol = (target == null && hasFlockHome()) ? 0.60f : 0.95f;
                this.level().playSound(null, this.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP,
                        SoundSource.HOSTILE, flapVol, 1.05f + this.random.nextFloat() * 0.14f);
            }
            this.setDeltaMovement(this.getDeltaMovement().scale(0.92));
        } else {
            flapSoundTimer = 0;
        }
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (isFlying() && this.isEffectiveAi()) {
            this.move(MoverType.SELF, this.getDeltaMovement());
            this.calculateEntityAnimation(false);
            return;
        }
        super.travel(travelVector);
    }

    private void spawnClientAmbientSparks() {
        if (!this.isAlive() || this.tickCount % 6 != 0) return;
        double ox = (this.random.nextDouble() - 0.5) * 2.4;
        double oy = 0.9 + this.random.nextDouble() * 1.4;
        double oz = (this.random.nextDouble() - 0.5) * 2.4;
        this.level().addParticle(ParticleTypes.FLAME, this.getX() + ox, this.getY() + oy, this.getZ() + oz,
                0.0, 0.025, 0.0);

        if (getMouthGlow() > 0.35f && !isBreathing()) {
            Vec3 m = getBreathMuzzlePos();
            this.level().addParticle(ParticleTypes.FLAME, m.x, m.y, m.z,
                    (this.random.nextDouble() - 0.5) * 0.04, 0.02, (this.random.nextDouble() - 0.5) * 0.04);
        }
    }

    /**
     * Hệ thống Hạt Lửa Vanilla sắc nét phía Client (KHÔNG gửi packet từng hạt từ server):
     * - Distance LOD: > 80 block tắt hạt, > 48 block giảm 50% số hạt.
     * - Pha 1 (`CHARGE`, 0–16t): 3 FLAME hút ngược vào miệng (từ cách 1.3b) + 1 LAVA mỗi 3 ticks.
     * - Pha 2 (`FIRING`, 0–40t): tối đa 12–14 hạt/tick gồm 7 FLAME lõi + 2 SMALL_FLAME liền mạch
     *   + 1 LAVA/2t + 1 LARGE_SMOKE/2t + hạt va chạm tại `impactPos` (2 FLAME/t + 1 LAVA/3t).
     */
    private void spawnClientBreathParticles() {
        if (!this.isAlive()) {
            return;
        }
        int phase = getBreathPhase();
        if (phase != BREATH_CHARGE && phase != BREATH_FIRING) {
            return;
        }

        // Distance LOD theo khoảng cách thực tới camera / người chơi cục bộ
        double distSq = resolveClientLocalDistSq();
        if (distSq > 80.0 * 80.0) {
            return;
        }
        boolean halfLod = distSq > 48.0 * 48.0;

        Vec3 muzzle = getBreathMuzzlePos();
        int bTicks = getBreathTicks();
        RandomSource rand = this.random;

        if (phase == BREATH_CHARGE) {
            if (bTicks >= BREATH_CHARGE_TICKS) {
                return;
            }
            Vec3 fwd = Vec3.directionFromRotation(Mth.clamp(this.getXRot(), -45.0f, 75.0f), this.yHeadRot);
            int flameCount = halfLod ? ((this.tickCount & 1) == 0 ? 2 : 1) : 3;
            for (int i = 0; i < flameCount; i++) {
                // Điểm sinh phía trước miệng cách ~1.3 block, hút ngược thẳng vào khoang miệng (`scale(0.18)`)
                double rx = fwd.x * 1.05 + (rand.nextDouble() - 0.5) * 1.35;
                double ry = fwd.y * 1.05 + (rand.nextDouble() - 0.5) * 1.15;
                double rz = fwd.z * 1.05 + (rand.nextDouble() - 0.5) * 1.35;
                double len = Math.sqrt(rx * rx + ry * ry + rz * rz);
                double norm = len > 1e-4 ? (1.3 / len) : 1.3;
                double sx = muzzle.x + rx * norm;
                double sy = muzzle.y + ry * norm;
                double sz = muzzle.z + rz * norm;
                double vx = (muzzle.x - sx) * 0.18;
                double vy = (muzzle.y - sy) * 0.18;
                double vz = (muzzle.z - sz) * 0.18;
                this.level().addParticle(ParticleTypes.FLAME, sx, sy, sz, vx, vy, vz);
            }
            int lavaStep = halfLod ? 6 : 3;
            if (bTicks % lavaStep == 0) {
                this.level().addParticle(ParticleTypes.LAVA, muzzle.x, muzzle.y, muzzle.z, 0.0, 0.02, 0.0);
            }
            return;
        }

        // === PHA 2: LUỒNG LỬA VANILLA HÌNH NÓN (`BREATH_FIRING`, 0..19 -> ngắt sạch khi hết tick 20) ===
        if (bTicks >= BREATH_FIRING_TICKS) {
            return;
        }
        Vec3 impact = getBreathTargetPos();
        double dx = impact.x - muzzle.x;
        double dy = impact.y - muzzle.y;
        double dz = impact.z - muzzle.z;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 0.25) {
            return;
        }
        double invDist = 1.0 / dist;
        double dirX = dx * invDist;
        double dirY = dy * invDist;
        double dirZ = dz * invDist;

        // Giảm nhẹ vận tốc khi mục tiêu / vách đá < 6 block để hạt không xuyên quá sâu vào tường
        double rangeSpeedScale = dist < 6.0 ? Mth.clamp(dist / 6.0, 0.35, 1.0) : 1.0;

        // 1. Lõi lửa chính: 7 FLAME / tick (3–4 khi LOD 50%)
        int coreCount = halfLod ? ((this.tickCount & 1) == 0 ? 4 : 3) : 7;
        for (int i = 0; i < coreCount; i++) {
            double ox = (rand.nextDouble() - 0.5) * 0.30; // bán kính ±0.15b
            double oy = (rand.nextDouble() - 0.5) * 0.30;
            double oz = (rand.nextDouble() - 0.5) * 0.30;
            double spreadX = dirX + (rand.nextDouble() - 0.5) * 0.18; // ±0.09
            double spreadY = dirY + (rand.nextDouble() - 0.5) * 0.18;
            double spreadZ = dirZ + (rand.nextDouble() - 0.5) * 0.18;
            double speed = (0.95 + rand.nextDouble() * 0.40) * rangeSpeedScale; // 0.95 - 1.35 b/t
            this.level().addParticle(ParticleTypes.FLAME,
                    muzzle.x + ox, muzzle.y + oy, muzzle.z + oz,
                    spreadX * speed, spreadY * speed, spreadZ * speed);
        }

        // 2. Hạt bổ trợ dày đầu luồng: 2 SMALL_FLAME / tick (1 khi LOD 50%)
        int fillerCount = halfLod ? 1 : 2;
        for (int i = 0; i < fillerCount; i++) {
            double lead = 0.22 + i * 0.32;
            double sx = muzzle.x + dirX * lead + (rand.nextDouble() - 0.5) * 0.14;
            double sy = muzzle.y + dirY * lead + (rand.nextDouble() - 0.5) * 0.14;
            double sz = muzzle.z + dirZ * lead + (rand.nextDouble() - 0.5) * 0.14;
            double spreadX = dirX + (rand.nextDouble() - 0.5) * 0.09;
            double spreadY = dirY + (rand.nextDouble() - 0.5) * 0.09;
            double spreadZ = dirZ + (rand.nextDouble() - 0.5) * 0.09;
            double speed = (1.18 + rand.nextDouble() * 0.32) * rangeSpeedScale;
            this.level().addParticle(ParticleTypes.SMALL_FLAME, sx, sy, sz,
                    spreadX * speed, spreadY * speed, spreadZ * speed);
        }

        // 3. Tàn dung nham: 1 LAVA mỗi 2 ticks (mỗi 4 ticks khi LOD 50%)
        int lavaInterval = halfLod ? 4 : 2;
        if (bTicks % lavaInterval == 0) {
            double speed = 0.75 * rangeSpeedScale;
            this.level().addParticle(ParticleTypes.LAVA,
                    muzzle.x + (rand.nextDouble() - 0.5) * 0.20,
                    muzzle.y + (rand.nextDouble() - 0.5) * 0.20,
                    muzzle.z + (rand.nextDouble() - 0.5) * 0.20,
                    (dirX + (rand.nextDouble() - 0.5) * 0.14) * speed,
                    (dirY + 0.08 + (rand.nextDouble() - 0.5) * 0.10) * speed,
                    (dirZ + (rand.nextDouble() - 0.5) * 0.14) * speed);
        }

        // 4. Khói nhiệt viền ngoài: 1 LARGE_SMOKE mỗi 2 ticks lệch rìa ±0.16 (mỗi 4 ticks khi LOD 50%)
        int smokeInterval = halfLod ? 4 : 2;
        if ((bTicks + 1) % smokeInterval == 0) {
            double sx = dirX + (rand.nextDouble() - 0.5) * 0.32; // ±0.16
            double sy = dirY + (rand.nextDouble() - 0.5) * 0.32;
            double sz = dirZ + (rand.nextDouble() - 0.5) * 0.32;
            double speed = 0.76 * rangeSpeedScale;
            this.level().addParticle(ParticleTypes.LARGE_SMOKE,
                    muzzle.x + (rand.nextDouble() - 0.5) * 0.28,
                    muzzle.y + (rand.nextDouble() - 0.5) * 0.28,
                    muzzle.z + (rand.nextDouble() - 0.5) * 0.28,
                    sx * speed, sy * speed, sz * speed);
        }

        // 5. Hạt va chạm tại `impactPos` khi tia lửa chạm đất hoặc vách núi
        if (isBreathImpacted()) {
            double impX = impact.x - dirX * 0.18;
            double impY = impact.y - dirY * 0.18;
            double impZ = impact.z - dirZ * 0.18;
            int impactFlames = halfLod ? 1 : 2;
            for (int i = 0; i < impactFlames; i++) {
                double vx = (rand.nextDouble() - 0.5) * 0.44; // ±0.22
                double vz = (rand.nextDouble() - 0.5) * 0.44;
                this.level().addParticle(ParticleTypes.FLAME, impX, impY, impZ, vx, 0.08, vz);
            }
            int impactLavaStep = halfLod ? 6 : 3;
            if (bTicks % impactLavaStep == 0) {
                this.level().addParticle(ParticleTypes.LAVA, impX, impY + 0.05, impZ,
                        (rand.nextDouble() - 0.5) * 0.24, 0.14, (rand.nextDouble() - 0.5) * 0.24);
            }
        }
    }

    private double resolveClientLocalDistSq() {
        ClientDistSqProvider provider = clientDistSqProvider;
        if (provider != null) {
            return provider.getLocalPlayerDistSq(this);
        }
        Player nearest = this.level().getNearestPlayer(this, 84.0);
        return nearest != null ? nearest.distanceToSqr(this) : 90.0 * 90.0;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_FALL)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENDER_DRAGON_GROWL;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENDER_DRAGON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENDER_DRAGON_HURT;
    }

    @Override
    protected float getSoundVolume() {
        return 0.95f;
    }

    @Override
    public float getVoicePitch() {
        return 1.18f + (this.random.nextFloat() - 0.5f) * 0.12f;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WyvernFlightMode", getFlightMode());
        if (this.flockHomePos != null) {
            tag.putInt("WyvernFlockHomeX", this.flockHomePos.getX());
            tag.putInt("WyvernFlockHomeY", this.flockHomePos.getY());
            tag.putInt("WyvernFlockHomeZ", this.flockHomePos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setFlightMode(tag.getInt("WyvernFlightMode"));
        if (tag.contains("WyvernFlockHomeX") && tag.contains("WyvernFlockHomeY") && tag.contains("WyvernFlockHomeZ")) {
            this.flockHomePos = new BlockPos(
                    tag.getInt("WyvernFlockHomeX"),
                    tag.getInt("WyvernFlockHomeY"),
                    tag.getInt("WyvernFlockHomeZ")
            );
        } else {
            this.flockHomePos = null;
        }
    }

    // =========================================================================
    // GECKOLIB 4.8.3 INTERFACE
    // =========================================================================
    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "base", 0, state -> state.setAndContinue(BASE_ANIM)));
    }

    // =========================================================================
    // CLIENT SUB-TICK SMOOTH ANIMATION STATE HELPERS (ZERO ALLOCATION!)
    // =========================================================================
    public float consumeClientDtSec(float partialTick) {
        double nowSec = WyvernAnimMath.exactTime(this.tickCount, partialTick) * 0.05;
        float dt = Double.isNaN(clientLastTimeSec) ? 0.0f : (float) (nowSec - clientLastTimeSec);
        if (dt < 0.0f || dt > 0.25f) dt = 0.0f;
        clientLastTimeSec = nowSec;
        clientLastDtSec = dt;
        return dt;
    }

    public float getClientLastDtSec() {
        return clientLastDtSec;
    }

    public float stepClientFlyBlend(boolean flying, float dtSec) {
        clientFlyBlend = WyvernAnimMath.expDamp(clientFlyBlend, flying ? 1.0f : 0.0f, 8.5f, dtSec);
        return clientFlyBlend;
    }

    public float stepClientGlideBlend(boolean gliding, float dtSec) {
        clientGlideBlend = WyvernAnimMath.expDamp(clientGlideBlend, gliding ? 1.0f : 0.0f, 6.5f, dtSec);
        return clientGlideBlend;
    }

    public float stepClientWalkBlend(float targetWalk, float dtSec) {
        clientWalkBlend = WyvernAnimMath.expDamp(clientWalkBlend, targetWalk, 11.0f, dtSec);
        return clientWalkBlend;
    }

    public float stepClientBankDeg(float targetDeg, float dtSec) {
        clientBankDeg = WyvernAnimMath.expDamp(clientBankDeg, targetDeg, 7.5f, dtSec);
        return clientBankDeg;
    }

    public void stepClientHeadLook(float targetYaw, float targetPitch, float dtSec) {
        clientHeadYawDeg = WyvernAnimMath.expDamp(clientHeadYawDeg, targetYaw, 11.0f, dtSec);
        clientHeadPitchDeg = WyvernAnimMath.expDamp(clientHeadPitchDeg, targetPitch, 11.0f, dtSec);
    }

    public float getClientHeadYawDeg() {
        return clientHeadYawDeg;
    }

    public float getClientHeadPitchDeg() {
        return clientHeadPitchDeg;
    }

    public float stepClientMouthGlow(float dtSec) {
        clientMouthGlow = WyvernAnimMath.expDamp(clientMouthGlow, getMouthGlow(), 10.0f, dtSec);
        return clientMouthGlow;
    }

    public float stepClientDeathBlend(float dtSec) {
        clientDeathBlend = WyvernAnimMath.expDamp(clientDeathBlend, this.isDeadOrDying() ? 1.0f : 0.0f, 8.0f, dtSec);
        return clientDeathBlend;
    }

    /** Trả về tiến độ [0..1] mượt sub-tick của đòn cắn / phun lửa đang diễn ra (hoặc -1 nếu không tấn công). */
    public float sampleClientActionProgress(float partialTick) {
        int action = getActionType();
        int nonce = getActionNonce();
        double nowTick = WyvernAnimMath.exactTime(this.tickCount, partialTick);
        if (nonce != clientObservedActionNonce) {
            clientObservedActionNonce = nonce;
            clientActionStartTick = nowTick;
        }
        if (action == ACTION_NONE) {
            return -1.0f;
        }
        float dur = (action == ACTION_BITE) ? BITE_DURATION_TICKS : EMBER_SPIT_DURATION_TICKS;
        return Mth.clamp((float) ((nowTick - clientActionStartTick) / dur), 0.0f, 1.0f);
    }

    public void updateClientMouthWorldPos(double x, double y, double z) {
        this.clientMouthX = x;
        this.clientMouthY = y;
        this.clientMouthZ = z;
        this.clientMouthUpdateTick = this.tickCount;
    }

    public void stepClientBreathAim(float targetYawDeg, float targetPitchDeg, float dtSec) {
        this.clientBreathAimYawDeg = WyvernAnimMath.expDamp(this.clientBreathAimYawDeg, targetYawDeg, 14.0f, dtSec);
        this.clientBreathAimPitchDeg = WyvernAnimMath.expDamp(this.clientBreathAimPitchDeg, targetPitchDeg, 14.0f, dtSec);
    }

    public float getClientBreathAimYawDeg() {
        return this.clientBreathAimYawDeg;
    }

    public float getClientBreathAimPitchDeg() {
        return this.clientBreathAimPitchDeg;
    }

    // =========================================================================
    // AI GOALS (GỌN NHẸ CHUẨN MOB THƯỜNG: ĐI BỘ 2 CHÂN + BAY/LƯỢN + ĐỚP CẮN + PHUN LỬA NGẮN)
    // =========================================================================

    private static final class WyvernHybridCombatMoveGoal extends Goal {
        private final MagmaWyvernEntity wyvern;
        private int repathTicks = 0;
        private float strafeAngle = 0.0f;
        private int strafeSign = 1;

        WyvernHybridCombatMoveGoal(MagmaWyvernEntity wyvern) {
            this.wyvern = wyvern;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = wyvern.getTarget();
            return t != null && t.isAlive() && wyvern.getActionType() == ACTION_NONE && !wyvern.isBreathing();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            repathTicks = 0;
            strafeSign = wyvern.getRandom().nextBoolean() ? 1 : -1;
            LivingEntity t = wyvern.getTarget();
            if (t != null) {
                Vec3 d = wyvern.position().subtract(t.position());
                strafeAngle = (float) Math.atan2(d.z, d.x);
            }
            // Nếu rồng thuộc bầy trên trời vừa chuyển sang giao chiến -> cho thời lượng lượn sà xuống tấn công ổn định
            if (wyvern.isFlying() && wyvern.flightDurationTicks <= 20) {
                wyvern.flightDurationTicks = 110 + wyvern.getRandom().nextInt(70);
            }
        }

        @Override
        public void tick() {
            LivingEntity target = wyvern.getTarget();
            if (target == null || !target.isAlive()) return;

            Vec3 toTarget = target.position().subtract(wyvern.position());
            double distSq = toTarget.lengthSqr();
            double dist = Math.sqrt(distSq);
            wyvern.smoothFaceTarget(toTarget, wyvern.isFlying() ? 10.0f : 12.0f);

            if (!wyvern.isFlying()) {
                // Cất cánh khi mục tiêu ở khoảng trung/xa hoặc trên cao
                boolean shouldTakeOff = wyvern.flightCooldown <= 0
                        && (dist > 10.5 || target.getY() > wyvern.getY() + 3.0);
                if (shouldTakeOff) {
                    wyvern.setFlightMode(FLIGHT_FLY);
                    wyvern.flightDurationTicks = 130 + wyvern.getRandom().nextInt(60);
                    wyvern.setDeltaMovement(wyvern.getDeltaMovement().x, 0.52, wyvern.getDeltaMovement().z);
                    wyvern.level().playSound(null, wyvern.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP,
                            SoundSource.HOSTILE, 1.15f, 1.05f);
                    return;
                }

                // Đi bộ 2 chân Wyvern áp sát mục tiêu
                repathTicks--;
                if (repathTicks <= 0) {
                    repathTicks = dist > 12.0 ? 12 : 6;
                    if (dist > 3.2) {
                        wyvern.getNavigation().moveTo(target, 1.08);
                    } else {
                        wyvern.getNavigation().stop();
                    }
                }
            } else {
                // Đang bay: lượn vòng ở độ cao 4.5 - 7.0 block hoặc sà xuống đáp đất khi hết thời lượng bay
                if (wyvern.flightDurationTicks <= 0) {
                    Vec3 landingGoal = target.position().add(0.0, 0.5, 0.0);
                    Vec3 diff = landingGoal.subtract(wyvern.position());
                    double gy = wyvern.findGroundY(wyvern.getX(), wyvern.getY(), wyvern.getZ());
                    if (wyvern.getY() <= gy + 1.2 || wyvern.onGround()) {
                        wyvern.setFlightMode(FLIGHT_GROUND);
                        wyvern.flightCooldown = 140 + wyvern.getRandom().nextInt(80);
                    } else {
                        wyvern.setFlightMode(FLIGHT_GLIDE);
                        Vec3 vel = diff.length() > 0.4 ? diff.normalize().scale(0.46) : new Vec3(0, -0.32, 0);
                        wyvern.setDeltaMovement(wyvern.getDeltaMovement().lerp(new Vec3(vel.x, Math.min(-0.24, vel.y), vel.z), 0.18));
                    }
                    return;
                }

                strafeAngle += strafeSign * 0.042f;
                double radius = 9.5;
                double ax = target.getX() + Math.cos(strafeAngle) * radius;
                double az = target.getZ() + Math.sin(strafeAngle) * radius;
                double gy = wyvern.findGroundY(ax, target.getY(), az);
                double ay = Mth.clamp(gy + 5.5, target.getY() + 3.2, gy + 8.5);

                Vec3 delta = new Vec3(ax, ay, az).subtract(wyvern.position());
                double len = delta.length();
                Vec3 desiredVel = len > 0.4 ? delta.normalize().scale(Math.min(0.46, len * 0.14)) : Vec3.ZERO;
                Vec3 nextVel = wyvern.getDeltaMovement().lerp(desiredVel, 0.20);
                wyvern.setDeltaMovement(nextVel);

                // Chuyển mượt giữa vỗ cánh (`FLY`) khi đang lấy độ cao và sải cánh lượn (`GLIDE`) khi đang giữ độ cao/hạ nhẹ
                boolean gliding = nextVel.y <= 0.02 && nextVel.horizontalDistanceSqr() > 0.05 && (wyvern.tickCount % 50) > 28;
                wyvern.setFlightMode(gliding ? FLIGHT_GLIDE : FLIGHT_FLY);
            }
        }
    }

    /** Đớp cắn cận chiến (`Bite` — 16 ticks): rút cổ lấy đà -> lao đầu đớp mạnh tại tick 8. */
    private static final class WyvernBiteGoal extends Goal {
        private final MagmaWyvernEntity wyvern;
        private int tick = 0;

        WyvernBiteGoal(MagmaWyvernEntity wyvern) {
            this.wyvern = wyvern;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = wyvern.getTarget();
            if (t == null || !t.isAlive() || wyvern.isFlying()
                    || wyvern.getActionType() != ACTION_NONE || wyvern.isBreathing()) {
                return false;
            }
            return wyvern.biteCooldown <= 0 && wyvern.distanceToSqr(t) <= 4.6 * 4.6;
        }

        @Override
        public boolean canContinueToUse() {
            return tick < BITE_DURATION_TICKS && wyvern.isAlive();
        }

        @Override
        public void start() {
            tick = 0;
            wyvern.getNavigation().stop();
            wyvern.startAction(ACTION_BITE);
            LivingEntity t = wyvern.getTarget();
            if (t != null) {
                wyvern.smoothFaceTarget(t.position().subtract(wyvern.position()), 35.0f);
            }
        }

        @Override
        public void tick() {
            tick++;
            LivingEntity t = wyvern.getTarget();
            if (tick <= 6 && t != null && t.isAlive()) {
                wyvern.smoothFaceTarget(t.position().subtract(wyvern.position()), 18.0f);
            }

            if (tick == 7) {
                Vec3 fwd = Vec3.directionFromRotation(0.0f, wyvern.yBodyRot).scale(0.45);
                wyvern.setDeltaMovement(fwd.x, 0.06, fwd.z);
            }

            if (tick == 8 && wyvern.level() instanceof ServerLevel sl) {
                sl.playSound(null, wyvern.blockPosition(), SoundEvents.RAVAGER_ATTACK,
                        SoundSource.HOSTILE, 1.15f, 1.10f);
                if (t != null && t.isAlive() && wyvern.distanceToSqr(t) <= 5.2 * 5.2) {
                    float dmg = (float) wyvern.getAttributeValue(Attributes.ATTACK_DAMAGE);
                    t.hurt(sl.damageSources().mobAttack(wyvern), dmg);
                    t.igniteForSeconds(3);
                    Vec3 kb = t.position().subtract(wyvern.position()).normalize().scale(0.55).add(0.0, 0.22, 0.0);
                    t.setDeltaMovement(t.getDeltaMovement().add(kb));
                    t.hurtMarked = true;
                }
            }
        }

        @Override
        public void stop() {
            wyvern.clearAction();
            wyvern.biteCooldown = 28;
        }
    }

    /** Phun tia lửa ngắn (`Ember Spit` — 22 ticks): há miệng tụ sáng cam trong họng -> bắn 1 cầu lửa nhỏ không phá khối tại tick 12. */
    private static final class WyvernEmberSpitGoal extends Goal {
        private final MagmaWyvernEntity wyvern;
        private int tick = 0;

        WyvernEmberSpitGoal(MagmaWyvernEntity wyvern) {
            this.wyvern = wyvern;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = wyvern.getTarget();
            if (t == null || !t.isAlive() || wyvern.getActionType() != ACTION_NONE || wyvern.isBreathing()) {
                return false;
            }
            if (wyvern.spitCooldown > 0) return false;
            double dSq = wyvern.distanceToSqr(t);
            return dSq >= 5.2 * 5.2 && dSq <= 22.0 * 22.0 && wyvern.hasLineOfSight(t);
        }

        @Override
        public boolean canContinueToUse() {
            return tick < EMBER_SPIT_DURATION_TICKS && wyvern.isAlive();
        }

        @Override
        public void start() {
            tick = 0;
            wyvern.getNavigation().stop();
            wyvern.startAction(ACTION_EMBER_SPIT);
            wyvern.setMouthGlow(1.0f);
            if (wyvern.level() instanceof ServerLevel sl) {
                sl.playSound(null, wyvern.blockPosition(), SoundEvents.BLAZE_AMBIENT,
                        SoundSource.HOSTILE, 1.0f, 0.85f);
            }
        }

        @Override
        public void tick() {
            tick++;
            LivingEntity t = wyvern.getTarget();
            if (t != null && t.isAlive()) {
                wyvern.smoothFaceTarget(t.position().subtract(wyvern.position()), 16.0f);
            }
            if (wyvern.isFlying()) {
                wyvern.setDeltaMovement(wyvern.getDeltaMovement().scale(0.84));
            }

            if (tick == 12 && t != null && t.isAlive() && wyvern.level() instanceof ServerLevel sl) {
                Vec3 mouth = wyvern.estimateMouthWorldPos();
                Vec3 aim = t.getEyePosition().subtract(0.0, 0.25, 0.0);
                Vec3 dir = aim.subtract(mouth);
                double dist = Math.max(2.0, dir.length());
                Vec3 vel = dir.normalize().scale(1.18).add(0.0, dist * 0.0065, 0.0);
                WyvernEmberEntity.spawn(sl, wyvern, mouth, vel, 8.5f);
                sl.playSound(null, wyvern.blockPosition(), SoundEvents.BLAZE_SHOOT,
                        SoundSource.HOSTILE, 1.25f, 0.92f);
                sl.sendParticles(ParticleTypes.FLAME, mouth.x, mouth.y, mouth.z, 8, 0.2, 0.2, 0.2, 0.05);
            }

            if (tick >= 16) {
                wyvern.setMouthGlow(Math.max(0.0f, (22 - tick) / 6.0f));
            }
        }

        @Override
        public void stop() {
            wyvern.clearAction();
            wyvern.spitCooldown = 78 + wyvern.getRandom().nextInt(30);
        }
    }

    /**
     * Kỹ năng Khạc Lửa (`MagmaBreathGoal`):
     * - 3 pha chuẩn đồng bộ qua SynchedEntityData: CHARGE (16t) -> FIRING (40t) -> RECOVER (14t).
     * - Cooldown cố định 200 ticks (10.0s); Flock Stagger tối đa 2 con khạc lửa cùng lúc trong 32 block
     *   (nếu đủ 2 con sẽ trì hoãn 40–60 ticks).
     * - Trên không: lượn chậm ngang ở độ cao 10–16 block, cúi đầu phun chéo xuống mục tiêu.
     * - Trên đất: khóa bước chân, ghì trụ 2 chân sau và quét đầu ngang theo mục tiêu.
     * - Tốc độ xoay khóa tối đa 2.8°/tick để né được; raycast `level.clip` dừng đúng mặt vách núi
     *   (KHÔNG phá block, KHÔNG rải lửa cháy lan); hitbox hình nón (0.5b -> 1.7b) gây 4.0 sát thương lửa
     *   + ignite 4.0s + đẩy lùi nhẹ mỗi 5 ticks, loại trừ đồng loại MagmaWyvernEntity.
     */
    private static final class MagmaBreathGoal extends Goal {
        private final MagmaWyvernEntity wyvern;
        private int phase = BREATH_NONE;
        private int phaseTick = 0;
        private float aimYaw = 0.0f;
        private float aimPitch = 0.0f;
        private int strafeDir = 1;
        private double airDesiredHeight = 13.0;
        private Vec3 lastImpactPos = Vec3.ZERO;
        private boolean lastHitBlock = false;

        MagmaBreathGoal(MagmaWyvernEntity wyvern) {
            this.wyvern = wyvern;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = wyvern.getTarget();
            if (t == null || !t.isAlive() || wyvern.getActionType() != ACTION_NONE || wyvern.isBreathing()) {
                return false;
            }
            if (wyvern.breathCooldown > 0 || wyvern.breathStaggerDelay > 0) {
                return false;
            }
            double dSq = wyvern.distanceToSqr(t);
            if (dSq < BREATH_MIN_RANGE * BREATH_MIN_RANGE || dSq > BREATH_MAX_RANGE * BREATH_MAX_RANGE) {
                return false;
            }
            if (!wyvern.hasLineOfSight(t)) {
                return false;
            }

            // Siết giới hạn bầy đàn (Strict Flock Stagger): tối đa 1 con khạc lửa (CHARGE/FIRING) trong bán kính 40 block
            AABB flockScan = wyvern.getBoundingBox().inflate(40.0D);
            int activeBreathers = wyvern.level().getEntitiesOfClass(
                    MagmaWyvernEntity.class,
                    flockScan,
                    other -> other != wyvern && other.isAlive() && other.isActivelyBreathing()
            ).size();
            if (activeBreathers >= 1) {
                wyvern.breathStaggerDelay = 60 + wyvern.getRandom().nextInt(41); // lùi lịch chờ 60 - 100 ticks (3.0s - 5.0s)
                return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return wyvern.isAlive() && phase != BREATH_NONE;
        }

        @Override
        public void start() {
            this.phase = BREATH_CHARGE;
            this.phaseTick = 0;
            this.strafeDir = wyvern.getRandom().nextBoolean() ? 1 : -1;
            this.airDesiredHeight = 10.0 + wyvern.getRandom().nextDouble() * 6.0; // 10 - 16 block

            wyvern.getNavigation().stop();
            if (wyvern.isFlying()) {
                wyvern.flightDurationTicks = Math.max(wyvern.flightDurationTicks, 90);
            }

            LivingEntity target = wyvern.getTarget();
            Vec3 muzzle = wyvern.getBreathMuzzlePos();
            if (target != null && target.isAlive()) {
                Vec3 aimPoint = targetAimPoint(target);
                Vec3 diff = aimPoint.subtract(muzzle);
                this.aimYaw = yawFromVec(diff);
                this.aimPitch = pitchFromVec(diff);
            } else {
                this.aimYaw = wyvern.yHeadRot;
                this.aimPitch = wyvern.getXRot();
            }

            syncAimAndRaycast(muzzle);
            wyvern.setBreathState(BREATH_CHARGE, 0);
            wyvern.setMouthGlow(0.15f);

            // Âm thanh Pha 1: ENDER_DRAGON_GROWL pitch 0.75F
            wyvern.level().playSound(null, wyvern.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL,
                    SoundSource.HOSTILE, 1.25f, 0.75f);
        }

        @Override
        public void tick() {
            LivingEntity target = wyvern.getTarget();
            applyStanceMovement(target);

            if (phase == BREATH_CHARGE) {
                // Nếu mục tiêu chết giữa chừng pha tụ lực -> chuyển sang hồi khí mượt
                if (target == null || !target.isAlive()) {
                    enterRecover();
                    return;
                }

                // Khóa hướng ban đầu mượt theo mục tiêu trong pha tụ hỏa
                Vec3 muzzle = wyvern.getBreathMuzzlePos();
                Vec3 diff = targetAimPoint(target).subtract(muzzle);
                float desiredYaw = yawFromVec(diff);
                float desiredPitch = pitchFromVec(diff);
                this.aimYaw = stepAngle(this.aimYaw, desiredYaw, 5.5f);
                this.aimPitch = Mth.clamp(stepLinear(this.aimPitch, desiredPitch, 4.5f), -42.0f, 72.0f);

                applyWyvernOrientation(6.0f);
                syncAimAndRaycast(wyvern.getBreathMuzzlePos());

                float chargeProg = Mth.clamp((phaseTick + 1.0f) / BREATH_CHARGE_TICKS, 0.0f, 1.0f);
                wyvern.setMouthGlow(chargeProg);
                wyvern.setBreathState(BREATH_CHARGE, phaseTick);

                phaseTick++;
                if (phaseTick >= BREATH_CHARGE_TICKS) {
                    phase = BREATH_FIRING;
                    phaseTick = 0;
                    wyvern.setBreathState(BREATH_FIRING, 0);
                    wyvern.setMouthGlow(1.0f);
                }
                return;
            }

            if (phase == BREATH_FIRING) {
                if (target != null && target.isAlive()) {
                    // Đuổi mục tiêu với tốc độ xoay giới hạn cứng tối đa 2.8° / tick để người chơi né được
                    Vec3 muzzle = wyvern.getBreathMuzzlePos();
                    Vec3 diff = targetAimPoint(target).subtract(muzzle);
                    float desiredYaw = yawFromVec(diff);
                    float desiredPitch = pitchFromVec(diff);
                    this.aimYaw = stepAngle(this.aimYaw, desiredYaw, BREATH_MAX_TURN_DEG_PER_TICK);
                    this.aimPitch = Mth.clamp(
                            stepLinear(this.aimPitch, desiredPitch, BREATH_MAX_TURN_DEG_PER_TICK),
                            -42.0f, 74.0f
                    );
                } else {
                    // Mục tiêu đã bị hạ -> chuyển êm sang pha hồi khí
                    enterRecover();
                    return;
                }

                applyWyvernOrientation(BREATH_MAX_TURN_DEG_PER_TICK + 0.6f);
                Vec3 muzzle = wyvern.getBreathMuzzlePos();
                Vec3 breathDir = syncAimAndRaycast(muzzle);
                wyvern.setBreathState(BREATH_FIRING, phaseTick);
                wyvern.setMouthGlow(1.0f);

                // Âm thanh phun lửa lặp mỗi 6 ticks: BLAZE_SHOOT + FIRE_AMBIENT (pitch 0.65F)
                if (phaseTick % 6 == 0) {
                    wyvern.level().playSound(null, wyvern.blockPosition(), SoundEvents.BLAZE_SHOOT,
                            SoundSource.HOSTILE, 0.85f, 0.65f);
                    wyvern.level().playSound(null, wyvern.blockPosition(), SoundEvents.FIRE_AMBIENT,
                            SoundSource.HOSTILE, 1.15f, 0.65f);
                }

                // Hitbox hình nón & sát thương công bằng mỗi 5 ticks (0.25s)
                if (phaseTick % 5 == 0 && wyvern.level() instanceof ServerLevel sl) {
                    applyConeBreathDamage(sl, muzzle, lastImpactPos, breathDir);
                }

                phaseTick++;
                if (phaseTick >= BREATH_FIRING_TICKS) {
                    enterRecover();
                }
                return;
            }

            if (phase == BREATH_RECOVER) {
                wyvern.setBreathState(BREATH_RECOVER, phaseTick);
                float fade = 1.0f - Mth.clamp(phaseTick / 7.5f, 0.0f, 1.0f);
                wyvern.setMouthGlow(fade);
                wyvern.setXRot(Mth.lerp(0.28f, wyvern.getXRot(), 0.0f));

                phaseTick++;
                if (phaseTick >= BREATH_RECOVER_TICKS) {
                    phase = BREATH_NONE;
                }
            }
        }

        private void enterRecover() {
            this.phase = BREATH_RECOVER;
            this.phaseTick = 0;
            wyvern.setBreathState(BREATH_RECOVER, 0);
        }

        @Override
        public void stop() {
            this.phase = BREATH_NONE;
            this.phaseTick = 0;
            wyvern.setBreathState(BREATH_NONE, 0);
            wyvern.setBreathTargetPos(wyvern.position(), false);
            wyvern.setMouthGlow(0.0f);
            // Cooldown cá nhân 360 - 460 ticks (18.0s - 23.0s)
            wyvern.breathCooldown = BREATH_COOLDOWN_MIN_TICKS
                    + wyvern.getRandom().nextInt(BREATH_COOLDOWN_EXTRA_TICKS);
        }

        private void applyStanceMovement(@Nullable LivingEntity target) {
            if (!wyvern.isFlying()) {
                // Mặt đất: khóa di chuyển chân, ghì trụ 2 chân sau vững vàng
                wyvern.getNavigation().stop();
                Vec3 dm = wyvern.getDeltaMovement();
                wyvern.setDeltaMovement(dm.x * 0.20, dm.y, dm.z * 0.20);
                return;
            }

            // Trên không: lượn chậm ngang ở độ cao 10 - 16 block rồi cúi đầu phun chéo xuống mục tiêu
            double tx = target != null ? target.getX() : lastImpactPos.x;
            double ty = target != null ? target.getY() : wyvern.getY() - 12.0;
            double tz = target != null ? target.getZ() : lastImpactPos.z;

            double rx = wyvern.getX() - tx;
            double rz = wyvern.getZ() - tz;
            double horizDist = Math.sqrt(rx * rx + rz * rz);
            double nx = horizDist > 0.2 ? (rx / horizDist) : 1.0;
            double nz = horizDist > 0.2 ? (rz / horizDist) : 0.0;

            // Vận tốc tiếp tuyến ngang chậm (~0.17 b/t) + giữ khoảng cách ngang an toàn 7..13 block
            double tanX = -nz * strafeDir * 0.17;
            double tanZ = nx * strafeDir * 0.17;
            double radialPush = 0.0;
            if (horizDist < 7.0) radialPush = 0.08;
            else if (horizDist > 13.5) radialPush = -0.10;

            double groundY = wyvern.findGroundY(wyvern.getX(), wyvern.getY(), wyvern.getZ());
            double refFloor = Math.max(groundY, ty);
            double targetAlt = Mth.clamp(refFloor + airDesiredHeight, refFloor + 10.0, refFloor + 16.0);
            double vy = Mth.clamp((targetAlt - wyvern.getY()) * 0.10, -0.18, 0.22);

            Vec3 desiredVel = new Vec3(tanX + nx * radialPush, vy, tanZ + nz * radialPush);
            Vec3 nextVel = wyvern.getDeltaMovement().lerp(desiredVel, 0.16);
            wyvern.setDeltaMovement(nextVel);
            wyvern.setFlightMode(vy > 0.05 ? FLIGHT_FLY : FLIGHT_GLIDE);
        }

        private void applyWyvernOrientation(float bodyTurnDeg) {
            // Quét đầu theo góc nhắm, thân xoay theo vừa phải để cổ xoay tự nhiên
            float bodyDiff = Mth.wrapDegrees(aimYaw - wyvern.yBodyRot);
            float bodyStep = Mth.clamp(bodyDiff, -bodyTurnDeg, bodyTurnDeg);
            float nextBody = Mth.wrapDegrees(wyvern.yBodyRot + bodyStep);
            wyvern.yBodyRot = nextBody;
            wyvern.setYRot(aimYaw);
            wyvern.yHeadRot = aimYaw;
            wyvern.setXRot(aimPitch);
        }

        private Vec3 syncAimAndRaycast(Vec3 muzzle) {
            Vec3 breathDir = Vec3.directionFromRotation(aimPitch, aimYaw).normalize();
            Vec3 maxEnd = muzzle.add(breathDir.scale(BREATH_MAX_RANGE));

            // Raycast chặn bởi địa hình / vách núi (KHÔNG phá block, KHÔNG đặt block lửa!)
            BlockHitResult hit = wyvern.level().clip(new ClipContext(
                    muzzle,
                    maxEnd,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    wyvern
            ));
            this.lastHitBlock = hit.getType() == HitResult.Type.BLOCK;
            this.lastImpactPos = this.lastHitBlock ? hit.getLocation() : maxEnd;
            wyvern.setBreathTargetPos(this.lastImpactPos, this.lastHitBlock);
            return breathDir;
        }

        private void applyConeBreathDamage(ServerLevel sl, Vec3 muzzle, Vec3 impact, Vec3 breathDir) {
            Vec3 seg = impact.subtract(muzzle);
            double segLen = seg.length();
            if (segLen < 0.25) {
                return;
            }
            Vec3 segDir = seg.scale(1.0 / segLen);

            AABB scanBox = new AABB(muzzle, impact).inflate(2.2D);
            var candidates = sl.getEntitiesOfClass(
                    LivingEntity.class,
                    scanBox,
                    e -> e.isAlive() && !e.isSpectator() && !(e instanceof MagmaWyvernEntity)
            );
            if (candidates.isEmpty()) {
                return;
            }

            DamageSource fireBreathSource = new DamageSource(
                    sl.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.ON_FIRE),
                    wyvern
            );

            for (LivingEntity victim : candidates) {
                Vec3 victimCenter = victim.position().add(0.0, victim.getBbHeight() * 0.5, 0.0);
                Vec3 toVictim = victimCenter.subtract(muzzle);
                double along = toVictim.dot(segDir);
                if (along < -0.3 || along > segLen + 0.55) {
                    continue;
                }

                // Bán kính hình nón nở đều từ 0.5b tại miệng đến 1.7b ở tầm tối đa 18b
                double t = Mth.clamp(along / BREATH_MAX_RANGE, 0.0, 1.0);
                double coneRadius = Mth.lerp(t, 0.5, 1.7) + victim.getBbWidth() * 0.5;
                Vec3 closest = muzzle.add(segDir.scale(Mth.clamp(along, 0.0, segLen)));
                if (closest.distanceToSqr(victimCenter) > coneRadius * coneRadius) {
                    continue;
                }

                // Gây 4.0 sát thương lửa, đốt cháy 4.0s và đẩy lùi nhẹ theo hướng luồng lửa
                victim.hurt(fireBreathSource, 4.0f);
                victim.igniteForSeconds(4.0f);
                Vec3 push = new Vec3(breathDir.x * 0.20, Math.max(0.04, breathDir.y * 0.08 + 0.05), breathDir.z * 0.20);
                victim.setDeltaMovement(victim.getDeltaMovement().add(push));
                victim.hurtMarked = true;
            }
        }

        private static Vec3 targetAimPoint(LivingEntity target) {
            return target.position().add(0.0, target.getBbHeight() * 0.52, 0.0);
        }

        private static float yawFromVec(Vec3 v) {
            return Mth.wrapDegrees((float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90.0f);
        }

        private static float pitchFromVec(Vec3 v) {
            double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
            return (float) (-(Mth.atan2(v.y, Math.max(1e-4, horiz)) * Mth.RAD_TO_DEG));
        }

        private static float stepAngle(float currentDeg, float targetDeg, float maxStepDeg) {
            float diff = Mth.clamp(Mth.wrapDegrees(targetDeg - currentDeg), -maxStepDeg, maxStepDeg);
            return Mth.wrapDegrees(currentDeg + diff);
        }

        private static float stepLinear(float current, float target, float maxStep) {
            return current + Mth.clamp(target - current, -maxStep, maxStep);
        }
    }

    /**
     * AI bay lượn theo đàn nhẹ (60+ FPS) quanh `flockHomePos` trên bầu trời vùng núi khi không giao chiến:
     * - Lượn vòng rộng bán kính 18–28 block ở độ cao 16–32 block trên sườn núi.
     * - Lực tách đàn nhẹ (`separation`, giữ khoảng cách tối thiểu 5.0 block) để cánh không đâm xuyên nhau.
     * - Sau khi sà xuống giao chiến xong sẽ tự cất cánh bay vút trở lại nhập đàn trên không.
     */
    private static final class FlockSkySoarGoal extends Goal {
        private static final double MIN_SEPARATION_DIST = 5.0;
        private static final double MIN_SEPARATION_DIST_SQ = MIN_SEPARATION_DIST * MIN_SEPARATION_DIST;

        private final MagmaWyvernEntity wyvern;
        private double orbitRadius = 22.0;
        private double desiredAboveGround = 24.0;
        private float orbitAngle = 0.0f;
        private float angularSpeed = 0.017f;
        private int orbitDir = 1;
        private double wavePhase = 0.0;
        private int glidePhaseOffset = 0;

        // Bộ đệm giảm tải truy vấn heightmap & entity (giữ 60+ FPS ổn định)
        private int terrainSampleCooldown = 0;
        private int separationSampleCooldown = 0;
        private double cachedTargetY = Double.NaN;
        private Vec3 cachedSeparation = Vec3.ZERO;

        FlockSkySoarGoal(MagmaWyvernEntity wyvern) {
            this.wyvern = wyvern;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!wyvern.hasFlockHome() || wyvern.getActionType() != ACTION_NONE || wyvern.isBreathing()) {
                return false;
            }
            LivingEntity t = wyvern.getTarget();
            return t == null || !t.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            BlockPos home = wyvern.getFlockHomePos();
            if (home == null) {
                return;
            }
            RandomSource rand = wyvern.getRandom();
            this.orbitRadius = 18.0 + rand.nextDouble() * 10.0;         // 18..28 block
            this.desiredAboveGround = 16.0 + rand.nextDouble() * 16.0;  // 16..32 block trên sườn núi
            this.angularSpeed = 0.014f + rand.nextFloat() * 0.006f;
            // Cả bầy xoay cùng chiều quay dựa theo tọa độ neo -> bay thành đàn đồng điệu, ít cắt mặt nhau
            this.orbitDir = (((home.getX() ^ home.getZ()) & 1) == 0) ? 1 : -1;
            this.wavePhase = rand.nextDouble() * Mth.TWO_PI;
            this.glidePhaseOffset = rand.nextInt(90);
            this.orbitAngle = (float) Math.atan2(
                    wyvern.getZ() - (home.getZ() + 0.5),
                    wyvern.getX() - (home.getX() + 0.5)
            );
            this.terrainSampleCooldown = 0;
            this.separationSampleCooldown = 0;
            this.cachedTargetY = home.getY();
            this.cachedSeparation = Vec3.ZERO;

            // Nếu vừa đáp đất giao chiến xong -> lập tức vỗ cánh bay vút lên lại đội hình
            if (!wyvern.isFlying()) {
                wyvern.setFlightMode(FLIGHT_FLY);
                Vec3 dm = wyvern.getDeltaMovement();
                wyvern.setDeltaMovement(dm.x, 0.48, dm.z);
                wyvern.level().playSound(null, wyvern.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP,
                        SoundSource.HOSTILE, 0.90f, 1.05f);
            }
        }

        @Override
        public void tick() {
            BlockPos home = wyvern.getFlockHomePos();
            if (home == null) {
                return;
            }

            if (!wyvern.isFlying()) {
                wyvern.setFlightMode(FLIGHT_FLY);
            }

            // Tiến góc quỹ đạo mượt theo hướng lượn của bầy
            orbitAngle += orbitDir * angularSpeed;
            double wpX = home.getX() + 0.5 + Math.cos(orbitAngle) * orbitRadius;
            double wpZ = home.getZ() + 0.5 + Math.sin(orbitAngle) * orbitRadius;

            // Lấy mẫu độ cao địa hình mỗi 4 tick để duy trì 16–32 block phía trên sườn núi
            if (--terrainSampleCooldown <= 0 || !Double.isFinite(cachedTargetY)) {
                terrainSampleCooldown = 4;
                int wpGround = wyvern.level().getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(wpX), Mth.floor(wpZ));
                int hereGround = wyvern.level().getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(wyvern.getX()), Mth.floor(wyvern.getZ()));
                double refGround = Math.max(wpGround, hereGround);
                double minSkyY = refGround + 16.0;
                double maxSkyY = Math.min(wyvern.level().getMaxBuildHeight() - 8.0, refGround + 32.0);
                double gentleWave = Math.sin(wyvern.tickCount * 0.035 + wavePhase) * 2.5;
                cachedTargetY = Mth.clamp(
                        refGround + desiredAboveGround + gentleWave,
                        minSkyY,
                        Math.max(minSkyY, maxSkyY)
                );
            }

            // Lực tách đàn nhẹ (separation >= 5.0 block) kiểm tra mỗi 3 tick để giữ 60+ FPS
            if (--separationSampleCooldown <= 0) {
                separationSampleCooldown = 3;
                cachedSeparation = computeFlockSeparation();
            }

            Vec3 toWaypoint = new Vec3(wpX - wyvern.getX(), cachedTargetY - wyvern.getY(), wpZ - wyvern.getZ());
            double dist = toWaypoint.length();
            Vec3 cruiseVel = dist > 0.5
                    ? toWaypoint.scale(Math.min(0.46, dist * 0.085) / dist)
                    : Vec3.ZERO;

            // Giới hạn tốc độ leo / hạ độ cao mượt mà
            double vy = Mth.clamp(cruiseVel.y + cachedSeparation.y, -0.24, 0.28);
            double vx = cruiseVel.x + cachedSeparation.x;
            double vz = cruiseVel.z + cachedSeparation.z;

            // Tránh vách đá nhô cao bất ngờ
            if (wyvern.horizontalCollision) {
                Vec3 toHome = new Vec3(home.getX() + 0.5 - wyvern.getX(), 0.0, home.getZ() + 0.5 - wyvern.getZ());
                if (toHome.horizontalDistanceSqr() > 0.25) {
                    Vec3 inward = toHome.normalize().scale(0.28);
                    vx = inward.x;
                    vz = inward.z;
                }
                vy = Math.max(vy, 0.26);
            }

            Vec3 desiredVel = new Vec3(vx, vy, vz);
            Vec3 nextVel = wyvern.getDeltaMovement().lerp(desiredVel, 0.20);
            wyvern.setDeltaMovement(nextVel);

            if (nextVel.horizontalDistanceSqr() > 0.0025) {
                wyvern.smoothFaceTarget(nextVel, 6.5f);
            }

            // Đan xen tự nhiên giữa vỗ cánh (`FLIGHT_FLY`) khi lấy độ cao và sải cánh lượn (`FLIGHT_GLIDE`)
            boolean climbing = nextVel.y > 0.05 || wyvern.getY() < cachedTargetY - 3.5;
            boolean glideWindow = ((wyvern.tickCount + glidePhaseOffset) % 90) < 54;
            wyvern.setFlightMode((!climbing && glideWindow && nextVel.horizontalDistanceSqr() > 0.025)
                    ? FLIGHT_GLIDE
                    : FLIGHT_FLY);
        }

        private Vec3 computeFlockSeparation() {
            AABB scanBox = wyvern.getBoundingBox().inflate(5.5D);
            var peers = wyvern.level().getEntitiesOfClass(
                    MagmaWyvernEntity.class,
                    scanBox,
                    other -> other != wyvern && other.isAlive()
            );
            if (peers.isEmpty()) {
                return Vec3.ZERO;
            }
            double sx = 0.0;
            double sy = 0.0;
            double sz = 0.0;
            for (MagmaWyvernEntity other : peers) {
                double dx = wyvern.getX() - other.getX();
                double dy = wyvern.getY() - other.getY();
                double dz = wyvern.getZ() - other.getZ();
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq < MIN_SEPARATION_DIST_SQ) {
                    double dist = Math.sqrt(distSq);
                    double weight = (MIN_SEPARATION_DIST - dist) / MIN_SEPARATION_DIST;
                    if (dist > 0.05) {
                        double inv = 1.0 / dist;
                        sx += dx * inv * weight * 0.26;
                        sy += dy * inv * weight * 0.14;
                        sz += dz * inv * weight * 0.26;
                    } else {
                        sx += ((wyvern.getId() & 1) == 0 ? 0.22 : -0.22);
                        sy += 0.12;
                    }
                }
            }
            double magSq = sx * sx + sy * sy + sz * sz;
            if (magSq > 0.34 * 0.34) {
                double scale = 0.34 / Math.sqrt(magSq);
                sx *= scale;
                sy *= scale;
                sz *= scale;
            }
            return new Vec3(sx, sy, sz);
        }
    }

    /** Đi bộ trên mặt đất CHỈ áp dụng cho rồng không bay và không thuộc bầy lượn trên trời. */
    private static final class WyvernGroundStrollGoal extends WaterAvoidingRandomStrollGoal {
        private final MagmaWyvernEntity wyvern;

        WyvernGroundStrollGoal(MagmaWyvernEntity wyvern, double speed) {
            super(wyvern, speed);
            this.wyvern = wyvern;
        }

        @Override
        public boolean canUse() {
            return !wyvern.isFlying() && !wyvern.hasFlockHome() && !wyvern.isBreathing() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !wyvern.isFlying() && !wyvern.hasFlockHome() && !wyvern.isBreathing() && super.canContinueToUse();
        }
    }
}
