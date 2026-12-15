package com.chroniclekeeps.client.sketchfab;

import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.GeoBone;

/** Zero-allocation bone transform helpers matching GeckoLib 4.9.6 BakedModelFactory sign laws. */
public final class GeoAnimUtil {
	private GeoAnimUtil() {}

	public static void addDeg(GeoBone b, float rx, float ry, float rz) {
		if (b == null) return;
		var s = b.getInitialSnapshot();
		b.setRotX(s.getRotX() + rx * Mth.DEG_TO_RAD);
		b.setRotY(s.getRotY() + ry * Mth.DEG_TO_RAD);
		b.setRotZ(s.getRotZ() + rz * Mth.DEG_TO_RAD);
	}

	public static void setPos(GeoBone b, float dx, float dy, float dz) {
		if (b == null) return;
		var s = b.getInitialSnapshot();
		b.setPosX(s.getOffsetX() + dx);
		b.setPosY(s.getOffsetY() + dy);
		b.setPosZ(s.getOffsetZ() + dz);
	}
}
