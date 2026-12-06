package com.chroniclekeeps.client.wyvern;

import com.chroniclekeeps.entity.wyvern.WyvernEmberEntity;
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
 * Renderer độc lập (Zero-Allocation, 0 phụ thuộc Boss VFX) cho cầu lửa nhỏ `WyvernEmberEntity`.
 * Vẽ lõi tinh thể lửa vàng trắng xoay bên trong lớp vỏ dung nham cam rực phát sáng fullbright.
 */
public final class WyvernEmberRenderer extends EntityRenderer<WyvernEmberEntity> {
    private static final ResourceLocation EMBER_TEX =
            ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");
    private static final RenderType INNER_TYPE = RenderType.eyes(EMBER_TEX);
    private static final RenderType OUTER_TYPE = RenderType.entityTranslucentEmissive(EMBER_TEX);
    private static final Quaternionf SCRATCH_Q = new Quaternionf();
    private static final float[] RING_X = {1.0f, 0.0f, -1.0f, 0.0f};
    private static final float[] RING_Z = {0.0f, 1.0f, 0.0f, -1.0f};

    public WyvernEmberRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(WyvernEmberEntity entity, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        float age = entity.tickCount + partialTick;
        float size = entity.getEmberScale();
        float pulse = 1.0f + Mth.sin(age * 0.65f) * 0.12f;

        // 1. Lõi vàng trắng nóng rực xoay nhanh
        VertexConsumer inner = buffers.getBuffer(INNER_TYPE);
        poseStack.pushPose();
        poseStack.mulPose(SCRATCH_Q.rotationY(age * (16.0f * Mth.DEG_TO_RAD)));
        poseStack.mulPose(SCRATCH_Q.rotationX(age * (11.0f * Mth.DEG_TO_RAD)));
        drawOctahedron(inner, poseStack.last(), size * 0.48f * pulse, 255, 244, 175, 255);
        poseStack.popPose();

        // 2. Lớp vỏ dung nham cam xoay ngược chiều
        VertexConsumer outer = buffers.getBuffer(OUTER_TYPE);
        poseStack.pushPose();
        poseStack.mulPose(SCRATCH_Q.rotationY(-age * (13.0f * Mth.DEG_TO_RAD)));
        poseStack.mulPose(SCRATCH_Q.rotationZ(age * (14.0f * Mth.DEG_TO_RAD)));
        drawOctahedron(outer, poseStack.last(), size * 0.85f * pulse, 255, 118, 22, 200);
        poseStack.popPose();
    }

    private static void drawOctahedron(VertexConsumer vc, PoseStack.Pose pose, float radius,
                                       int r, int g, int b, int a) {
        float apex = radius * 1.15f;
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) & 3;
            float x0 = RING_X[i] * radius, z0 = RING_Z[i] * radius;
            float x1 = RING_X[next] * radius, z1 = RING_Z[next] * radius;
            emitDoubleFace(vc, pose, x0, 0f, z0, x1, 0f, z1, 0f, apex, 0f, r, g, b, a);
            emitDoubleFace(vc, pose, x1, 0f, z1, x0, 0f, z0, 0f, -apex, 0f, r, g, b, a);
        }
    }

    private static void emitDoubleFace(VertexConsumer vc, PoseStack.Pose pose,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       int r, int g, int b, int a) {
        vtx(vc, pose, x0, y0, z0, r, g, b, a, 0.1f, 0.9f, 1f);
        vtx(vc, pose, x1, y1, z1, r, g, b, a, 0.9f, 0.9f, 1f);
        vtx(vc, pose, x2, y2, z2, r, g, b, a, 0.5f, 0.1f, 1f);
        vtx(vc, pose, x2, y2, z2, r, g, b, a, 0.5f, 0.1f, 1f);

        vtx(vc, pose, x2, y2, z2, r, g, b, a, 0.5f, 0.1f, -1f);
        vtx(vc, pose, x2, y2, z2, r, g, b, a, 0.5f, 0.1f, -1f);
        vtx(vc, pose, x1, y1, z1, r, g, b, a, 0.9f, 0.9f, -1f);
        vtx(vc, pose, x0, y0, z0, r, g, b, a, 0.1f, 0.9f, -1f);
    }

    private static void vtx(VertexConsumer vc, PoseStack.Pose pose,
                            float x, float y, float z,
                            int r, int g, int b, int a,
                            float u, float v, float ny) {
        vc.addVertex(pose, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0f, ny, 0f);
    }

    @Override
    public ResourceLocation getTextureLocation(WyvernEmberEntity entity) {
        return EMBER_TEX;
    }
}
