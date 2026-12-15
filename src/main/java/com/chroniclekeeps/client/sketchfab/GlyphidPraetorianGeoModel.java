package com.chroniclekeeps.client.sketchfab;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.sketchfab.AbstractSketchfabMob;
import com.chroniclekeeps.entity.sketchfab.GlyphidPraetorianEntity;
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
 * 60+ FPS GeckoLib 4 GeoModel for Z3nsiter's <b>Glyphid Praetorian</b> executing
 * {@code animation.model.new} (2.13s hinged jaw-roar + white tusk flare cycle),
 * alternating shield-foreleg &amp; 6-rear-leg scuttle, tusk bite, and corrosive acid breath spray!
 */
public class GlyphidPraetorianGeoModel extends GeoModel<GlyphidPraetorianEntity> {
	private static final ResourceLocation MODEL = ChronicleKeepsMod.id("geo/entity/glyphid_praetorian.geo.json");
	private static final ResourceLocation TEXTURE = ChronicleKeepsMod.id("textures/entity/glyphid_praetorian.png");
	private static final ResourceLocation ANIM = ChronicleKeepsMod.id("animations/entity/glyphid_praetorian.animation.json");

	private static final float[] REAR_YAWS = {6.0f, -20.0f, -48.0f};
	private static final String[] REAR_R = {"rear_r1", "rear_r2", "rear_r3"};
	private static final String[] REAR_L = {"rear_l1", "rear_l2", "rear_l3"};

	@Override public ResourceLocation getModelResource(GlyphidPraetorianEntity a, GeoRenderer<GlyphidPraetorianEntity> r) { return MODEL; }
	@Override @Deprecated public ResourceLocation getModelResource(GlyphidPraetorianEntity a) { return MODEL; }
	@Override public ResourceLocation getTextureResource(GlyphidPraetorianEntity a, GeoRenderer<GlyphidPraetorianEntity> r) { return TEXTURE; }
	@Override @Deprecated public ResourceLocation getTextureResource(GlyphidPraetorianEntity a) { return TEXTURE; }
	@Override public ResourceLocation getAnimationResource(GlyphidPraetorianEntity a) { return ANIM; }

	@Override
	public void setCustomAnimations(GlyphidPraetorianEntity mob, long instanceId, AnimationState<GlyphidPraetorianEntity> state) {
		super.setCustomAnimations(mob, instanceId, state);
		float pt = state.getPartialTick();
		float ageSec = (mob.tickCount + pt) * 0.05f;
		float dt = mob.consumeClientDt(pt);
		var p = getAnimationProcessor();

		// DEATH (1.40s): Collapses flat onto belly, shield-forelegs splay wide, jaws slacken
		float deathSec = mob.getClientDeathSecExact(pt);
		if (deathSec >= 0.0f) {
			float u = AbstractSketchfabMob.easeInOutCubic(deathSec / 0.70f);
			setPos(p.getBone("body"), 0.0f, -4.8f * u, 0.0f);
			addDeg(p.getBone("body"), -6.0f * u, 0.0f, 10.0f * u);
			addDeg(p.getBone("jaw_lower"), -22.0f * u, 0.0f, 0.0f);
			addDeg(p.getBone("front_r_upper"), 0.0f, -18.0f * u,  18.0f * u);
			addDeg(p.getBone("front_l_upper"), 0.0f,  18.0f * u, -18.0f * u);
			for (int i = 0; i < 3; i++) {
				addDeg(p.getBone(REAR_R[i]), 0.0f,  REAR_YAWS[i],  24.0f * u);
				addDeg(p.getBone(REAR_L[i]), 0.0f, -REAR_YAWS[i], -24.0f * u);
			}
			return;
		}

		// Exact 2.13s Sketchfab idle/roar-breathe loop (64f @ 30fps, steps/676, 678, 704!)
		float walkW = mob.stepWalkBlend(Mth.clamp(mob.walkAnimation.speed(pt) * 2.8f, 0.0f, 1.0f), dt);
		float walkPhase = mob.stepWalkPhase(dt, Mth.TWO_PI / 0.85f);
		float sinW = Mth.sin(walkPhase);

		float idlePhase = (ageSec % 2.13f) / 2.13f;
		float roarPeak = 0.0f;
		if (idlePhase >= 0.22f && idlePhase <= 0.62f) {
			roarPeak = Mth.sin(((idlePhase - 0.22f) / 0.40f) * Mth.PI);
		}
		roarPeak *= (1.0f - walkW * 0.65f);
		float breath = Mth.sin(ageSec * 2.95f);

		float bodyY = breath * 0.45f * (1.0f - walkW) + Math.abs(sinW) * 0.65f * walkW;
		float bodyX = roarPeak * 5.0f;
		float abdoX = breath * 4.5f + roarPeak * 6.0f;

		float headX = roarPeak * 10.0f;
		float jawUpX = 4.0f + roarPeak * 22.0f;
		float jawLoX = -6.0f - roarPeak * 30.0f;
		float tuskFlare = 4.0f + roarPeak * 16.0f;

		float frUpY = sinW * 18.0f * walkW, frUpZ = Math.max(0.0f, Mth.cos(walkPhase)) * 14.0f * walkW;
		float flUpY = sinW * 18.0f * walkW, flUpZ = -Math.max(0.0f, -Mth.cos(walkPhase)) * 14.0f * walkW;
		float frLoX = -Math.max(0.0f, Mth.cos(walkPhase)) * 16.0f * walkW;
		float flLoX = -Math.max(0.0f, -Mth.cos(walkPhase)) * 16.0f * walkW;

		byte act = mob.getClientAction();
		float at = mob.getClientActionTickExact(pt);
		if (act == GlyphidPraetorianEntity.ACTION_BITE) {
			if (at < 6.0f) {
				float u = AbstractSketchfabMob.easeInOutCubic(at / 6.0f);
				bodyX += 10.0f * u; headX += 14.0f * u;
				jawUpX = 28.0f * u; jawLoX = -38.0f * u; tuskFlare = 22.0f * u;
				frUpZ += 16.0f * u; flUpZ -= 16.0f * u;
			} else if (at < 10.0f) {
				float u = AbstractSketchfabMob.easeOutBack((at - 6.0f) / 4.0f);
				bodyX -= 8.0f * u; headX -= 10.0f * u;
				jawUpX = Mth.lerp(u, 28.0f, -4.0f); jawLoX = Mth.lerp(u, -38.0f, 4.0f); tuskFlare = Mth.lerp(u, 22.0f, -6.0f);
			} else {
				float u = 1.0f - AbstractSketchfabMob.smoothstep((at - 10.0f) / 6.0f);
				bodyX -= 8.0f * u; headX -= 10.0f * u;
			}
		} else if (act == GlyphidPraetorianEntity.ACTION_ACID_SPRAY) {
			float u = at < 8.0f ? AbstractSketchfabMob.easeInOutCubic(at / 8.0f)
				: (at < 24.0f ? 1.0f : 1.0f - AbstractSketchfabMob.smoothstep((at - 24.0f) / 6.0f));
			float shake = (at >= 10.0f && at <= 24.0f) ? Mth.sin(at * 2.8f) * 4.5f : 0.0f;
			bodyX += 12.0f * u;
			abdoX += 14.0f * u + shake * 0.8f;
			headX += 16.0f * u + shake * 0.4f;
			jawUpX = 28.0f * u; jawLoX = -42.0f * u; tuskFlare = 24.0f * u;
			frUpY += 16.0f * u; frUpZ += 10.0f * u;
			flUpY -= 16.0f * u; flUpZ -= 10.0f * u;
		}

		setPos(p.getBone("body"), 0.0f, bodyY, 0.0f);
		addDeg(p.getBone("body"), bodyX, 0.0f, 0.0f);
		addDeg(p.getBone("abdomen"), abdoX, 0.0f, 0.0f);

		EntityModelData md = state.getData(DataTickets.ENTITY_MODEL_DATA);
		float lookP = (md != null && act == AbstractSketchfabMob.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.headPitch()), -16.0f, 16.0f) : 0.0f;
		float lookY = (md != null && act == AbstractSketchfabMob.ACTION_NONE) ? Mth.clamp(Mth.wrapDegrees(md.netHeadYaw()), -24.0f, 24.0f) : 0.0f;
		addDeg(p.getBone("head"), headX + lookP, lookY, 0.0f);
		addDeg(p.getBone("jaw_upper"), jawUpX, 0.0f, 0.0f);
		addDeg(p.getBone("jaw_lower"), jawLoX, 0.0f, 0.0f);
		addDeg(p.getBone("tusk_r"), tuskFlare * 0.7f, -tuskFlare, 0.0f);
		addDeg(p.getBone("tusk_l"), tuskFlare * 0.7f,  tuskFlare, 0.0f);

		// Massive forward shield-forelegs
		addDeg(p.getBone("front_r_upper"), 0.0f, frUpY, frUpZ);
		addDeg(p.getBone("front_r_lower"), frLoX, 0.0f, 0.0f);
		addDeg(p.getBone("front_l_upper"), 0.0f, flUpY, flUpZ);
		addDeg(p.getBone("front_l_lower"), flLoX, 0.0f, 0.0f);

		// 6 slender rear walking legs alternating insectoid tripod gait!
		for (int i = 0; i < 3; i++) {
			float pr = walkPhase + ((i % 2 == 0) ? 0.0f : Mth.PI);
			float pl = walkPhase + ((i % 2 == 0) ? Mth.PI : 0.0f);
			float rSw = Mth.sin(pr) * 16.0f * walkW;
			float rLf = Math.max(0.0f, Mth.cos(pr)) * 14.0f * walkW;
			float lSw = Mth.sin(pl) * 16.0f * walkW;
			float lLf = Math.max(0.0f, Mth.cos(pl)) * 14.0f * walkW;
			addDeg(p.getBone(REAR_R[i]), 0.0f,  REAR_YAWS[i] + rSw,  rLf);
			addDeg(p.getBone(REAR_L[i]), 0.0f, -REAR_YAWS[i] - lSw, -lLf);
		}
	}
}
