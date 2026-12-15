package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.AbyssalAnchorColossusEntity;
import com.chroniclekeeps.entity.AbyssalAnchorProjectileEntity;
import com.chroniclekeeps.entity.AbyssalVfxEntity;
import com.chroniclekeeps.entity.AmethystArchonEntity;
import com.chroniclekeeps.entity.AmethystJavelinEntity;
import com.chroniclekeeps.entity.AmethystPrismBeamEntity;
import com.chroniclekeeps.entity.AmethystShardProjectileEntity;
import com.chroniclekeeps.entity.AmethystSpikeEntity;
import com.chroniclekeeps.entity.AmethystStalactiteEntity;
import com.chroniclekeeps.entity.AmethystVfxEntity;
import com.chroniclekeeps.entity.AnubisExecutionerEntity;
import com.chroniclekeeps.entity.AnubisKhopeshWaveEntity;
import com.chroniclekeeps.entity.AnubisVfxEntity;
import com.chroniclekeeps.entity.ArchonCrystalShardEntity;
import com.chroniclekeeps.entity.AstralRodProjectileEntity;
import com.chroniclekeeps.entity.BastionCentaurEntity;
import com.chroniclekeeps.entity.CathedralKingEntity;
import com.chroniclekeeps.entity.CatacombSoulWeaverEntity;
import com.chroniclekeeps.entity.CatacombSoulWeaverCageEntity;
import com.chroniclekeeps.entity.CherryShogunEntity;
import com.chroniclekeeps.entity.CloudspireGaleArrowEntity;
import com.chroniclekeeps.entity.CloudspireVfxEntity;
import com.chroniclekeeps.entity.CloudspireWyvernEntity;
import com.chroniclekeeps.entity.CryptBoneSpikeEntity;
import com.chroniclekeeps.entity.CryptMawBehemothEntity;
import com.chroniclekeeps.entity.CryptMawSoulHoundEntity;
import com.chroniclekeeps.entity.CryptSkeletonSoldierEntity;
import com.chroniclekeeps.entity.GildedScorpionEntity;
import com.chroniclekeeps.entity.GildedVenomLanceEntity;
import com.chroniclekeeps.entity.HollowStagCloneEntity;
import com.chroniclekeeps.entity.HollowStagEntity;
import com.chroniclekeeps.entity.EntanglingRootEntity;
import com.chroniclekeeps.entity.FoundryMagmaWyrmEntity;
import com.chroniclekeeps.entity.FoundryMagmaWyrmWhipArcEntity;
import com.chroniclekeeps.entity.FoundrySlagMortarEntity;
import com.chroniclekeeps.entity.FrostCubEntity;
import com.chroniclekeeps.entity.GlacialSpikeEntity;
import com.chroniclekeeps.entity.IceTigerBossEntity;
import com.chroniclekeeps.entity.InfernalCentaurMagmaSpikeEntity;
import com.chroniclekeeps.entity.InfernalCentaurTridentProjectileEntity;
import com.chroniclekeeps.entity.InfernalMagmaSpikeEntity;
import com.chroniclekeeps.entity.InfernalTuskBehemothEntity;
import com.chroniclekeeps.entity.InfernalTuskFlailMeteorEntity;
import com.chroniclekeeps.entity.JungleSentinelEntity;
import com.chroniclekeeps.entity.MegalodonEntity;
import com.chroniclekeeps.entity.MiniWytherEntity;
import com.chroniclekeeps.entity.MoltenGoldProjectileEntity;
import com.chroniclekeeps.entity.PoseidonEntity;
import com.chroniclekeeps.entity.RadiantSlashEntity;
import com.chroniclekeeps.entity.SakuraDragonProjectileEntity;
import com.chroniclekeeps.entity.SakuraSlashProjectileEntity;
import com.chroniclekeeps.entity.SakuraSlashVfxEntity;
import com.chroniclekeeps.entity.SentinelEarthSpikeEntity;
import com.chroniclekeeps.entity.SkyFeatherShardEntity;
import com.chroniclekeeps.entity.SoulfireArrowEntity;
import com.chroniclekeeps.entity.SoulfireSkeletonArcherEntity;
import com.chroniclekeeps.entity.SoulWebOrbEntity;
import com.chroniclekeeps.entity.SwampBogWardenEntity;
import com.chroniclekeeps.entity.SwampRootSpikeEntity;
import com.chroniclekeeps.entity.TempestBreathBeamEntity;
import com.chroniclekeeps.entity.ThrownBoulderEntity;
import com.chroniclekeeps.entity.VenomMireBoltEntity;
import com.chroniclekeeps.entity.VoidLeviathanRayEntity;
import com.chroniclekeeps.entity.VoidLeviathanRayLanceArrowEntity;
import com.chroniclekeeps.entity.VoidLeviathanRayStarShardEntity;
import com.chroniclekeeps.entity.WarpedVoidMantisEntity;
import com.chroniclekeeps.entity.WarpedVoidMantisRiftSlashEntity;
import com.chroniclekeeps.entity.WytherBossEntity;
import com.chroniclekeeps.entity.WytherSkullEntity;
import com.chroniclekeeps.entity.ape.StonebackApeEntity;
import com.chroniclekeeps.entity.ape.StonebackApeSpawning;
import com.chroniclekeeps.entity.creeper.JadeCrownCreeperEntity;
import com.chroniclekeeps.entity.creeper.JadeCrownCreeperSpawning;
import com.chroniclekeeps.entity.elite.kitsune.KitsuneCrystalOrbEntity;
import com.chroniclekeeps.entity.elite.kitsune.SilverKitsuneEntity;
import com.chroniclekeeps.entity.rogue.SkeletonRogueEntity;
import com.chroniclekeeps.entity.sketchfab.CrystalSpiderEntity;
import com.chroniclekeeps.entity.sketchfab.GlyphidPraetorianEntity;
import com.chroniclekeeps.entity.sketchfab.MegaWardenEntity;
import com.chroniclekeeps.entity.wyvern.MagmaWyvernEntity;
import com.chroniclekeeps.entity.wyvern.WyvernEmberEntity;
import com.chroniclekeeps.entity.wyvern.WyvernSpawning;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.biome.Biomes;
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

	public static final EntityType<AmethystArchonEntity> AMETHYST_ARCHON = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_archon"),
		EntityType.Builder.of(AmethystArchonEntity::new, MobCategory.MONSTER)
			.sized(2.0f, 5.0f)
			.eyeHeight(4.3f)
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AmethystSpikeEntity> AMETHYST_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_spike"),
		EntityType.Builder.<AmethystSpikeEntity>of(AmethystSpikeEntity::new, MobCategory.MISC)
			.sized(1.1f, 2.5f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AmethystShardProjectileEntity> AMETHYST_SHARD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_shard"),
		EntityType.Builder.<AmethystShardProjectileEntity>of(AmethystShardProjectileEntity::new, MobCategory.MISC)
			.sized(0.7f, 0.7f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AmethystVfxEntity> AMETHYST_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_vfx"),
		EntityType.Builder.<AmethystVfxEntity>of(AmethystVfxEntity::new, MobCategory.MISC)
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

	public static final EntityType<AmethystJavelinEntity> AMETHYST_JAVELIN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_javelin"),
		EntityType.Builder.<AmethystJavelinEntity>of(AmethystJavelinEntity::new, MobCategory.MISC)
			.sized(0.9f, 0.9f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AmethystStalactiteEntity> AMETHYST_STALACTITE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_stalactite"),
		EntityType.Builder.<AmethystStalactiteEntity>of(AmethystStalactiteEntity::new, MobCategory.MISC)
			.sized(1.4f, 2.8f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AmethystPrismBeamEntity> AMETHYST_PRISM_BEAM = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("amethyst_prism_beam"),
		EntityType.Builder.<AmethystPrismBeamEntity>of(AmethystPrismBeamEntity::new, MobCategory.MISC)
			.sized(0.2f, 0.2f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CloudspireWyvernEntity> CLOUDSPIRE_WYVERN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("cloudspire_wyvern"),
		EntityType.Builder.of(CloudspireWyvernEntity::new, MobCategory.MONSTER)
			.sized(4.6f, 6.4f)
			.eyeHeight(5.8f)
			.fireImmune()
			.clientTrackingRange(20)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<TempestBreathBeamEntity> TEMPEST_BREATH_BEAM = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("tempest_breath_beam"),
		EntityType.Builder.<TempestBreathBeamEntity>of(TempestBreathBeamEntity::new, MobCategory.MISC)
			.sized(0.2f, 0.2f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SkyFeatherShardEntity> SKY_FEATHER_SHARD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("sky_feather_shard"),
		EntityType.Builder.<SkyFeatherShardEntity>of(SkyFeatherShardEntity::new, MobCategory.MISC)
			.sized(0.7f, 0.7f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CloudspireVfxEntity> CLOUDSPIRE_VFX = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("cloudspire_vfx"),
		EntityType.Builder.<CloudspireVfxEntity>of(CloudspireVfxEntity::new, MobCategory.MISC)
			.sized(0.2f, 0.2f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CryptMawBehemothEntity> CRYPT_MAW_BEHEMOTH = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("crypt_maw_behemoth"),
		EntityType.Builder.of(CryptMawBehemothEntity::new, MobCategory.MONSTER)
			.sized(6.2f, 6.4f)
			.eyeHeight(5.0f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CryptBoneSpikeEntity> CRYPT_BONE_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("crypt_bone_spike"),
		EntityType.Builder.<CryptBoneSpikeEntity>of(CryptBoneSpikeEntity::new, MobCategory.MISC)
			.sized(1.1f, 2.5f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<InfernalTuskBehemothEntity> INFERNAL_TUSK_BEHEMOTH = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("infernal_tusk_behemoth"),
		EntityType.Builder.of(InfernalTuskBehemothEntity::new, MobCategory.MONSTER)
			.sized(3.6f, 3.0f)
			.eyeHeight(2.35f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<InfernalMagmaSpikeEntity> INFERNAL_MAGMA_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("infernal_magma_spike"),
		EntityType.Builder.<InfernalMagmaSpikeEntity>of(InfernalMagmaSpikeEntity::new, MobCategory.MISC)
			.sized(1.1f, 2.5f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CatacombSoulWeaverEntity> CATACOMB_SOUL_WEAVER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("catacomb_soul_weaver"),
		EntityType.Builder.of(CatacombSoulWeaverEntity::new, MobCategory.MONSTER)
			.sized(3.6f, 2.6f)
			.eyeHeight(1.35f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<SoulWebOrbEntity> SOUL_WEB_ORB = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("soul_web_orb"),
		EntityType.Builder.<SoulWebOrbEntity>of(SoulWebOrbEntity::new, MobCategory.MISC)
			.sized(0.75f, 0.75f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<FoundryMagmaWyrmEntity> FOUNDRY_MAGMA_WYRM = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("foundry_magma_wyrm"),
		EntityType.Builder.of(FoundryMagmaWyrmEntity::new, MobCategory.MONSTER)
			.sized(5.4f, 6.8f)
			.eyeHeight(6.1f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<FoundrySlagMortarEntity> FOUNDRY_SLAG_MORTAR = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("foundry_slag_mortar"),
		EntityType.Builder.<FoundrySlagMortarEntity>of(FoundrySlagMortarEntity::new, MobCategory.MISC)
			.sized(0.8f, 0.8f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(16)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<WarpedVoidMantisEntity> WARPED_VOID_MANTIS = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("warped_void_mantis"),
		EntityType.Builder.of(WarpedVoidMantisEntity::new, MobCategory.MONSTER)
			.sized(2.6f, 4.2f)
			.eyeHeight(3.45f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<BastionCentaurEntity> BASTION_CENTAUR = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("bastion_centaur"),
		EntityType.Builder.of(BastionCentaurEntity::new, MobCategory.MONSTER)
			.sized(6.0f, 8.8f)
			.eyeHeight(7.8f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<VoidLeviathanRayEntity> VOID_LEVIATHAN_RAY = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("void_leviathan_ray"),
		EntityType.Builder.of(VoidLeviathanRayEntity::new, MobCategory.MONSTER)
			.sized(5.2f, 2.6f)
			.eyeHeight(1.35f)
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<AstralRodProjectileEntity> ASTRAL_ROD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("astral_rod"),
		EntityType.Builder.<AstralRodProjectileEntity>of(AstralRodProjectileEntity::new, MobCategory.MISC)
			.sized(0.75f, 0.75f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CryptSkeletonSoldierEntity> CRYPT_SKELETON_SOLDIER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("crypt_skeleton_soldier"),
		EntityType.Builder.of(CryptSkeletonSoldierEntity::new, MobCategory.MONSTER)
			.sized(0.6f, 1.95f)
			.eyeHeight(1.72f)
			.clientTrackingRange(10)
			.build()
	);

	public static final EntityType<SoulfireSkeletonArcherEntity> SOULFIRE_SKELETON_ARCHER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("soulfire_skeleton_archer"),
		EntityType.Builder.of(SoulfireSkeletonArcherEntity::new, MobCategory.MONSTER)
			.sized(0.6f, 2.0f)
			.eyeHeight(1.74f)
			.clientTrackingRange(10)
			.build()
	);

	public static final EntityType<SoulfireArrowEntity> SOULFIRE_ARROW = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("soulfire_arrow"),
		EntityType.Builder.<SoulfireArrowEntity>of(SoulfireArrowEntity::new, MobCategory.MISC)
			.sized(0.5f, 0.5f)
			.eyeHeight(0.13f)
			.clientTrackingRange(4)
			.updateInterval(20)
			.build()
	);

	public static final EntityType<GildedVenomLanceEntity> GILDED_VENOM_LANCE_PROJECTILE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("gilded_venom_lance_projectile"),
		EntityType.Builder.<GildedVenomLanceEntity>of(GildedVenomLanceEntity::new, MobCategory.MISC)
			.sized(0.5f, 0.5f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<ArchonCrystalShardEntity> ARCHON_CRYSTAL_SHARD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("archon_crystal_shard"),
		EntityType.Builder.<ArchonCrystalShardEntity>of(ArchonCrystalShardEntity::new, MobCategory.MISC)
			.sized(0.45f, 0.45f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CloudspireGaleArrowEntity> CLOUDSPIRE_GALE_ARROW = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("cloudspire_gale_arrow"),
		EntityType.Builder.<CloudspireGaleArrowEntity>of(CloudspireGaleArrowEntity::new, MobCategory.MISC)
			.sized(0.5f, 0.5f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CryptMawSoulHoundEntity> CRYPT_MAW_SOUL_HOUND = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("crypt_maw_soul_hound"),
		EntityType.Builder.of(CryptMawSoulHoundEntity::new, MobCategory.MISC)
			.sized(0.85f, 1.05f)
			.eyeHeight(0.85f)
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<InfernalTuskFlailMeteorEntity> INFERNAL_TUSK_FLAIL_METEOR = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("infernal_tusk_flail_meteor"),
		EntityType.Builder.<InfernalTuskFlailMeteorEntity>of(InfernalTuskFlailMeteorEntity::new, MobCategory.MISC)
			.sized(0.9f, 0.9f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<CatacombSoulWeaverCageEntity> CATACOMB_SOUL_WEAVER_CAGE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("catacomb_soul_weaver_cage"),
		EntityType.Builder.<CatacombSoulWeaverCageEntity>of(CatacombSoulWeaverCageEntity::new, MobCategory.MISC)
			.sized(1.8f, 2.3f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<FoundryMagmaWyrmWhipArcEntity> FOUNDRY_MAGMA_WYRM_WHIP_ARC = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("foundry_magma_wyrm_whip_arc"),
		EntityType.Builder.<FoundryMagmaWyrmWhipArcEntity>of(FoundryMagmaWyrmWhipArcEntity::new, MobCategory.MISC)
			.sized(2.6f, 0.9f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<WarpedVoidMantisRiftSlashEntity> WARPED_VOID_MANTIS_RIFT_SLASH = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("warped_void_mantis_rift_slash"),
		EntityType.Builder.<WarpedVoidMantisRiftSlashEntity>of(WarpedVoidMantisRiftSlashEntity::new, MobCategory.MISC)
			.sized(1.8f, 1.8f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<InfernalCentaurTridentProjectileEntity> INFERNAL_CENTAUR_TRIDENT_PROJECTILE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("infernal_centaur_trident_projectile"),
		EntityType.Builder.<InfernalCentaurTridentProjectileEntity>of(InfernalCentaurTridentProjectileEntity::new, MobCategory.MISC)
			.sized(0.75f, 0.75f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(28)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<InfernalCentaurMagmaSpikeEntity> INFERNAL_CENTAUR_MAGMA_SPIKE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("infernal_centaur_magma_spike"),
		EntityType.Builder.<InfernalCentaurMagmaSpikeEntity>of(InfernalCentaurMagmaSpikeEntity::new, MobCategory.MISC)
			.sized(1.3f, 2.2f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(24)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<VoidLeviathanRayLanceArrowEntity> VOID_LEVIATHAN_RAY_LANCE_ARROW = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("void_leviathan_ray_lance_arrow"),
		EntityType.Builder.<VoidLeviathanRayLanceArrowEntity>of(VoidLeviathanRayLanceArrowEntity::new, MobCategory.MISC)
			.sized(0.5f, 0.5f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build()
	);

	public static final EntityType<VoidLeviathanRayStarShardEntity> VOID_LEVIATHAN_RAY_STAR_SHARD = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("void_leviathan_ray_star_shard"),
		EntityType.Builder.<VoidLeviathanRayStarShardEntity>of(VoidLeviathanRayStarShardEntity::new, MobCategory.MISC)
			.sized(0.55f, 0.55f)
			.noSave()
			.fireImmune()
			.clientTrackingRange(32)
			.updateInterval(1)
			.build()
	);

	// Standalone Regular Mob (NOT a Boss): Stoneback Ape (knuckle-walking muscular primate)
	public static final EntityType<StonebackApeEntity> STONEBACK_APE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("stoneback_ape"),
		EntityType.Builder.of(StonebackApeEntity::new, MobCategory.MONSTER)
			.sized(StonebackApeEntity.HITBOX_WIDTH, StonebackApeEntity.HITBOX_HEIGHT)
			.eyeHeight(StonebackApeEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(10)
			.updateInterval(2)
			.build()
	);

	// Standalone Regular Mob (NOT a Boss): Jade Crown Creeper (splitting 5-petal crowned Creeper)
	public static final EntityType<JadeCrownCreeperEntity> JADE_CROWN_CREEPER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("jade_crown_creeper"),
		EntityType.Builder.of(JadeCrownCreeperEntity::new, MobCategory.MONSTER)
			.sized(JadeCrownCreeperEntity.HITBOX_WIDTH, JadeCrownCreeperEntity.HITBOX_HEIGHT)
			.eyeHeight(JadeCrownCreeperEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(8)
			.updateInterval(2)
			.build()
	);

	// Standalone Elite Boss: Silver Nine-Tailed Kitsune & Amethyst Crystal Orb Projectile
	public static final EntityType<SilverKitsuneEntity> SILVER_KITSUNE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("silver_kitsune"),
		EntityType.Builder.of(SilverKitsuneEntity::new, MobCategory.MONSTER)
			.sized(SilverKitsuneEntity.HITBOX_WIDTH, SilverKitsuneEntity.HITBOX_HEIGHT)
			.eyeHeight(SilverKitsuneEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(12)
			.updateInterval(2)
			.build()
	);

	public static final EntityType<KitsuneCrystalOrbEntity> SILVER_KITSUNE_ORB = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("silver_kitsune_orb"),
		EntityType.Builder.<KitsuneCrystalOrbEntity>of(KitsuneCrystalOrbEntity::new, MobCategory.MISC)
			.sized(0.65f, 0.65f)
			.noSave()
			.noSummon()
			.fireImmune()
			.clientTrackingRange(48)
			.updateInterval(1)
			.build()
	);

	// Standalone Dungeon Assassin Mob: Skeleton Rogue (dual poison daggers + 6 Sketchfab animations)
	public static final EntityType<SkeletonRogueEntity> SKELETON_ROGUE = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("skeleton_rogue"),
		EntityType.Builder.of(SkeletonRogueEntity::new, MobCategory.MONSTER)
			.sized(SkeletonRogueEntity.HITBOX_WIDTH, SkeletonRogueEntity.HITBOX_HEIGHT)
			.eyeHeight(SkeletonRogueEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(10)
			.updateInterval(2)
			.build()
	);

	// Sketchfab Creature Suite (Mega Warden, Crystal Spider, Glyphid Praetorian)
	public static final EntityType<MegaWardenEntity> MEGA_WARDEN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("mega_warden"),
		EntityType.Builder.of(MegaWardenEntity::new, MobCategory.MONSTER)
			.sized(MegaWardenEntity.HITBOX_WIDTH, MegaWardenEntity.HITBOX_HEIGHT)
			.eyeHeight(MegaWardenEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(16)
			.updateInterval(2)
			.build()
	);

	public static final EntityType<CrystalSpiderEntity> CRYSTAL_SPIDER = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("crystal_spider"),
		EntityType.Builder.of(CrystalSpiderEntity::new, MobCategory.MONSTER)
			.sized(CrystalSpiderEntity.HITBOX_WIDTH, CrystalSpiderEntity.HITBOX_HEIGHT)
			.eyeHeight(CrystalSpiderEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(12)
			.updateInterval(2)
			.build()
	);

	public static final EntityType<GlyphidPraetorianEntity> GLYPHID_PRAETORIAN = Registry.register(
		BuiltInRegistries.ENTITY_TYPE,
		ChronicleKeepsMod.id("glyphid_praetorian"),
		EntityType.Builder.of(GlyphidPraetorianEntity::new, MobCategory.MONSTER)
			.sized(GlyphidPraetorianEntity.HITBOX_WIDTH, GlyphidPraetorianEntity.HITBOX_HEIGHT)
			.eyeHeight(GlyphidPraetorianEntity.HITBOX_EYE_HEIGHT)
			.clientTrackingRange(12)
			.updateInterval(2)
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
		FabricDefaultAttributeRegistry.register(AMETHYST_ARCHON, AmethystArchonEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CLOUDSPIRE_WYVERN, CloudspireWyvernEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CRYPT_MAW_BEHEMOTH, CryptMawBehemothEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(INFERNAL_TUSK_BEHEMOTH, InfernalTuskBehemothEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CATACOMB_SOUL_WEAVER, CatacombSoulWeaverEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FOUNDRY_MAGMA_WYRM, FoundryMagmaWyrmEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(WARPED_VOID_MANTIS, WarpedVoidMantisEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BASTION_CENTAUR, BastionCentaurEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(VOID_LEVIATHAN_RAY, VoidLeviathanRayEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CRYPT_SKELETON_SOLDIER, CryptSkeletonSoldierEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOULFIRE_SKELETON_ARCHER, SoulfireSkeletonArcherEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CRYPT_MAW_SOUL_HOUND, CryptMawSoulHoundEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(STONEBACK_APE, StonebackApeEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(JADE_CROWN_CREEPER, JadeCrownCreeperEntity.createJadeCrownAttributes());
		FabricDefaultAttributeRegistry.register(SILVER_KITSUNE, SilverKitsuneEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SKELETON_ROGUE, SkeletonRogueEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MEGA_WARDEN, MegaWardenEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CRYSTAL_SPIDER, CrystalSpiderEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GLYPHID_PRAETORIAN, GlyphidPraetorianEntity.createAttributes());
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
		SpawnPlacements.register(
			CRYPT_SKELETON_SOLDIER,
			SpawnPlacementTypes.ON_GROUND,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			Monster::checkMonsterSpawnRules
		);
		SpawnPlacements.register(
			SOULFIRE_SKELETON_ARCHER,
			SpawnPlacementTypes.ON_GROUND,
			Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			Monster::checkMonsterSpawnRules
		);
		BiomeModifications.addSpawn(
			BiomeSelectors.foundInOverworld(),
			MobCategory.MONSTER,
			CRYPT_SKELETON_SOLDIER,
			18,
			1,
			3
		);
		BiomeModifications.addSpawn(
			BiomeSelectors.includeByKey(
				Biomes.SWAMP,
				Biomes.MANGROVE_SWAMP,
				Biomes.DARK_FOREST,
				Biomes.SOUL_SAND_VALLEY
			),
			MobCategory.MONSTER,
			SOULFIRE_SKELETON_ARCHER,
			22,
			1,
			3
		);
		StonebackApeSpawning.init();
		JadeCrownCreeperSpawning.init();
	}
}
