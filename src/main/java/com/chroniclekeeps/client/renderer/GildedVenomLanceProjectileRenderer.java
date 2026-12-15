package com.chroniclekeeps.client.renderer;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.client.model.GildedVenomLanceProjectileGeoModel;
import com.chroniclekeeps.entity.GildedVenomLanceEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Client-only 3D GeckoLib Renderer for {@link GildedVenomLanceEntity}:
 * <ul>
 *   <li>Directly reuses {@code gilded_venom_lance.geo.json}, diffuse {@code .png}, and selective
 *       amber {@link AutoGlowingGeoLayer} ({@code _emissive.png}) at {@code 0.94f} hand-matched scale.</li>
 *   <li>Rotates local {@code +Y} (golden spear apex) cleanly along exact interpolated flight/impale direction
 *       via {@code Ry(-yaw) * Rx(pitch + 90)}. When embedded ({@code IMPALED_ENTITY} / {@code STUCK_BLOCK}),
 *       shifts {@code -2.32f} along local {@code Y} so the spearhead buries inside the target/wall while the
 *       twin golden pincers, venom orb, shaft, and amber pommel protrude cleanly outside!</li>
 *   <li>Renders a continuous, razor-thin ({@code 0.044b} full width) crossed-{@code +} antique-gold 3D chain
 *       from the amber pommel crystal to the thrower's right/left hand across EVERY frame of
 *       {@code FLYING}, {@code IMPALED_ENTITY}, {@code STUCK_BLOCK}, and {@code RETURNING} — ZERO wide laser glare.</li>
 * </ul>
 */
public class GildedVenomLanceProjectileRenderer extends GeoEntityRenderer<GildedVenomLanceEntity> {
	private static final ResourceLocation CHAIN_LINK_TEX =
		ChronicleKeepsMod.id("textures/entity/vfx/abyssal_chain_link.png");

	private static final float LANCE_SCALE          = 0.94f;
	private static final float FLIGHT_OFFSET_Y      = -1.70f;
	private static final float EMBEDDED_OFFSET_Y    = -2.32f; // Tip buried +0.64b in target/block; pincers/shaft/pommel exposed!
	private static final float THIN_CHAIN_HALF_W    = 0.022f; // 0.044 block total width (strictly 0.035f–0.05f spec!)

	public GildedVenomLanceProjectileRenderer(EntityRendererProvider.Context context) {
		super(context, new GildedVenomLanceProjectileGeoModel());
		this.withScale(LANCE_SCALE);
		this.shadowRadius = 0.0f;
		this.addRenderLayer(new AutoGlowingGeoLayer<>(this) {
			@Override
			protected RenderType getRenderType(
				GildedVenomLanceEntity animatable,
				@Nullable MultiBufferSource bufferSource
			) {
				return RenderType.entityTranslucentEmissive(GildedVenomLanceProjectileGeoModel.EMISSIVE_TEXTURE);
			}
		});
	}

	@Override
	public boolean shouldRender(GildedVenomLanceEntity entity, Frustum frustum, double camX, double camY, double camZ) {
		return true;
	}

	@Override
	public RenderType getRenderType(
		GildedVenomLanceEntity animatable,
		ResourceLocation texture,
		@Nullable MultiBufferSource bufferSource,
		float partialTick
	) {
		return RenderType.entityCutoutNoCull(texture);
	}

	private static float getCenterOffsetY(int state) {
		return (state == GildedVenomLanceEntity.STATE_IMPALED_ENTITY
			|| state == GildedVenomLanceEntity.STATE_STUCK_BLOCK)
			? EMBEDDED_OFFSET_Y
			: FLIGHT_OFFSET_Y;
	}

	@Override
	protected void applyRotations(
		GildedVenomLanceEntity animatable,
		PoseStack poseStack,
		float ageInTicks,
		float rotationYaw,
		float partialTick,
		float nativeScale
	) {
		int state = animatable.getLanceState();
		float yaw;
		float pitch;
		if (state == GildedVenomLanceEntity.STATE_IMPALED_ENTITY
			|| state == GildedVenomLanceEntity.STATE_STUCK_BLOCK) {
			yaw = animatable.getLockedYaw();
			pitch = animatable.getLockedPitch();
		} else {
			yaw = Mth.rotLerp(partialTick, animatable.yRotO, animatable.getYRot());
			pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
		}

		// Local +Y (spearhead apex) -> exact flight/impale world vector; -Y (amber pommel) -> straight behind
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch + 90.0f));
		poseStack.translate(0.0f, getCenterOffsetY(state), 0.0f);
	}

	@Override
	public void render(
		GildedVenomLanceEntity entity,
		float entityYaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource bufferSource,
		int packedLight
	) {
		// 1. Render the full 3D Gilded Venom Lance + selective amber emissive glow
		super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

		// 2. Render continuous, razor-thin crossed-quad golden chain from amber pommel to thrower's hand
		//    across ALL flight/tether/return frames (ZERO thick glowing laser!)
		Player owner = entity.getOwnerPlayer();
		if (owner == null || !owner.isAlive()) {
			return;
		}

		int state = entity.getLanceState();
		float yaw = (state == GildedVenomLanceEntity.STATE_IMPALED_ENTITY
			|| state == GildedVenomLanceEntity.STATE_STUCK_BLOCK)
			? entity.getLockedYaw()
			: Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		float pitch = (state == GildedVenomLanceEntity.STATE_IMPALED_ENTITY
			|| state == GildedVenomLanceEntity.STATE_STUCK_BLOCK)
			? entity.getLockedPitch()
			: Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

		Vec3 lancePos = new Vec3(
			Mth.lerp(partialTick, entity.xo, entity.getX()),
			Mth.lerp(partialTick, entity.yo, entity.getY()),
			Mth.lerp(partialTick, entity.zo, entity.getZ())
		);
		Vec3 forwardDir = Vec3.directionFromRotation(pitch, yaw).normalize();
		// Exact world-relative position of the amber pommel crystal behind entity origin
		Vec3 pommelLocal = forwardDir.scale(getCenterOffsetY(state) * LANCE_SCALE);
		Vec3 ownerHandLocal = getLerpedPlayerHandPos(owner, entity.isMainHandThrow(), partialTick).subtract(lancePos);

		Vec3 span = ownerHandLocal.subtract(pommelLocal);
		double len = span.length();
		if (len < 0.12) {
			return;
		}
		// Skip only during the first ~0.5 tick before the lance pommel clears the player's hand
		if (state == GildedVenomLanceEntity.STATE_FLYING && pommelLocal.subtract(ownerHandLocal).dot(forwardDir) < 0.05) {
			return;
		}

		Vec3 dir = span.scale(1.0 / len);
		Vec3 refUp = Math.abs(dir.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 sideA = dir.cross(refUp).normalize();
		Vec3 sideB = dir.cross(sideA).normalize();

		poseStack.pushPose();
		PoseStack.Pose pose = poseStack.last();
		VertexConsumer chainVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(CHAIN_LINK_TEX));

		int segs = Math.max(4, Math.min(20, (int) Math.ceil(len * 1.4)));
		float sagMax = (float) Math.min(0.18, len * 0.014)
			* (state == GildedVenomLanceEntity.STATE_IMPALED_ENTITY ? 0.65f : 0.35f);
		float vRepeat = (float) Math.max(1.0, len / 0.24);

		for (int i = 0; i < segs; i++) {
			float f0 = (float) i / (float) segs;
			float f1 = (float) (i + 1) / (float) segs;
			float sag0 = -4.0f * f0 * (1.0f - f0) * sagMax;
			float sag1 = -4.0f * f1 * (1.0f - f1) * sagMax;

			Vec3 p0 = pommelLocal.lerp(ownerHandLocal, f0).add(0.0, sag0, 0.0);
			Vec3 p1 = pommelLocal.lerp(ownerHandLocal, f1).add(0.0, sag1, 0.0);
			float v0 = f0 * vRepeat;
			float v1 = f1 * vRepeat;

			// Crossed '+' thin antique-gold/amber chain links (0.044b width, crisp metallic shade, ZERO laser glare!)
			drawRibbonQuad(pose, chainVc, p0, p1, sideA, THIN_CHAIN_HALF_W, v0, v1, 255, 198, 72, 255, LightTexture.FULL_BRIGHT);
			drawRibbonQuad(pose, chainVc, p0, p1, sideB, THIN_CHAIN_HALF_W, v0 + 0.5f, v1 + 0.5f, 224, 156, 38, 255, LightTexture.FULL_BRIGHT);
		}

		poseStack.popPose();
	}

	private static Vec3 getLerpedPlayerHandPos(Player owner, boolean mainHand, float partialTick) {
		Vec3 eye = owner.getEyePosition(partialTick);
		Vec3 fwd = owner.getViewVector(partialTick).normalize();
		Vec3 worldUp = Math.abs(fwd.y) > 0.94 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = fwd.cross(worldUp).normalize();
		Vec3 up = right.cross(fwd).normalize();

		double side = mainHand ? 0.34 : -0.34;
		return eye.add(right.scale(side)).add(up.scale(-0.28)).add(fwd.scale(0.55));
	}

	private static void drawRibbonQuad(
		PoseStack.Pose pose,
		VertexConsumer vc,
		Vec3 p0,
		Vec3 p1,
		Vec3 axis,
		float halfW,
		float v0,
		float v1,
		int r,
		int g,
		int b,
		int a,
		int light
	) {
		float ax = (float) axis.x * halfW;
		float ay = (float) axis.y * halfW;
		float az = (float) axis.z * halfW;

		float x0 = (float) p0.x, y0 = (float) p0.y, z0 = (float) p0.z;
		float x1 = (float) p1.x, y1 = (float) p1.y, z1 = (float) p1.z;

		vc.addVertex(pose, x0 - ax, y0 - ay, z0 - az).setColor(r, g, b, a).setUv(0.0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x0 + ax, y0 + ay, z0 + az).setColor(r, g, b, a).setUv(1.0f, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x1 + ax, y1 + ay, z1 + az).setColor(r, g, b, a).setUv(1.0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
		vc.addVertex(pose, x1 - ax, y1 - ay, z1 - az).setColor(r, g, b, a).setUv(0.0f, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0f, 1.0f, 0.0f);
	}
}
