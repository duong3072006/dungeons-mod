package com.chroniclekeeps.mixin;

import com.google.common.base.Stopwatch;
import com.mojang.datafixers.util.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs interactive player {@code /locate biome} searches asynchronously on {@link Util#backgroundExecutor()}
 * so searching for rare biomes across Biomes O' Plenty + TerraBlender regions NEVER freezes the
 * server tick thread or locks up player movement/input.
 */
@Mixin(LocateCommand.class)
public abstract class LocateCommandMixin {
	@Unique
	private static final Set<UUID> CHRONICLEKEEPS_ACTIVE_BIOME_SEARCHES = ConcurrentHashMap.newKeySet();

	@Inject(method = "locateBiome", at = @At("HEAD"), cancellable = true)
	private static void chroniclekeeps$locateBiomeAsyncForPlayers(
		CommandSourceStack source,
		ResourceOrTagArgument.Result<Biome> biomeResult,
		CallbackInfoReturnable<Integer> cir
	) {
		if (!(source.getEntity() instanceof ServerPlayer player)) {
			return; // Keep synchronous behavior for command blocks / server console
		}

		UUID playerId = player.getUUID();
		if (!CHRONICLEKEEPS_ACTIVE_BIOME_SEARCHES.add(playerId)) {
			source.sendFailure(Component.literal("Đang thực hiện một lệnh tìm biome khác, vui lòng đợi vài giây..."));
			cir.setReturnValue(0);
			return;
		}

		ServerLevel level = source.getLevel();
		MinecraftServer server = source.getServer();
		BlockPos origin = BlockPos.containing(source.getPosition());
		Stopwatch stopwatch = Stopwatch.createStarted(Util.TICKER);

		source.sendSuccess(
			() -> Component.literal("Đang tìm biome " + biomeResult.asPrintable() + "...")
				.withStyle(ChatFormatting.GRAY),
			false
		);

		CompletableFuture.runAsync(() -> {
			try {
				// Pure read-only thread-safe noise biome evaluation (never touches chunks or entities!)
				Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(biomeResult, origin, 6400, 32, 64);
				stopwatch.stop();
				server.execute(() -> {
					if (!server.isRunning()) {
						return;
					}
					if (found == null) {
						source.sendFailure(
							Component.translatable("commands.locate.biome.not_found", biomeResult.asPrintable())
						);
					} else {
						LocateCommand.showLocateResult(
							source,
							biomeResult,
							origin,
							found,
							"commands.locate.biome.success",
							true,
							stopwatch.elapsed()
						);
					}
				});
			} catch (Throwable t) {
				server.execute(() -> source.sendFailure(
					Component.translatable("commands.locate.biome.not_found", biomeResult.asPrintable())
				));
			} finally {
				CHRONICLEKEEPS_ACTIVE_BIOME_SEARCHES.remove(playerId);
			}
		}, Util.backgroundExecutor());

		cir.setReturnValue(1);
	}
}
