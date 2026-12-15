package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.client.model.ArchonCrystalShardGeoModel;
import com.chroniclekeeps.entity.ArchonCrystalShardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Client-only 3D GeckoLib Renderer for {@link ArchonCrystalShardEntity} ({@code chroniclekeeps:archon_crystal_shard}).
 * <ul>
 *   <li>Aligns local {@code -Y} (the razor diamond crystal apex at {@code Y = 0.0u}) strictly along
 *       the synced {@code 24°–32°} oblique plunge vector via {@code Ry(beta) * Rx(-tilt) * Ry(spinYaw)}.</li>
 *   <li>Applies synced randomized scale ({@code 0.75f–1.35f}), smooth {@code 0.25 -> 1.0} crystallization during
 *       {@code HOVERING}, and a crisp {@code 2}-tick high-frequency tremor on the moment of ground impalement!</li>
 *   <li>Entity world position itself buries {@code 0.55–0.75 * scale} blocks deep into solid earth on {@code IMPALED},
 *       leaving 55%–65% of the razor-faceted glowing diamond shaft jutting diagonally out of the ground.</li>
 * </ul>
 */
public class ArchonCrystalShardRenderer extends GeoEntityRenderer<ArchonCrystalShardEntity> {
	public ArchonCrystalShardRenderer(EntityRendererProvider.Context context) {
		super(context, new ArchonCrystalShardGeoModel());
		this.shadowRadius = 0.24f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				ArchonCrystalShardEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(ArchonCrystalShardGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(ArchonCrystalShardEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		ArchonCrystalShardEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	@Override
	protected void applyRotations(
		ArchonCrystalShardEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		float dx = animatable.getDirX();
		float dy = animatable.getDirY();
		float dz = animatable.getDirZ();
		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len > 1.0E-4f) {
			dx /= len;
			dy /= len;
			dz /= len;
		} else {
			dx = 0.0f;
			dy = -1.0f;
			dz = 0.0f;
		}

		// Exact closed-form alignment: Ry(beta) * Rx(-tilt) maps local (0, -1, 0) -> (dx, dy, dz)!
		float horiz = Mth.sqrt(dx * dx + dz * dz);
		float tiltDeg = (float) Math.toDegrees(Math.atan2(horiz, -dy));
		float betaDeg = (float) Math.toDegrees(Math.atan2(dx, dz));

		poseStack.mulPose(Axis.YP.rotationDegrees(betaDeg));
		poseStack.mulPose(Axis.XP.rotationDegrees(-tiltDeg));
		poseStack.mulPose(Axis.YP.rotationDegrees(animatable.getSpinYaw()));

		int state = animatable.getShardState();
		float baseScale = animatable.getModelScale();
		float scale = baseScale;

		if (state == ArchonCrystalShardEntity.STATE_HOVERING) {
			float ticks = animatable.getStateTicks() + partialTick;
			scale = baseScale * Mth.clamp(0.25f + (ticks / 4.0f) * 0.75f, 0.25f, 1.0f);
		} else if (state == ArchonCrystalShardEntity.STATE_IMPALED) {
			// Crisp 2-tick ground-impact tremor right as the spear slams deep into rock/earth!
			float impaleT = animatable.getStateTicks() + partialTick;
			if (impaleT < 2.0f) {
				float decay = 1.0f - (impaleT * 0.5f);
				float amp = 0.048f * decay * baseScale;
				float tx = Mth.sin(impaleT * 30.0f) * amp;
				float tz = Mth.cos(impaleT * 34.0f) * amp;
				poseStack.translate(tx, 0.0f, tz);
			}
		}

		poseStack.scale(scale, scale, scale);
	}
}
