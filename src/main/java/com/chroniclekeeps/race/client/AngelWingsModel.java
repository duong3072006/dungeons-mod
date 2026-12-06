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
 * 3-Segment Articulated Feathered Angel Wings (root -> mid -> tip) anchored cleanly to the back surface
 * of PlayerModel.body (`z >= 0` local geometry so the root never pierces torso or chestplate armor).
 *
 * Features distinct 3-tier Z-layered plumage (upper sunlit ivory coverts -> sweeping white-cream flight blades
 * -> warm golden inner under-plumes) driven by frame-rate independent continuous phase animation.
 */
public class AngelWingsModel extends EntityModel<AbstractClientPlayer> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("angel_wings"), "main"
	);

	private final ModelPart leftRoot;
	private final ModelPart leftMid;
	private final ModelPart leftTip;
	private final ModelPart rightRoot;
	private final ModelPart rightMid;
	private final ModelPart rightTip;

	public AngelWingsModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.leftRoot = root.getChild("left_wing_root");
		this.leftMid = this.leftRoot.getChild("left_wing_mid");
		this.leftTip = this.leftMid.getChild("left_wing_tip");
		this.rightRoot = root.getChild("right_wing_root");
		this.rightMid = this.rightRoot.getChild("right_wing_mid");
		this.rightTip = this.rightMid.getChild("right_wing_tip");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		buildWingSide(root, "left", 1.0F);
		buildWingSide(root, "right", -1.0F);

		return LayerDefinition.create(mesh, 128, 128);
	}

	private static void buildWingSide(PartDefinition root, String side, float sign) {
		boolean mirror = sign < 0.0F;

		// =========================================================================
		// 1. INNER SHOULDER MANTLE (3-tier Z depth: z >= 0.0 so ZERO torso clipping!)
		//    Pivot sits flush on player scapula (x = ±1.75, y = 2.45, z = 2.30 / 3.20 armor)
		// =========================================================================
		CubeListBuilder rootCubes = CubeListBuilder.create();
		// Scapula anchor feather tuft & thick curved ivory upper arch (rear outer layer: z = 0.0..1.55)
		addBoxMirrored(rootCubes, mirror, 0, 0, sign, -0.35F, -1.5F, 0.00F, 4.7F, 3.5F, 1.55F);
		addBoxMirrored(rootCubes, mirror, 0, 8, sign, 3.3F, -3.3F, 0.10F, 4.5F, 3.3F, 1.35F);
		// Layer 1 (rear-most raised covert shingle row for crisp 3D step relief: z = 0.72..1.62)
		addBoxMirrored(rootCubes, mirror, 0, 18, sign, 0.2F, 1.2F, 0.72F, 6.9F, 2.5F, 0.90F);
		// Layer 3 (warm golden-cream inner under-plume shelf: z = 0.05..0.55)
		addBoxMirrored(rootCubes, mirror, 64, 0, sign, 0.3F, 1.7F, 0.05F, 6.7F, 3.4F, 0.50F);
		// Layer 2 (5 stepped secondary flight feathers hanging cleanly between layers: z = 0.32..1.00)
		addBoxMirrored(rootCubes, mirror, 0, 32, sign, 0.2F, 2.2F, 0.32F, 1.70F, 6.2F, 0.68F);
		addBoxMirrored(rootCubes, mirror, 8, 32, sign, 1.65F, 1.5F, 0.34F, 1.72F, 7.6F, 0.68F);
		addBoxMirrored(rootCubes, mirror, 16, 32, sign, 3.05F, 0.7F, 0.36F, 1.75F, 8.8F, 0.68F);
		addBoxMirrored(rootCubes, mirror, 24, 32, sign, 4.45F, -0.2F, 0.38F, 1.80F, 9.8F, 0.68F);
		addBoxMirrored(rootCubes, mirror, 32, 32, sign, 5.85F, -1.1F, 0.40F, 1.80F, 10.6F, 0.68F);

		PartDefinition wingRoot = root.addOrReplaceChild(
			side + "_wing_root",
			rootCubes,
			PartPose.offset(sign * 1.75F, 2.45F, 2.30F)
		);

		// =========================================================================
		// 2. MID-WING CRESCENT ARCH + OVERLAPPING COVERTS + 5 FANNED PRIMARY BLADES
		// =========================================================================
		CubeListBuilder midCubes = CubeListBuilder.create();
		// Upper leading feather ridge
		addBoxMirrored(midCubes, mirror, 0, 12, sign, -0.6F, -2.5F, 0.12F, 8.2F, 2.8F, 1.28F);
		// Raised outer covert row (catches light cleanly above primary roots!)
		addBoxMirrored(midCubes, mirror, 0, 22, sign, -0.2F, 0.0F, 0.72F, 7.4F, 2.7F, 0.82F);
		// Recessed warm gold underside covert row
		addBoxMirrored(midCubes, mirror, 64, 14, sign, 0.0F, 0.3F, 0.08F, 7.2F, 3.2F, 0.50F);

		PartDefinition wingMid = wingRoot.addOrReplaceChild(
			side + "_wing_mid",
			midCubes,
			PartPose.offset(sign * 6.95F, -2.75F, 0.12F)
		);

		float[][] midFeathers = {
			// {x, y, width, length, zRotDeg}
			{ 0.1F, 1.5F, 1.80F, 9.6F,   6.0F },
			{ 1.6F, 0.7F, 1.85F, 10.6F,  1.0F },
			{ 3.1F, -0.1F, 1.85F, 11.4F, -4.0F },
			{ 4.6F, -0.9F, 1.85F, 11.8F, -10.0F },
			{ 6.0F, -1.7F, 1.80F, 11.2F, -16.0F }
		};
		for (int i = 0; i < midFeathers.length; i++) {
			float[] m = midFeathers[i];
			CubeListBuilder fb = CubeListBuilder.create();
			addBoxMirrored(fb, mirror, 4 + i * 8, 40, sign, -m[2] * 0.5F, 0.0F, 0.32F, m[2], m[3], 0.65F);
			wingMid.addOrReplaceChild(
				side + "_mid_feather_" + i,
				fb,
				PartPose.offsetAndRotation(sign * m[0], m[1], 0.0F, 0.0F, 0.0F, sign * m[4] * Mth.DEG_TO_RAD)
			);
		}

		// =========================================================================
		// 3. OUTER RADIANT FLIGHT PINIONS (7 stepped individual soaring feathers)
		// =========================================================================
		CubeListBuilder tipBridge = CubeListBuilder.create();
		addBoxMirrored(tipBridge, mirror, 0, 16, sign, -1.0F, -2.4F, 0.22F, 3.8F, 2.5F, 0.98F);
		addBoxMirrored(tipBridge, mirror, 64, 24, sign, -0.6F, 0.0F, 0.62F, 3.2F, 2.6F, 0.68F);
		PartDefinition wingTip = wingMid.addOrReplaceChild(
			side + "_wing_tip",
			tipBridge,
			PartPose.offset(sign * 6.8F, -1.7F, 0.10F)
		);

		float[][] tipSpecs = {
			// {xOff, yOff, len, height, zRotDeg}
			{ -0.4F, -2.0F, 11.0F, 1.78F, -26.0F },
			{ -0.2F, -0.8F, 10.2F, 1.76F, -16.0F },
			{ -0.1F,  0.5F,  9.3F, 1.74F,  -6.0F },
			{ -0.1F,  1.8F,  8.3F, 1.72F,   4.0F },
			{ -0.2F,  3.1F,  7.1F, 1.68F,  14.0F },
			{ -0.4F,  4.3F,  5.9F, 1.64F,  24.0F },
			{ -0.6F,  5.4F,  4.6F, 1.60F,  34.0F }
		};
		for (int i = 0; i < tipSpecs.length; i++) {
			float[] s = tipSpecs[i];
			CubeListBuilder fb = CubeListBuilder.create();
			// Alternate subtle Z stagger (+0.08 / 0.0) so adjacent soaring feathers read cleanly in 3D!
			float zLayer = 0.34F + (i % 2) * 0.12F;
			addBoxMirrored(fb, mirror, 64, 64 + i * 8, sign, 0.0F, -s[3] * 0.5F, zLayer, s[2], s[3], 0.62F);
			wingTip.addOrReplaceChild(
				side + "_tip_feather_" + i,
				fb,
				PartPose.offsetAndRotation(sign * s[0], s[1], 0.0F, 0.0F, 0.0F, sign * s[4] * Mth.DEG_TO_RAD)
			);
		}
	}

	private static void addBoxMirrored(
		CubeListBuilder builder, boolean mirror, int u, int v, float sign,
		float x, float y, float z, float dx, float dy, float dz
	) {
		float rx = sign >= 0.0F ? x : -(x + dx);
		builder.texOffs(u, v).mirror(mirror).addBox(rx, y, z, dx, dy, dz);
	}

	/**
	 * Smooth, phase-continuous angelic wing animation driven by RaceWingAnimState:
	 * - Never swings forward past the shoulder plane (`leftRoot.yRot <= -0.18F`) -> zero arm/helmet clipping!
	 * - Negative `xRot` keeps the upper wing arch tilted cleanly behind the head/shoulders in all poses.
	 * - Rhythmic graceful idle breathing, fluid stride sweep, sleek crouch tuck, and wide buoyant soaring beats.
	 */
	public void animateWings(RaceWingAnimState state, boolean hasChestArmor) {
		float zAnchor = hasChestArmor ? 3.20F : 2.30F;
		float yAnchor = Mth.lerp(state.crouchBlend, 2.45F, 2.05F);
		this.leftRoot.z = zAnchor;
		this.rightRoot.z = zAnchor;
		this.leftRoot.y = yAnchor;
		this.rightRoot.y = yAnchor;

		float phase = state.flapPhase;
		float waveRoot = Mth.sin(phase);
		float waveMid = Mth.sin(phase - 0.62F);
		float waveTip = Mth.sin(phase - 1.24F);

		// Compute back-sweep angle (positive magnitude = swept behind back; applied negative on Left, positive on Right)
		float groundSweep = 0.54F - state.moveBlend * 0.05F + state.sprintBlend * 0.22F;
		float activeSweep = Mth.lerp(state.airborneBlend, groundSweep, 0.34F);
		activeSweep = Mth.lerp(state.crouchBlend, activeSweep, 0.84F);
		activeSweep = Mth.lerp(state.swimBlend, activeSweep, 0.98F);

		// Rhythmic flap amplitude (clear serene idle beat -> lively walk -> broad buoyant airborne beat)
		float groundAmpY = 0.10F + state.moveBlend * 0.06F + state.sprintBlend * 0.03F;
		float flapAmpY = Mth.lerp(state.airborneBlend, groundAmpY, 0.16F);
		flapAmpY *= (1.0F - state.crouchBlend * 0.55F) * (1.0F - state.swimBlend * 0.65F);

		// Strictly clamp sweep >= 0.18 rad (~10.5° behind shoulder plane) so wings NEVER clip arms/shoulders!
		float leftRootY = -Math.max(0.18F, activeSweep - waveRoot * flapAmpY);

		// Mid & tip follow backward organically with cascading feather-whip lag (never bending forward!)
		float midSweepBase = Mth.lerp(state.airborneBlend, 0.18F + state.crouchBlend * 0.14F, 0.08F);
		float midAmpY = Mth.lerp(state.airborneBlend, 0.07F + state.moveBlend * 0.04F, 0.15F) * (1.0F - state.crouchBlend * 0.5F);
		float leftMidY = -Math.max(0.02F, midSweepBase - waveMid * midAmpY);

		float tipSweepBase = Mth.lerp(state.airborneBlend, 0.14F + state.crouchBlend * 0.10F, 0.06F);
		float tipAmpY = Mth.lerp(state.airborneBlend, 0.08F + state.moveBlend * 0.05F, 0.20F) * (1.0F - state.crouchBlend * 0.5F);
		float leftTipY = -(tipSweepBase - waveTip * tipAmpY);

		// Vertical wingbeat lift (negative zRot on Left = lifted upward gracefully!)
		float baseLift = Mth.lerp(state.airborneBlend, -0.14F, -0.26F);
		baseLift = Mth.lerp(state.crouchBlend, baseLift, 0.06F);
		float liftAmpZ = Mth.lerp(state.airborneBlend, 0.055F + state.moveBlend * 0.035F, 0.17F) * (1.0F - state.crouchBlend * 0.5F);
		float leftRootZ = baseLift + waveRoot * liftAmpZ;

		float leftMidZ = Mth.lerp(state.airborneBlend, -0.12F, -0.10F) + waveMid * Mth.lerp(state.airborneBlend, 0.04F, 0.15F);
		float leftTipZ = Mth.lerp(state.airborneBlend, -0.08F, -0.06F) + waveTip * Mth.lerp(state.airborneBlend, 0.05F, 0.19F);

		// Negative xRot tilts upper wing arch gently AWAY from head/helmet & stays aligned during crouch/sprint!
		float pitchBack = -0.06F - state.sprintBlend * 0.08F - state.crouchBlend * 0.14F - state.airborneBlend * 0.04F;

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
		RaceWingAnimState state = RaceWingAnimState.sampleAndAdvance(entity, com.chroniclekeeps.race.RaceType.ANGEL, true, limbSwingAmount, ageInTicks);
		animateWings(state, false);
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
		this.leftRoot.render(poseStack, buffer, packedLight, packedOverlay, color);
		this.rightRoot.render(poseStack, buffer, packedLight, packedOverlay, color);
	}
}
