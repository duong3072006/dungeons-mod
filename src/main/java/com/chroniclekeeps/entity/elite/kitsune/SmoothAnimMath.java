package com.chroniclekeeps.entity.elite.kitsune;

import net.minecraft.util.Mth;

/**
 * Zero-allocation sub-tick animation math helpers for 60+ FPS rendering of the
 * Silver Nine-Tailed Kitsune Elite Boss ({@code chroniclekeeps:silver_kitsune}).
 */
public final class SmoothAnimMath {
	private SmoothAnimMath() {
	}

	/** Sub-tick continuous time ({@code ageInTicks + partialTick}) for silky 60+ FPS interpolation. */
	public static double exactTime(int tickCount, float partialTick) {
		return (double) tickCount + (double) partialTick;
	}

	/** Frame-rate independent exponential damping between current and target values. */
	public static float expDamp(float current, float target, float lambda, float dtSec) {
		if (dtSec <= 0.0f) {
			return current;
		}
		float factor = 1.0f - (float) Math.exp(-lambda * dtSec);
		return current + (target - current) * factor;
	}

	/** Smooth Hermite S-curve over {@code [0, 1]}. */
	public static float smoothstep(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c * c * (3.0f - 2.0f * c);
	}

	/** Smooth cubic ease-in-out over {@code [0, 1]}. */
	public static float easeInOutCubic(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c < 0.5f ? 4.0f * c * c * c : 1.0f - (float) Math.pow(-2.0f * c + 2.0f, 3.0) * 0.5f;
	}

	/** Snappy quartic ease-out for pounces, tail sweeps, and stomps. */
	public static float easeOutQuart(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		float inv = 1.0f - c;
		return 1.0f - inv * inv * inv * inv;
	}

	/** Staggered floating sine wave for the 4 amethyst crystal orbs: {@code sin(exactTime * 0.12F + orbIndex * 1.5F)}. */
	public static float orbBobSin(double exactTicks, int orbIndex) {
		return Mth.sin((float) (exactTicks * 0.12) + orbIndex * 1.5f);
	}
}
