package com.chroniclekeeps.weapon.claw.dravens_claw.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Zero-Allocation <b>Multi-Claw 3-Line Parametric 3D Slash Arc VFX Renderer</b> for
 * <b>Móng Vuốt Draven</b> ({@code chroniclekeeps:dravens_claw}):
 *
 * <ul>
 *   <li><b>3 Parallel Razor-Thin Crescent Lines:</b> Every claw strike renders 3 tightly-spaced parallel
 *       18-segment beveled crescents tapered to needle tips at BOTH ends ({@code R = 1.9–2.2b}, {@code FULL_BRIGHT},
 *       {@code NO_CULL}), sweeping open in {@code 2–3 ticks} and fading cleanly in {@code 4 ticks}!</li>
 *   <li><b>Steel-Claw Palette:</b> Luminous ice-white cutting core ({@code #F2FAFF}) + cold steel-blue rim
 *       ({@code #68B8FF -> #2C58A8}) — zero muddy gray, zero oversized screen clutter!</li>
 *   <li><b>Extra Pure-Melee Primitives:</b> 3-prong straight claw thrust streaks ({@code 2.0b} for Combo 4),
 *       chest-height X-shaped 3-claw tear ({@code +1.6b, eyeY - 0.25} for Skill {@code [G]}),
 *       and 3D metallic spark burst (Perfect Parry).</li>
 * </ul>
 */
public final class DravensClawSlashRenderer {
	private static final ResourceLocation ARC_TEX =
		ChronicleKeepsMod.id("textures/vfx/dravens_claw_arc.png");

	private static RenderType bodyRenderType;
	private static RenderType coreAdditiveType;

	private static RenderType getBodyRenderType() {
		if (bodyRenderType == null) bodyRenderType = ClawRenderTypes.createBodyType(ARC_TEX);
		return bodyRenderType;
	}

	private static RenderType getCoreAdditiveType() {
		if (coreAdditiveType == null) coreAdditiveType = ClawRenderTypes.createAdditiveCoreType(ARC_TEX);
		return coreAdditiveType;
	}

	private static final int ARC_SEGMENTS = 18;
	private static final int MAX_CLAW_ARCS = 24;
	private static final int MAX_THRUSTS = 12;
	private static final int MAX_SPARKS = 24;
	private static final double MAX_RENDER_DIST_SQR = 44.0D * 44.0D;

	private static final ActiveClawArc[] ARC_POOL = new ActiveClawArc[MAX_CLAW_ARCS];
	private static final ClawThrustProng[] THRUST_POOL = new ClawThrustProng[MAX_THRUSTS];
	private static final ParrySpark3D[] SPARK_POOL = new ParrySpark3D[MAX_SPARKS];

	private static int arcCursor = 0;
	private static int thrustCursor = 0;
	private static int sparkCursor = 0;

	static {
		for (int i = 0; i < MAX_CLAW_ARCS; i++) ARC_POOL[i] = new ActiveClawArc();
		for (int i = 0; i < MAX_THRUSTS; i++) THRUST_POOL[i] = new ClawThrustProng();
		for (int i = 0; i < MAX_SPARKS; i++) SPARK_POOL[i] = new ParrySpark3D();
	}

	private DravensClawSlashRenderer() {}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(DravensClawSlashRenderer::renderAll);
	}

	public static void clear() {
		for (int i = 0; i < MAX_CLAW_ARCS; i++) ARC_POOL[i].active = false;
		for (int i = 0; i < MAX_THRUSTS; i++) THRUST_POOL[i].active = false;
		for (int i = 0; i < MAX_SPARKS; i++) SPARK_POOL[i].active = false;
	}

	// =========================================================================
	// PUBLIC SPAWN API (1:1 SYNCED WITH TIMELINE IMPACT TICKS)
	// =========================================================================

	/**
	 * Spawns a crisp 3-line parallel claw crescent arc anchored cleanly to the player's arm reach.
	 */
	public static void spawnMultiClawArc(Player player, ClawArcSpec spec) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		float yaw = player.getYRot();
		float pitch = spec.followPitch ? Mth.clamp(player.getXRot(), -35.0f, 35.0f) : 0.0f;

		float yawRad = yaw * Mth.DEG_TO_RAD;
		float fx = -Mth.sin(yawRad);
		float fz =  Mth.cos(yawRad);

		float cx = (float) player.getX() + fx * spec.forwardOffset;
		float cy = (float) player.getY() + spec.heightOffset;
		float cz = (float) player.getZ() + fz * spec.forwardOffset;

		ActiveClawArc slot = ARC_POOL[arcCursor];
		arcCursor = (arcCursor + 1) % MAX_CLAW_ARCS;
		slot.spawn(
			player.getId(), spec.followOwner, spec.forwardOffset, spec.heightOffset,
			cx, cy, cz, yaw, pitch,
			spec.planeTiltDeg, spec.sweepDir, spec.arcDegrees,
			spec.outerRadius, spec.lineWidth, spec.clawSpacing,
			spec.sweepTicks, spec.fadeTicks, 0.0f, worldTime
		);
	}

	/**
	 * Skill {@code [V]} Beat 5 Finisher: strictly centered vertical 3-claw overhead chop
	 * ({@code localX = 0.0F, centerY = playerY + 1.15F, forwardOffset = +0.55F, radius = 1.85F, clawSpacing = 0.10F}).
	 */
	public static void spawnVerticalClawFinisher(Player player) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		float yaw = player.getYRot();
		float yawRad = yaw * Mth.DEG_TO_RAD;
		float fx = -Mth.sin(yawRad);
		float fz =  Mth.cos(yawRad);

		float fwdOff = 0.55f;
		float yOff   = 1.15f;

		ActiveClawArc slot = ARC_POOL[arcCursor];
		arcCursor = (arcCursor + 1) % MAX_CLAW_ARCS;
		slot.spawnRange(
			player.getId(), true, fwdOff, yOff,
			(float) player.getX() + fx * fwdOff,
			(float) player.getY() + yOff,
			(float) player.getZ() + fz * fwdOff,
			yaw, 0.0f,
			90.0f,
			62.0f,
			-28.0f,
			1.85f,
			0.135f,
			0.10f,
			2.6f,
			4.6f,
			0.0f,
			worldTime
		);
	}

	/**
	 * Combo 4: 3 slender parallel piercing claw prongs ({@code length = 1.8F}) launching dead-straight from
	 * the outstretched claw tips along the player crosshair!
	 */
	public static void spawnTripleThrustProngs(Player player, float lengthBlocks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		float yaw = player.getYRot();
		float pitch = Mth.clamp(player.getXRot(), -35.0f, 35.0f);
		Vec3 look = Vec3.directionFromRotation(pitch, yaw).normalize();
		float yawRad = yaw * Mth.DEG_TO_RAD;
		float rx = -Mth.cos(yawRad);
		float rz = -Mth.sin(yawRad);

		// Start cleanly right at the outstretched right-hand claw tips (R = +0.22, U = playerY + 1.28, F = +0.85)
		float baseX = (float) (player.getX() + rx * 0.22 + look.x * 0.85);
		float baseY = (float) (player.getY() + 1.28 + look.y * 0.85);
		float baseZ = (float) (player.getZ() + rz * 0.22 + look.z * 0.85);

		// 3 razor-thin parallel claw streaks spaced tightly across the 4 steel claws (0.09F spacing)!
		float[] sideOffs = { -0.09f, 0.0f, 0.09f };
		float[] lenScales = { 0.92f, 1.04f, 0.92f };
		for (int k = 0; k < 3; k++) {
			ClawThrustProng slot = THRUST_POOL[thrustCursor];
			thrustCursor = (thrustCursor + 1) % MAX_THRUSTS;
			slot.spawn(
				baseX + rx * sideOffs[k],
				baseY + (k == 1 ? 0.02f : -0.01f),
				baseZ + rz * sideOffs[k],
				(float) look.x, (float) look.y, (float) look.z,
				lengthBlocks * lenScales[k],
				0.048f,
				worldTime,
				4.8f
			);
		}
	}

	/**
	 * Perfect Parry 3D metallic spark flash burst directly in front of the raised armored gauntlet!
	 */
	public static void spawnParrySparkBurst(Player player) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle().normalize();
		float cx = (float) (eye.x + look.x * 0.80);
		float cy = (float) (eye.y - 0.16 + look.y * 0.80);
		float cz = (float) (eye.z + look.z * 0.80);

		for (int i = 0; i < 8; i++) {
			ParrySpark3D sp = SPARK_POOL[sparkCursor];
			sparkCursor = (sparkCursor + 1) % MAX_SPARKS;
			float ang = (i * Mth.TWO_PI) / 8.0f + 0.25f;
			float vx = Mth.cos(ang) * 0.18f;
			float vy = Mth.sin(ang) * 0.18f + 0.04f;
			float vz = Mth.sin(ang * 1.7f) * 0.16f;
			sp.spawn(cx, cy, cz, vx, vy, vz, 0.24f + (i % 3) * 0.06f, worldTime, 5.5f);
		}
	}

	// =========================================================================
	// ZERO-ALLOCATION RENDER LOOP (60–240 FPS)
	// =========================================================================

	private static void renderAll(WorldRenderContext ctx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		MultiBufferSource consumers = ctx.consumers();
		PoseStack poseStack = ctx.matrixStack();
		if (consumers == null || poseStack == null) return;

		Vec3 camPos = ctx.camera().getPosition();
		float partialTick = ctx.tickCounter().getGameTimeDeltaPartialTick(true);
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF) + partialTick;
		PoseStack.Pose matrix = poseStack.last();

		boolean anyBody = false;
		boolean anyCore = false;

		for (int i = 0; i < MAX_CLAW_ARCS; i++) {
			ActiveClawArc arc = ARC_POOL[i];
			arc.visible = false;
			if (!arc.active) continue;
			float age = worldTime - arc.spawnTime;
			if (age < -1.0f || age >= arc.sweepTicks + arc.fadeTicks) {
				arc.active = false;
				continue;
			}
			if (arc.followOwner && arc.ownerEntityId >= 0) {
				var ent = mc.level.getEntity(arc.ownerEntityId);
				if (ent != null) {
					float yawRad = arc.yawDeg * Mth.DEG_TO_RAD;
					float fx = -Mth.sin(yawRad);
					float fz =  Mth.cos(yawRad);
					arc.cx = (float) Mth.lerp(partialTick, ent.xOld, ent.getX()) + fx * arc.fwdOff;
					arc.cy = (float) Mth.lerp(partialTick, ent.yOld, ent.getY()) + arc.yOff;
					arc.cz = (float) Mth.lerp(partialTick, ent.zOld, ent.getZ()) + fz * arc.fwdOff;
				}
			}
			double dx = arc.cx - camPos.x, dy = arc.cy - camPos.y, dz = arc.cz - camPos.z;
			if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQR) continue;
			arc.visible = true;
			arc.age = Math.max(0.0f, age);
			anyBody = true;
			anyCore = true;
		}

		for (int i = 0; i < MAX_THRUSTS; i++) {
			ClawThrustProng pr = THRUST_POOL[i];
			pr.visible = false;
			if (!pr.active) continue;
			float age = worldTime - pr.spawnTime;
			if (age < -1.0f || age >= pr.lifetime) {
				pr.active = false;
				continue;
			}
			pr.visible = true;
			pr.age = Math.max(0.0f, age);
			anyBody = true;
			anyCore = true;
		}

		for (int i = 0; i < MAX_SPARKS; i++) {
			ParrySpark3D sp = SPARK_POOL[i];
			sp.visible = false;
			if (!sp.active) continue;
			float age = worldTime - sp.spawnTime;
			if (age < -1.0f || age >= sp.lifetime) {
				sp.active = false;
				continue;
			}
			sp.visible = true;
			sp.age = Math.max(0.0f, age);
			anyCore = true;
		}

		if (!anyBody && !anyCore) return;

		// PASS 1: Cold steel-blue outer rim (#68B8FF -> #2C58A8)
		if (anyBody) {
			RenderType bodyType = getBodyRenderType();
			VertexConsumer bodyVc = consumers.getBuffer(bodyType);
			for (int i = 0; i < MAX_CLAW_ARCS; i++) {
				ActiveClawArc arc = ARC_POOL[i];
				if (arc.visible) renderTripleClawArc(matrix, bodyVc, arc, camPos.x, camPos.y, camPos.z, false);
			}
			for (int i = 0; i < MAX_THRUSTS; i++) {
				ClawThrustProng pr = THRUST_POOL[i];
				if (pr.visible) renderThrustProng(matrix, bodyVc, pr, camPos.x, camPos.y, camPos.z, false);
			}
			if (consumers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(bodyType);
		}

		// PASS 2: Luminous razor ice-white core (#F2FAFF) + Parry sparks
		if (anyCore) {
			RenderType coreType = getCoreAdditiveType();
			VertexConsumer coreVc = consumers.getBuffer(coreType);
			for (int i = 0; i < MAX_CLAW_ARCS; i++) {
				ActiveClawArc arc = ARC_POOL[i];
				if (arc.visible) renderTripleClawArc(matrix, coreVc, arc, camPos.x, camPos.y, camPos.z, true);
			}
			for (int i = 0; i < MAX_THRUSTS; i++) {
				ClawThrustProng pr = THRUST_POOL[i];
				if (pr.visible) renderThrustProng(matrix, coreVc, pr, camPos.x, camPos.y, camPos.z, true);
			}
			for (int i = 0; i < MAX_SPARKS; i++) {
				ParrySpark3D sp = SPARK_POOL[i];
				if (sp.visible) renderParrySpark(matrix, coreVc, sp, camPos.x, camPos.y, camPos.z);
			}
			if (consumers instanceof MultiBufferSource.BufferSource bs) bs.endBatch(coreType);
		}
	}

	/**
	 * Renders 3 parallel razor-thin claw crescents offset cleanly along the slash plane normal ({@code planeUp}),
	 * with the center claw reaching slightly farther (+0.07b) and wider than the 2 flanking claws!
	 */
	private static void renderTripleClawArc(
		PoseStack.Pose matrix,
		VertexConsumer vc,
		ActiveClawArc arc,
		double camX, double camY, double camZ,
		boolean corePass
	) {
		float age = arc.age;
		float openRaw = Mth.clamp(age / Math.max(0.5f, arc.sweepTicks), 0.0f, 1.0f);
		float invOpen = 1.0f - openRaw;
		float openFrac = 0.16f + 0.84f * (1.0f - invOpen * invOpen * invOpen);

		float fadeStart = (arc.holdBeforeFadeTicks > 0.0f)
			? (arc.sweepTicks + arc.holdBeforeFadeTicks)
			: (arc.sweepTicks * 0.65f);
		float totalLife = arc.sweepTicks + arc.fadeTicks;
		float fadeDur = Math.max(1.0f, totalLife - fadeStart);
		float fadeP = Mth.clamp((age - fadeStart) / fadeDur, 0.0f, 1.0f);
		float alpha = (1.0f - fadeP) * (1.0f - fadeP);
		if (alpha <= 0.02f) return;

		float tailFrac = fadeP * fadeP * 0.60f;
		float headFrac = Math.max(tailFrac + 0.12f, openFrac);
		float widthScale = 1.0f - 0.50f * fadeP;

		// Orthonormal slash-plane basis: fwd, planeRight, planeUp
		float yawRad = arc.yawDeg * Mth.DEG_TO_RAD;
		float pitchRad = arc.pitchDeg * Mth.DEG_TO_RAD;
		float cosP = Mth.cos(pitchRad), sinP = Mth.sin(pitchRad);
		float fx = -Mth.sin(yawRad) * cosP;
		float fy = -sinP;
		float fz =  Mth.cos(yawRad) * cosP;

		float r0x = -Mth.cos(yawRad);
		float r0z = -Mth.sin(yawRad);
		float u0x = -r0z * fy;
		float u0y =  r0z * fx - r0x * fz;
		float u0z =  r0x * fy;

		float tiltRad = arc.planeTiltDeg * Mth.DEG_TO_RAD;
		float ct = Mth.cos(tiltRad), st = Mth.sin(tiltRad);
		float prx = r0x * ct + u0x * st;
		float pry =            u0y * st;
		float prz = r0z * ct + u0z * st;

		float pux = -r0x * st + u0x * ct;
		float puy =             u0y * ct;
		float puz = -r0z * st + u0z * ct;

		float baseOx = (float) (arc.cx - camX);
		float baseOy = (float) (arc.cy - camY);
		float baseOz = (float) (arc.cz - camZ);

		// Emit 3 tightly parallel claw arcs (-1, 0, +1 along planeUp normal!)
		for (int line = -1; line <= 1; line++) {
			float normalShift = line * arc.clawSpacing;
			float rScale = (line == 0) ? 1.03f : 0.96f;
			float wScale = (line == 0) ? 1.10f : 0.85f;
			float aScale = (line == 0) ? 1.00f : 0.88f;

			float ox = baseOx + pux * normalShift;
			float oy = baseOy + puy * normalShift;
			float oz = baseOz + puz * normalShift;

			float rOuter = arc.outerRadius * rScale * (0.93f + 0.08f * openFrac);
			float bandW = arc.lineWidth * wScale * widthScale;
			float bevelH = bandW * 0.22f;

			for (int i = 0; i < ARC_SEGMENTS; i++) {
				float s0 = (float) i / (float) ARC_SEGMENTS;
				float s1 = (float) (i + 1) / (float) ARC_SEGMENTS;

				float g0 = Mth.lerp(s0, tailFrac, headFrac);
				float g1 = Mth.lerp(s1, tailFrac, headFrac);

				float ang0 = Mth.lerp(g0, arc.startAngleRad, arc.endAngleRad);
				float ang1 = Mth.lerp(g1, arc.startAngleRad, arc.endAngleRad);

				float env0 = Mth.sin(s0 * Mth.PI);
				float env1 = Mth.sin(s1 * Mth.PI);
				float w0 = bandW * (float) Math.pow(Math.max(0.0f, env0), 0.68f);
				float w1 = bandW * (float) Math.pow(Math.max(0.0f, env1), 0.68f);
				float th0 = bevelH * env0;
				float th1 = bevelH * env1;

				float ca0 = Mth.cos(ang0), sa0 = Mth.sin(ang0);
				float ca1 = Mth.cos(ang1), sa1 = Mth.sin(ang1);

				float dx0 = fx * ca0 + prx * sa0;
				float dy0 = fy * ca0 + pry * sa0;
				float dz0 = fz * ca0 + prz * sa0;

				float dx1 = fx * ca1 + prx * sa1;
				float dy1 = fy * ca1 + pry * sa1;
				float dz1 = fz * ca1 + prz * sa1;

				float outerX0 = ox + dx0 * rOuter, outerY0 = oy + dy0 * rOuter, outerZ0 = oz + dz0 * rOuter;
				float outerX1 = ox + dx1 * rOuter, outerY1 = oy + dy1 * rOuter, outerZ1 = oz + dz1 * rOuter;

				float tipFade0 = (0.28f + 0.72f * env0) * aScale;
				float tipFade1 = (0.28f + 0.72f * env1) * aScale;

				if (!corePass) {
					// Steel-blue rim (#68B8FF -> #2C58A8)
					float rIn0 = Math.max(0.20f, rOuter - w0), rIn1 = Math.max(0.20f, rOuter - w1);
					float inX0 = ox + dx0 * rIn0, inY0 = oy + dy0 * rIn0, inZ0 = oz + dz0 * rIn0;
					float inX1 = ox + dx1 * rIn1, inY1 = oy + dy1 * rIn1, inZ1 = oz + dz1 * rIn1;

					int aOut0 = (int) (222 * alpha * tipFade0);
					int aOut1 = (int) (222 * alpha * tipFade1);
					int aIn0  = (int) (135 * alpha * tipFade0);
					int aIn1  = (int) (135 * alpha * tipFade1);

					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  inX0 + pux * th0, inY0 + puy * th0, inZ0 + puz * th0,
						inX1 + pux * th1, inY1 + puy * th1, inZ1 + puz * th1,  outerX1, outerY1, outerZ1,
						104, 184, 255, aOut0, aOut1,  44, 88, 168, aIn0, aIn1, s0, s1, 0.04f, 0.96f);
					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  inX0 - pux * th0, inY0 - puy * th0, inZ0 - puz * th0,
						inX1 - pux * th1, inY1 - puy * th1, inZ1 - puz * th1,  outerX1, outerY1, outerZ1,
						104, 184, 255, aOut0, aOut1,  44, 88, 168, aIn0, aIn1, s0, s1, 0.04f, 0.96f);
				} else {
					// Razor luminous white-steel cutting core (#F2FAFF -> #68B8FF)
					float rCore0 = rOuter - w0 * 0.44f, rCore1 = rOuter - w1 * 0.44f;
					float cX0 = ox + dx0 * rCore0, cY0 = oy + dy0 * rCore0, cZ0 = oz + dz0 * rCore0;
					float cX1 = ox + dx1 * rCore1, cY1 = oy + dy1 * rCore1, cZ1 = oz + dz1 * rCore1;

					int aCore0 = (int) (250 * alpha * tipFade0);
					int aCore1 = (int) (250 * alpha * tipFade1);

					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  cX0 + pux * (th0 * 0.55f), cY0 + puy * (th0 * 0.55f), cZ0 + puz * (th0 * 0.55f),
						cX1 + pux * (th1 * 0.55f), cY1 + puy * (th1 * 0.55f), cZ1 + puz * (th1 * 0.55f),  outerX1, outerY1, outerZ1,
						242, 250, 255, aCore0, aCore1,  104, 184, 255, (int) (aCore0 * 0.55f), (int) (aCore1 * 0.55f), s0, s1, 0.0f, 0.52f);
					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  cX0 - pux * (th0 * 0.55f), cY0 - puy * (th0 * 0.55f), cZ0 - puz * (th0 * 0.55f),
						cX1 - pux * (th1 * 0.55f), cY1 - puy * (th1 * 0.55f), cZ1 - puz * (th1 * 0.55f),  outerX1, outerY1, outerZ1,
						242, 250, 255, aCore0, aCore1,  104, 184, 255, (int) (aCore0 * 0.55f), (int) (aCore1 * 0.55f), s0, s1, 0.0f, 0.52f);
				}
			}
		}
	}

	private static void renderThrustProng(
		PoseStack.Pose matrix, VertexConsumer vc, ClawThrustProng n,
		double camX, double camY, double camZ, boolean corePass
	) {
		float p = Mth.clamp(n.age / n.lifetime, 0.0f, 1.0f);
		float uExt = Mth.clamp(p / 0.26f, 0.20f, 1.0f);
		float ext = 1.0f - (1.0f - uExt) * (1.0f - uExt);
		float alpha = (1.0f - p) * (1.0f - p);
		if (alpha <= 0.02f) return;

		float len = n.length * ext;
		float hw = n.halfWidth * (1.0f - 0.50f * p);
		float ox = (float) (n.x - camX), oy = (float) (n.y - camY), oz = (float) (n.z - camZ);

		float ax = -n.dz, az = n.dx;
		float alen = Mth.sqrt(ax * ax + az * az);
		if (alen < 1.0E-4f) { ax = 1.0f; az = 0.0f; } else { ax /= alen; az /= alen; }
		float bx = n.dy * az;
		float by = n.dz * ax - n.dx * az;
		float bz = -n.dy * ax;

		float mx = ox + n.dx * (len * 0.36f), my = oy + n.dy * (len * 0.36f), mz = oz + n.dz * (len * 0.36f);
		float tx = ox + n.dx * len,           ty = oy + n.dy * len,           tz = oz + n.dz * len;

		if (!corePass) {
			int a = (int) (210 * alpha);
			emitQuad(matrix, vc, ox, oy, oz, mx + ax * hw, my, mz + az * hw, tx, ty, tz, mx - ax * hw, my, mz - az * hw,
				104, 184, 255, a, a, 44, 88, 168, a, a, 0.1f, 0.9f, 0.0f, 0.35f);
			emitQuad(matrix, vc, ox, oy, oz, mx + bx * hw, my + by * hw, mz + bz * hw, tx, ty, tz, mx - bx * hw, my - by * hw, mz - bz * hw,
				104, 184, 255, a, a, 44, 88, 168, a, a, 0.1f, 0.9f, 0.0f, 0.35f);
		} else {
			int a = (int) (250 * alpha);
			float chw = hw * 0.48f;
			emitQuad(matrix, vc, ox, oy, oz, mx + ax * chw, my, mz + az * chw, tx, ty, tz, mx - ax * chw, my, mz - az * chw,
				242, 250, 255, a, a, 242, 250, 255, a, a, 0.1f, 0.9f, 0.0f, 0.25f);
			emitQuad(matrix, vc, ox, oy, oz, mx + bx * chw, my + by * chw, mz + bz * chw, tx, ty, tz, mx - bx * chw, my - by * chw, mz - bz * chw,
				242, 250, 255, a, a, 242, 250, 255, a, a, 0.1f, 0.9f, 0.0f, 0.25f);
		}
	}

	private static void renderParrySpark(
		PoseStack.Pose matrix, VertexConsumer vc, ParrySpark3D sp,
		double camX, double camY, double camZ
	) {
		float p = Mth.clamp(sp.age / sp.lifetime, 0.0f, 1.0f);
		float alpha = (1.0f - p) * (1.0f - p);
		if (alpha <= 0.02f) return;

		float x = (float) (sp.x + sp.vx * sp.age - camX);
		float y = (float) (sp.y + sp.vy * sp.age - camY);
		float z = (float) (sp.z + sp.vz * sp.age - camZ);
		float len = sp.size * (1.0f - 0.55f * p);
		float hw = len * 0.22f;
		int aCore = (int) (248 * alpha);

		float tx = x + sp.vx * 1.4f, ty = y + sp.vy * 1.4f, tz = z + sp.vz * 1.4f;
		float bx = x - sp.vx * 0.6f, by = y - sp.vy * 0.6f, bz = z - sp.vz * 0.6f;

		emitQuad(matrix, vc,
			bx, by, bz, x, y + hw, z, tx, ty, tz, x, y - hw, z,
			242, 250, 255, aCore, aCore, 104, 184, 255, (int) (aCore * 0.65f), (int) (aCore * 0.65f), 0.1f, 0.9f, 0.0f, 0.35f);
		emitQuad(matrix, vc,
			bx, by, bz, x + hw, y, z, tx, ty, tz, x - hw, y, z,
			242, 250, 255, aCore, aCore, 104, 184, 255, (int) (aCore * 0.65f), (int) (aCore * 0.65f), 0.1f, 0.9f, 0.0f, 0.35f);
	}

	private static void emitQuad(
		PoseStack.Pose matrix, VertexConsumer vc,
		float x0, float y0, float z0, float x1, float y1, float z1,
		float x2, float y2, float z2, float x3, float y3, float z3,
		int rOut, int gOut, int bOut, int aOut0, int aOut1,
		int rIn,  int gIn,  int bIn,  int aIn0,  int aIn1,
		float u0, float u1, float vOut, float vIn
	) {
		vc.addVertex(matrix, x0, y0, z0).setColor(rOut, gOut, bOut, aOut0).setUv(u0, vOut).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
		vc.addVertex(matrix, x1, y1, z1).setColor(rIn,  gIn,  bIn,  aIn0 ).setUv(u0, vIn ).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
		vc.addVertex(matrix, x2, y2, z2).setColor(rIn,  gIn,  bIn,  aIn1 ).setUv(u1, vIn ).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
		vc.addVertex(matrix, x3, y3, z3).setColor(rOut, gOut, bOut, aOut1).setUv(u1, vOut).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
	}

	public record ClawArcSpec(
		float planeTiltDeg,
		float sweepDir,
		float arcDegrees,
		float outerRadius,
		float lineWidth,
		float clawSpacing,
		float sweepTicks,
		float fadeTicks,
		float forwardOffset,
		float heightOffset,
		boolean followOwner,
		boolean followPitch
	) {}

	private static final class ActiveClawArc {
		boolean active = false, visible = false;
		float age = 0.0f;
		int ownerEntityId = -1;
		boolean followOwner = false;
		float fwdOff, yOff, cx, cy, cz, yawDeg, pitchDeg;
		float planeTiltDeg, startAngleRad, endAngleRad;
		float outerRadius, lineWidth, clawSpacing, sweepTicks, fadeTicks, holdBeforeFadeTicks, spawnTime;

		void spawn(
			int ownerEntityId, boolean followOwner, float fwdOff, float yOff,
			float cx, float cy, float cz, float yawDeg, float pitchDeg,
			float planeTiltDeg, float sweepDir, float arcDegrees,
			float outerRadius, float lineWidth, float clawSpacing,
			float sweepTicks, float fadeTicks, float holdBeforeFadeTicks, float spawnTime
		) {
			float half = arcDegrees * 0.5f;
			spawnRange(
				ownerEntityId, followOwner, fwdOff, yOff, cx, cy, cz, yawDeg, pitchDeg,
				planeTiltDeg, half * sweepDir, -half * sweepDir,
				outerRadius, lineWidth, clawSpacing, sweepTicks, fadeTicks, holdBeforeFadeTicks, spawnTime
			);
		}

		void spawnRange(
			int ownerEntityId, boolean followOwner, float fwdOff, float yOff,
			float cx, float cy, float cz, float yawDeg, float pitchDeg,
			float planeTiltDeg, float startDeg, float endDeg,
			float outerRadius, float lineWidth, float clawSpacing,
			float sweepTicks, float fadeTicks, float holdBeforeFadeTicks, float spawnTime
		) {
			this.active = true;
			this.ownerEntityId = ownerEntityId;
			this.followOwner = followOwner;
			this.fwdOff = fwdOff; this.yOff = yOff;
			this.cx = cx; this.cy = cy; this.cz = cz;
			this.yawDeg = yawDeg; this.pitchDeg = pitchDeg;
			this.planeTiltDeg = planeTiltDeg;
			this.startAngleRad = startDeg * Mth.DEG_TO_RAD;
			this.endAngleRad = endDeg * Mth.DEG_TO_RAD;
			this.outerRadius = outerRadius;
			this.lineWidth = lineWidth;
			this.clawSpacing = clawSpacing;
			this.sweepTicks = sweepTicks;
			this.fadeTicks = fadeTicks;
			this.holdBeforeFadeTicks = holdBeforeFadeTicks;
			this.spawnTime = spawnTime;
		}
	}

	private static final class ClawThrustProng {
		boolean active = false, visible = false;
		float age = 0.0f, x, y, z, dx, dy, dz, length, halfWidth, spawnTime, lifetime;

		void spawn(float x, float y, float z, float dx, float dy, float dz,
		           float length, float halfWidth, float spawnTime, float lifetime) {
			this.active = true;
			this.x = x; this.y = y; this.z = z;
			this.dx = dx; this.dy = dy; this.dz = dz;
			this.length = length; this.halfWidth = halfWidth;
			this.spawnTime = spawnTime; this.lifetime = lifetime;
		}
	}

	private static final class ParrySpark3D {
		boolean active = false, visible = false;
		float age = 0.0f, x, y, z, vx, vy, vz, size, spawnTime, lifetime;

		void spawn(float x, float y, float z, float vx, float vy, float vz, float size, float spawnTime, float lifetime) {
			this.active = true;
			this.x = x; this.y = y; this.z = z;
			this.vx = vx; this.vy = vy; this.vz = vz;
			this.size = size; this.spawnTime = spawnTime; this.lifetime = lifetime;
		}
	}

	private static final class ClawRenderTypes extends RenderStateShard {
		private ClawRenderTypes() { super("", () -> {}, () -> {}); }

		static RenderType createBodyType(ResourceLocation tex) {
			RenderType.CompositeState state = RenderType.CompositeState.builder()
				.setShaderState(RENDERTYPE_EYES_SHADER)
				.setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
				.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
				.setCullState(NO_CULL)
				.setWriteMaskState(COLOR_WRITE)
				.createCompositeState(false);
			return RenderType.create("chroniclekeeps_claw_arc_body", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, state);
		}

		static RenderType createAdditiveCoreType(ResourceLocation tex) {
			RenderType.CompositeState state = RenderType.CompositeState.builder()
				.setShaderState(RENDERTYPE_EYES_SHADER)
				.setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
				.setTransparencyState(ADDITIVE_TRANSPARENCY)
				.setCullState(NO_CULL)
				.setWriteMaskState(COLOR_WRITE)
				.createCompositeState(false);
			return RenderType.create("chroniclekeeps_claw_arc_core", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, state);
		}
	}
}
