package com.chroniclekeeps.entity.creeper;

import net.minecraft.util.Mth;

/**
 * Zero-allocation sub-tick animation math helpers dedicated to the standalone
 * {@code com.chroniclekeeps.entity.creeper} module (60+ FPS smooth motion).
 */
public final class SmoothCreeperMath {
	private SmoothCreeperMath() {
	}

	public static double exactTime(int tickCount, float partialTick) {
		return (double) tickCount + (double) partialTick;
	}

	public static float expDamp(float current, float target, float lambda, float dtSec) {
		if (dtSec <= 0.0f) {
			return current;
		}
		float alpha = 1.0f - (float) Math.exp(-lambda * dtSec);
		return Mth.lerp(alpha, current, target);
	}

	public static float smoothstep(float x) {
		float t = Mth.clamp(x, 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}
}
