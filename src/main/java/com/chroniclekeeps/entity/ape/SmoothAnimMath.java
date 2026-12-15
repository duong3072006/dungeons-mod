package com.chroniclekeeps.entity.ape;

import net.minecraft.util.Mth;

/**
 * Zero-allocation 60+ FPS sub-tick interpolation &amp; easing utilities dedicated strictly
 * to the standalone {@code chroniclekeeps:stoneback_ape} mob module.
 */
public final class SmoothAnimMath {
	private SmoothAnimMath() {
	}

	public static double exactTime(long currentTick, float partialTick) {
		return (double) currentTick + (double) partialTick;
	}

	public static float progress(float exactElapsed, float maxDuration) {
		if (maxDuration <= 1.0E-5F) {
			return 1.0F;
		}
		return Mth.clamp(exactElapsed / maxDuration, 0.0F, 1.0F);
	}

	/** Frame-rate independent exponential smoothing factor: {@code 1 - e^(-speed * dt)}. */
	public static float expDampFactor(float speedPerSec, float dtSec) {
		if (dtSec <= 0.0F) {
			return 0.0F;
		}
		if (dtSec >= 0.5F) {
			return 1.0F;
		}
		return 1.0F - (float) Math.exp(-speedPerSec * dtSec);
	}

	public static float expDamp(float current, float target, float speedPerSec, float dtSec) {
		return current + (target - current) * expDampFactor(speedPerSec, dtSec);
	}

	public static float smoothstep(float t) {
		float u = Mth.clamp(t, 0.0F, 1.0F);
		return u * u * (3.0F - 2.0F * u);
	}

	public static float easeInOutCubic(float t) {
		float u = Mth.clamp(t, 0.0F, 1.0F);
		if (u < 0.5F) {
			return 4.0F * u * u * u;
		}
		float inv = -2.0F * u + 2.0F;
		return 1.0F - (inv * inv * inv) * 0.5F;
	}

	public static float easeOutQuart(float t) {
		float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
		float u2 = u * u;
		return 1.0F - u2 * u2;
	}

	public static float easeInCubic(float t) {
		float u = Mth.clamp(t, 0.0F, 1.0F);
		return u * u * u;
	}
}
