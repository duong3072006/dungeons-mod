package com.chroniclekeeps.client;

import com.chroniclekeeps.item.WarpedVoidMantisKusarigamaItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-only Dual-Wield state coordinator for {@link WarpedVoidMantisKusarigamaItem}.
 *
 * <ul>
 *   <li>{@link #isDualWielding(LivingEntity)}: {@code true} when Main Hand holds the Kusarigama AND
 *       Offhand is either empty OR also holds a Kusarigama.</li>
 *   <li>{@link #shouldRenderVirtualOffhand(LivingEntity)}: {@code true} strictly when Main Hand holds
 *       the Kusarigama AND Offhand is empty (never double-renders over a real offhand Kusarigama, shield,
 *       totem, or block!).</li>
 *   <li>Alternates {@code swingLeftActive} cleanly on every new swing start so Hit 1 = Right (Main Hand),
 *       Hit 2 = Left (Offhand), Hit 3 = Right, continuously across both air-swings and entity hits in F1 &amp; F5.</li>
 * </ul>
 */
public final class KusarigamaDualWieldClient {
	private static final class PlayerDualState {
		int swingCount = 0;
		boolean swingLeftActive = false;
		boolean wasSwinging = false;
		int lastSwingTime = -1;
		int lastRecordedSwingAge = -999;
	}

	private static final Map<UUID, PlayerDualState> PLAYER_STATES = new ConcurrentHashMap<>();

	private KusarigamaDualWieldClient() {
	}

	/**
	 * True when the entity is dual-wielding the Kusarigama — either 1 Kusarigama in Main Hand with an
	 * empty Offhand (virtual dual-wield) OR holding a real Kusarigama in both Main Hand and Offhand.
	 */
	public static boolean isDualWielding(LivingEntity entity) {
		if (entity == null) {
			return false;
		}
		ItemStack main = entity.getMainHandItem();
		if (!(main.getItem() instanceof WarpedVoidMantisKusarigamaItem)) {
			return false;
		}
		ItemStack off = entity.getOffhandItem();
		return off.isEmpty() || off.getItem() instanceof WarpedVoidMantisKusarigamaItem;
	}

	/**
	 * True ONLY when Main Hand holds the Kusarigama and Offhand is completely empty, so virtual
	 * offhand rendering never overlaps a shield, block, totem, or second physical Kusarigama.
	 */
	public static boolean shouldRenderVirtualOffhand(LivingEntity entity) {
		if (entity == null) {
			return false;
		}
		return entity.getMainHandItem().getItem() instanceof WarpedVoidMantisKusarigamaItem
			&& entity.getOffhandItem().isEmpty();
	}

	/**
	 * Returns whether the current melee strike belongs to the Offhand (Left) Kusarigama.
	 * Right-click chain throws always resolve to Main Hand ({@code false}).
	 */
	public static boolean isSwingLeftActive(LivingEntity entity) {
		if (!isDualWielding(entity)) {
			return false;
		}
		if (WarpedVoidMantisKusarigamaItem.isChainLaunched(entity.getMainHandItem())) {
			return false;
		}
		PlayerDualState state = PLAYER_STATES.get(entity.getUUID());
		return state != null && state.swingLeftActive;
	}

	/**
	 * Synchronous frame-start hook called from F1/F5 renderers so tick-0 swing frames never lag by 1 tick
	 * before toggling between Right (odd strikes) and Left (even strikes).
	 */
	public static void syncSwingState(Player player) {
		if (player == null) {
			return;
		}
		ItemStack mainStack = player.getMainHandItem();
		if (!(mainStack.getItem() instanceof WarpedVoidMantisKusarigamaItem kusarigama)) {
			PLAYER_STATES.remove(player.getUUID());
			return;
		}

		PlayerDualState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerDualState());

		boolean swinging = player.swinging;
		int swingTime = player.swingTime;
		boolean newSwingStarted = swinging && (
			(!state.wasSwinging)
			|| (swingTime < state.lastSwingTime)
			|| (swingTime == 1 && (player.tickCount - state.lastRecordedSwingAge) >= 2)
		);

		state.wasSwinging = swinging;
		state.lastSwingTime = swingTime;

		if (!newSwingStarted) {
			return;
		}

		// Guard against double-toggling within the same swing start window (tick 0 -> tick 1 of same strike)
		if (player.tickCount == state.lastRecordedSwingAge || (player.tickCount - state.lastRecordedSwingAge) < 2) {
			return;
		}
		state.lastRecordedSwingAge = player.tickCount;

		Minecraft mc = Minecraft.getInstance();
		boolean isLocal = (player == mc.player);
		boolean isFreshCast = WarpedVoidMantisKusarigamaItem.isChainLaunched(mainStack)
			|| (isLocal && player.getCooldowns().getCooldownPercent(kusarigama, 0.0f) > 0.96f);

		if (isFreshCast) {
			// Right-click chain throw always plays cleanly on the Main Hand
			state.swingLeftActive = false;
			return;
		}

		if (isDualWielding(player)) {
			state.swingCount++;
			// Strike 1 (odd) -> Right / Main Hand (false); Strike 2 (even) -> Left / Offhand (true)
			state.swingLeftActive = (state.swingCount % 2 == 0);
		} else {
			state.swingLeftActive = false;
		}

		// Trigger zero-latency GeckoLib attack_swing on local player for both air-swings & entity hits
		if (isLocal && player instanceof LocalPlayer localPlayer) {
			InteractionHand swingHand = localPlayer.swingingArm != null ? localPlayer.swingingArm : InteractionHand.MAIN_HAND;
			ItemStack held = localPlayer.getItemInHand(swingHand);
			if (held.getItem() instanceof WarpedVoidMantisKusarigamaItem) {
				long instanceId = GeoItem.getId(held);
				AnimatableManager<?> manager = kusarigama.getAnimatableInstanceCache().getManagerForId(instanceId);
				if (manager != null) {
					AnimationController<?> actionCtrl = manager.getAnimationControllers().get(WarpedVoidMantisKusarigamaItem.CTRL_ACTION);
					if (actionCtrl != null) {
						kusarigama.stopTriggeredAnim(localPlayer, instanceId, WarpedVoidMantisKusarigamaItem.CTRL_ACTION, null);
						kusarigama.triggerAnim(localPlayer, instanceId, WarpedVoidMantisKusarigamaItem.CTRL_ACTION, WarpedVoidMantisKusarigamaItem.TRIGGER_SWING);
					}
				}
			}
		}
	}

	/** Called each client tick to keep all visible players synchronized and prune state on world unload. */
	public static void tickClient(Minecraft client) {
		if (client.level == null) {
			PLAYER_STATES.clear();
			return;
		}
		for (Player player : client.level.players()) {
			syncSwingState(player);
		}
	}
}

