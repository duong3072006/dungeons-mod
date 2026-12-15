package com.chroniclekeeps.weapon.frostdragon.blade;

import com.chroniclekeeps.registry.ModItems;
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

import java.util.List;
import java.util.function.Consumer;

/**
 * <b>Băng Long Tinh Kiếm</b> ({@code chroniclekeeps:frost_dragon_blade}) —
 * Agile One-Handed Straight Crystal Frost Dragon Blade.
 *
 * <ul>
 *   <li><b>Stats:</b> 2600 durability, {@code +8.0} Attack Damage (9.0 base), {@code 2.0} Attack Speed,
 *       {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Combat System:</b> Pure melee 5-Hit Crystal Combo (0.9s window, tight 3D slash ribbons, NO projectiles),
 *       Right-Click 1-Hand Guard (-55% dmg) &amp; Perfect Parry (6t window: 100% negate, Slowness III 1.5s,
 *       unlocks instant Left-Click <i>Băng Nha Phản Kích</i> 145%), and 3 Active Melee Swordsmanship Skills ({@code R / G / V}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports.</li>
 * </ul>
 */
public class FrostDragonBladeItem extends Item implements GeoItem {
	public static final double BASE_BLADE_DAMAGE = 9.0D;

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.frost_dragon_blade.idle");

	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;
	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public FrostDragonBladeItem() {
		super(new Item.Properties()
			.durability(2600)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createBladeAttributes()));
		SingletonGeoAnimatable.registerSyncedAnimatable(this);
	}

	public static void registerClientRenderBridge(Consumer<Consumer<GeoRenderProvider>> bridge) {
		clientRenderBridge = bridge;
	}

	public static ItemAttributeModifiers createBladeAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 8.0D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.0D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.ETERNAL_FROST_CORE)
			|| repairCandidate.is(Items.BLUE_ICE)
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
		if (!level.isClientSide && FrostDragonBladeCombatManager.isActionLocked(player)) {
			return InteractionResultHolder.fail(stack);
		}
		player.startUsingItem(hand);
		if (!level.isClientSide) {
			FrostDragonBladeCombatManager.onGuardStarted(player);
		}
		return InteractionResultHolder.consume(stack);
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeCharged) {
		if (!level.isClientSide && living instanceof Player player) {
			FrostDragonBladeCombatManager.onGuardStopped(player);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.frost_dragon_blade.tagline")
			.withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.frost_dragon_blade.combo")
			.withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.frost_dragon_blade.guard")
			.withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.frost_dragon_blade.skill_v")
			.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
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
		controllers.add(new AnimationController<>(this, "idle_ctrl", 4, state -> state.setAndContinue(ANIM_IDLE)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return this.geoCache;
	}
}
