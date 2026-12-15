package com.chroniclekeeps;

import com.chroniclekeeps.client.CatacombSoulWeaverCleaverClientHandler;
import com.chroniclekeeps.client.FoundryMagmaWyrmWhipbladeClientHandler;
import com.chroniclekeeps.client.GauntletEffectsClient;
import com.chroniclekeeps.client.InfernalCentaurTridentClientHandler;
import com.chroniclekeeps.client.WarpedVoidMantisKusarigamaClientHandler;
import com.chroniclekeeps.client.model.CathedralKingModel;
import com.chroniclekeeps.client.model.GlacialSpikeModel;
import com.chroniclekeeps.client.model.MegalodonModel;
import com.chroniclekeeps.client.model.MiniWytherModel;
import com.chroniclekeeps.client.model.PoseidonModel;
import com.chroniclekeeps.client.model.SwampRootSpikeModel;
import com.chroniclekeeps.client.model.WytherBossModel;
import com.chroniclekeeps.client.renderer.AbyssalAnchorColossusRenderer;
import com.chroniclekeeps.client.renderer.AbyssalAnchorProjectileRenderer;
import com.chroniclekeeps.client.renderer.AbyssalColossusAnchorItemRenderer;
import com.chroniclekeeps.client.renderer.AbyssalVfxRenderer;
import com.chroniclekeeps.client.renderer.AmethystArchonRenderer;
import com.chroniclekeeps.client.renderer.AmethystJavelinRenderer;
import com.chroniclekeeps.client.renderer.AmethystPrismBeamRenderer;
import com.chroniclekeeps.client.renderer.AmethystShardRenderer;
import com.chroniclekeeps.client.renderer.AmethystSpikeRenderer;
import com.chroniclekeeps.client.renderer.AmethystStalactiteRenderer;
import com.chroniclekeeps.client.renderer.AmethystVfxRenderer;
import com.chroniclekeeps.client.renderer.AnubisExecutionerRenderer;
import com.chroniclekeeps.client.renderer.AnubisJudgmentKhopeshItemRenderer;
import com.chroniclekeeps.client.renderer.AnubisKhopeshWaveRenderer;
import com.chroniclekeeps.client.renderer.AnubisVfxRenderer;
import com.chroniclekeeps.client.renderer.ArchonCrystalShardRenderer;
import com.chroniclekeeps.client.renderer.ArchonPrismGreatswordItemRenderer;
import com.chroniclekeeps.client.renderer.AstralRodRenderer;
import com.chroniclekeeps.client.renderer.BastionCentaurRenderer;
import com.chroniclekeeps.client.renderer.BogLordSporeStaffItemRenderer;
import com.chroniclekeeps.client.renderer.CathedralKingRenderer;
import com.chroniclekeeps.client.renderer.CatacombSoulWeaverCageRenderer;
import com.chroniclekeeps.client.renderer.CatacombSoulWeaverCleaverItemRenderer;
import com.chroniclekeeps.client.renderer.CatacombSoulWeaverRenderer;
import com.chroniclekeeps.client.renderer.CherryShogunRenderer;
import com.chroniclekeeps.client.renderer.CloudspireGaleArrowRenderer;
import com.chroniclekeeps.client.renderer.CloudspireVfxRenderer;
import com.chroniclekeeps.client.renderer.CloudspireWindWingGreatbowItemRenderer;
import com.chroniclekeeps.client.renderer.CloudspireWyvernRenderer;
import com.chroniclekeeps.client.renderer.CryptBoneSpikeRenderer;
import com.chroniclekeeps.client.renderer.CryptMawBehemothRenderer;
import com.chroniclekeeps.client.renderer.CryptMawScytheItemRenderer;
import com.chroniclekeeps.client.renderer.CryptMawSoulHoundRenderer;
import com.chroniclekeeps.client.renderer.CryptSkeletonSoldierRenderer;
import com.chroniclekeeps.client.renderer.EntanglingRootRenderer;
import com.chroniclekeeps.client.renderer.FoundryMagmaWyrmRenderer;
import com.chroniclekeeps.client.renderer.FoundryMagmaWyrmWhipArcRenderer;
import com.chroniclekeeps.client.renderer.FoundryMagmaWyrmWhipbladeItemRenderer;
import com.chroniclekeeps.client.renderer.FoundrySlagMortarRenderer;
import com.chroniclekeeps.client.renderer.FrostCubRenderer;
import com.chroniclekeeps.client.renderer.GildedScorpionRenderer;
import com.chroniclekeeps.client.renderer.GildedVenomLanceItemRenderer;
import com.chroniclekeeps.client.renderer.GildedVenomLanceProjectileRenderer;
import com.chroniclekeeps.client.renderer.GlacialSpikeRenderer;
import com.chroniclekeeps.client.renderer.HollowStagCloneRenderer;
import com.chroniclekeeps.client.renderer.HollowStagHalberdItemRenderer;
import com.chroniclekeeps.client.renderer.HollowStagRenderer;
import com.chroniclekeeps.client.renderer.IceTigerBossRenderer;
import com.chroniclekeeps.client.renderer.InfernalCentaurMagmaSpikeRenderer;
import com.chroniclekeeps.client.renderer.InfernalCentaurTridentItemRenderer;
import com.chroniclekeeps.client.renderer.InfernalCentaurTridentProjectileRenderer;
import com.chroniclekeeps.client.renderer.InfernalMagmaSpikeRenderer;
import com.chroniclekeeps.client.renderer.InfernalTuskBehemothRenderer;
import com.chroniclekeeps.client.renderer.InfernalTuskFlailItemRenderer;
import com.chroniclekeeps.client.renderer.InfernalTuskFlailMeteorRenderer;
import com.chroniclekeeps.client.renderer.JungleSentinelRenderer;
import com.chroniclekeeps.client.renderer.MegalodonRenderer;
import com.chroniclekeeps.client.renderer.MiniWytherRenderer;
import com.chroniclekeeps.client.renderer.MoltenGoldProjectileRenderer;
import com.chroniclekeeps.client.renderer.PoseidonRenderer;
import com.chroniclekeeps.client.renderer.RadiantSlashRenderer;
import com.chroniclekeeps.client.renderer.SakuraDragonProjectileRenderer;
import com.chroniclekeeps.client.renderer.SakuraShogunOdachiItemRenderer;
import com.chroniclekeeps.client.renderer.SakuraSlashProjectileRenderer;
import com.chroniclekeeps.client.renderer.SakuraSlashVfxRenderer;
import com.chroniclekeeps.client.renderer.SentinelEarthSpikeRenderer;
import com.chroniclekeeps.client.renderer.SentinelGauntletItemRenderer;
import com.chroniclekeeps.client.renderer.SentinelGauntletsFeatureRenderer;
import com.chroniclekeeps.client.renderer.SkyFeatherShardRenderer;
import com.chroniclekeeps.client.renderer.SoulfireArrowRenderer;
import com.chroniclekeeps.client.renderer.SoulfireSkeletonArcherRenderer;
import com.chroniclekeeps.client.renderer.SoulWebOrbRenderer;
import com.chroniclekeeps.client.renderer.SwampBogWardenRenderer;
import com.chroniclekeeps.client.renderer.SwampRootSpikeRenderer;
import com.chroniclekeeps.client.renderer.TempestBreathBeamRenderer;
import com.chroniclekeeps.client.renderer.ThrownBoulderRenderer;
import com.chroniclekeeps.client.renderer.VenomMireBoltRenderer;
import com.chroniclekeeps.client.renderer.VoidLeviathanRayBowItemRenderer;
import com.chroniclekeeps.client.renderer.VoidLeviathanRayLanceArrowRenderer;
import com.chroniclekeeps.client.renderer.VoidLeviathanRayRenderer;
import com.chroniclekeeps.client.renderer.VoidLeviathanRayStarShardRenderer;
import com.chroniclekeeps.client.renderer.WarpedVoidMantisKusarigamaItemRenderer;
import com.chroniclekeeps.client.renderer.WarpedVoidMantisRenderer;
import com.chroniclekeeps.client.renderer.WarpedVoidMantisRiftSlashRenderer;
import com.chroniclekeeps.client.renderer.WhiteTigerFrostGlaiveItemRenderer;
import com.chroniclekeeps.client.renderer.WytherBossRenderer;
import com.chroniclekeeps.client.ape.StonebackApeRenderer;
import com.chroniclekeeps.client.creeper.JadeCrownCreeperRenderer;
import com.chroniclekeeps.client.elite.kitsune.KitsuneCrystalOrbRenderer;
import com.chroniclekeeps.client.elite.kitsune.SilverKitsuneRenderer;
import com.chroniclekeeps.client.rogue.SkeletonRogueClientNetworking;
import com.chroniclekeeps.client.rogue.SkeletonRogueRenderer;
import com.chroniclekeeps.client.sketchfab.AbstractSketchfabRenderer;
import com.chroniclekeeps.client.sketchfab.CrystalSpiderGeoModel;
import com.chroniclekeeps.client.sketchfab.GlyphidPraetorianGeoModel;
import com.chroniclekeeps.client.sketchfab.MegaWardenGeoModel;
import com.chroniclekeeps.client.sketchfab.SketchfabClientNetworking;
import com.chroniclekeeps.client.wyvern.MagmaWyvernRenderer;
import com.chroniclekeeps.client.wyvern.WyvernEmberRenderer;
import com.chroniclekeeps.item.AbyssalColossusAnchorItem;
import com.chroniclekeeps.item.AnubisJudgmentKhopeshItem;
import com.chroniclekeeps.item.ArchonPrismGreatswordItem;
import com.chroniclekeeps.item.BogLordSporeStaffItem;
import com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem;
import com.chroniclekeeps.item.CloudspireWindWingGreatbowItem;
import com.chroniclekeeps.item.CryptMawScytheItem;
import com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem;
import com.chroniclekeeps.item.GildedVenomLanceItem;
import com.chroniclekeeps.item.HollowStagHalberdItem;
import com.chroniclekeeps.item.InfernalCentaurTridentItem;
import com.chroniclekeeps.item.InfernalTuskFlailItem;
import com.chroniclekeeps.item.SakuraShogunOdachiItem;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.chroniclekeeps.item.VoidLeviathanRayBowItem;
import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import com.chroniclekeeps.item.WhiteTigerFrostGlaiveItem;
import com.chroniclekeeps.ore.client.ModOresClient;
import com.chroniclekeeps.race.client.AngelWingsModel;
import com.chroniclekeeps.race.client.DragonWingsModel;
import com.chroniclekeeps.race.client.RaceClientNetworking;
import com.chroniclekeeps.race.client.RaceHudRenderer;
import com.chroniclekeeps.race.client.RaceWingsClientHandler;
import com.chroniclekeeps.race.client.RaceWingsFeatureRenderer;
import com.chroniclekeeps.registry.ModEntities;
import com.chroniclekeeps.weapon.claw.dravens_claw.client.DravensClawClient;
import com.chroniclekeeps.weapon.frostdragon.blade.client.FrostDragonBladeClient;
import com.chroniclekeeps.weapon.frostdragon.client.WeaponSkillClientRouter;
import com.chroniclekeeps.weapon.frostdragon.greatsword.client.EclipseFrostGreatswordClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.WitherSkullRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;

public class ChronicleKeepsClientMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityModelLayerRegistry.registerModelLayer(WytherBossModel.LAYER_LOCATION, WytherBossModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(MiniWytherModel.LAYER_LOCATION, MiniWytherModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(MegalodonModel.LAYER_LOCATION, MegalodonModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(PoseidonModel.LAYER_LOCATION, PoseidonModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(CathedralKingModel.LAYER_LOCATION, CathedralKingModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(GlacialSpikeModel.LAYER_LOCATION, GlacialSpikeModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(SwampRootSpikeModel.LAYER_LOCATION, SwampRootSpikeModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(AngelWingsModel.LAYER_LOCATION, AngelWingsModel::createBodyLayer);
		EntityModelLayerRegistry.registerModelLayer(DragonWingsModel.LAYER_LOCATION, DragonWingsModel::createBodyLayer);
		EntityRendererRegistry.register(ModEntities.WYTHER_BOSS, WytherBossRenderer::new);
		EntityRendererRegistry.register(ModEntities.MINI_WYTHER, MiniWytherRenderer::new);
		EntityRendererRegistry.register(ModEntities.WYTHER_SKULL, WitherSkullRenderer::new);
		EntityRendererRegistry.register(ModEntities.MEGALODON, MegalodonRenderer::new);
		EntityRendererRegistry.register(ModEntities.POSEIDON, PoseidonRenderer::new);
		EntityRendererRegistry.register(ModEntities.CATHEDRAL_KING, CathedralKingRenderer::new);
		EntityRendererRegistry.register(ModEntities.RADIANT_SLASH, RadiantSlashRenderer::new);
		EntityRendererRegistry.register(ModEntities.ICE_TIGER_BOSS, IceTigerBossRenderer::new);
		EntityRendererRegistry.register(ModEntities.FROST_CUB, FrostCubRenderer::new);
		EntityRendererRegistry.register(ModEntities.GLACIAL_SPIKE, GlacialSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.JUNGLE_SENTINEL, JungleSentinelRenderer::new);
		EntityRendererRegistry.register(ModEntities.THROWN_BOULDER, ThrownBoulderRenderer::new);
		EntityRendererRegistry.register(ModEntities.ENTANGLING_ROOT, EntanglingRootRenderer::new);
		EntityRendererRegistry.register(ModEntities.SWAMP_BOG_WARDEN, SwampBogWardenRenderer::new);
		EntityRendererRegistry.register(ModEntities.SWAMP_ROOT_SPIKE, SwampRootSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.VENOM_MIRE_BOLT, VenomMireBoltRenderer::new);
		EntityRendererRegistry.register(ModEntities.HOLLOW_STAG, HollowStagRenderer::new);
		EntityRendererRegistry.register(ModEntities.HOLLOW_STAG_CLONE, HollowStagCloneRenderer::new);
		EntityRendererRegistry.register(ModEntities.GILDED_SCORPION, GildedScorpionRenderer::new);
		EntityRendererRegistry.register(ModEntities.MOLTEN_GOLD_PROJECTILE, MoltenGoldProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.CHERRY_SHOGUN, CherryShogunRenderer::new);
		EntityRendererRegistry.register(ModEntities.SAKURA_SLASH_PROJECTILE, SakuraSlashProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.SAKURA_SLASH_VFX, SakuraSlashVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.SAKURA_DRAGON_PROJECTILE, SakuraDragonProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.ABYSSAL_ANCHOR_COLOSSUS, AbyssalAnchorColossusRenderer::new);
		EntityRendererRegistry.register(ModEntities.ABYSSAL_ANCHOR_PROJECTILE, AbyssalAnchorProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.ABYSSAL_VFX, AbyssalVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANUBIS_EXECUTIONER, AnubisExecutionerRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANUBIS_KHOPESH_WAVE, AnubisKhopeshWaveRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANUBIS_VFX, AnubisVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.SENTINEL_EARTH_SPIKE, SentinelEarthSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.MAGMA_WYVERN, MagmaWyvernRenderer::new);
		EntityRendererRegistry.register(ModEntities.WYVERN_EMBER, WyvernEmberRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_ARCHON, AmethystArchonRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_SPIKE, AmethystSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_SHARD, AmethystShardRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_VFX, AmethystVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_JAVELIN, AmethystJavelinRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_STALACTITE, AmethystStalactiteRenderer::new);
		EntityRendererRegistry.register(ModEntities.AMETHYST_PRISM_BEAM, AmethystPrismBeamRenderer::new);
		EntityRendererRegistry.register(ModEntities.CLOUDSPIRE_WYVERN, CloudspireWyvernRenderer::new);
		EntityRendererRegistry.register(ModEntities.TEMPEST_BREATH_BEAM, TempestBreathBeamRenderer::new);
		EntityRendererRegistry.register(ModEntities.SKY_FEATHER_SHARD, SkyFeatherShardRenderer::new);
		EntityRendererRegistry.register(ModEntities.CLOUDSPIRE_VFX, CloudspireVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.CRYPT_MAW_BEHEMOTH, CryptMawBehemothRenderer::new);
		EntityRendererRegistry.register(ModEntities.CRYPT_BONE_SPIKE, CryptBoneSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.INFERNAL_TUSK_BEHEMOTH, InfernalTuskBehemothRenderer::new);
		EntityRendererRegistry.register(ModEntities.INFERNAL_MAGMA_SPIKE, InfernalMagmaSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.CATACOMB_SOUL_WEAVER, CatacombSoulWeaverRenderer::new);
		EntityRendererRegistry.register(ModEntities.SOUL_WEB_ORB, SoulWebOrbRenderer::new);
		EntityRendererRegistry.register(ModEntities.FOUNDRY_MAGMA_WYRM, FoundryMagmaWyrmRenderer::new);
		EntityRendererRegistry.register(ModEntities.FOUNDRY_SLAG_MORTAR, FoundrySlagMortarRenderer::new);
		EntityRendererRegistry.register(ModEntities.WARPED_VOID_MANTIS, WarpedVoidMantisRenderer::new);
		EntityRendererRegistry.register(ModEntities.BASTION_CENTAUR, BastionCentaurRenderer::new);
		EntityRendererRegistry.register(ModEntities.VOID_LEVIATHAN_RAY, VoidLeviathanRayRenderer::new);
		EntityRendererRegistry.register(ModEntities.ASTRAL_ROD, AstralRodRenderer::new);
		EntityRendererRegistry.register(ModEntities.CRYPT_SKELETON_SOLDIER, CryptSkeletonSoldierRenderer::new);
		EntityRendererRegistry.register(ModEntities.SOULFIRE_SKELETON_ARCHER, SoulfireSkeletonArcherRenderer::new);
		EntityRendererRegistry.register(ModEntities.SOULFIRE_ARROW, SoulfireArrowRenderer::new);
		EntityRendererRegistry.register(ModEntities.GILDED_VENOM_LANCE_PROJECTILE, GildedVenomLanceProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.ARCHON_CRYSTAL_SHARD, ArchonCrystalShardRenderer::new);
		EntityRendererRegistry.register(ModEntities.CLOUDSPIRE_GALE_ARROW, CloudspireGaleArrowRenderer::new);
		EntityRendererRegistry.register(ModEntities.CRYPT_MAW_SOUL_HOUND, CryptMawSoulHoundRenderer::new);
		EntityRendererRegistry.register(ModEntities.INFERNAL_TUSK_FLAIL_METEOR, InfernalTuskFlailMeteorRenderer::new);
		EntityRendererRegistry.register(ModEntities.CATACOMB_SOUL_WEAVER_CAGE, CatacombSoulWeaverCageRenderer::new);
		EntityRendererRegistry.register(ModEntities.FOUNDRY_MAGMA_WYRM_WHIP_ARC, FoundryMagmaWyrmWhipArcRenderer::new);
		EntityRendererRegistry.register(ModEntities.WARPED_VOID_MANTIS_RIFT_SLASH, WarpedVoidMantisRiftSlashRenderer::new);
		EntityRendererRegistry.register(ModEntities.INFERNAL_CENTAUR_TRIDENT_PROJECTILE, InfernalCentaurTridentProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.INFERNAL_CENTAUR_MAGMA_SPIKE, InfernalCentaurMagmaSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.VOID_LEVIATHAN_RAY_LANCE_ARROW, VoidLeviathanRayLanceArrowRenderer::new);
		EntityRendererRegistry.register(ModEntities.VOID_LEVIATHAN_RAY_STAR_SHARD, VoidLeviathanRayStarShardRenderer::new);
		EntityRendererRegistry.register(ModEntities.STONEBACK_APE, StonebackApeRenderer::new);
		EntityRendererRegistry.register(ModEntities.JADE_CROWN_CREEPER, JadeCrownCreeperRenderer::new);
		EntityRendererRegistry.register(ModEntities.SILVER_KITSUNE, SilverKitsuneRenderer::new);
		EntityRendererRegistry.register(ModEntities.SILVER_KITSUNE_ORB, KitsuneCrystalOrbRenderer::new);
		EntityRendererRegistry.register(ModEntities.SKELETON_ROGUE, SkeletonRogueRenderer::new);
		EntityRendererRegistry.register(ModEntities.MEGA_WARDEN, ctx -> new AbstractSketchfabRenderer<>(ctx, new MegaWardenGeoModel(), "mega_warden", 1.25f));
		EntityRendererRegistry.register(ModEntities.CRYSTAL_SPIDER, ctx -> new AbstractSketchfabRenderer<>(ctx, new CrystalSpiderGeoModel(), "crystal_spider", 0.95f));
		EntityRendererRegistry.register(ModEntities.GLYPHID_PRAETORIAN, ctx -> new AbstractSketchfabRenderer<>(ctx, new GlyphidPraetorianGeoModel(), "glyphid_praetorian", 1.15f));
		SentinelGauntletsItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return SentinelGauntletItemRenderer.getShared();
			}
		}));
		WhiteTigerFrostGlaiveItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return WhiteTigerFrostGlaiveItemRenderer.getShared();
			}
		}));
		BogLordSporeStaffItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return BogLordSporeStaffItemRenderer.getShared();
			}
		}));
		HollowStagHalberdItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return HollowStagHalberdItemRenderer.getShared();
			}
		}));
		GildedVenomLanceItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return GildedVenomLanceItemRenderer.getShared();
			}
		}));
		SakuraShogunOdachiItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return SakuraShogunOdachiItemRenderer.getShared();
			}
		}));
		AbyssalColossusAnchorItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return AbyssalColossusAnchorItemRenderer.getShared();
			}
		}));
		AnubisJudgmentKhopeshItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return AnubisJudgmentKhopeshItemRenderer.getShared();
			}
		}));
		ArchonPrismGreatswordItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return ArchonPrismGreatswordItemRenderer.getShared();
			}
		}));
		CloudspireWindWingGreatbowItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return CloudspireWindWingGreatbowItemRenderer.getShared();
			}
		}));
		CryptMawScytheItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return CryptMawScytheItemRenderer.getShared();
			}
		}));
		InfernalTuskFlailItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return InfernalTuskFlailItemRenderer.getShared();
			}
		}));
		CatacombSoulWeaverCleaverItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return CatacombSoulWeaverCleaverItemRenderer.getShared();
			}
		}));
		FoundryMagmaWyrmWhipbladeItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return FoundryMagmaWyrmWhipbladeItemRenderer.getShared();
			}
		}));
		WarpedVoidMantisKusarigamaItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return WarpedVoidMantisKusarigamaItemRenderer.getShared();
			}
		}));
		InfernalCentaurTridentItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return InfernalCentaurTridentItemRenderer.getShared();
			}
		}));
		VoidLeviathanRayBowItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return VoidLeviathanRayBowItemRenderer.getShared();
			}
		}));
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, registrationHelper, context) -> {
			if (entityRenderer instanceof PlayerRenderer playerRenderer) {
				registrationHelper.register(new RaceWingsFeatureRenderer(playerRenderer, context.getModelSet()));
				registrationHelper.register(new SentinelGauntletsFeatureRenderer(playerRenderer));
			}
		});
		RaceClientNetworking.registerClientReceivers();
		GauntletEffectsClient.register();
		CatacombSoulWeaverCleaverClientHandler.register();
		FoundryMagmaWyrmWhipbladeClientHandler.register();
		WarpedVoidMantisKusarigamaClientHandler.register();
		InfernalCentaurTridentClientHandler.register();
		SkeletonRogueClientNetworking.register();
		SketchfabClientNetworking.register();
		RaceHudRenderer.register();
		RaceWingsClientHandler.register();
		WeaponSkillClientRouter.register();
		EclipseFrostGreatswordClient.register();
		FrostDragonBladeClient.register();
		DravensClawClient.register();
		ModOresClient.register();
	}
}
