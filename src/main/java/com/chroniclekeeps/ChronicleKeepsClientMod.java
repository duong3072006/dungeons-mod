package com.chroniclekeeps;

import com.chroniclekeeps.client.GauntletEffectsClient;
import com.chroniclekeeps.client.model.CathedralKingModel;
import com.chroniclekeeps.client.model.GlacialSpikeModel;
import com.chroniclekeeps.client.model.MegalodonModel;
import com.chroniclekeeps.client.model.MiniWytherModel;
import com.chroniclekeeps.client.model.PoseidonModel;
import com.chroniclekeeps.client.model.SwampRootSpikeModel;
import com.chroniclekeeps.client.model.WytherBossModel;
import com.chroniclekeeps.client.renderer.AbyssalAnchorColossusRenderer;
import com.chroniclekeeps.client.renderer.AbyssalAnchorProjectileRenderer;
import com.chroniclekeeps.client.renderer.AbyssalVfxRenderer;
import com.chroniclekeeps.client.renderer.AnubisExecutionerRenderer;
import com.chroniclekeeps.client.renderer.AnubisKhopeshWaveRenderer;
import com.chroniclekeeps.client.renderer.AnubisVfxRenderer;
import com.chroniclekeeps.client.renderer.CathedralKingRenderer;
import com.chroniclekeeps.client.renderer.CherryShogunRenderer;
import com.chroniclekeeps.client.renderer.EntanglingRootRenderer;
import com.chroniclekeeps.client.renderer.FrostCubRenderer;
import com.chroniclekeeps.client.renderer.GildedScorpionRenderer;
import com.chroniclekeeps.client.renderer.GlacialSpikeRenderer;
import com.chroniclekeeps.client.renderer.HollowStagCloneRenderer;
import com.chroniclekeeps.client.renderer.HollowStagRenderer;
import com.chroniclekeeps.client.renderer.IceTigerBossRenderer;
import com.chroniclekeeps.client.renderer.JungleSentinelRenderer;
import com.chroniclekeeps.client.renderer.MegalodonRenderer;
import com.chroniclekeeps.client.renderer.MiniWytherRenderer;
import com.chroniclekeeps.client.renderer.MoltenGoldProjectileRenderer;
import com.chroniclekeeps.client.renderer.PoseidonRenderer;
import com.chroniclekeeps.client.renderer.RadiantSlashRenderer;
import com.chroniclekeeps.client.renderer.SakuraDomainVfxRenderer;
import com.chroniclekeeps.client.renderer.SakuraDragonProjectileRenderer;
import com.chroniclekeeps.client.renderer.SakuraSlashProjectileRenderer;
import com.chroniclekeeps.client.renderer.SakuraSlashVfxRenderer;
import com.chroniclekeeps.client.renderer.SentinelEarthSpikeRenderer;
import com.chroniclekeeps.client.renderer.SentinelGauntletItemRenderer;
import com.chroniclekeeps.client.renderer.SentinelGauntletsFeatureRenderer;
import com.chroniclekeeps.client.renderer.SentinelQuakeWaveRenderer;
import com.chroniclekeeps.client.renderer.SwampBogWardenRenderer;
import com.chroniclekeeps.client.renderer.SwampRootSpikeRenderer;
import com.chroniclekeeps.client.renderer.ThrownBoulderRenderer;
import com.chroniclekeeps.client.renderer.VenomMireBoltRenderer;
import com.chroniclekeeps.client.renderer.WytherBossRenderer;
import com.chroniclekeeps.client.wyvern.MagmaWyvernRenderer;
import com.chroniclekeeps.client.wyvern.WyvernEmberRenderer;
import com.chroniclekeeps.item.SentinelGauntletsItem;
import com.chroniclekeeps.race.client.AngelWingsModel;
import com.chroniclekeeps.race.client.DragonWingsModel;
import com.chroniclekeeps.race.client.RaceClientNetworking;
import com.chroniclekeeps.race.client.RaceHudRenderer;
import com.chroniclekeeps.race.client.RaceWingsClientHandler;
import com.chroniclekeeps.race.client.RaceWingsFeatureRenderer;
import com.chroniclekeeps.registry.ModEntities;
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
		EntityRendererRegistry.register(ModEntities.SAKURA_DOMAIN_VFX, SakuraDomainVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.SAKURA_DRAGON_PROJECTILE, SakuraDragonProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.ABYSSAL_ANCHOR_COLOSSUS, AbyssalAnchorColossusRenderer::new);
		EntityRendererRegistry.register(ModEntities.ABYSSAL_ANCHOR_PROJECTILE, AbyssalAnchorProjectileRenderer::new);
		EntityRendererRegistry.register(ModEntities.ABYSSAL_VFX, AbyssalVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANUBIS_EXECUTIONER, AnubisExecutionerRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANUBIS_KHOPESH_WAVE, AnubisKhopeshWaveRenderer::new);
		EntityRendererRegistry.register(ModEntities.ANUBIS_VFX, AnubisVfxRenderer::new);
		EntityRendererRegistry.register(ModEntities.SENTINEL_EARTH_SPIKE, SentinelEarthSpikeRenderer::new);
		EntityRendererRegistry.register(ModEntities.SENTINEL_QUAKE_WAVE, SentinelQuakeWaveRenderer::new);
		EntityRendererRegistry.register(ModEntities.MAGMA_WYVERN, MagmaWyvernRenderer::new);
		EntityRendererRegistry.register(ModEntities.WYVERN_EMBER, WyvernEmberRenderer::new);
		SentinelGauntletsItem.registerClientRenderBridge(consumer -> consumer.accept(new GeoRenderProvider() {
			@Override
			public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
				return SentinelGauntletItemRenderer.getShared();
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
		RaceHudRenderer.register();
		RaceWingsClientHandler.register();
	}
}
