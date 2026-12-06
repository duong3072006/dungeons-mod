package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AbyssalAnchorColossusEntity;
import com.chroniclekeeps.entity.AbyssalAnchorProjectileEntity;
import com.chroniclekeeps.entity.AbyssalVfxEntity;
import com.chroniclekeeps.entity.AnubisExecutionerEntity;
import com.chroniclekeeps.entity.AnubisKhopeshWaveEntity;
import com.chroniclekeeps.entity.AnubisVfxEntity;
import com.chroniclekeeps.entity.CathedralKingEntity;
import com.chroniclekeeps.entity.CherryShogunEntity;
import com.chroniclekeeps.entity.GildedScorpionEntity;
import com.chroniclekeeps.entity.HollowStagCloneEntity;
import com.chroniclekeeps.entity.HollowStagEntity;
import com.chroniclekeeps.entity.EntanglingRootEntity;
import com.chroniclekeeps.entity.FrostCubEntity;
import com.chroniclekeeps.entity.GlacialSpikeEntity;
import com.chroniclekeeps.entity.IceTigerBossEntity;
import com.chroniclekeeps.entity.JungleSentinelEntity;
import com.chroniclekeeps.entity.MegalodonEntity;
import com.chroniclekeeps.entity.MiniWytherEntity;
import com.chroniclekeeps.entity.MoltenGoldProjectileEntity;
import com.chroniclekeeps.entity.PoseidonEntity;
import com.chroniclekeeps.entity.RadiantSlashEntity;
import com.chroniclekeeps.entity.SakuraDomainVfxEntity;
import com.chroniclekeeps.entity.SakuraDragonProjectileEntity;
import com.chroniclekeeps.entity.SakuraSlashProjectileEntity;
import com.chroniclekeeps.entity.SakuraSlashVfxEntity;
import com.chroniclekeeps.entity.SentinelEarthSpikeEntity;
import com.chroniclekeeps.entity.SentinelQuakeWaveEntity;
import com.chroniclekeeps.entity.SwampBogWardenEntity;
import com.chroniclekeeps.entity.SwampRootSpikeEntity;
import com.chroniclekeeps.entity.ThrownBoulderEntity;
import com.chroniclekeeps.entity.VenomMireBoltEntity;
import com.chroniclekeeps.entity.WytherBossEntity;
import com.chroniclekeeps.entity.WytherSkullEntity;
import com.chroniclekeeps.entity.wyvern.MagmaWyvernEntity;
import com.chroniclekeeps.entity.wyvern.WyvernEmberEntity;
import com.chroniclekeeps.entity.wyvern.WyvernSpawning;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ModEntities {
	public static final EntityType<WytherBossEntity> WYTHER_BOSS = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("wyther_boss"),
		EntityType.Builder.of(WytherBossEntity::new, MobCategory.MONSTER)
			.sized(1.4f, 3.6f)
			.fireImmune()
			.clientTrackingRange(10)
			.build()
	);

	public static final EntityType<MiniWytherEntity> MINI_WYTHER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("mini_wyther"),
		EntityType.Builder.of(MiniWytherEntity::new, MobCategory.MONSTER)
			.sized(0.75f, 1.35f)
			.fireImmune()
			.clientTrackingRange(8)
			.build()
	);

	public static final EntityType<WytherSkullEntity> WYTHER_SKULL = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("wyther_skull"),
		EntityType.Builder.<WytherSkullEntity>of(WytherSkullEntity::new, MobCategory.MISC)
			.sized(0.3125f, 0.3125f)
			.clientTrackingRange(4)
			.updateInterval(10)
			.build()
	);

	public static final EntityType<MegalodonEntity> MEGALODON = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("megalodon"),
		EntityType.Builder.of(MegalodonEntity::new, MobCategory.MONSTER)
			.sized(3.8f, 2.4f)
			.eyeHeight(1.5f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<PoseidonEntity> POSEIDON = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("poseidon"),
		EntityType.Builder.of(PoseidonEntity::new, MobCategory.MONSTER)
			.sized(1.1f, 3.1f)
			.eyeHeight(2.75f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CathedralKingEntity> CATHEDRAL_KING = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("cathedral_king"),
		EntityType.Builder.of(CathedralKingEntity::new, MobCategory.MONSTER)
			.sized(1.25f, 3.15f)
			.eyeHeight(2.85f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<RadiantSlashEntity> RADIANT_SLASH = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("radiant_slash"),
		EntityType.Builder.<RadiantSlashEntity>of(RadiantSlashEntity::new, MobCategory.MISC)
			.sized(1.6f, 0.9f)
			.fireImmune()
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<IceTigerBossEntity> ICE_TIGER_BOSS = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("ice_tiger_boss"),
		EntityType.Builder.of(IceTigerBossEntity::new, MobCategory.MONSTER)
			.sized(3.08f, 2.66f)
			.eyeHeight(2.1f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<FrostCubEntity> FROST_CUB = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("frost_cub"),
		EntityType.Builder.of(FrostCubEntity::new, MobCategory.MONSTER)
			.sized(0.95f, 0.85f)
			.eyeHeight(0.66f)
			.clientTrackingRange(12)
			.updateInterval(2)
			.build()
	);

	public static final EntityType<GlacialSpikeEntity> GLACIAL_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("glacial_spike"),
		EntityType.Builder.<GlacialSpikeEntity>of(GlacialSpikeEntity::new, MobCategory.MISC)
			.sized(0.95f, 1.85f)
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<JungleSentinelEntity> JUNGLE_SENTINEL = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("jungle_sentinel"),
		EntityType.Builder.of(JungleSentinelEntity::new, MobCategory.MONSTER)
			.sized(2.8f, 3.6f)
			.eyeHeight(2.9f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<ThrownBoulderEntity> THROWN_BOULDER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("thrown_boulder"),
		EntityType.Builder.<ThrownBoulderEntity>of(ThrownBoulderEntity::new, MobCategory.MISC)
			.sized(1.15f, 1.15f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<EntanglingRootEntity> ENTANGLING_ROOT = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("entangling_root"),
		EntityType.Builder.<EntanglingRootEntity>of(EntanglingRootEntity::new, MobCategory.MISC)
			.sized(0.8f, 0.2f)
			.fireImmune()
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SwampBogWardenEntity> SWAMP_BOG_WARDEN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("swamp_bog_warden"),
		EntityType.Builder.of(SwampBogWardenEntity::new, MobCategory.MONSTER)
			.sized(4.0f, 4.4f)
			.eyeHeight(3.45f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SwampRootSpikeEntity> SWAMP_ROOT_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("swamp_root_spike"),
		EntityType.Builder.<SwampRootSpikeEntity>of(SwampRootSpikeEntity::new, MobCategory.MISC)
			.sized(0.95f, 2.2f)
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<VenomMireBoltEntity> VENOM_MIRE_BOLT = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("venom_mire_bolt"),
		EntityType.Builder.<VenomMireBoltEntity>of(VenomMireBoltEntity::new, MobCategory.MISC)
			.sized(0.75f, 0.75f)
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<HollowStagEntity> HOLLOW_STAG = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("hollow_stag"),
		EntityType.Builder.of(HollowStagEntity::new, MobCategory.MONSTER)
			.sized(2.4f, 4.6f)
			.eyeHeight(3.8f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<HollowStagCloneEntity> HOLLOW_STAG_CLONE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("hollow_stag_clone"),
		EntityType.Builder.of(HollowStagCloneEntity::new, MobCategory.MONSTER)
			.sized(1.8f, 3.8f)
			.eyeHeight(3.2f)
			.fireImmune()
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<GildedScorpionEntity> GILDED_SCORPION = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("gilded_scorpion"),
		EntityType.Builder.of(GildedScorpionEntity::new, MobCategory.MONSTER)
			.sized(3.2f, 3.0f)
			.eyeHeight(1.5f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<MoltenGoldProjectileEntity> MOLTEN_GOLD_PROJECTILE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("molten_gold_projectile"),
		EntityType.Builder.<MoltenGoldProjectileEntity>of(MoltenGoldProjectileEntity::new, MobCategory.MISC)
			.sized(0.65f, 0.65f)
			.fireImmune()
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CherryShogunEntity> CHERRY_SHOGUN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("cherry_shogun"),
		EntityType.Builder.of(CherryShogunEntity::new, MobCategory.MONSTER)
			.sized(1.6f, 4.2f)
			.eyeHeight(3.5f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SakuraSlashProjectileEntity> SAKURA_SLASH_PROJECTILE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sakura_slash_projectile"),
		EntityType.Builder.<SakuraSlashProjectileEntity>of(SakuraSlashProjectileEntity::new, MobCategory.MISC)
			.sized(1.8f, 0.9f)
			.fireImmune()
			.clientTrackingRange(12)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SakuraSlashVfxEntity> SAKURA_SLASH_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sakura_slash_vfx"),
		EntityType.Builder.<SakuraSlashVfxEntity>of(SakuraSlashVfxEntity::new, MobCategory.MISC)
			.sized(0.1f, 0.1f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SakuraDomainVfxEntity> SAKURA_DOMAIN_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sakura_domain_vfx"),
		EntityType.Builder.<SakuraDomainVfxEntity>of(SakuraDomainVfxEntity::new, MobCategory.MISC)
			.sized(0.1f, 0.1f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SakuraDragonProjectileEntity> SAKURA_DRAGON_PROJECTILE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sakura_dragon_projectile"),
		EntityType.Builder.<SakuraDragonProjectileEntity>of(SakuraDragonProjectileEntity::new, MobCategory.MISC)
			.sized(2.0f, 1.8f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AbyssalAnchorColossusEntity> ABYSSAL_ANCHOR_COLOSSUS = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("abyssal_anchor_colossus"),
		EntityType.Builder.of(AbyssalAnchorColossusEntity::new, MobCategory.MONSTER)
			.sized(2.0f, 4.1f)
			.eyeHeight(3.4f)
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AbyssalAnchorProjectileEntity> ABYSSAL_ANCHOR_PROJECTILE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("abyssal_anchor_projectile"),
		EntityType.Builder.<AbyssalAnchorProjectileEntity>of(AbyssalAnchorProjectileEntity::new, MobCategory.MISC)
			.sized(1.4f, 1.4f)
			.noSave()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AbyssalVfxEntity> ABYSSAL_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("abyssal_vfx"),
		EntityType.Builder.<AbyssalVfxEntity>of(AbyssalVfxEntity::new, MobCategory.MISC)
			.sized(0.1f, 0.1f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AnubisExecutionerEntity> ANUBIS_EXECUTIONER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("anubis_executioner"),
		EntityType.Builder.of(AnubisExecutionerEntity::new, MobCategory.MONSTER)
			.sized(1.6f, 4.3f)
			.eyeHeight(3.6f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AnubisKhopeshWaveEntity> ANUBIS_KHOPESH_WAVE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("anubis_khopesh_wave"),
		EntityType.Builder.<AnubisKhopeshWaveEntity>of(AnubisKhopeshWaveEntity::new, MobCategory.MISC)
			.sized(1.8f, 0.9f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AnubisVfxEntity> ANUBIS_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("anubis_vfx"),
		EntityType.Builder.<AnubisVfxEntity>of(AnubisVfxEntity::new, MobCategory.MISC)
			.sized(0.1f, 0.1f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SentinelEarthSpikeEntity> SENTINEL_EARTH_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sentinel_earth_spike"),
		EntityType.Builder.<SentinelEarthSpikeEntity>of(SentinelEarthSpikeEntity::new, MobCategory.MISC)
			.sized(1.1f, 2.2f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SentinelQuakeWaveEntity> SENTINEL_QUAKE_WAVE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sentinel_quake_wave"),
		EntityType.Builder.<SentinelQuakeWaveEntity>of(SentinelQuakeWaveEntity::new, MobCategory.MISC)
			.sized(0.1f, 0.1f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	// Standalone Regular Mob (NOT a Boss): Magma Wyvern & Ember Spit Projectile
	public static final EntityType<MagmaWyvernEntity> MAGMA_WYVERN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("magma_wyvern"),
		EntityType.Builder.of(MagmaWyvernEntity::new, MobCategory.MONSTER)
			.sized(MagmaWyvernEntity.HITBOX_WIDTH, MagmaWyvernEntity.HITBOX_HEIGHT)
			.eyeHeight(MagmaWyvernEntity.HITBOX_EYE_HEIGHT)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(2)
			.build()
	);

	public static final EntityType<WyvernEmberEntity> WYVERN_EMBER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("wyvern_ember"),
		EntityType.Builder.<WyvernEmberEntity>of(WyvernEmberEntity::new, MobCategory.MISC)
			.sized(0.55f, 0.55f)
			.noSave()
			.noSummon()
			.fireImmune()
			.clientTrackingRange(48)
			.updateInterval(1)
			.build()
	);

	private ModEntities() {
	}

	public static void register() {
		FabricDefaultAttributeRegistry.register(WYTHER_BOSS, WytherBossEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MINI_WYTHER, MiniWytherEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MEGALODON, MegalodonEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(POSEIDON, PoseidonEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CATHEDRAL_KING, CathedralKingEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ICE_TIGER_BOSS, IceTigerBossEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FROST_CUB, FrostCubEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(JUNGLE_SENTINEL, JungleSentinelEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SWAMP_BOG_WARDEN, SwampBogWardenEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(HOLLOW_STAG, HollowStagEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(HOLLOW_STAG_CLONE, HollowStagCloneEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GILDED_SCORPION, GildedScorpionEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CHERRY_SHOGUN, CherryShogunEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ABYSSAL_ANCHOR_COLOSSUS, AbyssalAnchorColossusEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ANUBIS_EXECUTIONER, AnubisExecutionerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MAGMA_WYVERN, MagmaWyvernEntity.createWyvernAttributes());
		SpawnPlacements.register(
			MEGALODON,
			SpawnPlacementTypes.IN_WATER,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			MegalodonEntity::checkMegalodonSpawnRules
		);
		SpawnPlacements.register(
			POSEIDON,
			SpawnPlacementTypes.IN_WATER,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			PoseidonEntity::checkPoseidonSpawnRules
		);
		WyvernSpawning.init();
	}
}
