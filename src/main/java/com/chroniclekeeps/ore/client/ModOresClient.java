package com.chroniclekeeps.ore.client;

import com.chroniclekeeps.ore.ModOres;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;

/**
 * Isolated client render-layer setup for the 18 Chronicle Keeps full-cube ore blocks.
 * Uses {@link RenderType#solid()} for native Vanilla cube occlusion and maximum FPS.
 */
public final class ModOresClient {
	private ModOresClient() {}

	public static void register() {
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.solid(), ModOres.ALL_ORE_BLOCKS);
	}
}
