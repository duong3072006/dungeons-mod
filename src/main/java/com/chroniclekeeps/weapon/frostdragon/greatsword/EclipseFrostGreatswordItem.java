package com.chroniclekeeps.weapon.frostdragon.greatsword;

import com.chroniclekeeps.ChronicleKeepsMod;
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
 * <b>Hắc Diệm Băng Long Trọng Kiếm</b> ({@code chroniclekeeps:eclipse_frost_greatsword}) —
 * Heavy Two-Handed Eclipse Crimson &amp; Frost Dragon Greatsword.
 *
 * <ul>
 *   <li><b>Stats:</b> 3200 durability, {@code +12.0} Attack Damage (13.0 base), {@code 1.1} Attack Speed,
 *       {@code +1.5} Attack Knockback, {@link Rarity#EPIC}, {@code fireResistant()}.</li>
 *   <li><b>Two-Handed Combat:</b> 4-Hit Armor-Breaking Heavy Combo (1.2s link window, 2t Hitstop),
 *       Right-Click Two-Handed Guard (-75% dmg) &amp; Perfect Parry (first 6 ticks: 100% negate, heavy knockback, 3s shield break),
 *       and 3 Active 3D Entity Skills ({@code R / G / V}).</li>
 *   <li><b>Strictly Server-Safe:</b> ZERO {@code net.minecraft.client.*} imports; client {@link GeoRenderProvider}
 *       is bridged solely from {@code EclipseFrostGreatswordClient}.</li>
 * </ul>
 */
public class EclipseFrostGreatswordItem extends Item implements GeoItem {
	public static final double BASE_GREATSWORD_DAMAGE = 13.0D;

	private static final RawAnimation ANIM_IDLE =
		RawAnimation.begin().thenLoop("animation.eclipse_frost_greatsword.idle");

	private static volatile Consumer<Consumer<GeoRenderProvider>> clientRenderBridge;
	private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

	public EclipseFrostGreatswordItem() {
		super(new Item.Properties()
			.durability(3200)
			.rarity(Rarity.EPIC)
			.fireResistant()
			.attributes(createGreatswordAttributes()));
		SingletonGeoAnimatable.registerSyncedAnimatable(this);
	}

	public static void registerClientRenderBridge(Consumer<Consumer<GeoRenderProvider>> bridge) {
		clientRenderBridge = bridge;
	}

	public static ItemAttributeModifiers createGreatswordAttributes() {
		return ItemAttributeModifiers.builder()
			.add(
				Attributes.ATTACK_DAMAGE,
				new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 12.0D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_SPEED,
				new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.9D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.add(
				Attributes.ATTACK_KNOCKBACK,
				new AttributeModifier(ChronicleKeepsMod.id("eclipse_greatsword_knockback"), 1.5D, AttributeModifier.Operation.ADD_VALUE),
				EquipmentSlotGroup.MAINHAND
			)
			.build();
	}

	@Override
	public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
		return repairCandidate.is(ModItems.ETERNAL_FROST_CORE)
			|| repairCandidate.is(Items.NETHERITE_INGOT)
			|| repairCandidate.is(Items.BLUE_ICE)
			|| super.isValidRepairItem(stack, repairCandidate);
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity entity) {
		return 72000;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		// Suppress vanilla block animation so our custom 2-hand broad-blade guard stance takes full control
		return UseAnim.NONE;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResultHolder.pass(stack);
		}
		if (!level.isClientSide && EclipseGreatswordCombatManager.isActionLocked(player)) {
			return InteractionResultHolder.fail(stack);
		}
		player.startUsingItem(hand);
		if (!level.isClientSide) {
			EclipseGreatswordCombatManager.onGuardStarted(player);
		}
		return InteractionResultHolder.consume(stack);
	}

	@Override
	public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeCharged) {
		if (!level.isClientSide && living instanceof Player player) {
			EclipseGreatswordCombatManager.onGuardStopped(player);
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.eclipse_frost_greatsword.tagline")
			.withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.eclipse_frost_greatsword.combo")
			.withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.eclipse_frost_greatsword.guard")
			.withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("tooltip.chroniclekeeps.eclipse_frost_greatsword.skill_v")
			.withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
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
