package com.chroniclekeeps.entity;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Mixin duck interface implemented on {@link net.minecraft.world.entity.LivingEntity}
 * storing server-authoritative X/Z coordinates for {@code chroniclekeeps:rooted}
 * true-immobilization clamping.
 */
public interface RootedAnchorAccess {
	void chroniclekeeps$setRootAnchor(double rootX, double rootZ, @Nullable UUID casterUuid);

	void chroniclekeeps$clearRootAnchor();

	boolean chroniclekeeps$hasRootAnchor();

	double chroniclekeeps$getRootX();

	double chroniclekeeps$getRootZ();

	@Nullable
	UUID chroniclekeeps$getRootCasterUuid();

	int chroniclekeeps$incrementRootTicks();
}

