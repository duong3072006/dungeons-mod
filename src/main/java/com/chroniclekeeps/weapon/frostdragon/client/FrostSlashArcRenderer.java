package com.chroniclekeeps.weapon.frostdragon.client;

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
 * Zero-Allocation Katana-Grade Parametric 3D Crescent Slash Arc VFX Renderer ({@code FULL_BRIGHT},
 * {@code NO_CULL}, zero fog/night darkening, zero black/gray opacity) for the Frost Dragon weapon suite
 * ({@code frost_dragon_blade} &amp; {@code eclipse_frost_greatsword}).
 *
 * <ul>
 *   <li><b>20-Segment Needle-Tapered 3D Beveled Crescents:</b> Sweeps rapidly open ({@code 2–4 ticks}) with
 *       trailing tail catch-up and crisp razor pinch fade ({@code 4–5 ticks}), visible cleanly from every 360° angle
 *       in both F5 and F1!</li>
 *   <li><b>Two Pure Luminous Palettes (ZERO black/gray mud):</b>
 *       <ul>
 *         <li>{@link #STYLE_SINGLE_BLADE}: blazing ice-white core {@code #F2FFFF} -&gt; crystal frost blue {@code #5CD8FF}
 *             ({@code R ~ 2.1–2.5b}).</li>
 *         <li>{@link #STYLE_GREATSWORD}: blazing frost-white edge {@code #EAFBFF} -&gt; royal blue body {@code #3874FF}
 *             -&gt; translucent obsidian-violet tail {@code #5A248A} ({@code R ~ 3.0–4.8b}).</li>
 *       </ul>
 *   </li>
 *   <li><b>Extra Pure-Melee Frost Primitives:</b> {@code spawnThrustNeedle} (2.8b piercing beam for Combo 4) &amp;
 *       {@code spawnIceShardBurst} (compact faceted 3D ice shards for Single Blade {@code [V]} finisher).</li>
 * </ul>
 */
public final class FrostSlashArcRenderer {
	public static final int STYLE_SINGLE_BLADE = 0;
	public static final int STYLE_GREATSWORD   = 1;

	private static final ResourceLocation CRESCENT_TEX =
		ChronicleKeepsMod.id("textures/vfx/frost_slash_crescent.png");

	/** Pass 1: Vivid FULL_BRIGHT translucent colored crescent body (lazily initialized on render thread). */
	private static RenderType bodyRenderType;
	/** Pass 2: Blazing FULL_BRIGHT additive leading cutting core (lazily initialized on render thread). */
	private static RenderType coreAdditiveType;

	private static RenderType getBodyRenderType() {
		if (bodyRenderType == null) bodyRenderType = SlashArcRenderTypes.createBodyType(CRESCENT_TEX);
		return bodyRenderType;
	}

	private static RenderType getCoreAdditiveType() {
		if (coreAdditiveType == null) coreAdditiveType = SlashArcRenderTypes.createAdditiveCoreType(CRESCENT_TEX);
		return coreAdditiveType;
	}

	private static final int ARC_SEGMENTS = 20;
	private static final int MAX_ARCS     = 24;
	private static final int MAX_NEEDLES  = 8;
	private static final int MAX_SHARDS   = 32;
	private static final double MAX_RENDER_DIST_SQR = 48.0D * 48.0D;

	private static final ActiveSlashArc[] ARC_POOL    = new ActiveSlashArc[MAX_ARCS];
	private static final ThrustNeedle[]   NEEDLE_POOL = new ThrustNeedle[MAX_NEEDLES];
	private static final IceShard3D[]     SHARD_POOL  = new IceShard3D[MAX_SHARDS];

	private static int arcCursor    = 0;
	private static int needleCursor = 0;
	private static int shardCursor  = 0;

	static {
		for (int i = 0; i < MAX_ARCS; i++)    ARC_POOL[i]    = new ActiveSlashArc();
		for (int i = 0; i < MAX_NEEDLES; i++) NEEDLE_POOL[i] = new ThrustNeedle();
		for (int i = 0; i < MAX_SHARDS; i++)  SHARD_POOL[i]  = new IceShard3D();
	}

	private FrostSlashArcRenderer() {}

	public static void register() {
		WorldRenderEvents.AFTER_ENTITIES.register(FrostSlashArcRenderer::renderAll);
	}

	public static void clear() {
		for (int i = 0; i < MAX_ARCS; i++)    ARC_POOL[i].active = false;
		for (int i = 0; i < MAX_NEEDLES; i++) NEEDLE_POOL[i].active = false;
		for (int i = 0; i < MAX_SHARDS; i++)  SHARD_POOL[i].active = false;
	}

	// =========================================================================
	// PUBLIC SPAWN API (CALLED ON EXACT TIMELINE IMPACT / SLASH TICKS!)
	// =========================================================================

	/**
	 * Spawns a Parametric 3D Crescent Slash Arc anchored around the wielding player's chest.
	 *
	 * @param planeTiltDeg angle of the crescent's right-axis from horizontal:
	 *                     {@code 0°} = horizontal, {@code +38°} = upper-right / lower-left plane,
	 *                     {@code -42°} = upper-left / lower-right plane, {@code +90°} = vertical overhead-&gt;ground!
	 * @param sweepDir     {@code +1.0f} sweeps from {@code +planeRight -> +fwd -> -planeRight} (R-&gt;L or Top-&gt;Down);
	 *                     {@code -1.0f} sweeps reverse (L-&gt;R or Bottom-&gt;Up).
	 */
	public static void spawnPlayerSlashArc(Player player, SlashArcSpec spec) {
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

		ActiveSlashArc slot = ARC_POOL[arcCursor];
		arcCursor = (arcCursor + 1) % MAX_ARCS;
		slot.spawn(
			player.getId(), spec.followOwner, spec.forwardOffset, spec.heightOffset,
			cx, cy, cz, yaw, pitch,
			spec.planeTiltDeg, spec.sweepDir, spec.arcDegrees,
			spec.outerRadius, spec.bandWidth, spec.bevelHalfThick,
			spec.sweepTicks, spec.fadeTicks, spec.style, worldTime
		);
	}

	/**
	 * Spawns a sword-proportioned vertical overhead-to-ground crescent arc ({@code radius = 2.35F},
	 * centered at waist height {@code playerY + 1.0F}, sweeping cleanly from {@code +75°} overhead down to {@code -15°} ground)
	 * synced 1:1 with the handheld {@code eclipse_frost_greatsword} Ultimate {@code [V]} vertical cleave at Tick 18!
	 */
	public static void spawnGiantVerticalCleaveArc(Player player, float lockedYaw) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		float yawRad = lockedYaw * Mth.DEG_TO_RAD;
		float fx = -Mth.sin(yawRad);
		float fz =  Mth.cos(yawRad);

		ActiveSlashArc slot = ARC_POOL[arcCursor];
		arcCursor = (arcCursor + 1) % MAX_ARCS;
		slot.spawnRange(
			-1, false, 0.0f, 0.0f,
			(float) player.getX() + fx * 0.40f,
			(float) player.getY() + 1.00f,
			(float) player.getZ() + fz * 0.40f,
			lockedYaw, 0.0f,
			90.0f,  // Pure vertical plane: +planeRight = +UP -> +fwd -> -UP (straight down to ground!)
			75.0f,  // Starts cleanly overhead (+75°)
			-15.0f, // Terminates squarely at ground level (-15°)
			2.35f,  // Proportioned tightly to the ~2.2b handheld greatsword!
			0.72f,
			0.11f,
			3.5f,
			5.5f,
			STYLE_GREATSWORD,
			worldTime
		);
	}

	/**
	 * Spawns a slender 2.8-block straight frost piercing needle beam along exact player aim
	 * for Single Blade Combo 4 (straight lunge thrust).
	 */
	public static void spawnThrustNeedle(Player player, float lengthBlocks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		float yaw = player.getYRot();
		float pitch = Mth.clamp(player.getXRot(), -35.0f, 35.0f);
		Vec3 look = Vec3.directionFromRotation(pitch, yaw).normalize();
		float yawRad = yaw * Mth.DEG_TO_RAD;
		float rx = -Mth.cos(yawRad);
		float rz = -Mth.sin(yawRad);

		ThrustNeedle slot = NEEDLE_POOL[needleCursor];
		needleCursor = (needleCursor + 1) % MAX_NEEDLES;
		slot.spawn(
			(float) (player.getEyePosition().x + rx * 0.16 + look.x * 0.70),
			(float) (player.getEyePosition().y - 0.24 + look.y * 0.70),
			(float) (player.getEyePosition().z + rz * 0.16 + look.z * 0.70),
			(float) look.x, (float) look.y, (float) look.z,
			lengthBlocks, 0.16f, worldTime, 5.5f
		);
	}

	/**
	 * Spawns compact faceted spinning 3D ice crystal shards bursting cleanly at Single Blade Ultimate {@code [V]} finisher!
	 */
	public static void spawnFinisherCrystalShards(Player player) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		float worldTime = (float) (mc.level.getGameTime() & 0xFFFFF);
		float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
		float fx = -Mth.sin(yawRad);
		float fz =  Mth.cos(yawRad);
		spawnIceShardBurst(
			(float) player.getX() + fx * 1.95f,
			(float) player.getY() + 0.95f,
			(float) player.getZ() + fz * 1.95f,
			fx, fz, 6, 0.26f, 0.17f, worldTime, 8.5f
		);
	}

	private static void spawnIceShardBurst(
		float cx, float cy, float cz, float fx, float fz,
		int count, float speed, float size, float worldTime, float lifetime
	) {
		float rx = -fz;
		float rz =  fx;
		for (int i = 0; i < count; i++) {
			IceShard3D sh = SHARD_POOL[shardCursor];
			shardCursor = (shardCursor + 1) % MAX_SHARDS;
			float fan = (count <= 1) ? 0.0f : ((float) i / (count - 1) * 2.0f - 1.0f);
			float spread = fan * 0.78f;
			float vy = 0.07f + ((i % 3) * 0.05f);
			float vx = (fx * 0.75f + rx * spread) * speed;
			float vz = (fz * 0.75f + rz * spread) * speed;
			float sz = size * (0.82f + (i % 3) * 0.18f);
			sh.spawn(
				cx + rx * fan * 0.16f, cy + (i % 2) * 0.10f, cz + rz * fan * 0.16f,
				vx, vy, vz, sz, (i * 59.0f) % 360.0f, worldTime, lifetime
			);
		}
	}

	// =========================================================================
	// ZERO-ALLOCATION MAIN RENDER LOOP (60–240 FPS)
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

		// 0. Update positions, expire finished slots & mark visible primitives (ZERO allocation)
		boolean anyBody = false;
		boolean anyCore = false;

		for (int i = 0; i < MAX_ARCS; i++) {
			ActiveSlashArc arc = ARC_POOL[i];
			arc.visibleThisFrame = false;
			if (!arc.active) continue;
			float age = worldTime - arc.spawnTime;
			float totalLife = arc.sweepTicks + arc.fadeTicks;
			if (age < -1.0f || age >= totalLife) {
				arc.active = false;
				continue;
			}
			// Optional live follow during combo steps so moving players carry their arc naturally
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
			double dx = arc.cx - camPos.x;
			double dy = arc.cy - camPos.y;
			double dz = arc.cz - camPos.z;
			if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQR) continue;

			arc.visibleThisFrame = true;
			arc.ageThisFrame = Math.max(0.0f, age);
			anyBody = true;
			anyCore = true;
		}

		for (int i = 0; i < MAX_NEEDLES; i++) {
			ThrustNeedle n = NEEDLE_POOL[i];
			n.visibleThisFrame = false;
			if (!n.active) continue;
			float age = worldTime - n.spawnTime;
			if (age < -1.0f || age >= n.lifetime) {
				n.active = false;
				continue;
			}
			n.visibleThisFrame = true;
			n.ageThisFrame = Math.max(0.0f, age);
			anyBody = true;
			anyCore = true;
		}

		for (int i = 0; i < MAX_SHARDS; i++) {
			IceShard3D sh = SHARD_POOL[i];
			sh.visibleThisFrame = false;
			if (!sh.active) continue;
			float age = worldTime - sh.spawnTime;
			if (age < -1.0f || age >= sh.lifetime) {
				sh.active = false;
				continue;
			}
			sh.visibleThisFrame = true;
			sh.ageThisFrame = Math.max(0.0f, age);
			anyCore = true;
		}

		if (!anyBody && !anyCore) return;

		// PASS 1: Vivid translucent crescent body & piercing needle sheath (single shared BufferBuilder!)
		if (anyBody) {
			RenderType bodyType = getBodyRenderType();
			VertexConsumer bodyVc = consumers.getBuffer(bodyType);
			for (int i = 0; i < MAX_ARCS; i++) {
				ActiveSlashArc arc = ARC_POOL[i];
				if (arc.visibleThisFrame) {
					renderCrescentArcPass(matrix, bodyVc, arc, arc.ageThisFrame, camPos.x, camPos.y, camPos.z, false);
				}
			}
			for (int i = 0; i < MAX_NEEDLES; i++) {
				ThrustNeedle n = NEEDLE_POOL[i];
				if (n.visibleThisFrame) {
					renderThrustNeedlePass(matrix, bodyVc, n, n.ageThisFrame, camPos.x, camPos.y, camPos.z, false);
				}
			}
			if (consumers instanceof MultiBufferSource.BufferSource bs) {
				bs.endBatch(bodyType);
			}
		}

		// PASS 2: Blazing additive leading core & 3D ice crystal shards (drawn cleanly on top of Pass 1!)
		if (anyCore) {
			RenderType coreType = getCoreAdditiveType();
			VertexConsumer coreVc = consumers.getBuffer(coreType);
			for (int i = 0; i < MAX_ARCS; i++) {
				ActiveSlashArc arc = ARC_POOL[i];
				if (arc.visibleThisFrame) {
					renderCrescentArcPass(matrix, coreVc, arc, arc.ageThisFrame, camPos.x, camPos.y, camPos.z, true);
				}
			}
			for (int i = 0; i < MAX_NEEDLES; i++) {
				ThrustNeedle n = NEEDLE_POOL[i];
				if (n.visibleThisFrame) {
					renderThrustNeedlePass(matrix, coreVc, n, n.ageThisFrame, camPos.x, camPos.y, camPos.z, true);
				}
			}
			for (int i = 0; i < MAX_SHARDS; i++) {
				IceShard3D sh = SHARD_POOL[i];
				if (sh.visibleThisFrame) {
					renderIceShard3D(matrix, coreVc, sh, sh.ageThisFrame, camPos.x, camPos.y, camPos.z);
				}
			}
			if (consumers instanceof MultiBufferSource.BufferSource bs) {
				bs.endBatch(coreType);
			}
		}
	}

	private static void renderCrescentArcPass(
		PoseStack.Pose matrix,
		VertexConsumer vc,
		ActiveSlashArc arc,
		float age,
		double camX, double camY, double camZ,
		boolean corePass
	) {
		float openRaw = Mth.clamp(age / Math.max(0.5f, arc.sweepTicks), 0.0f, 1.0f);
		float invOpen = 1.0f - openRaw;
		float openFrac = 0.14f + 0.86f * (1.0f - invOpen * invOpen * invOpen);

		float fadeStart = arc.sweepTicks * 0.65f;
		float fadeDur = Math.max(1.0f, arc.fadeTicks + arc.sweepTicks * 0.35f);
		float fadeP = Mth.clamp((age - fadeStart) / fadeDur, 0.0f, 1.0f);
		float alpha = (1.0f - fadeP) * (1.0f - fadeP);
		if (alpha <= 0.02f) return;

		// Trailing tail chases crescent tip smoothly during dissolve (Katana snap!)
		float tailFrac = fadeP * fadeP * 0.56f;
		float headFrac = Math.max(tailFrac + 0.12f, openFrac);
		float widthScale = 1.0f - 0.52f * fadeP;

		// Exact orthonormal slash-plane basis: fwd, planeRight, planeUp!
		float yawRad = arc.yawDeg * Mth.DEG_TO_RAD;
		float pitchRad = arc.pitchDeg * Mth.DEG_TO_RAD;
		float cosP = Mth.cos(pitchRad), sinP = Mth.sin(pitchRad);
		float fx = -Mth.sin(yawRad) * cosP;
		float fy = -sinP;
		float fz =  Mth.cos(yawRad) * cosP;

		float r0x = -Mth.cos(yawRad);
		float r0z = -Mth.sin(yawRad);
		// up0 = right0 x fwd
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

		float ox = (float) (arc.cx - camX);
		float oy = (float) (arc.cy - camY);
		float oz = (float) (arc.cz - camZ);

		float rOuter = arc.outerRadius * (0.92f + 0.10f * openFrac);
		float bandW = arc.bandWidth * widthScale;
		float bevelH = arc.bevelHalfThick * widthScale;

		boolean isGreat = (arc.style == STYLE_GREATSWORD);

		for (int i = 0; i < ARC_SEGMENTS; i++) {
			float s0 = (float) i / (float) ARC_SEGMENTS;
			float s1 = (float) (i + 1) / (float) ARC_SEGMENTS;

			float g0 = Mth.lerp(s0, tailFrac, headFrac);
			float g1 = Mth.lerp(s1, tailFrac, headFrac);

			float ang0 = Mth.lerp(g0, arc.startAngleRad, arc.endAngleRad);
			float ang1 = Mth.lerp(g1, arc.startAngleRad, arc.endAngleRad);

			// Needle-sharp geometric taper at BOTH ends of the active crescent!
			float env0 = Mth.sin(s0 * Mth.PI);
			float env1 = Mth.sin(s1 * Mth.PI);
			float w0 = bandW * (float) Math.pow(Math.max(0.0f, env0), 0.72f);
			float w1 = bandW * (float) Math.pow(Math.max(0.0f, env1), 0.72f);
			float th0 = bevelH * env0;
			float th1 = bevelH * env1;

			// Unit radial vectors along crescent plane: dir(a) = cos(a)*fwd + sin(a)*planeRight
			float ca0 = Mth.cos(ang0), sa0 = Mth.sin(ang0);
			float ca1 = Mth.cos(ang1), sa1 = Mth.sin(ang1);

			float dx0 = fx * ca0 + prx * sa0;
			float dy0 = fy * ca0 + pry * sa0;
			float dz0 = fz * ca0 + prz * sa0;

			float dx1 = fx * ca1 + prx * sa1;
			float dy1 = fy * ca1 + pry * sa1;
			float dz1 = fz * ca1 + prz * sa1;

			float outerX0 = ox + dx0 * rOuter,       outerY0 = oy + dy0 * rOuter,       outerZ0 = oz + dz0 * rOuter;
			float outerX1 = ox + dx1 * rOuter,       outerY1 = oy + dy1 * rOuter,       outerZ1 = oz + dz1 * rOuter;

			float tipFade0 = 0.25f + 0.75f * env0;
			float tipFade1 = 0.25f + 0.75f * env1;

			if (!corePass) {
				float rIn0 = Math.max(0.25f, rOuter - w0), rIn1 = Math.max(0.25f, rOuter - w1);
				float inX0 = ox + dx0 * rIn0, inY0 = oy + dy0 * rIn0, inZ0 = oz + dz0 * rIn0;
				float inX1 = ox + dx1 * rIn1, inY1 = oy + dy1 * rIn1, inZ1 = oz + dz1 * rIn1;

				if (isGreat) {
					float rMid0 = rOuter - w0 * 0.42f, rMid1 = rOuter - w1 * 0.42f;
					float midX0 = ox + dx0 * rMid0, midY0 = oy + dy0 * rMid0, midZ0 = oz + dz0 * rMid0;
					float midX1 = ox + dx1 * rMid1, midY1 = oy + dy1 * rMid1, midZ1 = oz + dz1 * rMid1;

					// GREATSWORD Pass 1: Royal Blue mid body (#3874FF) -> Translucent Obsidian-Violet rim (#5A248A)
					int aMid0 = (int) (218 * alpha * tipFade0);
					int aMid1 = (int) (218 * alpha * tipFade1);
					int aTail0 = (int) (145 * alpha * tipFade0);
					int aTail1 = (int) (145 * alpha * tipFade1);

					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  midX0 + pux * th0, midY0 + puy * th0, midZ0 + puz * th0,
						midX1 + pux * th1, midY1 + puy * th1, midZ1 + puz * th1,  outerX1, outerY1, outerZ1,
						56, 116, 255, aMid0, aMid1,  56, 116, 255, aMid0, aMid1, s0, s1, 0.05f, 0.48f);
					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  midX0 - pux * th0, midY0 - puy * th0, midZ0 - puz * th0,
						midX1 - pux * th1, midY1 - puy * th1, midZ1 - puz * th1,  outerX1, outerY1, outerZ1,
						56, 116, 255, aMid0, aMid1,  56, 116, 255, aMid0, aMid1, s0, s1, 0.05f, 0.48f);

					emitQuad(matrix, vc,
						midX0 + pux * th0, midY0 + puy * th0, midZ0 + puz * th0,  inX0, inY0, inZ0,
						inX1, inY1, inZ1,  midX1 + pux * th1, midY1 + puy * th1, midZ1 + puz * th1,
						56, 116, 255, aMid0, aMid1,  90, 36, 138, aTail0, aTail1, s0, s1, 0.48f, 0.98f);
					emitQuad(matrix, vc,
						midX0 - pux * th0, midY0 - puy * th0, midZ0 - puz * th0,  inX0, inY0, inZ0,
						inX1, inY1, inZ1,  midX1 - pux * th1, midY1 - puy * th1, midZ1 - puz * th1,
						56, 116, 255, aMid0, aMid1,  90, 36, 138, aTail0, aTail1, s0, s1, 0.48f, 0.98f);
				} else {
					// SINGLE BLADE Pass 1: Razor crystal-frost blue body (#5CD8FF)
					int aBody0 = (int) (205 * alpha * tipFade0);
					int aBody1 = (int) (205 * alpha * tipFade1);

					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  inX0 + pux * th0, inY0 + puy * th0, inZ0 + puz * th0,
						inX1 + pux * th1, inY1 + puy * th1, inZ1 + puz * th1,  outerX1, outerY1, outerZ1,
						128, 228, 255, aBody0, aBody1,  92, 216, 255, (int) (aBody0 * 0.55f), (int) (aBody1 * 0.55f), s0, s1, 0.05f, 0.96f);
					emitQuad(matrix, vc,
						outerX0, outerY0, outerZ0,  inX0 - pux * th0, inY0 - puy * th0, inZ0 - puz * th0,
						inX1 - pux * th1, inY1 - puy * th1, inZ1 - puz * th1,  outerX1, outerY1, outerZ1,
						128, 228, 255, aBody0, aBody1,  92, 216, 255, (int) (aBody0 * 0.55f), (int) (aBody1 * 0.55f), s0, s1, 0.05f, 0.96f);
				}
			} else {
				// PASS 2: Blazing additive leading ice-white cutting core (#EAFBFF/#F2FFFF -> #58CCFF)!
				float coreFrac = isGreat ? 0.34f : 0.42f;
				float thMul    = isGreat ? 0.65f : 0.60f;
				float rCore0 = rOuter - w0 * coreFrac, rCore1 = rOuter - w1 * coreFrac;
				float cX0 = ox + dx0 * rCore0, cY0 = oy + dy0 * rCore0, cZ0 = oz + dz0 * rCore0;
				float cX1 = ox + dx1 * rCore1, cY1 = oy + dy1 * rCore1, cZ1 = oz + dz1 * rCore1;
				int aCore0 = (int) ((isGreat ? 245 : 248) * alpha * tipFade0);
				int aCore1 = (int) ((isGreat ? 245 : 248) * alpha * tipFade1);
				int rLead = isGreat ? 234 : 242, gLead = isGreat ? 251 : 255;
				int rTail = isGreat ? 88  : 92,  gTail = isGreat ? 204 : 216;
				float tailMul = isGreat ? 0.65f : 0.55f;

				emitQuad(matrix, vc,
					outerX0, outerY0, outerZ0,  cX0 + pux * (th0 * thMul), cY0 + puy * (th0 * thMul), cZ0 + puz * (th0 * thMul),
					cX1 + pux * (th1 * thMul), cY1 + puy * (th1 * thMul), cZ1 + puz * (th1 * thMul),  outerX1, outerY1, outerZ1,
					rLead, gLead, 255, aCore0, aCore1,  rTail, gTail, 255, (int) (aCore0 * tailMul), (int) (aCore1 * tailMul), s0, s1, 0.0f, 0.55f);
				emitQuad(matrix, vc,
					outerX0, outerY0, outerZ0,  cX0 - pux * (th0 * thMul), cY0 - puy * (th0 * thMul), cZ0 - puz * (th0 * thMul),
					cX1 - pux * (th1 * thMul), cY1 - puy * (th1 * thMul), cZ1 - puz * (th1 * thMul),  outerX1, outerY1, outerZ1,
					rLead, gLead, 255, aCore0, aCore1,  rTail, gTail, 255, (int) (aCore0 * tailMul), (int) (aCore1 * tailMul), s0, s1, 0.0f, 0.55f);
			}
		}
	}

	private static void renderThrustNeedlePass(
		PoseStack.Pose matrix,
		VertexConsumer vc,
		ThrustNeedle n,
		float age,
		double camX, double camY, double camZ,
		boolean corePass
	) {
		float p = Mth.clamp(age / n.lifetime, 0.0f, 1.0f);
		float ext = 1.0f - (1.0f - Mth.clamp(p / 0.28f, 0.2f, 1.0f)) * (1.0f - Mth.clamp(p / 0.28f, 0.2f, 1.0f));
		float alpha = (1.0f - p) * (1.0f - p);
		if (alpha <= 0.02f) return;

		float len = n.length * ext;
		float hw = n.halfWidth * (1.0f - 0.55f * p);

		float ox = (float) (n.x - camX);
		float oy = (float) (n.y - camY);
		float oz = (float) (n.z - camZ);

		// Build 2 perpendicular vectors orthogonal to (dx, dy, dz)
		float ax = -n.dz, ay = 0.0f, az = n.dx;
		float alen = Mth.sqrt(ax * ax + az * az);
		if (alen < 1.0E-4f) { ax = 1.0f; az = 0.0f; } else { ax /= alen; az /= alen; }
		float bx = n.dy * az - n.dz * ay;
		float by = n.dz * ax - n.dx * az;
		float bz = n.dx * ay - n.dy * ax;

		float midX = ox + n.dx * (len * 0.38f), midY = oy + n.dy * (len * 0.38f), midZ = oz + n.dz * (len * 0.38f);
		float tipX = ox + n.dx * len,           tipY = oy + n.dy * len,           tipZ = oz + n.dz * len;

		if (!corePass) {
			int aBody = (int) (210 * alpha);
			drawNeedleDiamond(matrix, vc, ox, oy, oz, midX, midY, midZ, tipX, tipY, tipZ, ax * hw, ay * hw, az * hw, 92, 216, 255, aBody);
			drawNeedleDiamond(matrix, vc, ox, oy, oz, midX, midY, midZ, tipX, tipY, tipZ, bx * hw, by * hw, bz * hw, 92, 216, 255, aBody);
		} else {
			int aCore = (int) (250 * alpha);
			drawNeedleDiamond(matrix, vc, ox, oy, oz, midX, midY, midZ, tipX, tipY, tipZ, ax * (hw * 0.48f), ay * (hw * 0.48f), az * (hw * 0.48f), 242, 255, 255, aCore);
			drawNeedleDiamond(matrix, vc, ox, oy, oz, midX, midY, midZ, tipX, tipY, tipZ, bx * (hw * 0.48f), by * (hw * 0.48f), bz * (hw * 0.48f), 242, 255, 255, aCore);
		}
	}

	private static void drawNeedleDiamond(
		PoseStack.Pose matrix, VertexConsumer vc,
		float ox, float oy, float oz,
		float mx, float my, float mz,
		float tx, float ty, float tz,
		float wx, float wy, float wz,
		int r, int g, int b, int a
	) {
		emitQuad(matrix, vc,
			ox, oy, oz,  mx + wx, my + wy, mz + wz,  tx, ty, tz,  mx - wx, my - wy, mz - wz,
			r, g, b, a, a,  r, g, b, a, a, 0.1f, 0.9f, 0.0f, 0.30f);
	}

	private static void renderIceShard3D(
		PoseStack.Pose matrix, VertexConsumer vc, IceShard3D sh, float age,
		double camX, double camY, double camZ
	) {
		float p = Mth.clamp(age / sh.lifetime, 0.0f, 1.0f);
		float alpha = (1.0f - p * p);
		if (alpha <= 0.02f) return;

		float x = (float) (sh.x + sh.vx * age - camX);
		float y = (float) (sh.y + sh.vy * age - 0.008f * age * age - camY);
		float z = (float) (sh.z + sh.vz * age - camZ);

		float spin = (sh.spinOffset + age * 28.0f) * Mth.DEG_TO_RAD;
		float cs = Mth.cos(spin), sn = Mth.sin(spin);
		float scale = sh.size * (1.0f - 0.45f * p);
		float halfLen = scale * 1.85f;
		float halfWid = scale * 0.48f;

		int aCore = (int) (245 * alpha);
		int aRim  = (int) (185 * alpha);

		float tx = x + cs * halfLen, ty = y + halfLen * 0.42f, tz = z + sn * halfLen;
		float bx = x - cs * halfLen, by = y - halfLen * 0.42f, bz = z - sn * halfLen;
		float sx = -sn * halfWid, sz = cs * halfWid;

		emitQuad(matrix, vc,
			bx, by, bz,  x + sx, y + halfWid * 0.65f, z + sz,  tx, ty, tz,  x - sx, y - halfWid * 0.65f, z - sz,
			242, 255, 255, aCore, aCore,  92, 216, 255, aRim, aRim, 0.2f, 0.8f, 0.0f, 0.35f);
		emitQuad(matrix, vc,
			bx, by, bz,  x, y + halfWid, z,  tx, ty, tz,  x, y - halfWid, z,
			242, 255, 255, aCore, aCore,  92, 216, 255, aRim, aRim, 0.2f, 0.8f, 0.0f, 0.35f);
	}

	private static void emitQuad(
		PoseStack.Pose matrix, VertexConsumer vc,
		float x0, float y0, float z0,
		float x1, float y1, float z1,
		float x2, float y2, float z2,
		float x3, float y3, float z3,
		int rOut, int gOut, int bOut, int aOut0, int aOut1,
		int rIn,  int gIn,  int bIn,  int aIn0,  int aIn1,
		float u0, float u1, float vOut, float vIn
	) {
		vc.addVertex(matrix, x0, y0, z0).setColor(rOut, gOut, bOut, aOut0).setUv(u0, vOut).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
		vc.addVertex(matrix, x1, y1, z1).setColor(rIn,  gIn,  bIn,  aIn0 ).setUv(u0, vIn ).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
		vc.addVertex(matrix, x2, y2, z2).setColor(rIn,  gIn,  bIn,  aIn1 ).setUv(u1, vIn ).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
		vc.addVertex(matrix, x3, y3, z3).setColor(rOut, gOut, bOut, aOut1).setUv(u1, vOut).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(matrix, 0.0f, 1.0f, 0.0f);
	}

	// =========================================================================
	// IMMUTABLE SLASH ARC SPECIFICATION & ZERO-ALLOCATION POOLS
	// =========================================================================

	public record SlashArcSpec(
		float planeTiltDeg,
		float sweepDir,
		float arcDegrees,
		float outerRadius,
		float bandWidth,
		float bevelHalfThick,
		float sweepTicks,
		float fadeTicks,
		float forwardOffset,
		float heightOffset,
		boolean followOwner,
		boolean followPitch,
		int style
	) {}

	private static final class ActiveSlashArc {
		boolean active = false;
		boolean visibleThisFrame = false;
		float ageThisFrame = 0.0f;
		int ownerEntityId = -1;
		boolean followOwner = false;
		float fwdOff, yOff;
		float cx, cy, cz;
		float yawDeg, pitchDeg;
		float planeTiltDeg, startAngleRad, endAngleRad;
		float outerRadius, bandWidth, bevelHalfThick;
		float sweepTicks, fadeTicks;
		int style;
		float spawnTime;

		void spawn(
			int ownerEntityId, boolean followOwner, float fwdOff, float yOff,
			float cx, float cy, float cz, float yawDeg, float pitchDeg,
			float planeTiltDeg, float sweepDir, float arcDegrees,
			float outerRadius, float bandWidth, float bevelHalfThick,
			float sweepTicks, float fadeTicks, int style, float spawnTime
		) {
			float halfDeg = arcDegrees * 0.5f;
			spawnRange(
				ownerEntityId, followOwner, fwdOff, yOff,
				cx, cy, cz, yawDeg, pitchDeg,
				planeTiltDeg, halfDeg * sweepDir, -halfDeg * sweepDir,
				outerRadius, bandWidth, bevelHalfThick,
				sweepTicks, fadeTicks, style, spawnTime
			);
		}

		void spawnRange(
			int ownerEntityId, boolean followOwner, float fwdOff, float yOff,
			float cx, float cy, float cz, float yawDeg, float pitchDeg,
			float planeTiltDeg, float startAngleDeg, float endAngleDeg,
			float outerRadius, float bandWidth, float bevelHalfThick,
			float sweepTicks, float fadeTicks, int style, float spawnTime
		) {
			this.active = true;
			this.ownerEntityId = ownerEntityId;
			this.followOwner = followOwner;
			this.fwdOff = fwdOff;
			this.yOff = yOff;
			this.cx = cx; this.cy = cy; this.cz = cz;
			this.yawDeg = yawDeg; this.pitchDeg = pitchDeg;
			this.planeTiltDeg = planeTiltDeg;
			this.startAngleRad = startAngleDeg * Mth.DEG_TO_RAD;
			this.endAngleRad = endAngleDeg * Mth.DEG_TO_RAD;
			this.outerRadius = outerRadius;
			this.bandWidth = bandWidth;
			this.bevelHalfThick = bevelHalfThick;
			this.sweepTicks = sweepTicks;
			this.fadeTicks = fadeTicks;
			this.style = style;
			this.spawnTime = spawnTime;
		}
	}

	private static final class ThrustNeedle {
		boolean active = false;
		boolean visibleThisFrame = false;
		float ageThisFrame = 0.0f;
		float x, y, z, dx, dy, dz;
		float length, halfWidth, spawnTime, lifetime;

		void spawn(float x, float y, float z, float dx, float dy, float dz,
		           float length, float halfWidth, float spawnTime, float lifetime) {
			this.active = true;
			this.x = x; this.y = y; this.z = z;
			this.dx = dx; this.dy = dy; this.dz = dz;
			this.length = length; this.halfWidth = halfWidth;
			this.spawnTime = spawnTime; this.lifetime = lifetime;
		}
	}

	private static final class IceShard3D {
		boolean active = false;
		boolean visibleThisFrame = false;
		float ageThisFrame = 0.0f;
		float x, y, z, vx, vy, vz;
		float size, spinOffset, spawnTime, lifetime;

		void spawn(float x, float y, float z, float vx, float vy, float vz,
		           float size, float spinOffset, float spawnTime, float lifetime) {
			this.active = true;
			this.x = x; this.y = y; this.z = z;
			this.vx = vx; this.vy = vy; this.vz = vz;
			this.size = size; this.spinOffset = spinOffset;
			this.spawnTime = spawnTime; this.lifetime = lifetime;
		}
	}

	/**
	 * Custom FULL_BRIGHT RenderTypes immune to fog &amp; night darkening ({@code RENDERTYPE_EYES_SHADER},
	 * {@code NO_CULL}, {@code COLOR_WRITE} without depth-buffer occlusion!).
	 */
	private static final class SlashArcRenderTypes extends RenderType {
		private SlashArcRenderTypes() {
			super("frost_slash_dummy", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {});
		}

		static RenderType createBodyType(ResourceLocation tex) {
			return RenderType.create(
				"chroniclekeeps_frost_slash_body",
				DefaultVertexFormat.NEW_ENTITY,
				VertexFormat.Mode.QUADS,
				1536,
				false,
				true,
				RenderType.CompositeState.builder()
					.setShaderState(RENDERTYPE_EYES_SHADER)
					.setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
					.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
					.setCullState(NO_CULL)
					.setWriteMaskState(COLOR_WRITE)
					.setOverlayState(OVERLAY)
					.createCompositeState(false)
			);
		}

		static RenderType createAdditiveCoreType(ResourceLocation tex) {
			return RenderType.create(
				"chroniclekeeps_frost_slash_core",
				DefaultVertexFormat.NEW_ENTITY,
				VertexFormat.Mode.QUADS,
				1536,
				false,
				true,
				RenderType.CompositeState.builder()
					.setShaderState(RENDERTYPE_EYES_SHADER)
					.setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
					.setTransparencyState(LIGHTNING_TRANSPARENCY)
					.setCullState(NO_CULL)
					.setWriteMaskState(COLOR_WRITE)
					.setOverlayState(OVERLAY)
					.createCompositeState(false)
			);
		}
	}
}
