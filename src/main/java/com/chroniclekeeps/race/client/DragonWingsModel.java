package com.chroniclekeeps.race.client;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/**
 * 3-Segment Articulated Dragon Wings anchored flush on the back surface of PlayerModel.body (`z >= 0` root).
 * Features dark obsidian scaled wing-arms, dorsal spines, iconic curved ivory wrist thumb-claw,
 * 4 radiating bone finger spars with ivory claw tips, and 4 exact-UV scalloped crimson leathery membranes.
 *
 * Driven by continuous phase-safe animation with asymmetric power-stroke flapping and zero forward kink/clipping.
 */
public class DragonWingsModel extends EntityModel<AbstractClientPlayer> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("dragon_wings"), "main"
	);

	private final ModelPart leftRoot;
	private final ModelPart leftMid;
	private final ModelPart leftTip;
	private final ModelPart rightRoot;
	private final ModelPart rightMid;
	private final ModelPart rightTip;

	public DragonWingsModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.leftRoot = root.getChild("left_dragon_root");
		this.leftMid = this.leftRoot.getChild("left_dragon_mid");
		this.leftTip = this.leftMid.getChild("left_dragon_tip");
		this.rightRoot = root.getChild("right_dragon_root");
		this.rightMid = this.rightRoot.getChild("right_dragon_mid");
		this.rightTip = this.rightMid.getChild("right_dragon_tip");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		buildDragonSide(root, "left", 1.0F);
		buildDragonSide(root, "right", -1.0F);

		return LayerDefinition.create(mesh, 128, 128);
	}

	private static void buildDragonSide(PartDefinition root, String side, float sign) {
		boolean mirror = sign < 0.0F;

		// =========================================================================
		// 1. MUSCULAR SHOULDER WING-ARM (`z = 0.0..1.85` flush on back, ZERO torso clip!)
		//    + PANEL 1 (Inner Scalloped Crimson Membrane, 8x12 centered on bone midplane z = 0.90)
		// =========================================================================
		CubeListBuilder rootCubes = CubeListBuilder.create();
		// Scapula muscle socket + thick obsidian upper wing-arm (shoulder -> elbow)
		addBoxMirrored(rootCubes, mirror, 0, 0, sign, -0.35F, -1.4F, 0.00F, 7.6F, 2.3F, 1.80F);
		// Raised dorsal ridge scales along top of upper arm
		addBoxMirrored(rootCubes, mirror, 0, 10, sign, 0.9F, -2.15F, 0.35F, 5.4F, 0.95F, 1.05F);
		// Exact UV Panel 1 (u=0, v=32, dx=8, dy=12, dz=0) — double-sided scalloped crimson web!
		addBoxMirrored(rootCubes, mirror, 0, 32, sign, -0.35F, 0.70F, 0.88F, 8.0F, 12.0F, 0.0F);

		PartDefinition wingRoot = root.addOrReplaceChild(
			side + "_dragon_root",
			rootCubes,
			PartPose.offset(sign * 1.80F, 2.55F, 2.30F)
		);

		// =========================================================================
		// 2. ASCENDING FOREARM SPAR + CURVED IVORY WRIST THUMB CLAW + PANEL 2 (10x14)
		// =========================================================================
		CubeListBuilder midCubes = CubeListBuilder.create();
		// Sweeping obsidian forearm spar rising boldly to the high wrist apex
		addBoxMirrored(midCubes, mirror, 0, 4, sign, -0.5F, -1.8F, 0.08F, 9.2F, 2.1F, 1.64F);
		// Forearm dorsal scale ridge
		addBoxMirrored(midCubes, mirror, 0, 10, sign, 1.0F, -2.45F, 0.42F, 6.2F, 0.80F, 0.92F);
		// Exact UV Panel 2 (u=20, v=32, dx=10, dy=14, dz=0) — deep bat-arch scalloped crimson web!
		addBoxMirrored(midCubes, mirror, 20, 32, sign, -0.6F, 0.10F, 0.88F, 10.0F, 14.0F, 0.0F);

		PartDefinition wingMid = wingRoot.addOrReplaceChild(
			side + "_dragon_mid",
			midCubes,
			PartPose.offset(sign * 6.85F, -0.80F, 0.06F)
		);

		// Iconic Curved Ivory Wrist Thumb-Claw crowning the wrist apex!
		CubeListBuilder thumbCubes = CubeListBuilder.create();
		addBoxMirrored(thumbCubes, mirror, 0, 14, sign, -0.80F, -1.4F, 0.14F, 2.0F, 2.3F, 1.52F);
		addBoxMirrored(thumbCubes, mirror, 64, 0, sign, -0.55F, -4.1F, 0.36F, 1.35F, 2.9F, 1.08F);
		addBoxMirrored(thumbCubes, mirror, 72, 4, sign, -0.35F, -5.9F, 0.46F, 0.95F, 2.0F, 0.86F);
		wingMid.addOrReplaceChild(
			side + "_thumb_claw",
			thumbCubes,
			PartPose.offsetAndRotation(sign * 8.15F, -1.4F, 0.0F, 0.04F, 0.0F, sign * -12.0F * Mth.DEG_TO_RAD)
		);

		// Inner downward Finger Spar 1 + Ivory Claw Tip framing the outer edge of Panel 2!
		CubeListBuilder f1Cubes = CubeListBuilder.create();
		addBoxMirrored(f1Cubes, mirror, 0, 16, sign, -0.60F, 0.0F, 0.36F, 1.25F, 13.2F, 1.04F);
		addBoxMirrored(f1Cubes, mirror, 64, 10, sign, -0.45F, 13.0F, 0.46F, 0.95F, 2.4F, 0.84F);
		wingMid.addOrReplaceChild(
			side + "_finger_1",
			f1Cubes,
			PartPose.offsetAndRotation(sign * 8.25F, -0.2F, 0.02F, 0.0F, 0.0F, sign * 6.0F * Mth.DEG_TO_RAD)
		);

		// =========================================================================
		// 3. OUTER WINGTIP FAN: 3 Radiating Clawed Spars + Panels 3 & 4 Crimson Membranes
		// =========================================================================
		CubeListBuilder tipCubes = CubeListBuilder.create();
		// Exact UV Panel 3 (u=48, v=32, dx=13, dy=14, dz=0) — swept tattered outer wingtip membrane!
		addBoxMirrored(tipCubes, mirror, 48, 32, sign, -0.3F, -0.4F, 0.86F, 13.0F, 14.0F, 0.0F);

		PartDefinition wingTip = wingMid.addOrReplaceChild(
			side + "_dragon_tip",
			tipCubes,
			PartPose.offset(sign * 8.25F, -1.30F, 0.04F)
		);

		// Panel 4 (u=84, v=32, dx=10, dy=12, dz=0) stretched cleanly between Finger 3 & Finger 2!
		CubeListBuilder lowerWeb = CubeListBuilder.create();
		addBoxMirrored(lowerWeb, mirror, 84, 32, sign, -0.2F, 0.0F, 0.84F, 10.0F, 12.0F, 0.0F);
		wingTip.addOrReplaceChild(
			side + "_lower_tip_web",
			lowerWeb,
			PartPose.offsetAndRotation(0.0F, 1.0F, 0.0F, 0.0F, 0.0F, sign * 28.0F * Mth.DEG_TO_RAD)
		);

		// Leading-Edge Outer Finger Spar 4 + Curved Ivory Wingtip Claw!
		CubeListBuilder f4Cubes = CubeListBuilder.create();
		addBoxMirrored(f4Cubes, mirror, 0, 0, sign, -0.3F, -0.85F, 0.24F, 11.4F, 1.55F, 1.24F);
		addBoxMirrored(f4Cubes, mirror, 64, 0, sign, 10.9F, -0.70F, 0.38F, 2.5F, 1.15F, 0.96F);
		wingTip.addOrReplaceChild(
			side + "_finger_4",
			f4Cubes,
			PartPose.offsetAndRotation(0.0F, -0.3F, 0.0F, 0.0F, 0.0F, sign * -4.0F * Mth.DEG_TO_RAD)
		);

		// Middle Radiating Finger Spar 3 + Ivory Claw Tip!
		CubeListBuilder f3Cubes = CubeListBuilder.create();
		addBoxMirrored(f3Cubes, mirror, 0, 8, sign, -0.2F, -0.65F, 0.34F, 10.8F, 1.30F, 1.04F);
		addBoxMirrored(f3Cubes, mirror, 64, 8, sign, 10.4F, -0.50F, 0.44F, 2.2F, 1.00F, 0.84F);
		wingTip.addOrReplaceChild(
			side + "_finger_3",
			f3Cubes,
			PartPose.offsetAndRotation(0.0F, 0.4F, 0.0F, 0.0F, 0.0F, sign * 28.0F * Mth.DEG_TO_RAD)
		);

		// Lower Radiating Finger Spar 2 + Ivory Claw Tip!
		CubeListBuilder f2Cubes = CubeListBuilder.create();
		addBoxMirrored(f2Cubes, mirror, 0, 14, sign, -0.2F, -0.60F, 0.38F, 9.8F, 1.25F, 0.98F);
		addBoxMirrored(f2Cubes, mirror, 64, 14, sign, 9.4F, -0.45F, 0.48F, 2.0F, 0.95F, 0.78F);
		wingTip.addOrReplaceChild(
			side + "_finger_2",
			f2Cubes,
			PartPose.offsetAndRotation(0.0F, 0.9F, 0.0F, 0.0F, 0.0F, sign * 56.0F * Mth.DEG_TO_RAD)
		);
	}

	private static void addBoxMirrored(
		CubeListBuilder builder, boolean mirror, int u, int v, float sign,
		float x, float y, float z, float dx, float dy, float dz
	) {
		float rx = sign >= 0.0F ? x : -(x + dx);
		builder.texOffs(u, v).mirror(mirror).addBox(rx, y, z, dx, dy, dz);
	}

	/**
	 * Decisive, powerful articulated draconic wing animation driven by RaceWingAnimState:
	 * - Eliminates forward zig-zag kink (`leftMidY` & `leftTipY` now sweep cleanly backward with the arm!).
	 * - Asymmetric power-stroke curve (`sin(p) + 0.22 * sin(2*p)`) delivers punchy, weighty downstrokes.
	 * - Strictly clamped behind the shoulder plane (`leftRootY <= -0.18F`) + negative `xRot` -> zero body/arm/helmet clipping!
	 */
	public void animateWings(RaceWingAnimState state, boolean hasChestArmor) {
		float zAnchor = hasChestArmor ? 3.25F : 2.30F;
		float yAnchor = Mth.lerp(state.crouchBlend, 2.55F, 2.15F);
		this.leftRoot.z = zAnchor;
		this.rightRoot.z = zAnchor;
		this.leftRoot.y = yAnchor;
		this.rightRoot.y = yAnchor;

		float phase = state.flapPhase;
		// Asymmetric power-stroke shaping: decisive snap on downstroke, heavy recovery lift
		float waveRoot = Mth.sin(phase) + 0.20F * Mth.sin(phase * 2.0F);
		float waveMid = Mth.sin(phase - 0.68F) + 0.16F * Mth.sin((phase - 0.68F) * 2.0F);
		float waveTip = Mth.sin(phase - 1.32F) + 0.14F * Mth.sin((phase - 1.32F) * 2.0F);

		// Base sweep behind torso (idle proud fold -> walk pump -> sprint swept mantle -> massive airborne spread!)
		float groundSweep = 0.62F - state.moveBlend * 0.04F + state.sprintBlend * 0.20F;
		float activeSweep = Mth.lerp(state.airborneBlend, groundSweep, 0.36F);
		activeSweep = Mth.lerp(state.crouchBlend, activeSweep, 0.90F);
		activeSweep = Mth.lerp(state.swimBlend, activeSweep, 1.02F);

		float groundAmpY = 0.075F + state.moveBlend * 0.065F + state.sprintBlend * 0.035F;
		float flapAmpY = Mth.lerp(state.airborneBlend, groundAmpY, 0.17F);
		flapAmpY *= (1.0F - state.crouchBlend * 0.60F) * (1.0F - state.swimBlend * 0.70F);

		// Strictly keep root swept behind back (>= 0.18 rad) so wings NEVER swing forward into arms/camera!
		float leftRootY = -Math.max(0.18F, activeSweep - waveRoot * flapAmpY);

		// Clean backward-curving forearm & wingtip articulation (NO positive forward zig-zag kink!)
		float midSweep = Mth.lerp(state.airborneBlend, 0.16F + state.crouchBlend * 0.18F, 0.04F);
		float midAmpY = Mth.lerp(state.airborneBlend, 0.055F + state.moveBlend * 0.045F, 0.16F) * (1.0F - state.crouchBlend * 0.55F);
		float leftMidY = -(midSweep - waveMid * midAmpY);

		float tipSweep = Mth.lerp(state.airborneBlend, 0.18F + state.crouchBlend * 0.14F, 0.05F);
		float tipAmpY = Mth.lerp(state.airborneBlend, 0.065F + state.moveBlend * 0.055F, 0.21F) * (1.0F - state.crouchBlend * 0.55F);
		float leftTipY = -(tipSweep - waveTip * tipAmpY);

		// High draconic arch when folded, opening boldly outward & driving heavy vertical downstrokes in flight!
		float rootLiftBase = Mth.lerp(state.airborneBlend, -0.20F, -0.28F);
		rootLiftBase = Mth.lerp(state.crouchBlend, rootLiftBase, 0.04F);
		float liftAmpZ = Mth.lerp(state.airborneBlend, 0.045F + state.moveBlend * 0.045F, 0.20F) * (1.0F - state.crouchBlend * 0.55F);
		float leftRootZ = rootLiftBase + waveRoot * liftAmpZ;

		float leftMidZ = Mth.lerp(state.airborneBlend, -0.44F, -0.28F)
			+ state.crouchBlend * 0.12F
			+ waveMid * Mth.lerp(state.airborneBlend, 0.04F, 0.16F);

		float leftTipZ = Mth.lerp(state.airborneBlend, 0.52F, 0.30F)
			- state.crouchBlend * 0.08F
			+ waveTip * Mth.lerp(state.airborneBlend, 0.05F, 0.20F);

		// Negative xRot angles the upper wing-arm & wrist thumb-claw cleanly back away from helmet/head!
		float pitchBack = -0.07F - state.sprintBlend * 0.09F - state.crouchBlend * 0.16F - state.airborneBlend * 0.05F;

		this.leftRoot.xRot = pitchBack;
		this.leftRoot.yRot = leftRootY;
		this.leftRoot.zRot = leftRootZ;

		this.leftMid.xRot = 0.0F;
		this.leftMid.yRot = leftMidY;
		this.leftMid.zRot = leftMidZ;

		this.leftTip.xRot = 0.0F;
		this.leftTip.yRot = leftTipY;
		this.leftTip.zRot = leftTipZ;

		this.rightRoot.xRot = pitchBack;
		this.rightRoot.yRot = -leftRootY;
		this.rightRoot.zRot = -leftRootZ;

		this.rightMid.xRot = 0.0F;
		this.rightMid.yRot = -leftMidY;
		this.rightMid.zRot = -leftMidZ;

		this.rightTip.xRot = 0.0F;
		this.rightTip.yRot = -leftTipY;
		this.rightTip.zRot = -leftTipZ;
	}

	@Override
	public void setupAnim(AbstractClientPlayer entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		RaceWingAnimState state = RaceWingAnimState.sampleAndAdvance(entity, com.chroniclekeeps.race.RaceType.DRAGONBORN, true, limbSwingAmount, ageInTicks);
		animateWings(state, false);
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
		this.leftRoot.render(poseStack, buffer, packedLight, packedOverlay, color);
		this.rightRoot.render(poseStack, buffer, packedLight, packedOverlay, color);
	}
}
