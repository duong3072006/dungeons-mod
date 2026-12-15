package com.chroniclekeeps.client.elite.kitsune;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.elite.kitsune.KitsuneCrystalOrbEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * Zero-Allocation 60+ FPS Faceted Crystal Renderer for {@link KitsuneCrystalOrbEntity}:
 * renders the exact 3 interlocking 45°-rotated pixel-art amethyst crystal cubes + glowing core
 * sampled directly from {@code silver_kitsune.png} &amp; {@code silver_kitsune_glowmask.png},
 * matching the 4 floating crystal orbs above the Silver Nine-Tailed Kitsune's back seamlessly!
 */
public final class KitsuneCrystalOrbRenderer extends EntityRenderer<KitsuneCrystalOrbEntity> {
	private static final ResourceLocation BASE_TEX =
		ChronicleKeepsMod.id("textures/entity/silver_kitsune.png");
	private static final ResourceLocation GLOW_TEX =
		ChronicleKeepsMod.id("textures/entity/silver_kitsune_glowmask.png");

	private static final RenderType BASE_TYPE = RenderType.entityCutoutNoCull(BASE_TEX);
	private static final RenderType GLOW_TYPE = RenderType.entityTranslucentEmissive(GLOW_TEX);

	// Exact UV rects allocated by generate_silver_kitsune.py on the 256x256 atlas:
	// Shell facet: (0, 0, 10, 10), Core crystal: (11, 0, 6, 6)
	private static final float SHELL_U0 = 0.0f / 256.0f;
	private static final float SHELL_V0 = 0.0f / 256.0f;
	private static final float SHELL_U1 = 10.0f / 256.0f;
	private static final float SHELL_V1 = 10.0f / 256.0f;

	private static final float CORE_U0 = 11.0f / 256.0f;
	private static final float CORE_V0 = 0.0f / 256.0f;
	private static final float CORE_U1 = 17.0f / 256.0f;
	private static final float CORE_V1 = 6.0f / 256.0f;

	private static final float RAD_45 = 45.0f * Mth.DEG_TO_RAD;
	private static final Quaternionf SCRATCH_Q = new Quaternionf();

	public KitsuneCrystalOrbRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
	}

	@Override
	public void render(
		KitsuneCrystalOrbEntity entity,
		float yaw,
		float partialTick,
		PoseStack poseStack,
		MultiBufferSource buffers,
		int packedLight
	) {
		float age = entity.tickCount + partialTick;
		float half = entity.getOrbScale() * 0.5f * (1.0f + Mth.sin(age * 0.52f) * 0.08f);
		float coreHalf = half * 0.62f;

		poseStack.pushPose();
		poseStack.mulPose(SCRATCH_Q.rotationY(age * (14.0f * Mth.DEG_TO_RAD)));
		poseStack.mulPose(SCRATCH_Q.rotationX(age * (10.0f * Mth.DEG_TO_RAD)));
		poseStack.mulPose(SCRATCH_Q.rotationZ(age * (8.0f * Mth.DEG_TO_RAD)));

		// Pass 1: Crisp opaque faceted dark-to-bright amethyst shell (3 interlocked 45° cubes!)
		VertexConsumer baseVc = buffers.getBuffer(BASE_TYPE);
		drawPolyhedralShell(baseVc, poseStack, half, SHELL_U0, SHELL_V0, SHELL_U1, SHELL_V1, LightTexture.FULL_BRIGHT);

		// Pass 2: Selective FULL_BRIGHT emissive bevel edges + radiant pink-violet crystal heart!
		VertexConsumer glowVc = buffers.getBuffer(GLOW_TYPE);
		drawPolyhedralShell(glowVc, poseStack, half * 1.005f, SHELL_U0, SHELL_V0, SHELL_U1, SHELL_V1, LightTexture.FULL_BRIGHT);
		drawTexturedCube(glowVc, poseStack.last(), coreHalf, CORE_U0, CORE_V0, CORE_U1, CORE_V1, LightTexture.FULL_BRIGHT);

		poseStack.popPose();
	}

	private static void drawPolyhedralShell(
		VertexConsumer vc, PoseStack poseStack, float h,
		float u0, float v0, float u1, float v1, int light
	) {
		// Cube A (axis-aligned)
		drawTexturedCube(vc, poseStack.last(), h, u0, v0, u1, v1, light);

		// Cube B (rotated 45° XZ)
		poseStack.pushPose();
		poseStack.mulPose(SCRATCH_Q.rotationX(RAD_45));
		poseStack.mulPose(SCRATCH_Q.rotationZ(RAD_45));
		drawTexturedCube(vc, poseStack.last(), h, u0, v0, u1, v1, light);
		poseStack.popPose();

		// Cube C (rotated 45° YZ)
		poseStack.pushPose();
		poseStack.mulPose(SCRATCH_Q.rotationY(RAD_45));
		poseStack.mulPose(SCRATCH_Q.rotationZ(RAD_45));
		drawTexturedCube(vc, poseStack.last(), h, u0, v0, u1, v1, light);
		poseStack.popPose();
	}

	private static void drawTexturedCube(
		VertexConsumer vc, PoseStack.Pose pose, float h,
		float u0, float v0, float u1, float v1, int light
	) {
		// North (-Z)
		quad(vc, pose, -h,  h, -h,   h,  h, -h,   h, -h, -h,  -h, -h, -h, u0, v0, u1, v1,  0,  0, -1, light);
		// South (+Z)
		quad(vc, pose,  h,  h,  h,  -h,  h,  h,  -h, -h,  h,   h, -h,  h, u0, v0, u1, v1,  0,  0,  1, light);
		// West (-X)
		quad(vc, pose, -h,  h,  h,  -h,  h, -h,  -h, -h, -h,  -h, -h,  h, u0, v0, u1, v1, -1,  0,  0, light);
		// East (+X)
		quad(vc, pose,  h,  h, -h,   h,  h,  h,   h, -h,  h,   h, -h, -h, u0, v0, u1, v1,  1,  0,  0, light);
		// Up (+Y)
		quad(vc, pose, -h,  h,  h,   h,  h,  h,   h,  h, -h,  -h,  h, -h, u0, v0, u1, v1,  0,  1,  0, light);
		// Down (-Y)
		quad(vc, pose, -h, -h, -h,   h, -h, -h,   h, -h,  h,  -h, -h,  h, u0, v0, u1, v1,  0, -1,  0, light);
	}

	private static void quad(
		VertexConsumer vc, PoseStack.Pose pose,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		float u0, float v0, float u1, float v1,
		float nx, float ny, float nz,
		int light
	) {
		vtx(vc, pose, x0, y0, z0, u0, v0, nx, ny, nz, light);
		vtx(vc, pose, x1, y1, z1, u1, v0, nx, ny, nz, light);
		vtx(vc, pose, x2, y2, z2, u1, v1, nx, ny, nz, light);
		vtx(vc, pose, x3, y3, z3, u0, v1, nx, ny, nz, light);
	}

	private static void vtx(
		VertexConsumer vc, PoseStack.Pose pose,
		float x, float y, float z,
		float u, float v,
		float nx, float ny, float nz,
		int light
	) {
		vc.addVertex(pose, x, y, z)
			.setColor(255, 255, 255, 255)
			.setUv(u, v)
			.setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(light)
			.setNormal(pose, nx, ny, nz);
	}

	@Override
	public ResourceLocation getTextureLocation(KitsuneCrystalOrbEntity entity) {
		return BASE_TEX;
	}
}
