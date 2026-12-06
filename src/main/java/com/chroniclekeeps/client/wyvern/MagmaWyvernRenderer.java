package com.chroniclekeeps.client.wyvern;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.wyvern.MagmaWyvernEntity;
import com.chroniclekeeps.entity.wyvern.WyvernAnimMath;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib 4.8.3 Renderer cho Magma Wyvern (Zero-Allocation Render Loop, 60+ FPS):
 * - Dùng `RenderType.entityCutoutNoCull` cache tĩnh -> tắt backface culling để màng cánh rách dung nham
 *   và hàng răng nanh sắc nét hoàn hảo từ cả mặt trên lẫn mặt dưới.
 * - `WyvernEmissiveLayer` dùng `magma_wyvern_glowmask.png` (`LightTexture.FULL_BRIGHT`), chỉ phát sáng
 *   đúng 5 chi tiết: đỉnh 4 sừng trắng nóng, đỉnh 6 gai cổ cam-vàng, mắt vàng hổ phách, khoang miệng
 *   dung nham và các mảng lửa trên màng cánh rách!
 */
public final class MagmaWyvernRenderer extends GeoEntityRenderer<MagmaWyvernEntity> {
    private static final ResourceLocation BASE_TEX = ChronicleKeepsMod.id("textures/entity/magma_wyvern.png");
    private static final ResourceLocation GLOW_TEX = ChronicleKeepsMod.id("textures/entity/magma_wyvern_glowmask.png");
    private static final RenderType BASE_RENDER_TYPE = RenderType.entityCutoutNoCull(BASE_TEX);
    private static final RenderType GLOW_RENDER_TYPE = RenderType.entityTranslucentEmissive(GLOW_TEX);

    static {
        // Kết nối khoảng cách thực tới camera / người chơi cục bộ cho Distance LOD hạt lửa phía Client
        MagmaWyvernEntity.setClientDistSqProvider(entity -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.cameraEntity != null) {
                return mc.cameraEntity.distanceToSqr(entity);
            }
            return mc.player != null ? mc.player.distanceToSqr(entity) : 0.0;
        });
    }

    private float emissiveBaseIntensity = 0.85f;
    private float emissivePartialTick = 0.0f;

    public MagmaWyvernRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new MagmaWyvernGeoModel());
        this.shadowRadius = 1.35f;
        this.addRenderLayer(new WyvernEmissiveLayer(this));
    }

    @Override
    public RenderType getRenderType(MagmaWyvernEntity animatable, ResourceLocation texture,
                                    @Nullable MultiBufferSource bufferSource, float partialTick) {
        return BASE_TEX.equals(texture) ? BASE_RENDER_TYPE : RenderType.entityCutoutNoCull(texture);
    }

    @Override
    public boolean shouldRender(MagmaWyvernEntity entity, Frustum camera, double camX, double camY, double camZ) {
        return super.shouldRender(entity, camera, camX, camY, camZ)
                || camera.isVisible(entity.getBoundingBoxForCulling());
    }

    @Override
    protected float getDeathMaxRotation(MagmaWyvernEntity animatable) {
        return 0.0f; // Procedural death collapse trong MagmaWyvernGeoModel xử lý tư thế ngã tự nhiên!
    }

    @Override
    public void preRender(PoseStack poseStack, MagmaWyvernEntity animatable, BakedGeoModel model,
                          @Nullable MultiBufferSource bufferSource, @Nullable VertexConsumer buffer,
                          boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        if (!isReRender) {
            float scale = MagmaWyvernEntity.RENDER_SCALE;
            poseStack.scale(scale, scale, scale);
        }
    }

    @Override
    public void render(MagmaWyvernEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        this.shadowRadius = entity.isFlying() ? 1.0f : 1.45f;
        super.render(entity, Mth.wrapDegrees(entityYaw), partialTick, poseStack, bufferSource, packedLight);
    }

    @Override
    public void renderFinal(PoseStack poseStack, MagmaWyvernEntity animatable, BakedGeoModel model,
                            MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                            int packedLight, int packedOverlay, int colour) {
        super.renderFinal(poseStack, animatable, model, bufferSource, buffer, partialTick, packedLight, packedOverlay, colour);
        var mouth = model.getBone("mouth_origin").orElse(null);
        if (mouth != null) {
            Vector3d wp = mouth.getWorldPosition();
            if (Double.isFinite(wp.x) && Double.isFinite(wp.y) && Double.isFinite(wp.z)) {
                animatable.updateClientMouthWorldPos(wp.x, wp.y, wp.z);
            }
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, MagmaWyvernEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        int effectiveColour = colour;
        if (isReRender && GLOW_RENDER_TYPE.equals(renderType) && animatable.isBreathing() && animatable.isAlive()) {
            effectiveColour = computeBreathSpineGlowColor(animatable, bone.getName(),
                    this.emissiveBaseIntensity, this.emissivePartialTick);
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, effectiveColour);
    }

    /**
     * Hiệu ứng sáng đuổi dọc hàng gai cổ (`neck_1` -> `neck_2` -> `neck_3` -> `head`/`jaw`)
     * trên chính `_glowmask.png` sẵn có trong Pha 1 Tụ Hỏa & duy trì rực trong Pha 2 Phun Lửa.
     */
    private static int computeBreathSpineGlowColor(MagmaWyvernEntity wyvern, String boneName,
                                                   float baseIntensity, float partialTick) {
        int phase = wyvern.getBreathPhase();
        float exactTime = Math.max(0.0f, wyvern.getBreathTicks() + partialTick);
        float surge = 0.0f;

        boolean isNeck1 = "neck_1".equals(boneName);
        boolean isNeck2 = "neck_2".equals(boneName);
        boolean isNeck3 = "neck_3".equals(boneName);
        boolean isMouthHead = "head".equals(boneName) || "jaw".equals(boneName);

        if (isNeck1 || isNeck2 || isNeck3 || isMouthHead) {
            if (phase == MagmaWyvernEntity.BREATH_CHARGE) {
                float p = WyvernAnimMath.progress(exactTime, MagmaWyvernEntity.BREATH_CHARGE_TICKS);
                if (isNeck1) {
                    surge = WyvernAnimMath.smoothstep(Mth.clamp(p / 0.45f, 0.0f, 1.0f));
                } else if (isNeck2) {
                    surge = WyvernAnimMath.smoothstep(Mth.clamp((p - 0.25f) / 0.45f, 0.0f, 1.0f));
                } else if (isNeck3) {
                    surge = WyvernAnimMath.smoothstep(Mth.clamp((p - 0.50f) / 0.45f, 0.0f, 1.0f));
                } else {
                    surge = WyvernAnimMath.smoothstep(Mth.clamp((p - 0.65f) / 0.35f, 0.0f, 1.0f));
                }
            } else if (phase == MagmaWyvernEntity.BREATH_FIRING) {
                surge = 0.90f + 0.10f * Mth.sin(exactTime * 1.9f);
            } else if (phase == MagmaWyvernEntity.BREATH_RECOVER) {
                surge = 1.0f - WyvernAnimMath.easeInOutCubic(WyvernAnimMath.progress(exactTime, 7.5f));
            }
        }

        float intensity = Mth.clamp(Mth.lerp(surge, baseIntensity, 1.0f), 0.25f, 1.0f);
        int alpha = Mth.clamp(Math.round(intensity * 255.0f), 64, 255);
        return (alpha << 24) | 0x00FFFFFF;
    }

    private static final class WyvernEmissiveLayer extends AutoGlowingGeoLayer<MagmaWyvernEntity> {
        private final MagmaWyvernRenderer owner;

        WyvernEmissiveLayer(MagmaWyvernRenderer renderer) {
            super(renderer);
            this.owner = renderer;
        }

        @Override
        public void render(PoseStack poseStack, MagmaWyvernEntity animatable, BakedGeoModel bakedModel,
                           @Nullable RenderType renderType, MultiBufferSource bufferSource, @Nullable VertexConsumer buffer,
                           float partialTick, int packedLight, int packedOverlay) {
            float dtSec = animatable.getClientLastDtSec();
            float timeSec = (animatable.tickCount + partialTick) * 0.05f;
            float mouthCharge = animatable.stepClientMouthGlow(dtSec);
            float pulse = 0.84f + 0.10f * Mth.sin(timeSec * 2.6f);

            // Trong pha tụ hỏa, giữ thân hơi dịu (0.72) để sóng rực từ neck_1 -> neck_2 -> neck_3 nổi bật rõ rệt
            float intensity = animatable.getBreathPhase() == MagmaWyvernEntity.BREATH_CHARGE
                    ? 0.72f
                    : Mth.clamp(Mth.lerp(mouthCharge, pulse, 1.0f), 0.25f, 1.0f);
            if (animatable.isDeadOrDying()) {
                intensity *= 0.35f;
            }
            this.owner.emissiveBaseIntensity = intensity;
            this.owner.emissivePartialTick = partialTick;

            int alpha = Mth.clamp(Math.round(intensity * 255.0f), 64, 255);
            int packedColor = (alpha << 24) | 0x00FFFFFF;

            getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable, GLOW_RENDER_TYPE,
                    bufferSource.getBuffer(GLOW_RENDER_TYPE), partialTick, LightTexture.FULL_BRIGHT, packedOverlay, packedColor);
        }
    }
}
