package com.chroniclekeeps.client.wyvern;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.wyvern.MagmaWyvernEntity;
import com.chroniclekeeps.entity.wyvern.WyvernAnimMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

/**
 * GeckoLib 4.8.3 GeoModel + Bộ Nội Suy Chuyển Động Sub-Tick 60–144 FPS (Zero-Allocation) cho Magma Wyvern:
 *
 * Quy ước dấu xoay `GeoBone.setRot*` đã kiểm chứng toán học trên GeckoLib 4.8.3 (entity hướng -Z, trái +X, lên +Y):
 * - Thân / Cổ / Đầu (`setRotX`): `+deg` = ngẩng mũi/ngực LÊN TRỜI; `-deg` = cúi XUỐNG ĐẤT.
 * - Hàm dưới (`jaw.setRotX`): `-deg` = HÁ MIỆNG XUỐNG DƯỚI (`0°` = ngậm, `-52°` = há rộng phun lửa).
 * - Đuôi 6 đốt (`tail_1..6.setRotX`): `-deg` = nâng đuôi LÊN; `+deg` = rủ đuôi XUỐNG.
 * - Chân sau (`thigh/shin.setRotX`): `+deg` = vung chân RA TRƯỚC (`-Z`); `-deg` = co/đạp chân RA SAU (`+Z`).
 * - Cánh trái (`s = +1`) / Cánh phải (`s = -1`):
 *   * `setRotY(s * +fold)` = gập cánh RA SAU (`+Z`); `setRotY(s * -spread)` = mở cánh RA TRƯỚC (`-Z`).
 *   * `setRotZ(s * -lift)` = nâng khung xương cánh LÊN TRỜI (`+Y`); `setRotZ(s * +down)` = đập/rủ cánh XUỐNG ĐẤT (`-Y`).
 */
public class MagmaWyvernGeoModel extends GeoModel<MagmaWyvernEntity> {
    private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/magma_wyvern.geo.json");
    private static final ResourceLocation ANIMATION = ChronicleKeepsMod.id("animations/entity/magma_wyvern.animation.json");
    private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/magma_wyvern.png");

    private static final String[] TAIL_NAMES = {"tail_1", "tail_2", "tail_3", "tail_4", "tail_5", "tail_6"};
    private static final String[] L_FINGERS = {"left_wing_finger_1", "left_wing_finger_2", "left_wing_finger_3"};
    private static final String[] R_FINGERS = {"right_wing_finger_1", "right_wing_finger_2", "right_wing_finger_3"};

    // Trục bản lề chính xác dọc theo đường nối màng cánh trong hệ trục GL GeckoLib (cánh trái s = +1):
    // Xoay khớp khuỷu / cổ tay / ngón 1 đúng quanh trục đường ghép giúp khe hở toán học = 0.000 ở mọi góc đập cánh!
    private static final float ELBOW_HINGE_X =  0.3391f;
    private static final float ELBOW_HINGE_Y = -0.8624f;
    private static final float ELBOW_HINGE_Z =  0.3758f;

    private static final float WRIST_HINGE_X =  0.1707f;
    private static final float WRIST_HINGE_Y = -0.9029f;
    private static final float WRIST_HINGE_Z =  0.3946f;

    private static final float F2_HINGE_X    = -0.5324f;
    private static final float F2_HINGE_Y    = -0.7743f;
    private static final float F2_HINGE_Z    =  0.3421f;

    @Override
    public ResourceLocation getModelResource(MagmaWyvernEntity animatable, GeoRenderer<MagmaWyvernEntity> renderer) {
        return MODEL;
    }

    @Override
    @Deprecated
    public ResourceLocation getModelResource(MagmaWyvernEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(MagmaWyvernEntity animatable, GeoRenderer<MagmaWyvernEntity> renderer) {
        return TEXTURE;
    }

    @Override
    @Deprecated
    public ResourceLocation getTextureResource(MagmaWyvernEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(MagmaWyvernEntity animatable) {
        return ANIMATION;
    }

    private static void setDeg(GeoBone b, float rxDeg, float ryDeg, float rzDeg) {
        if (b != null) {
            b.setRotX(rxDeg * Mth.DEG_TO_RAD);
            b.setRotY(ryDeg * Mth.DEG_TO_RAD);
            b.setRotZ(rzDeg * Mth.DEG_TO_RAD);
        }
    }

    private static void addDeg(GeoBone b, float rxDeg, float ryDeg, float rzDeg) {
        if (b != null) {
            b.setRotX(b.getRotX() + rxDeg * Mth.DEG_TO_RAD);
            b.setRotY(b.getRotY() + ryDeg * Mth.DEG_TO_RAD);
            b.setRotZ(b.getRotZ() + rzDeg * Mth.DEG_TO_RAD);
        }
    }

    /**
     * Xoay xương quanh đúng trục bản lề {@code (ux, uy, uz)} (zero-allocation Rodrigues -> ZYX Euler GeckoLib).
     * Đối xứng gương hoàn hảo giữa cánh trái ({@code s = +1}) và cánh phải ({@code s = -1}) bằng cách truyền
     * {@code (s * ux, uy, uz, s * angleDeg)}.
     */
    private static void setHingeDeg(GeoBone b, float ux, float uy, float uz, float angleDeg) {
        if (b == null) {
            return;
        }
        if (Math.abs(angleDeg) < 1.0E-4f) {
            b.setRotX(0.0f);
            b.setRotY(0.0f);
            b.setRotZ(0.0f);
            return;
        }
        float rad = angleDeg * Mth.DEG_TO_RAD;
        float c = Mth.cos(rad);
        float sn = Mth.sin(rad);
        float omc = 1.0f - c;

        float r00 = c + ux * ux * omc;
        float r10 = uy * ux * omc + uz * sn;
        float r20 = uz * ux * omc - uy * sn;
        float r21 = uz * uy * omc + ux * sn;
        float r22 = c + uz * uz * omc;

        float sy = Mth.clamp(-r20, -1.0f, 1.0f);
        float ry = (float) Math.asin(sy);
        float rx;
        float rz;
        if (Math.abs(Math.abs(sy) - 1.0f) > 1.0E-5f) {
            rz = (float) Mth.atan2(r10, r00);
            rx = (float) Mth.atan2(r21, r22);
        } else {
            float r01 = ux * uy * omc - uz * sn;
            float r11 = c + uy * uy * omc;
            rz = (float) Mth.atan2(-r01, r11);
            rx = 0.0f;
        }
        b.setRotX(rx);
        b.setRotY(ry);
        b.setRotZ(rz);
    }

    @Override
    public void setCustomAnimations(MagmaWyvernEntity wyvern, long instanceId,
                                    AnimationState<MagmaWyvernEntity> state) {
        super.setCustomAnimations(wyvern, instanceId, state);

        float partialTick = state.getPartialTick();
        float ageTicks = wyvern.tickCount + partialTick;
        float ageSec = ageTicks * 0.05f;
        float dtSec = wyvern.consumeClientDtSec(partialTick);

        GeoBone mouthOrigin = getAnimationProcessor().getBone("mouth_origin");
        if (mouthOrigin != null) {
            mouthOrigin.setTrackingMatrices(true);
        }

        // --- 1. TRỌNG SỐ HÒA TRỘN TRẠNG THÁI MƯỢT 60+ FPS (EXP-DAMP) ---
        boolean isFlying = wyvern.isFlying();
        boolean isGliding = wyvern.getFlightMode() == MagmaWyvernEntity.FLIGHT_GLIDE;
        float flyW = wyvern.stepClientFlyBlend(isFlying, dtSec);
        float glideW = wyvern.stepClientGlideBlend(isFlying && isGliding, dtSec);
        float flapW = flyW * (1.0f - glideW);
        float groundW = 1.0f - flyW;

        float rawWalkSpeed = wyvern.walkAnimation.speed(partialTick);
        float walkTarget = groundW * Mth.clamp(rawWalkSpeed * 2.2f, 0.0f, 1.0f);
        float walkW = wyvern.stepClientWalkBlend(walkTarget, dtSec);
        float idleW = Mth.clamp(groundW * (1.0f - walkW * 0.85f), 0.0f, 1.0f);
        float walkPhase = wyvern.walkAnimation.position(partialTick) * 0.72f;
        float deathW = WyvernAnimMath.smoothstep(wyvern.stepClientDeathBlend(dtSec));
        float aliveW = 1.0f - deathW;

        float yawDelta = Mth.wrapDegrees(wyvern.yBodyRot - wyvern.yBodyRotO);
        float targetBank = (isFlying && aliveW > 0.5f) ? Mth.clamp(yawDelta * 4.5f, -26.0f, 26.0f) : 0.0f;
        float bankDeg = wyvern.stepClientBankDeg(targetBank, dtSec);

        // --- 2. NHỊP THỞ & SÓNG VỖ CÁNH CÓ ĐỘ TRỄ 2–3 TICKS ---
        float breath = Mth.sin(ageSec * 2.35f);
        float flapOmega = 6.6f; // ~1.05 nhịp vỗ cánh uy lực mỗi giây
        // `flapArm` dẫn động: âm = nâng lên trời, dương = đập mạnh xuống tạo lực nâng!
        float flapArm = Mth.sin(ageSec * flapOmega);
        float flapArmCos = Mth.cos(ageSec * flapOmega);
        // Cẳng cánh trễ 2.5 ticks (0.125s), cổ tay & 4 ngón cánh vẩy trễ 3 ticks (0.15s..0.22s)!
        float flapFore = Mth.sin((ageSec - 0.125f) * flapOmega);
        float flapHand = Mth.sin((ageSec - 0.16f) * flapOmega);

        // --- 3. ĐÁNH GIÁ ĐÒN TẤN CÔNG CƠ BẢN (BITE / EMBER SPIT) ---
        float actionProg = wyvern.sampleClientActionProgress(partialTick);
        int actionType = wyvern.getActionType();
        float biteWind = 0.0f, biteSnap = 0.0f, biteJawOpen = 0.0f;
        float spitRaise = 0.0f, spitRecoil = 0.0f, spitJawOpen = 0.0f;

        if (actionProg >= 0.0f && aliveW > 0.5f) {
            if (actionType == MagmaWyvernEntity.ACTION_BITE) {
                if (actionProg < 0.38f) {
                    float u = WyvernAnimMath.easeInOutCubic(actionProg / 0.38f);
                    biteWind = u;
                    biteJawOpen = u * 44.0f;
                } else if (actionProg < 0.56f) {
                    float u = WyvernAnimMath.easeOutQuart((actionProg - 0.38f) / 0.18f);
                    biteWind = 1.0f - u;
                    biteSnap = u;
                    biteJawOpen = Mth.lerp(u, 44.0f, 3.0f);
                } else {
                    float u = WyvernAnimMath.easeInOutCubic((actionProg - 0.56f) / 0.44f);
                    biteSnap = 1.0f - u;
                    biteJawOpen = Mth.lerp(u, 3.0f, 0.0f);
                }
            } else if (actionType == MagmaWyvernEntity.ACTION_EMBER_SPIT) {
                if (actionProg < 0.52f) {
                    float u = WyvernAnimMath.easeInOutCubic(actionProg / 0.52f);
                    spitRaise = u;
                    spitJawOpen = u * 52.0f;
                } else if (actionProg < 0.68f) {
                    float u = WyvernAnimMath.easeOutQuart((actionProg - 0.52f) / 0.16f);
                    spitRaise = 1.0f - u * 0.45f;
                    spitRecoil = u;
                    spitJawOpen = Mth.lerp(u, 52.0f, 30.0f);
                } else {
                    float u = WyvernAnimMath.easeInOutCubic((actionProg - 0.68f) / 0.32f);
                    spitRaise = 0.55f * (1.0f - u);
                    spitRecoil = 1.0f - u;
                    spitJawOpen = Mth.lerp(u, 30.0f, 0.0f);
                }
            }
        }

        // --- 3B. ANIMATION KHẠC LỬA 60+ FPS (`CHARGE 16t -> FIRING 40t -> RECOVER 14t`) ---
        int breathPhase = wyvern.getBreathPhase();
        float exactBreathTime = Math.max(0.0f, wyvern.getBreathTicks() + partialTick);
        float breathChargeW = 0.0f;
        float breathFireW = 0.0f;
        float breathAimW = 0.0f;
        float breathJawOpen = 0.0f;
        float breathWingFlare = 0.0f;
        float breathStanceW = 0.0f;
        float breathRecoil = 0.0f;

        float rawBreathYaw = 0.0f;
        float rawBreathPitchUp = 0.0f;
        if (breathPhase != MagmaWyvernEntity.BREATH_NONE && aliveW > 0.5f) {
            Vec3 muzzle = wyvern.getBreathMuzzlePos();
            Vec3 impact = wyvern.getBreathTargetPos();
            Vec3 bDiff = impact.subtract(muzzle);
            if (bDiff.lengthSqr() > 0.04) {
                float worldYaw = Mth.wrapDegrees((float) (Mth.atan2(bDiff.z, bDiff.x) * Mth.RAD_TO_DEG) - 90.0f);
                float bodyYaw = Mth.rotLerp(partialTick, wyvern.yBodyRotO, wyvern.yBodyRot);
                // Dấu đảo theo quy ước EntityModelData của GeckoLib (`-netHeadYaw`)
                rawBreathYaw = -Mth.clamp(Mth.wrapDegrees(worldYaw - bodyYaw), -48.0f, 48.0f);
                double horiz = Math.sqrt(bDiff.x * bDiff.x + bDiff.z * bDiff.z);
                float worldPitchUp = (float) (Mth.atan2(bDiff.y, Math.max(1e-4, horiz)) * Mth.RAD_TO_DEG);
                rawBreathPitchUp = Mth.clamp(worldPitchUp, -64.0f, 36.0f);
            }

            if (breathPhase == MagmaWyvernEntity.BREATH_CHARGE) {
                // Pha 1 — Tụ Hỏa (14 ticks): ưỡn ngực, uốn ngược 3 đốt cổ chữ S (easeInOutCubic), mở jaw 0° -> 48°, bung cánh nhẹ
                float clampedT = Math.min(exactBreathTime, (float) MagmaWyvernEntity.BREATH_CHARGE_TICKS);
                float u = WyvernAnimMath.easeInOutCubic(
                        WyvernAnimMath.progress(clampedT, MagmaWyvernEntity.BREATH_CHARGE_TICKS));
                breathChargeW = u;
                breathAimW = 0.45f * u;
                breathJawOpen = 48.0f * u;
                breathWingFlare = 14.0f * u;
                breathStanceW = u;
            } else if (breathPhase == MagmaWyvernEntity.BREATH_FIRING) {
                // Pha 2 — Phun Lửa (20 ticks): phóng cổ theo breathDir, giữ jaw 48° ± 2.5° rung theo sin(exactTime * 1.8F)
                float clampedT = Math.min(exactBreathTime, (float) MagmaWyvernEntity.BREATH_FIRING_TICKS);
                float lunge = WyvernAnimMath.easeOutQuart(WyvernAnimMath.progress(clampedT, 3.0f));
                breathChargeW = 1.0f - lunge;
                breathFireW = lunge;
                breathAimW = Mth.lerp(lunge, 0.45f, 1.0f);
                breathJawOpen = 48.0f + 2.5f * Mth.sin(clampedT * 1.8f);
                breathWingFlare = 12.0f + 2.0f * Mth.sin(clampedT * 1.4f);
                breathStanceW = 1.0f;
                breathRecoil = lunge * Mth.sin(clampedT * 2.2f);
            } else if (breathPhase == MagmaWyvernEntity.BREATH_RECOVER) {
                // Pha 3 — Hồi Khí (10 ticks): khép jaw về 0°, nội suy cổ & cánh về Idle/Fly mượt trong 7.5 ticks
                float clampedT = Math.min(exactBreathTime, (float) MagmaWyvernEntity.BREATH_RECOVER_TICKS);
                float rec = 1.0f - WyvernAnimMath.easeInOutCubic(WyvernAnimMath.progress(clampedT, 7.5f));
                breathFireW = rec;
                breathAimW = rec;
                breathJawOpen = 48.0f * rec;
                breathWingFlare = 12.0f * rec;
                breathStanceW = rec;
            }
        }
        wyvern.stepClientBreathAim(rawBreathYaw, rawBreathPitchUp, dtSec);
        float aimBreathYaw = wyvern.getClientBreathAimYawDeg();
        float aimBreathPitchUp = wyvern.getClientBreathAimPitchDeg();

        // =====================================================================
        // 4. THÂN ƯỠN NGỰC 38° (`pelvis -> torso_mid -> chest`) — KHÔNG BAO GIỜ GỤC ĐẦU!
        // =====================================================================
        GeoBone pelvis = getAnimationProcessor().getBone("pelvis");
        GeoBone torsoMid = getAnimationProcessor().getBone("torso_mid");
        GeoBone chest = getAnimationProcessor().getBone("chest");

        // Khi `flapFore > 0` (đập cánh mạnh xuống), thân được nâng bổng lên nhẹ (`+2.2u`)!
        float pelvisY = 0.30f * breath * idleW
                + Math.abs(Mth.cos(walkPhase)) * 1.05f * walkW
                + (5.0f + 2.2f * flapFore * (1.0f - glideW)) * flyW
                - 1.2f * breathStanceW * groundW
                - 13.5f * deathW;
        float pelvisZ = (biteWind * 2.2f - biteSnap * 4.8f + breathChargeW * 2.0f - breathFireW * 1.6f) * groundW;

        // Bind pose ĐÃ ưỡn ngực 38° sẵn:
        // - Idle giữ nguyên dáng uy nghi + phập phồng nhẹ (`+1.5° * breath`)
        // - Walk giữ dáng nghiêng cao (`-4°` thăng bằng nhẹ, tuyệt đối không cúi gục!)
        // - Fly duỗi ngang khí động học (`-22°` trên pelvis)
        float pelvisRotX = ((+1.5f * breath) * idleW
                + (-4.0f) * walkW
                + (-22.0f * (1.0f - glideW) - 26.0f * glideW) * flyW
                + (+5.0f * biteWind - 7.0f * biteSnap + 6.0f * spitRaise)
                + (+4.0f * breathChargeW - 3.5f * breathFireW) * groundW) * aliveW
                - 12.0f * deathW;
        float pelvisRotY = (Mth.cos(walkPhase) * 4.2f * walkW) * aliveW;
        float pelvisRotZ = (Mth.sin(walkPhase) * 3.2f * walkW - bankDeg * flyW) * aliveW + 72.0f * deathW;

        if (pelvis != null) {
            pelvis.setPosY(pelvisY);
            pelvis.setPosZ(pelvisZ);
            setDeg(pelvis, pelvisRotX, pelvisRotY, pelvisRotZ);
        }

        setDeg(torsoMid,
                ((+1.8f * breath) * idleW + (+1.0f) * walkW + (-6.0f) * flyW
                        + (+4.0f * biteWind - 5.0f * biteSnap + 4.0f * spitRaise)
                        + (+5.5f * breathChargeW - 3.0f * breathFireW + 0.9f * breathRecoil)) * aliveW,
                (-Mth.cos(walkPhase) * 3.0f * walkW) * aliveW,
                0.0f);
        setDeg(chest,
                ((+2.8f * breath) * idleW + (+2.0f) * walkW + (-4.0f - 2.5f * flapArm * (1.0f - glideW)) * flyW
                        + (+5.0f * biteWind - 6.0f * biteSnap + 6.0f * spitRaise)
                        + (+8.5f * breathChargeW - 4.0f * breathFireW + 1.2f * breathRecoil)) * aliveW,
                (-Mth.cos(walkPhase) * 2.8f * walkW) * aliveW,
                0.0f);

        // =====================================================================
        // 5. CỔ 3 ĐỐT CHỮ S (`neck_1 -> neck_2 -> neck_3`), ĐẦU & HÀM (`jaw`)
        // =====================================================================
        GeoBone n1 = getAnimationProcessor().getBone("neck_1");
        GeoBone n2 = getAnimationProcessor().getBone("neck_2");
        GeoBone n3 = getAnimationProcessor().getBone("neck_3");
        GeoBone head = getAnimationProcessor().getBone("head");
        GeoBone jaw = getAnimationProcessor().getBone("jaw");

        float nw1 = Mth.sin(ageSec * 2.35f - 0.38f);
        float nw2 = Mth.sin(ageSec * 2.35f - 0.80f);
        float nw3 = Mth.sin(ageSec * 2.35f - 1.22f);
        float idleSway = Mth.sin(ageSec * 1.05f);

        // Bù góc duỗi thân lúc bay để cổ/đầu phóng thẳng chính xác theo `breathDir` cả trên đất lẫn trên không
        float breathPitchDelta = aimBreathPitchUp - (-6.0f * flyW);

        // Cổ 3 đốt uốn sóng nối tiếp mềm mại quanh dáng chữ S cao hơn vai!
        // Pha 1 (CHARGE): uốn ngược chữ S mạnh lấy đà (+24° / +14° / -16°);
        // Pha 2 (FIRING): phóng thẳng cổ hướng theo `breathDir` kèm rung áp suất lửa nhẹ.
        setDeg(n1,
                ((+2.6f * nw1) * idleW + (+2.0f + 2.0f * Mth.sin(walkPhase * 2.0f)) * walkW
                        + (-8.0f + 2.5f * flapFore * (1.0f - glideW)) * flyW
                        + (+16.0f * biteWind - 20.0f * biteSnap + 10.0f * spitRaise - 8.0f * spitRecoil)
                        + (+24.0f * breathChargeW - 10.0f * breathFireW + 1.1f * breathRecoil)) * aliveW - 14.0f * deathW,
                (3.2f * idleSway * idleW * (1.0f - breathAimW)) * aliveW,
                0.0f);
        setDeg(n2,
                ((+2.4f * nw2) * idleW + (+1.0f) * walkW
                        + (-4.0f - 2.0f * flapFore * (1.0f - glideW)) * flyW
                        + (+12.0f * biteWind - 14.0f * biteSnap + 6.0f * spitRaise - 6.0f * spitRecoil)
                        + (+14.0f * breathChargeW - 4.0f * breathFireW - 0.8f * breathRecoil)) * aliveW - 10.0f * deathW,
                (3.0f * Mth.sin(ageSec * 1.05f - 0.45f) * idleW * (1.0f - breathAimW)) * aliveW,
                0.0f);
        setDeg(n3,
                ((-2.2f * nw3) * idleW + (-1.0f) * walkW
                        + (+14.0f - 1.5f * flapHand * (1.0f - glideW)) * flyW
                        + (+4.0f * biteWind - 8.0f * biteSnap - 4.0f * spitRaise - 4.0f * spitRecoil)
                        + (-16.0f * breathChargeW + 6.0f * breathFireW + 0.9f * breathRecoil)) * aliveW,
                (2.6f * Mth.sin(ageSec * 1.05f - 0.90f) * idleW * (1.0f - breathAimW)) * aliveW,
                0.0f);

        // Đầu giữ thăng bằng cao, ánh nhìn dữ tợn về phía trước (+deg khi bay để bù góc duỗi ngang thân!)
        float baseHeadX = ((-1.8f * nw3) * idleW + (+1.0f) * walkW + (+22.0f) * flyW
                + (-12.0f * biteWind + 12.0f * biteSnap - 6.0f * spitRaise + 10.0f * spitRecoil)
                + (-12.0f * breathChargeW + 8.0f * breathFireW - 1.0f * breathRecoil)) * aliveW + 8.0f * deathW;
        setDeg(head, baseHeadX, 0.0f, 0.0f);

        // HÀM DƯỚI: `-deg` = HÁ MIỆNG XUỐNG DƯỚI (0° -> 48° khi tụ hỏa, 48° ± 2.5° khi phun, 48° -> 0° khi hồi khí)
        float idleJawOpen = (5.5f + 3.0f * Mth.sin(ageSec * 2.35f - 1.35f)) * idleW + 7.0f * walkW + 9.0f * flyW;
        float normalJaw = idleJawOpen + biteJawOpen + spitJawOpen;
        float breathJawBlend = Mth.clamp(breathStanceW, 0.0f, 1.0f);
        float blendedJaw = Mth.lerp(breathJawBlend, normalJaw, breathJawOpen);
        float finalJawOpen = Mth.clamp(blendedJaw * aliveW + 18.0f * deathW, 0.0f, 62.0f);
        setDeg(jaw, -finalJawOpen, 0.0f, 0.0f);

        // Head-tracking mượt: ưu tiên hướng `breathDir` chính xác trong lúc Khạc Lửa, ngược lại dùng EntityModelData
        EntityModelData modelData = state.getData(DataTickets.ENTITY_MODEL_DATA);
        float lookWeight = aliveW * (1.0f - Mth.clamp(biteWind + biteSnap + breathAimW, 0.0f, 1.0f));
        float targetYaw = (modelData != null && lookWeight > 0.05f)
                ? Mth.clamp(Mth.wrapDegrees(modelData.netHeadYaw()), -40.0f, 40.0f) : 0.0f;
        float targetPitch = (modelData != null && lookWeight > 0.05f)
                ? Mth.clamp(Mth.wrapDegrees(modelData.headPitch()), -14.0f, 24.0f) : 0.0f;
        wyvern.stepClientHeadLook(targetYaw, targetPitch, dtSec);

        float ly = wyvern.getClientHeadYawDeg() * lookWeight + aimBreathYaw * breathAimW * aliveW;
        float lp = wyvern.getClientHeadPitchDeg() * lookWeight + breathPitchDelta * breathAimW * aliveW;
        addDeg(n1, lp * 0.16f, ly * 0.18f, 0.0f);
        addDeg(n2, lp * 0.22f, ly * 0.24f, 0.0f);
        addDeg(n3, lp * 0.26f, ly * 0.26f, 0.0f);
        addDeg(head, lp * 0.36f, ly * 0.32f, 0.0f);

        // =====================================================================
        // 6. 2 CHÂN SAU WYVERN (BÁM PHẲNG Y=0, GHÌ TRỤ KHI KHẠC LỬA, CO RA SAU KHI BAY)
        // =====================================================================
        float legBrace = breathStanceW * groundW;
        animateHindLeg("left",  walkPhase,          idleW, walkW, flyW, breath, legBrace, deathW, aliveW, +1.0f);
        animateHindLeg("right", walkPhase + Mth.PI, idleW, walkW, flyW, breath, legBrace, deathW, aliveW, -1.0f);

        // =====================================================================
        // 7. ĐÔI CÁNH VÒM CHỮ M (KHUNG XƯƠNG MÉP TRÊN, MÀNG LỬA RỦ XUỐNG DƯỚI!)
        // =====================================================================
        float wingFlare = (biteWind * 12.0f + spitRaise * 16.0f + breathWingFlare) * groundW
                + (breathWingFlare * 0.35f) * flyW;
        animateWing("left",  L_FINGERS, +1.0f, idleW, walkW, flyW, flapW, glideW, breath, walkPhase,
                flapArm, flapArmCos, flapFore, flapHand, ageSec, flapOmega, wingFlare, deathW, aliveW);
        animateWing("right", R_FINGERS, -1.0f, idleW, walkW, flyW, flapW, glideW, breath, walkPhase,
                flapArm, flapArmCos, flapFore, flapHand, ageSec, flapOmega, wingFlare, deathW, aliveW);

        // =====================================================================
        // 8. ĐUÔI 6 ĐỐT UỐN SÓNG NỐI TIẾP (`tail_1..tail_6`)
        // =====================================================================
        for (int i = 0; i < TAIL_NAMES.length; i++) {
            GeoBone tb = getAnimationProcessor().getBone(TAIL_NAMES[i]);
            if (tb == null) continue;
            float amp = 1.0f + i * 0.22f;
            float delay = i * 0.54f;

            // Bind pose ĐÃ rủ cong đẹp gần mặt đất & vểnh nhẹ ở tail_6 -> chỉ dao động sóng mềm quanh 0°!
            float idlePitch = 2.8f * amp * Mth.sin(ageSec * 2.35f - delay);
            float idleYaw = 6.5f * amp * Mth.sin(ageSec * 1.85f - delay);

            // Walk: nâng nhẹ đuôi (-deg) tránh quệt đất & vẫy đối trọng ngược nhịp bước hông!
            float walkPitch = (-2.2f) + 2.2f * Mth.sin(walkPhase * 2.0f - delay);
            float walkYaw = -9.5f * amp * Mth.sin(walkPhase - i * 0.42f);

            // Fly: duỗi bớt độ rủ (-deg) để lướt khí động học + uốn bánh lái theo bankDeg!
            float flyLift = (i < 3) ? -5.0f : +2.5f;
            float flyPitch = flyLift + (4.0f * amp * Mth.sin((ageSec - i * 0.07f) * flapOmega)) * (1.0f - glideW)
                    + (1.5f * Mth.sin(ageSec * 2.5f - delay)) * glideW;
            float flyYaw = 4.0f * amp * Mth.sin(ageSec * 2.1f - delay) - bankDeg * (0.16f + i * 0.06f);

            float rx = (idlePitch * idleW + walkPitch * walkW + flyPitch * flyW) * aliveW - (3.0f * deathW);
            float ry = (idleYaw * idleW + walkYaw * walkW + flyYaw * flyW) * aliveW + (6.0f * deathW);
            setDeg(tb, rx, ry, 0.0f);
        }
    }

    private void animateHindLeg(String side, float phase,
                                float idleW, float walkW, float flyW, float breath, float legBrace,
                                float deathW, float aliveW, float sign) {
        GeoBone thigh = getAnimationProcessor().getBone(side + "_thigh");
        GeoBone shin = getAnimationProcessor().getBone(side + "_shin");
        GeoBone foot = getAnimationProcessor().getBone(side + "_foot");

        float sinP = Mth.sin(phase);
        float lift = Math.max(0.0f, Mth.cos(phase));

        // Idle: bám phẳng Y=0, bù nhịp thở rất nhẹ
        float iThigh = +2.2f * breath;
        float iShin = -4.4f * breath;
        float iFoot = +2.2f * breath;

        // Walk: bước sải Wyvern 2 chân chắc nịch (`+rotX` vung tới trước, `-rotX` đạp về sau!)
        float wThigh = +24.0f * sinP + 9.0f * lift;
        float wShin = -32.0f * lift - 6.0f * Math.max(0.0f, -sinP);
        float wFoot = -wThigh * 0.62f - wShin * 0.48f;

        // Fly / Glide: co gọn 2 chân RA SAU dưới bụng (`-deg`!)
        float fThigh = -48.0f;
        float fShin = -24.0f;
        float fFoot = -36.0f;

        float rxThigh = (iThigh * idleW + wThigh * walkW + fThigh * flyW + 6.5f * legBrace) * aliveW - 22.0f * deathW;
        float rxShin = (iShin * idleW + wShin * walkW + fShin * flyW - 13.0f * legBrace) * aliveW - 28.0f * deathW;
        float rxFoot = (iFoot * idleW + wFoot * walkW + fFoot * flyW + 6.5f * legBrace) * aliveW - 14.0f * deathW;

        setDeg(thigh, rxThigh, sign * (-3.0f * idleW - 5.0f * legBrace), sign * (+2.5f * idleW + 5.0f * flyW + 4.5f * legBrace));
        setDeg(shin, rxShin, 0.0f, 0.0f);
        setDeg(foot, rxFoot, sign * (+2.5f * idleW + 4.0f * legBrace), 0.0f);
    }

    private void animateWing(String side, String[] fingerNames, float s,
                             float idleW, float walkW, float flyW, float flapW, float glideW,
                             float breath, float walkPhase,
                             float flapArm, float flapArmCos, float flapFore, float flapHand,
                             float ageSec, float flapOmega, float wingFlare, float deathW, float aliveW) {
        GeoBone arm = getAnimationProcessor().getBone(side + "_wing_arm");
        GeoBone fore = getAnimationProcessor().getBone(side + "_wing_forearm");
        GeoBone hand = getAnimationProcessor().getBone(side + "_wing_hand");

        float walkBob = Mth.sin(walkPhase * 2.0f);
        float glideMicro = Mth.sin(ageSec * 3.0f) * 2.5f;

        // Bind pose ĐÃ có sải cánh vòm rộng +50% với 3 ngón mở thoáng (35.5° & 31.8°) và đầu cánh cao trên mặt đất!
        // Quy ước dấu chuẩn GeckoLib:
        //   rotY = s * (+fold) -> gập cánh ra sau (+Z)
        //   rotZ = s * (-lift) -> nâng lên trời (+Y), rotZ = s * (+down) -> đập/rủ xuống đất (-Y)

        // --- WING ARM (Khớp vai) ---
        // Idle: sải vòm uy nghi hai bên (ngả sau tổng ~25°, finger_1 vươn ngang cao, đầu cánh cách đất >0.6b), nhấp thở ±3.8°!
        float iArmX = +1.0f;
        float iArmY = s * (10.0f - wingFlare * 0.6f);
        float iArmZ = s * (3.0f + 3.8f * breath - wingFlare * 0.5f);

        // Walk: hơi khép nhẹ về sau (+20°) giữ khoảng hở rất rộng khỏi lồng ngực & đùi!
        float wArmX = +3.0f;
        float wArmY = s * (20.0f + 2.0f * walkBob);
        float wArmZ = s * (2.0f + 2.0f * walkBob);

        // Fly: dang rộng hết cỡ (-14° Y), duỗi phẳng đón gió (-32° X), đập lên-xuống dứt khoát (-54° -> +30° Z)!
        float flArmX = -32.0f - 8.0f * flapArm;
        float flArmY = s * (-14.0f + 10.0f * flapArmCos);
        float flArmZ = s * (-12.0f + 42.0f * flapArm);

        // Glide: sải rộng tối đa đầy uy lực (-34° X duỗi phẳng đón luồng khí, -18° Y mở rộng, -16° Z vồng nhẹ)
        float glArmX = -34.0f;
        float glArmY = s * -18.0f;
        float glArmZ = s * (-16.0f + glideMicro);

        setDeg(arm,
                (iArmX * idleW + wArmX * walkW + flArmX * flapW + glArmX * glideW) * aliveW - 10.0f * deathW,
                (iArmY * idleW + wArmY * walkW + flArmY * flapW + glArmY * glideW) * aliveW + s * 18.0f * deathW,
                (iArmZ * idleW + wArmZ * walkW + flArmZ * flapW + glArmZ * glideW) * aliveW + s * 22.0f * deathW);

        // --- WING FOREARM (Khớp khuỷu — xoay đúng quanh trục bản lề E -> E_trail: khe hở Khoang 3 & 4 = 0.000!) ---
        float iForeHinge  = -4.0f - 3.5f * breath + wingFlare * 0.40f;
        float wForeHinge  = -10.0f - 2.0f * walkBob;
        float flForeHinge = -22.0f * flapFore;
        float glForeHinge = +8.0f + glideMicro * 0.6f;
        float foreHingeDeg = (iForeHinge * idleW + wForeHinge * walkW + flForeHinge * flapW + glForeHinge * glideW) * aliveW
                - 14.0f * deathW;
        setHingeDeg(fore, s * ELBOW_HINGE_X, ELBOW_HINGE_Y, ELBOW_HINGE_Z, s * foreHingeDeg);

        // --- WING HAND (Khớp cổ tay — xoay đúng quanh trục bản lề W -> F3_tip: khe hở Khoang 2 & 3 = 0.000!) ---
        float iHandHinge  = -2.5f - 2.0f * breath + wingFlare * 0.25f;
        float wHandHinge  = -5.0f - 1.5f * walkBob;
        float flHandHinge = -18.0f * flapHand;
        float glHandHinge = +5.0f + glideMicro * 0.4f;
        float handHingeDeg = (iHandHinge * idleW + wHandHinge * walkW + flHandHinge * flapW + glHandHinge * glideW) * aliveW
                - 10.0f * deathW;
        setHingeDeg(hand, s * WRIST_HINGE_X, WRIST_HINGE_Y, WRIST_HINGE_Z, s * handHingeDeg);

        // --- 3 NGÓN XƯƠNG CÁNH: Ngón 1 vẩy thêm nhẹ quanh trục W -> F2_tip (khe hở Khoang 1 & 2 = 0.000!),
        //     Ngón 2 & Ngón 3 khóa khít cùng cổ tay để 4 khoang màng luôn là một khối liền mạch tuyệt đối! ---
        GeoBone f1Bone = getAnimationProcessor().getBone(fingerNames[0]);
        GeoBone f2Bone = getAnimationProcessor().getBone(fingerNames[1]);
        GeoBone f3Bone = getAnimationProcessor().getBone(fingerNames[2]);
        float tipLag = Mth.sin((ageSec - 0.165f) * flapOmega);
        float iF1Hinge  = -1.5f - 1.0f * breath;
        float wF1Hinge  = -2.0f;
        float flF1Hinge = -9.0f * tipLag;
        float glF1Hinge = +3.0f + glideMicro * 0.25f;
        float f1HingeDeg = (iF1Hinge * idleW + wF1Hinge * walkW + flF1Hinge * flapW + glF1Hinge * glideW) * aliveW
                - 6.0f * deathW;
        setHingeDeg(f1Bone, s * F2_HINGE_X, F2_HINGE_Y, F2_HINGE_Z, s * f1HingeDeg);
        setDeg(f2Bone, 0.0f, 0.0f, 0.0f);
        setDeg(f3Bone, 0.0f, 0.0f, 0.0f);
    }
}
