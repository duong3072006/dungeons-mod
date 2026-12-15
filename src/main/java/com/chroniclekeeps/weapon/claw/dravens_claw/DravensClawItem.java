package com.chroniclekeeps.weapon.claw.dravens_claw;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}) —
 * High-Speed Predatory Armored Claw Gauntlet (Minecraft Fabric 1.21.1, GeckoLib 4.9.6).
 *
 * <ul>
 *   <li><b>Stats:</b> 2400 durability, {@code +7.5} Attack Damage (8.5 base), {@code 2.4} Attack Speed,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Combat System:</b> Agile 5-Hit Claw Combo ({@code 0.85s} Follow-Through Hold),
 *       Right-Click Forearm Guard (-55% melee dmg) &amp; Perfect Parry (6t window: 100% negate, metallic spark burst,
 *       unlocks instant Left-Click Counter {@code 145%}), and 3 pure melee claw skills ({@code R / G / V}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class DravensClawItem extends Item implements GeoItem {
	public static final double BASE_CLAW_DAMAGE = 8.5D;

	private static final RawAnimation ANIM_BASE =
		RawAnimation.begin().thenLoop("animation.dravens_claw.base");

	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;
	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public DravensClawItem() {
		super(new Item.Properties()
			.durability(2400)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createClawAttributes()));
		SingletonGeoAnimatable.registerSyncedAnimatable(this);
	}

	public static void registerClientRenderBridge(Consumer<Consumer<GeoRenderProvider>> bridge) {
		clientRenderBridge = bridge;
	}

	public static ItemAttributeModifiers createClawAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 7.5D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -1.6D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(Items.IRON_INGOT)
			|| repairCandidate.is(Items.DIAMOND)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.NONE;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResultHolder.pass(stack);
		}
		if (!level.isClientSide && DravensClawCombatManager.isActionLocked(player)) {
			return InteractionResultHolder.fail(stack);
		}
		player.startUsingItem(hand);
		if (!level.isClientSide) {
			DravensClawCombatManager.onGuardStarted(player);
		}
		return InteractionResultHolder.consume(stack);
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeCharged) {
		if (!level.isClientSide && living instanceof Player player) {
			DravensClawCombatManager.onGuardStopped(player);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.dravens_claw.tagline")
			.withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.dravens_claw.combo")
			.withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.dravens_claw.guard")
			.withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.dravens_claw.skill_v")
			.withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
	}

	@Override
	public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
		Consumer<Consumer<GeoRenderProvider>> bridge = clientRenderBridge;
		if (bridge != null) {
			bridge.accept(consumer);
		}
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "base_ctrl", 4, state -> state.setAndContinue(ANIM_BASE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}
