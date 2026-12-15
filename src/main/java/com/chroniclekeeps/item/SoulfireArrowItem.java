package com.chroniclekeeps.item;

import com.chroniclekeeps.entity.SoulfireArrowEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Mũi Tên Hồn Hỏa ({@code chroniclekeeps:soulfire_arrow}) — Usable Soulfire Arrow item dropped by
 * {@link com.chroniclekeeps.entity.SoulfireSkeletonArcherEntity}. Fires {@link SoulfireArrowEntity}
 * from bows, crossbows, and dispensers (ignites targets with Soul Fire for 3s + Slowness I for 2s).
 *
 * <p>Strictly Server-Safe: ZERO {@code net.minecraft.client.*} imports.</p>
 */
public class SoulfireArrowItem extends ArrowItem {
	public SoulfireArrowItem(Properties properties) {
		super(properties);
	}

	@Override
	public AbstractArrow createArrow(
		Level level,
		ItemStack ammo,
		LivingEntity shooter,
		@Nullable ItemStack weapon
	) {
		return new SoulfireArrowEntity(level, shooter, ammo.copyWithCount(1), weapon);
	}

	@Override
	public Projectile asProjectile(Level level, Position pos, ItemStack stack, Direction direction) {
		SoulfireArrowEntity arrow = new SoulfireArrowEntity(
			level, pos.x(), pos.y(), pos.z(), stack.copyWithCount(1), null
		);
		arrow.pickup = AbstractArrow.Pickup.ALLOWED;
		return arrow;
	}
}

