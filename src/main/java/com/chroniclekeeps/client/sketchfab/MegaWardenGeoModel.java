package com.chroniclekeeps.client.sketchfab;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.sketchfab.AbstractSketchfabMob;
import com.chroniclekeeps.entity.sketchfab.MegaWardenEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoRenderer;

import static com.chroniclekeeps.client.sketchfab.GeoAnimUtil.addDeg;
import static com.chroniclekeeps.client.sketchfab.GeoAnimUtil.setPos;

/**
 * 60+ FPS GeckoLib 4 GeoModel for {@link MegaWardenEntity} synced to the 21-bone anatomical hunched rig:
 * {@code pelvis -> mid_torso -> upper_chest -> neck -> head -> jaw}, backward-swept antlers,
 * bent-elbow beast arms ({@code arm -> forearm -> hand}), and bent-knee legs ({@code leg -> shin -> foot}).
 * Maintains a predatory hunched breathing idle (never flat A-pose/T-pose) with zero joint separation.
 */
public class MegaWardenGeoModel extends GeoModel<MegaWardenEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/mega_warden.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/mega_warden.png");
	private static final ResourceLocation ANIM = ChronicleKeepsMod.id("animations/entity/mega_warden.animation.json");

	@Override public ResourceLocation getModelResource(MegaWardenEntity a, GeoRenderer<MegaWardenEntity> r) { return MODEL; }
	@Override @Deprecated public ResourceLocation getModelResource(MegaWardenEntity a) { return MODEL; }
	@Override public ResourceLocation getTextureResource(MegaWardenEntity a, GeoRenderer<MegaWardenEntity> r) { return TEXTURE; }
	@Override @Deprecated public ResourceLocation getTextureResource(MegaWardenEntity a) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(MegaWardenEntity a) { return ANIM; }

	@Override
	public void setCustomAnimations(MegaWardenEntity mob, long instanceId, AnimationState<MegaWardenEntity> state) {
		super.setCustomAnimations(mob, instanceId, state);
		float pt = state.getPartialTick();
		float ageSec = (mob.tickCount + pt) * 0.05f;
		float dt = mob.consumeClientDt(pt);
		var p = getAnimationProcessor();

		// DEATH (1.70s): Drops heavily onto bent knees -> crashes face-forward with glowing claws splayed wide!
		float deathSec = mob.getClientDeathSecExact(pt);
		if (deathSec >= 0.0f) {
			float u1 = AbstractSketchfabMob.easeInOutCubic(deathSec / 0.55f);
			float u2 = AbstractSketchfabMob.smoothstep((deathSec - 0.45f) / 0.55f);
			setPos(p.getBone("root"), 0.0f, Mth.lerp(u2, -3.5f * u1, 3.0f), Mth.lerp(u2, 0.0f, -14.0f));
			addDeg(p.getBone("root"), Mth.lerp(u2, -26.0f * u1, -88.0f), 0.0f, 0.0f);
			addDeg(p.getBone("mid_torso"), -6.0f * u1, 0.0f, 0.0f);
			addDeg(p.getBone("upper_chest"), -8.0f * u1, 0.0f, 0.0f);
			addDeg(p.getBone("head"), 16.0f * u2, 0.0f, 0.0f);
			addDeg(p.getBone("jaw"), -38.0f * u1, 0.0f, 0.0f);
			addDeg(p.getBone("right_arm"), 42.0f * u2, -8.0f, 36.0f);
			addDeg(p.getBone("right_forearm"), 16.0f, 0.0f, -6.0f);
			addDeg(p.getBone("left_arm"), 36.0f * u2, 8.0f, -40.0f);
			addDeg(p.getBone("left_forearm"), 14.0f, 0.0f, 6.0f);
			addDeg(p.getBone("right_leg"), -14.0f * u2, 0.0f, 6.0f);
			addDeg(p.getBone("right_shin"), 18.0f * u1, 0.0f, 0.0f);
			addDeg(p.getBone("left_leg"), -12.0f * u2, 0.0f, -6.0f);
			addDeg(p.getBone("left_shin"), 16.0f * u1, 0.0f, 0.0f);
			return;
		}

		float walkW = mob.stepWalkBlend(Mth.clamp(mob.walkAnimation.speed(pt) * 2.5f, 0.0f, 1.0f), dt);
		float walkPhase = mob.stepWalkPhase(dt, Mth.TWO_PI / 1.05f);
		float sinW = Mth.sin(walkPhase);
		float cosW = Mth.cos(walkPhase);

		// Menacing predatory breathing IDLE (never flat A-pose/T-pose!):
		// Chest & shoulders heave organically, cupped forearms held menacingly forward, head bowed listening!
		float breath = Mth.sin(ageSec * (Mth.TWO_PI / 4.0f));
		float sway = Mth.sin(ageSec * (Mth.TWO_PI / 6.0f));
		float listenTilt = Mth.sin(ageSec * 1.15f) * 5.0f;

		float iPelvisY = -0.45f + breath * 0.45f;
		float iMidX = -2.5f + breath * 2.0f;
		float iMidY = -sway * 5.0f;
		float iMidZ = sway * 2.0f;
		float iChestX = -3.5f + breath * 2.4f;
		float iChestY = -sway * 4.5f;
		float iChestZ = sway * 2.0f;
		float iNeckX = 2.0f - breath * 1.4f;
		float iHeadX = 5.0f - breath * 1.8f;
		float iHeadY = sway * 7.0f + listenTilt;
		float iJawX = -4.5f - Math.max(0.0f, breath) * 5.0f;

		// Cupped forearms held forward in front of torso (right +Z outward / -Z inward; left mirrored)
		float iRArmX = 12.0f + breath * 3.5f + sway * 6.0f;
		float iRArmY = -10.0f;
		float iRArmZ = 14.0f + breath * 2.0f;
		float iRForeX = 14.0f + breath * 4.0f;
		float iRForeZ = -8.0f;

		float iLArmX = 12.0f + breath * 3.5f - sway * 6.0f;
		float iLArmY = 10.0f;
		float iLArmZ = -14.0f - breath * 2.0f;
		float iLForeX = 14.0f + breath * 4.0f;
		float iLForeZ = 8.0f;

		// Heavy beast stomp WALK with dynamic knee bend & flat foot plant
		float wPelvisY = -1.2f + Math.abs(sinW) * 1.3f;
		float wMidX = -5.5f + Math.abs(sinW) * 2.0f;
		float wChestX = -7.0f + Math.abs(sinW) * 2.5f;
		float wChestY = -sinW * 8.0f;
		float wChestZ = sinW * 4.0f;

		float pelvisY = Mth.lerp(walkW, iPelvisY, wPelvisY);
		float midX = Mth.lerp(walkW, iMidX, wMidX);
		float midY = Mth.lerp(walkW, iMidY, -sinW * 4.0f);
		float midZ = Mth.lerp(walkW, iMidZ, sinW * 2.5f);
		float chestX = Mth.lerp(walkW, iChestX, wChestX);
		float chestY = Mth.lerp(walkW, iChestY, wChestY);
		float chestZ = Mth.lerp(walkW, iChestZ, wChestZ);
		float neckX = Mth.lerp(walkW, iNeckX, 2.5f);
		float headX = Mth.lerp(walkW, iHeadX, 6.0f);
		float headY = Mth.lerp(walkW, iHeadY, sinW * 5.0f);
		float jawX = Mth.lerp(walkW, iJawX, -10.0f - Math.abs(sinW) * 6.0f);

		float rArmX = Mth.lerp(walkW, iRArmX, -sinW * 24.0f + 10.0f);
		float rArmY = Mth.lerp(walkW, iRArmY, -8.0f);
		float rArmZ = Mth.lerp(walkW, iRArmZ, 15.0f);
		float rForeX = Mth.lerp(walkW, iRForeX, 14.0f + Math.max(0.0f, -sinW) * 10.0f);
		float rForeZ = Mth.lerp(walkW, iRForeZ, -6.0f);

		float lArmX = Mth.lerp(walkW, iLArmX, sinW * 24.0f + 10.0f);
		float lArmY = Mth.lerp(walkW, iLArmY, 8.0f);
		float lArmZ = Mth.lerp(walkW, iLArmZ, -15.0f);
		float lForeX = Mth.lerp(walkW, iLForeX, 14.0f + Math.max(0.0f, sinW) * 10.0f);
		float lForeZ = Mth.lerp(walkW, iLForeZ, 6.0f);

		float rLegX = Mth.lerp(walkW, 0.0f, sinW * 24.0f);
		float lLegX = Mth.lerp(walkW, 0.0f, -sinW * 24.0f);
		float rShinX = Mth.lerp(walkW, 0.0f, -Math.max(0.0f, cosW) * 20.0f);
		float lShinX = Mth.lerp(walkW, 0.0f, -Math.max(0.0f, -cosW) * 20.0f);
		float rFootX = -(rLegX + rShinX) * 0.45f;
		float lFootX = -(lLegX + lShinX) * 0.45f;

		byte act = mob.getClientAction();
		float at = mob.getClientActionTickExact(pt);
		final float bMidX = midX, bChestX = chestX, bHeadX = headX, bJawX = jawX;
		final float bRArmX = rArmX, bRArmY = rArmY, bRArmZ = rArmZ, bRForeX = rForeX;
		final float bLArmX = lArmX, bLArmY = lArmY, bLArmZ = lArmZ, bLForeX = lForeX;

		if (act == MegaWardenEntity.ACTION_SLAM) {
			if (at < 9.0f) {
				float u = AbstractSketchfabMob.easeInOutCubic(at / 9.0f);
				midX = Mth.lerp(u, bMidX, 8.0f);
				chestX = Mth.lerp(u, bChestX, 20.0f);
				headX = Mth.lerp(u, bHeadX, 14.0f);
				jawX = Mth.lerp(u, bJawX, -42.0f);
				rArmX = Mth.lerp(u, bRArmX, 134.0f); rArmZ = Mth.lerp(u, bRArmZ, 24.0f); rForeX = Mth.lerp(u, bRForeX, 20.0f);
				lArmX = Mth.lerp(u, bLArmX, 134.0f); lArmZ = Mth.lerp(u, bLArmZ, -24.0f); lForeX = Mth.lerp(u, bLForeX, 20.0f);
			} else if (at < 14.0f) {
				float u = AbstractSketchfabMob.easeOutBack((at - 9.0f) / 5.0f);
				midX = Mth.lerp(u, 8.0f, -14.0f);
				chestX = Mth.lerp(u, 20.0f, -24.0f);
				headX = Mth.lerp(u, 14.0f, 16.0f);
				jawX = Mth.lerp(u, -42.0f, -14.0f);
				rArmX = Mth.lerp(u, 134.0f, 38.0f); rArmZ = Mth.lerp(u, 24.0f, 12.0f); rForeX = Mth.lerp(u, 20.0f, 6.0f);
				lArmX = Mth.lerp(u, 134.0f, 38.0f); lArmZ = Mth.lerp(u, -24.0f, -12.0f); lForeX = Mth.lerp(u, 20.0f, 6.0f);
			} else {
				float u = AbstractSketchfabMob.smoothstep((at - 14.0f) / 8.0f);
				midX = Mth.lerp(u, -14.0f, bMidX); chestX = Mth.lerp(u, -24.0f, bChestX);
				headX = Mth.lerp(u, 16.0f, bHeadX); jawX = Mth.lerp(u, -14.0f, bJawX);
				rArmX = Mth.lerp(u, 38.0f, bRArmX); rArmZ = Mth.lerp(u, 12.0f, bRArmZ); rForeX = Mth.lerp(u, 6.0f, bRForeX);
				lArmX = Mth.lerp(u, 38.0f, bLArmX); lArmZ = Mth.lerp(u, -12.0f, bLArmZ); lForeX = Mth.lerp(u, 6.0f, bLForeX);
			}
		} else if (act == MegaWardenEntity.ACTION_SONIC_ROAR) {
			if (at < 18.0f) {
				float u = AbstractSketchfabMob.easeInOutCubic(at / 18.0f);
				float vib = Mth.sin(at * 2.4f) * 2.8f * u;
				midX = Mth.lerp(u, bMidX, -10.0f);
				chestX = Mth.lerp(u, bChestX, -14.0f);
				headX = Mth.lerp(u, bHeadX, -6.0f) + vib;
				jawX = Mth.lerp(u, bJawX, -24.0f);
				rArmX = Mth.lerp(u, bRArmX, 38.0f); rArmZ = Mth.lerp(u, bRArmZ, 8.0f); rForeX = Mth.lerp(u, bRForeX, 28.0f);
				lArmX = Mth.lerp(u, bLArmX, 38.0f); lArmZ = Mth.lerp(u, bLArmZ, -8.0f); lForeX = Mth.lerp(u, bLForeX, 28.0f);
			} else if (at < 26.0f) {
				float u = AbstractSketchfabMob.easeOutBack((at - 18.0f) / 8.0f);
				midX = Mth.lerp(u, -10.0f, 8.0f);
				chestX = Mth.lerp(u, -14.0f, 18.0f);
				headX = Mth.lerp(u, -6.0f, 22.0f);
				jawX = Mth.lerp(u, -24.0f, -46.0f);
				rArmX = Mth.lerp(u, 38.0f, -14.0f); rArmY = Mth.lerp(u, bRArmY, -24.0f); rArmZ = Mth.lerp(u, 8.0f, 52.0f); rForeX = 10.0f;
				lArmX = Mth.lerp(u, 38.0f, -14.0f); lArmY = Mth.lerp(u, bLArmY,  24.0f); lArmZ = Mth.lerp(u, -8.0f, -52.0f); lForeX = 10.0f;
			} else {
				float u = AbstractSketchfabMob.smoothstep((at - 26.0f) / 10.0f);
				midX = Mth.lerp(u, 8.0f, bMidX); chestX = Mth.lerp(u, 18.0f, bChestX);
				headX = Mth.lerp(u, 22.0f, bHeadX); jawX = Mth.lerp(u, -46.0f, bJawX);
				rArmX = Mth.lerp(u, -14.0f, bRArmX); rArmY = Mth.lerp(u, -24.0f, bRArmY); rArmZ = Mth.lerp(u, 52.0f, bRArmZ);
				lArmX = Mth.lerp(u, -14.0f, bLArmX); lArmY = Mth.lerp(u,  24.0f, bLArmY); lArmZ = Mth.lerp(u, -52.0f, bLArmZ);
			}
		}

		setPos(p.getBone("root"), 0.0f, 0.0f, 0.0f);
		addDeg(p.getBone("root"), 0.0f, 0.0f, 0.0f);
		setPos(p.getBone("pelvis"), 0.0f, pelvisY, 0.0f);
		addDeg(p.getBone("mid_torso"), midX, midY, midZ);
		addDeg(p.getBone("upper_chest"), chestX, chestY, chestZ);

		EntityModelData md = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float lookP = (md != null && act == AbstractSketchfabMob.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.headPitch()), -20.0f, 20.0f) : 0.0f;
		float lookY = (md != null && act == AbstractSketchfabMob.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.netHeadYaw()), -36.0f, 36.0f) : 0.0f;
		addDeg(p.getBone("neck"), neckX + lookP * 0.35f, lookY * 0.35f, 0.0f);
		addDeg(p.getBone("head"), headX + lookP * 0.65f, headY + lookY * 0.65f, 0.0f);
		addDeg(p.getBone("jaw"), jawX, 0.0f, 0.0f);

		float antTwitch = Mth.sin(ageSec * 9.0f) * (act == MegaWardenEntity.ACTION_SONIC_ROAR ? 13.0f : 4.2f);
		addDeg(p.getBone("right_antler"), 0.0f, 0.0f, antTwitch);
		addDeg(p.getBone("left_antler"), 0.0f, 0.0f, -antTwitch);

		addDeg(p.getBone("right_arm"), rArmX, rArmY, rArmZ);
		addDeg(p.getBone("right_forearm"), rForeX, 0.0f, rForeZ);
		addDeg(p.getBone("right_hand"), Mth.sin(ageSec * 2.6f) * 5.0f, 0.0f, 0.0f);

		addDeg(p.getBone("left_arm"), lArmX, lArmY, lArmZ);
		addDeg(p.getBone("left_forearm"), lForeX, 0.0f, lForeZ);
		addDeg(p.getBone("left_hand"), -Mth.sin(ageSec * 2.6f) * 5.0f, 0.0f, 0.0f);

		addDeg(p.getBone("right_leg"), rLegX, 0.0f, 0.0f);
		addDeg(p.getBone("right_shin"), rShinX, 0.0f, 0.0f);
		addDeg(p.getBone("right_foot"), rFootX, 0.0f, 0.0f);

		addDeg(p.getBone("left_leg"), lLegX, 0.0f, 0.0f);
		addDeg(p.getBone("left_shin"), lShinX, 0.0f, 0.0f);
		addDeg(p.getBone("left_foot"), lFootX, 0.0f, 0.0f);
	}
}
