package com.chroniclekeeps.race;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Race & Roulette management commands:
 *   /race wings [on|off|toggle]
 *   /race set <player> <race_id>
 *   /race get <player>
 *   /race reset <player>
 *   /race spin <player>
 *   /race reload
 *   /race pity <player> [set <count>]
 */
public final class RaceCommand {
	private static final SuggestionProvider<CommandSourceStack> RACE_SUGGESTIONS = (ctx, builder) ->
		SharedSuggestionProvider.suggest(
			RaceType.selectableRaces().stream().map(RaceType::id),
			builder
		);

	private RaceCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
	}

	private static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("race")
			.then(Commands.literal("wings")
				.executes(RaceCommand::executeToggleWings)
				.then(Commands.literal("on").executes(ctx -> executeSetWings(ctx, true)))
				.then(Commands.literal("off").executes(ctx -> executeSetWings(ctx, false)))
				.then(Commands.literal("toggle").executes(RaceCommand::executeToggleWings)))
			.then(Commands.literal("set")
				.requires(source -> source.hasPermission(2))
				.then(Commands.argument("player", EntityArgument.player())
					.then(Commands.argument("race_id", StringArgumentType.word())
						.suggests(RACE_SUGGESTIONS)
						.executes(RaceCommand::executeSet))))
			.then(Commands.literal("get")
				.requires(source -> source.hasPermission(2))
				.then(Commands.argument("player", EntityArgument.player())
					.executes(RaceCommand::executeGet)))
			.then(Commands.literal("reset")
				.requires(source -> source.hasPermission(2))
				.then(Commands.argument("player", EntityArgument.player())
					.executes(RaceCommand::executeReset)))
			.then(Commands.literal("spin")
				.requires(source -> source.hasPermission(2))
				.then(Commands.argument("player", EntityArgument.player())
					.executes(RaceCommand::executeReset)))
			.then(Commands.literal("reload")
				.requires(source -> source.hasPermission(2))
				.executes(RaceCommand::executeReload))
			.then(Commands.literal("pity")
				.requires(source -> source.hasPermission(2))
				.then(Commands.argument("player", EntityArgument.player())
					.executes(RaceCommand::executeGetPity)
					.then(Commands.literal("set")
						.then(Commands.argument("count", IntegerArgumentType.integer(0, 10000))
							.executes(RaceCommand::executeSetPity)))))
		);
	}

	private static int executeToggleWings(CommandContext<CommandSourceStack> ctx) {
		try {
			ServerPlayer player = ctx.getSource().getPlayerOrException();
			RaceNetworking.toggleWings(player);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}

	private static int executeSetWings(CommandContext<CommandSourceStack> ctx, boolean visible) {
		try {
			ServerPlayer player = ctx.getSource().getPlayerOrException();
			if (!ModAttachments.getRace(player).hasWings()) {
				ctx.getSource().sendFailure(Component.translatable("message.chroniclekeeps.wings_not_available"));
				return 0;
			}
			RaceNetworking.setWingsVisible(player, visible);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}

	private static int executeSet(CommandContext<CommandSourceStack> ctx) {
		try {
			ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
			String raceId = StringArgumentType.getString(ctx, "race_id");
			RaceType race = RaceType.byId(raceId);
			if (race == null || !race.isSelectable()) {
				ctx.getSource().sendFailure(Component.translatable("command.chroniclekeeps.race.invalid", raceId));
				return 0;
			}
			RaceNetworking.applyNewRace(target, race);
			ctx.getSource().sendSuccess(
				() -> Component.translatable("command.chroniclekeeps.race.set_success",
					target.getDisplayName(),
					race.displayName().copy().withStyle(ChatFormatting.GOLD)),
				true
			);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}

	private static int executeGet(CommandContext<CommandSourceStack> ctx) {
		try {
			ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
			PlayerRaceData data = ModAttachments.getData(target);
			RaceType race = data.race();
			ctx.getSource().sendSuccess(
				() -> Component.translatable("command.chroniclekeeps.race.get_result",
					target.getDisplayName(),
					race.displayName().copy().withStyle(ChatFormatting.AQUA),
					race.id()),
				false
			);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}

	private static int executeReset(CommandContext<CommandSourceStack> ctx) {
		try {
			ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
			PlayerRaceData prev = ModAttachments.getData(target);
			RaceType oldRace = prev.race();
			ModAttachments.setData(target, prev.resetForRoulette());
			RacePassiveHandler.onRaceChanged(target, oldRace, RaceType.NONE);
			RaceAttributeHandler.applyRaceAttributes(target, RaceType.NONE, true);
			RaceNetworking.openRouletteForPlayer(target);
			ctx.getSource().sendSuccess(
				() -> Component.translatable("command.chroniclekeeps.race.reset_success", target.getDisplayName()),
				true
			);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}

	private static int executeReload(CommandContext<CommandSourceStack> ctx) {
		RaceWeightConfig.Snapshot cfg = RaceWeightConfig.loadOrCreate();
		ctx.getSource().sendSuccess(
			() -> Component.translatable(
				"command.chroniclekeeps.race.reload_success",
				cfg.effectiveTotalWeight(),
				cfg.enablePitySystem() ? String.valueOf(cfg.pitySpinCount()) : "OFF"
			).withStyle(ChatFormatting.GREEN),
			true
		);
		return 1;
	}

	private static int executeGetPity(CommandContext<CommandSourceStack> ctx) {
		try {
			ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
			PlayerRaceData data = ModAttachments.getData(target);
			RaceWeightConfig.Snapshot cfg = RaceWeightConfig.get();
			ctx.getSource().sendSuccess(
				() -> Component.translatable(
					"command.chroniclekeeps.race.pity_get",
					target.getDisplayName(),
					data.pityCounter(),
					cfg.pitySpinCount(),
					data.totalSpins()
				).withStyle(ChatFormatting.GOLD),
				false
			);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}

	private static int executeSetPity(CommandContext<CommandSourceStack> ctx) {
		try {
			ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
			int count = IntegerArgumentType.getInteger(ctx, "count");
			PlayerRaceData updated = ModAttachments.getData(target).withPityCounter(count);
			ModAttachments.setData(target, updated);
			RaceNetworking.syncToClient(target);
			ctx.getSource().sendSuccess(
				() -> Component.translatable(
					"command.chroniclekeeps.race.pity_set",
					target.getDisplayName(),
					updated.pityCounter()
				).withStyle(ChatFormatting.GOLD),
				true
			);
			return 1;
		} catch (Exception e) {
			ctx.getSource().sendFailure(Component.literal(e.getMessage()));
			return 0;
		}
	}
}
