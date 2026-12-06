package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.WytherBossEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;

/**
 * Blockbench-faithful 3D model for Wyther Evolution Stage 2 (128x128 UV texture):
 * - Sleek central crowned skull (9x6x8 cranium, recessed mandible, swept-back 5-prong crown, single swept temple horns)
 * - Outward-angled armored shoulder skulls (~60° outward, sloped down over dual arm sockets) with cool icy steel-blue
 *   visor helms, side armor ribs, recessed chins, and bold 3-prong swept-back curved pauldron horns
 * - Compact stepped obsidian chest collar (with lighter charcoal top shelf), narrow crisp 5-pair open ribcage over a
 *   deep recessed thoracic spine, 3D dark lower-rib prongs, slim lumbar spine, open sculpted hip-wing pelvis & floating tail
 * - Four gaunt skeletal arms (squared outer elbows, 45°-diamond inner elbows) with palms-inward hands & 4 widely-splayed
 *   3-segment curved claws
 */
public class WytherBossModel extends HierarchicalModel<WytherBossEntity> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("wyther_boss"), "main"
	);

	private final ModelPart root;
	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart jaw;
	private final ModelPart shoulderSkullLeft;
	private final ModelPart shoulderSkullRight;
	private final ModelPart lowerSpine;
	private final ModelPart tail;
	private final ModelPart backShroudLeft;
	private final ModelPart backShroudRight;

	private final ModelPart outerArmLeft;
	private final ModelPart outerForearmLeft;
	private final ModelPart outerHandLeft;
	private final ModelPart outerArmRight;
	private final ModelPart outerForearmRight;
	private final ModelPart outerHandRight;

	private final ModelPart innerArmLeft;
	private final ModelPart innerForearmLeft;
	private final ModelPart innerHandLeft;
	private final ModelPart innerArmRight;
	private final ModelPart innerForearmRight;
	private final ModelPart innerHandRight;
	private final ModelPart[] animatedParts;

	public WytherBossModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.root = root;
		this.body = root.getChild("body");
		this.head = this.body.getChild("head");
		this.jaw = this.head.getChild("jaw");
		this.shoulderSkullLeft = this.body.getChild("shoulder_skull_left");
		this.shoulderSkullRight = this.body.getChild("shoulder_skull_right");
		this.lowerSpine = this.body.getChild("lower_spine");
		this.tail = this.lowerSpine.getChild("pelvis").getChild("tail");
		this.backShroudLeft = this.body.getChild("back_shroud_left");
		this.backShroudRight = this.body.getChild("back_shroud_right");

		this.outerArmLeft = this.body.getChild("outer_arm_left");
		this.outerForearmLeft = this.outerArmLeft.getChild("forearm");
		this.outerHandLeft = this.outerForearmLeft.getChild("hand");

		this.outerArmRight = this.body.getChild("outer_arm_right");
		this.outerForearmRight = this.outerArmRight.getChild("forearm");
		this.outerHandRight = this.outerForearmRight.getChild("hand");

		this.innerArmLeft = this.body.getChild("inner_arm_left");
		this.innerForearmLeft = this.innerArmLeft.getChild("forearm");
		this.innerHandLeft = this.innerForearmLeft.getChild("hand");

		this.innerArmRight = this.body.getChild("inner_arm_right");
		this.innerForearmRight = this.innerArmRight.getChild("forearm");
		this.innerHandRight = this.innerForearmRight.getChild("hand");

		// Reset only the 21 actually-animated parts per frame (zero Stream allocation across 112 parts!)
		this.animatedParts = new ModelPart[] {
			this.body, this.head, this.jaw,
			this.shoulderSkullLeft, this.shoulderSkullRight,
			this.lowerSpine, this.tail, this.backShroudLeft, this.backShroudRight,
			this.outerArmLeft, this.outerForearmLeft, this.outerHandLeft,
			this.outerArmRight, this.outerForearmRight, this.outerHandRight,
			this.innerArmLeft, this.innerForearmLeft, this.innerHandLeft,
			this.innerArmRight, this.innerForearmRight, this.innerHandRight
		};
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Upper torso pivot floating cleanly inside the hovering hitbox
		PartDefinition body = root.addOrReplaceChild(
			"body",
			CubeListBuilder.create()
				// Compact jet-obsidian lower chest overhang right above ribcage (10x3x7)
				.texOffs(0, 34).addBox(-5.0f, -0.5f, -3.7f, 10.0f, 3.0f, 7.0f, new CubeDeformation(0.25f, -0.25f, 0.0f))
				// Stepped upper chest collar shelf with lighter charcoal top bevel (10x3x6)
				.texOffs(38, 34).addBox(-5.0f, -3.1f, -2.7f, 10.0f, 3.0f, 6.0f, new CubeDeformation(0.0f, -0.15f, 0.0f))
				// Hunched rear upper-back trapezius hump rising behind the central neck (9x4x5)
				.texOffs(74, 34).addBox(-4.5f, -5.4f, 0.6f, 9.0f, 4.0f, 5.0f)
				// Recessed dark shoulder-socket struts (hidden deep behind chest notch so shoulders read cleanly!)
				.texOffs(0, 34).addBox(-9.0f, -0.4f, -0.2f, 4.0f, 2.2f, 3.4f)
				.texOffs(0, 34).addBox(5.0f, -0.4f, -0.2f, 4.0f, 2.2f, 3.4f)
				// Slim thoracic spine deeply RECESSED inside the ribcage cavity (not flush with front ribs!)
				.texOffs(30, 50).addBox(-1.5f, 1.8f, 1.0f, 3.0f, 14.0f, 3.0f, new CubeDeformation(-0.25f, 0.0f, -0.25f)),
			PartPose.offset(0.0f, -17.0f, 0.0f)
		);

		// === SLEEK COMPACT 5-PAIR OPEN RIBCAGE WITH DEEP HOLLOW STERNUM GAP & 3D LOWER PRONGS ===
		CubeListBuilder ribs = CubeListBuilder.create();
		for (int i = 0; i < 5; i++) {
			float ry = 2.8f + i * 2.15f;
			float inset = (i == 0 || i == 4) ? 0.45f : 0.0f;
			float rz = -3.3f + (i == 4 ? 0.35f : 0.0f);
			// Crisp thin horizontal ribs (4.6w x 1.15h x 5.6d) leaving a deep 2.2px hollow center sternum gap
			ribs.texOffs(0, 50).addBox(-5.9f + inset * 0.5f, ry, rz, 5.0f, 1.0f, 6.0f, new CubeDeformation(-0.2f - inset * 0.5f, 0.08f, -0.2f));
			ribs.texOffs(0, 50).mirror().addBox(0.9f - inset * 0.5f, ry, rz, 5.0f, 1.0f, 6.0f, new CubeDeformation(-0.2f - inset * 0.5f, 0.08f, -0.2f)).mirror(false);
		}
		// 3D dark vertical lower-rib prongs framing the open underside of the ribcage (replaces flat front curtains!)
		float[] prongZ = { -1.6f, 0.3f, 2.1f };
		float[] prongX = { 4.8f, 5.1f, 4.4f };
		for (int p = 0; p < prongZ.length; p++) {
			ribs.texOffs(24, 50).addBox(-prongX[p] - 0.5f, 11.8f, prongZ[p], 1.0f, 4.0f, 1.0f, new CubeDeformation(0.05f, p == 1 ? 0.3f : -0.2f, 0.05f));
			ribs.texOffs(24, 50).addBox(prongX[p] - 0.5f, 11.8f, prongZ[p], 1.0f, 4.0f, 1.0f, new CubeDeformation(0.05f, p == 1 ? 0.3f : -0.2f, 0.05f));
		}
		// Two shorter inner floating false-rib tips framing the lower sternum
		ribs.texOffs(24, 50).addBox(-2.9f, 12.2f, -2.0f, 1.0f, 3.2f, 1.0f);
		ribs.texOffs(24, 50).addBox(1.9f, 12.2f, -2.0f, 1.0f, 3.2f, 1.0f);
		body.addOrReplaceChild("ribcage", ribs, PartPose.ZERO);

		// === SLIM EXPOSED LUMBAR SPINE -> SCULPTED SKELETAL HIP-WING PELVIS -> FLOATING WITHER TAIL ===
		PartDefinition lowerSpine = body.addOrReplaceChild(
			"lower_spine",
			CubeListBuilder.create()
				.texOffs(30, 50).addBox(-1.5f, 0.0f, -1.5f, 3.0f, 8.6f, 3.0f, new CubeDeformation(-0.3f, 0.0f, -0.3f)),
			PartPose.offset(0.0f, 15.0f, 1.4f)
		);

		PartDefinition pelvis = lowerSpine.addOrReplaceChild(
			"pelvis",
			CubeListBuilder.create()
				// Sculpted central skeletal sacrum shield (6x5x3, open on left/right bottom!)
				.texOffs(44, 50).addBox(-3.0f, 0.0f, -1.6f, 6.0f, 5.0f, 3.0f)
				// Tapered lower sacrum tip
				.texOffs(44, 50).addBox(-2.0f, 4.5f, -1.1f, 4.0f, 2.2f, 2.2f),
			PartPose.offset(0.0f, 7.8f, -0.3f)
		);
		// Left & right flared skeletal hip-wing guards (distinct gap between sacrum and outer hip wings!)
		pelvis.addOrReplaceChild(
			"hip_wing_left",
			CubeListBuilder.create().texOffs(64, 50).addBox(-1.5f, 0.0f, -1.5f, 3.0f, 7.0f, 3.0f, new CubeDeformation(0.1f, 0.0f, -0.2f)),
			PartPose.offsetAndRotation(4.2f, 0.2f, 0.0f, -0.10f, 0.18f, -0.14f)
		);
		pelvis.addOrReplaceChild(
			"hip_wing_right",
			CubeListBuilder.create().texOffs(64, 50).mirror().addBox(-1.5f, 0.0f, -1.5f, 3.0f, 7.0f, 3.0f, new CubeDeformation(0.1f, 0.0f, -0.2f)),
			PartPose.offsetAndRotation(-4.2f, 0.2f, 0.0f, -0.10f, -0.18f, 0.14f)
		);
		// Tattered alpha-cutout outer hip wisps draping beside the hip wings
		pelvis.addOrReplaceChild(
			"hip_plate_left",
			CubeListBuilder.create().texOffs(24, 78).addBox(-3.0f, 0.0f, -0.5f, 6.0f, 9.0f, 1.0f),
			PartPose.offsetAndRotation(5.6f, 1.0f, 0.0f, -0.16f, Mth.HALF_PI, 0.0f)
		);
		pelvis.addOrReplaceChild(
			"hip_plate_right",
			CubeListBuilder.create().texOffs(24, 78).mirror().addBox(-3.0f, 0.0f, -0.5f, 6.0f, 9.0f, 1.0f),
			PartPose.offsetAndRotation(-5.6f, 1.0f, 0.0f, -0.16f, -Mth.HALF_PI, 0.0f)
		);

		pelvis.addOrReplaceChild(
			"tail",
			CubeListBuilder.create()
				.texOffs(42, 78).addBox(-2.0f, 0.0f, -1.0f, 4.0f, 8.0f, 2.0f)
				.texOffs(42, 78).addBox(-1.5f, 6.2f, 0.3f, 3.0f, 6.2f, 2.0f, new CubeDeformation(-0.25f)),
			PartPose.offsetAndRotation(0.0f, 5.2f, 0.4f, 0.24f, 0.0f, 0.0f)
		);

		// === LAYERED TATTERED GHOSTLY BACK SHROUD / SHADOW WING-CAPE ===
		body.addOrReplaceChild(
			"back_shroud_left",
			CubeListBuilder.create()
				.texOffs(0, 78).addBox(-1.0f, 0.0f, 0.0f, 10.0f, 20.0f, 1.0f)
				.texOffs(0, 78).addBox(2.2f, 2.4f, 1.5f, 10.0f, 20.0f, 1.0f),
			PartPose.offsetAndRotation(2.0f, -2.2f, 5.2f, 0.44f, 0.24f, -0.18f)
		);
		body.addOrReplaceChild(
			"back_shroud_right",
			CubeListBuilder.create()
				.texOffs(0, 78).mirror().addBox(-9.0f, 0.0f, 0.0f, 10.0f, 20.0f, 1.0f)
				.texOffs(0, 78).mirror().addBox(-12.2f, 2.4f, 1.5f, 10.0f, 20.0f, 1.0f),
			PartPose.offsetAndRotation(-2.0f, -2.2f, 5.2f, 0.44f, -0.24f, 0.18f)
		);

		// === CENTRAL CROWNED SKULL (SLEEK 9x6x8 CRANIUM + SWEPT-BACK CROWN + SINGLE TEMPLE HORNS + RECESSED JAW) ===
		PartDefinition head = body.addOrReplaceChild(
			"head",
			CubeListBuilder.create()
				// Compact dark cervical neck column
				.texOffs(30, 50).addBox(-1.5f, -3.2f, -1.2f, 3.0f, 4.0f, 3.0f, new CubeDeformation(-0.15f))
				// Main blocky skeletal cranium (9x6x8 — crisp 2x2 pastel sakura-pink eyes & 1x2 nose)
				.texOffs(0, 0).addBox(-4.5f, -9.0f, -4.4f, 9.0f, 6.0f, 8.0f)
				// Tight brow/crown base cap wrapping the upper cranium (exact 9x2x8 UV)
				.texOffs(58, 0).addBox(-4.5f, -10.5f, -4.4f, 9.0f, 2.0f, 8.0f, new CubeDeformation(0.2f, 0.0f, 0.15f)),
			PartPose.offset(0.0f, -2.4f, -1.6f)
		);

		// Recessed narrow lower mandible (exact 5x3x5 UV, hinges open cleanly during attacks)
		head.addOrReplaceChild(
			"jaw",
			CubeListBuilder.create()
				.texOffs(36, 0).addBox(-2.5f, -0.25f, -3.6f, 5.0f, 3.0f, 5.0f, new CubeDeformation(0.0f, -0.25f, 0.0f)),
			PartPose.offset(0.0f, -3.0f, -0.4f)
		);

		// 5-Prong Swept-Back Jagged Bone Crown (negative xRot sweeps backward matching Sketchfab!)
		PartDefinition crownCenter = head.addOrReplaceChild("crown_center",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.9f, -3.6f, -0.9f, 1.8f, 3.8f, 1.8f),
			PartPose.offsetAndRotation(0.0f, -10.2f, -3.2f, -0.24f, 0.0f, 0.0f));
		crownCenter.addOrReplaceChild("tip",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.7f, -3.0f, -0.7f, 1.4f, 3.2f, 1.4f),
			PartPose.offsetAndRotation(0.0f, -3.3f, 0.0f, -0.22f, 0.0f, 0.0f));

		PartDefinition crownInnerL = head.addOrReplaceChild("crown_inner_l",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.85f, -3.2f, -0.85f, 1.7f, 3.4f, 1.7f),
			PartPose.offsetAndRotation(2.5f, -10.1f, -2.5f, -0.28f, 0.0f, 0.30f));
		crownInnerL.addOrReplaceChild("tip",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.65f, -2.6f, -0.65f, 1.3f, 2.8f, 1.3f),
			PartPose.offsetAndRotation(0.0f, -2.9f, 0.0f, -0.22f, 0.0f, 0.10f));

		PartDefinition crownInnerR = head.addOrReplaceChild("crown_inner_r",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.85f, -3.2f, -0.85f, 1.7f, 3.4f, 1.7f),
			PartPose.offsetAndRotation(-2.5f, -10.1f, -2.5f, -0.28f, 0.0f, -0.30f));
		crownInnerR.addOrReplaceChild("tip",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.65f, -2.6f, -0.65f, 1.3f, 2.8f, 1.3f),
			PartPose.offsetAndRotation(0.0f, -2.9f, 0.0f, -0.22f, 0.0f, -0.10f));

		head.addOrReplaceChild("crown_outer_l",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.75f, -3.4f, -0.75f, 1.5f, 3.6f, 1.5f),
			PartPose.offsetAndRotation(4.1f, -9.8f, -1.0f, -0.36f, 0.0f, 0.54f));
		head.addOrReplaceChild("crown_outer_r",
			CubeListBuilder.create().texOffs(94, 0).addBox(-0.75f, -3.4f, -0.75f, 1.5f, 3.6f, 1.5f),
			PartPose.offsetAndRotation(-4.1f, -9.8f, -1.0f, -0.36f, 0.0f, -0.54f));

		// Single sleek swept-back temple horn per side
		head.addOrReplaceChild("ear_horn_l",
			CubeListBuilder.create().texOffs(104, 0).addBox(0.0f, -0.75f, -0.75f, 4.0f, 1.5f, 1.5f),
			PartPose.offsetAndRotation(4.2f, -7.8f, 0.4f, 0.0f, -0.46f, -0.28f));
		head.addOrReplaceChild("ear_horn_r",
			CubeListBuilder.create().texOffs(104, 0).mirror().addBox(-4.0f, -0.75f, -0.75f, 4.0f, 1.5f, 1.5f),
			PartPose.offsetAndRotation(-4.2f, -7.8f, 0.4f, 0.0f, 0.46f, 0.28f));

		// === TWO OUTWARD-FACING ARMORED SHOULDER SKULLS WITH BOLD SWEPT STEEL-BLUE CRESTS ===
		buildShoulderSkull(body, "shoulder_skull_left", 8.8f, -1.2f, -0.2f, 1.0f);
		buildShoulderSkull(body, "shoulder_skull_right", -8.8f, -1.2f, -0.2f, -1.0f);

		// === FOUR GAUNT SLIM SKELETAL ARMS & WIDELY-SPLAYED 3-SEGMENT CLAWS ===
		// Outer / forward primary arms (slender 2.4px shafts, squared elbow cuffs, emerging right under shoulder skulls)
		buildSkeletalArm(body, "outer_arm_left", 9.6f, 2.2f, -0.5f, 11.2f, 10.6f, false, 1.0f);
		buildSkeletalArm(body, "outer_arm_right", -9.6f, 2.2f, -0.5f, 11.2f, 10.6f, false, -1.0f);

		// Inner / rear secondary arms (slender 2.3px shafts, 45°-diamond elbows, clean air gap beside narrow ribcage)
		buildSkeletalArm(body, "inner_arm_left", 7.1f, 3.0f, 2.3f, 10.2f, 9.8f, true, 1.0f);
		buildSkeletalArm(body, "inner_arm_right", -7.1f, 3.0f, 2.3f, 10.2f, 9.8f, true, -1.0f);

		return LayerDefinition.create(mesh, 128, 128);
	}

	/**
	 * Builds each shoulder skull facing outward (~60° yaw) and draped down over the shoulder socket,
	 * crowned with a symmetrical 3-prong swept-back icy steel-blue crest (curving inward toward the central head!).
	 */
	private static void buildShoulderSkull(PartDefinition body, String name, float x, float y, float z, float side) {
		PartDefinition skull = body.addOrReplaceChild(
			name,
			CubeListBuilder.create()
				// Low-profile obsidian lower skull (exact 7x4x7 UV) with soft dusty rose-peach 2x2 eyes
				.texOffs(0, 18).addBox(-3.5f, -1.2f, -3.5f, 7.0f, 4.0f, 7.0f)
				// Tight beveled icy steel-blue armored pauldron helm cap (exact 8x2x8 UV)
				.texOffs(30, 18).addBox(-4.0f, -3.0f, -4.0f, 8.0f, 2.0f, 8.0f, new CubeDeformation(-0.2f, 0.0f, -0.2f)),
			// Rotate ~60° outward so face looks outward-forward, sloped steeply like warrior pauldrons!
			PartPose.offsetAndRotation(x, y, z, 0.14f, side * -1.05f, side * 0.42f)
		);

		// Recessed lower mandible/chin tucked beneath the eyes with subtle rosy hinge corner
		skull.addOrReplaceChild(
			"chin",
			CubeListBuilder.create().texOffs(112, 18).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 2.0f, 4.0f, new CubeDeformation(0.2f, -0.25f, 0.1f)),
			PartPose.offset(0.0f, 2.3f, -0.6f)
		);

		// Angled overhanging steel-blue visor brow plate shadowing the eyes
		skull.addOrReplaceChild(
			"visor_brow",
			CubeListBuilder.create().texOffs(64, 18).addBox(-4.0f, -0.5f, -1.8f, 8.0f, 1.0f, 2.0f, new CubeDeformation(-0.15f, 0.12f, 0.05f)),
			PartPose.offsetAndRotation(0.0f, -1.9f, -2.8f, 0.24f, 0.0f, 0.0f)
		);

		// Layered steel-blue temple armor plates hugging left & right cheeks of the shoulder skull
		skull.addOrReplaceChild(
			"side_plate_l",
			CubeListBuilder.create().texOffs(96, 18).addBox(-1.0f, -1.5f, -3.0f, 2.0f, 3.0f, 6.0f, new CubeDeformation(-0.25f, -0.15f, -0.2f)),
			PartPose.offsetAndRotation(3.5f, -1.6f, 0.2f, 0.0f, 0.0f, 0.34f)
		);
		skull.addOrReplaceChild(
			"side_plate_r",
			CubeListBuilder.create().texOffs(96, 18).mirror().addBox(-1.0f, -1.5f, -3.0f, 2.0f, 3.0f, 6.0f, new CubeDeformation(-0.25f, -0.15f, -0.2f)),
			PartPose.offsetAndRotation(-3.5f, -1.6f, 0.2f, 0.0f, 0.0f, -0.34f)
		);

		// 3 BOLD 2-segment icy steel-blue crest horns in skull-local space sweeping BACK (+Z = INWARD toward central head!)
		PartDefinition centerCrest = skull.addOrReplaceChild("crest_center",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.95f, -3.8f, -0.95f, 1.9f, 4.0f, 1.9f),
			PartPose.offsetAndRotation(0.0f, -2.7f, -2.1f, -0.30f, 0.0f, 0.0f));
		centerCrest.addOrReplaceChild("tip",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.75f, -3.2f, -0.75f, 1.5f, 3.4f, 1.5f),
			PartPose.offsetAndRotation(0.0f, -3.4f, 0.0f, -0.28f, 0.0f, 0.0f));

		PartDefinition leftCrest = skull.addOrReplaceChild("crest_left",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.85f, -3.6f, -0.85f, 1.7f, 3.8f, 1.7f),
			PartPose.offsetAndRotation(2.5f, -2.6f, -0.8f, -0.34f, 0.0f, 0.34f));
		leftCrest.addOrReplaceChild("tip",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.65f, -3.0f, -0.65f, 1.3f, 3.2f, 1.3f),
			PartPose.offsetAndRotation(0.0f, -3.2f, 0.0f, -0.26f, 0.0f, -0.18f));

		PartDefinition rightCrest = skull.addOrReplaceChild("crest_right",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.85f, -3.6f, -0.85f, 1.7f, 3.8f, 1.7f),
			PartPose.offsetAndRotation(-2.5f, -2.6f, -0.8f, -0.34f, 0.0f, -0.34f));
		rightCrest.addOrReplaceChild("tip",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.65f, -3.0f, -0.65f, 1.3f, 3.2f, 1.3f),
			PartPose.offsetAndRotation(0.0f, -3.2f, 0.0f, -0.26f, 0.0f, 0.18f));

		// Rear dorsal spine ridge completing the sculpted armored shoulder crown
		skull.addOrReplaceChild("crest_rear",
			CubeListBuilder.create().texOffs(86, 18).addBox(-0.8f, -3.2f, -0.8f, 1.6f, 3.4f, 1.6f),
			PartPose.offsetAndRotation(0.0f, -2.5f, 2.0f, -0.52f, 0.0f, 0.0f));
	}

	private static void buildSkeletalArm(
		PartDefinition body,
		String name,
		float x,
		float y,
		float z,
		float upperLen,
		float lowerLen,
		boolean diamondElbow,
		float side
	) {
		float slim = diamondElbow ? -0.35f : -0.30f;
		PartDefinition arm = body.addOrReplaceChild(
			name,
			CubeListBuilder.create()
				// Slender gaunt 2.3-2.4px bone shaft using exact 3x12x3 UV via negative deformation
				.texOffs(78, 50).addBox(-1.5f, 0.0f, -1.5f, 3.0f, upperLen, 3.0f, new CubeDeformation(slim, 0.0f, slim)),
			PartPose.offsetAndRotation(x, y, z, -0.06f, 0.0f, side * -0.20f)
		);

		// Elbow joint distinction: crisp slim squared cuff on outer arms vs 45°-rotated diamond block on inner arms
		if (diamondElbow) {
			arm.addOrReplaceChild(
				"elbow_diamond",
				CubeListBuilder.create().texOffs(92, 50).addBox(-2.0f, -1.5f, -2.0f, 4.0f, 3.0f, 4.0f, new CubeDeformation(-0.65f, -0.15f, -0.65f)),
				PartPose.offsetAndRotation(0.0f, upperLen, 0.0f, 0.0f, 0.0f, Mth.PI / 4.0f)
			);
		} else {
			arm.addOrReplaceChild(
				"elbow_collar",
				CubeListBuilder.create().texOffs(92, 50).addBox(-2.0f, -1.5f, -2.0f, 4.0f, 3.0f, 4.0f, new CubeDeformation(-0.45f, -0.45f, -0.45f)),
				PartPose.offset(0.0f, upperLen, 0.0f)
			);
		}

		// Forearm bends cleanly forward at the elbow while keeping clear outward spacing
		PartDefinition forearm = arm.addOrReplaceChild(
			"forearm",
			CubeListBuilder.create()
				.texOffs(78, 50).addBox(-1.5f, 0.0f, -1.5f, 3.0f, lowerLen, 3.0f, new CubeDeformation(slim - 0.05f, 0.0f, slim - 0.05f)),
			PartPose.offsetAndRotation(0.0f, upperLen, 0.0f, -0.34f, 0.0f, side * 0.05f)
		);

		// Palms-inward skeletal wrist/palm (3x4x5: broad front-to-back along Z, angled slightly forward-inward like Sketchfab!)
		PartDefinition hand = forearm.addOrReplaceChild(
			"hand",
			CubeListBuilder.create()
				.texOffs(92, 60).addBox(-1.5f, 0.0f, -2.5f, 3.0f, 4.0f, 5.0f, new CubeDeformation(-0.15f, -0.15f, -0.15f)),
			PartPose.offsetAndRotation(0.0f, lowerLen, 0.0f, -0.08f, side * -0.24f, side * 0.06f)
		);

		// 4 slender, widely-separated 3-segment skeletal claws fanning OUTWARD along Z and curving INWARD toward palm
		float[] fingerZ = { -2.05f, -0.70f, 0.70f, 2.05f };
		float[] baseLen = { 3.5f, 4.1f, 4.0f, 3.4f };
		for (int f = 0; f < fingerZ.length; f++) {
			float fz = fingerZ[f];
			float fanX = (f - 1.5f) * 0.21f;
			float curlBaseZ = side * (0.12f + (f == 0 || f == 3 ? 0.05f : 0.0f));

			PartDefinition fBase = hand.addOrReplaceChild(
				"claw_" + f,
				CubeListBuilder.create().texOffs(112, 50).addBox(-0.40f, 0.0f, -0.40f, 0.80f, baseLen[f], 0.80f),
				PartPose.offsetAndRotation(side * 0.25f, 3.4f, fz, fanX, 0.0f, curlBaseZ)
			);
			PartDefinition fMid = fBase.addOrReplaceChild(
				"mid",
				CubeListBuilder.create().texOffs(112, 50).addBox(-0.34f, 0.0f, -0.34f, 0.68f, 3.4f, 0.68f),
				PartPose.offsetAndRotation(0.0f, baseLen[f] - 0.2f, 0.0f, fanX * 0.15f, 0.0f, side * 0.30f)
			);
			fMid.addOrReplaceChild(
				"tip",
				CubeListBuilder.create().texOffs(112, 50).addBox(-0.26f, 0.0f, -0.26f, 0.52f, 2.8f, 0.52f),
				PartPose.offsetAndRotation(0.0f, 3.2f, 0.0f, 0.0f, 0.0f, side * 0.36f)
			);
		}
	}

	@Override
	public ModelPart root() {
		return this.root;
	}

	@Override
	public void setupAnim(
		WytherBossEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch
	) {
		for (ModelPart part : this.animatedParts) {
			part.resetPose();
		}

		float t = ageInTicks;
		float glide = Mth.clamp(limbSwingAmount, 0.0f, 1.0f);
		float bobSpeed = entity.isPhaseTwo() ? 0.15f : 0.095f;

		// 1. Ethereal floating hover bob + forward predatory glide tilt when flying
		this.body.y += Mth.sin(t * bobSpeed) * 2.1f;
		this.body.xRot = 0.06f + glide * 0.26f + Mth.sin(t * 0.065f) * 0.04f;
		this.body.zRot = Mth.cos(t * 0.055f) * 0.03f;

		// 2. Central head & outward-angled armored shoulder skulls track smoothly (strict [-50°, +50°] yaw, [-30°, +30°] pitch)
		float wrappedYaw = Mth.wrapDegrees(netHeadYaw);
		float wrappedPitch = Mth.wrapDegrees(headPitch);
		float yawRad = Mth.clamp(wrappedYaw, -50.0f, 50.0f) * Mth.DEG_TO_RAD;
		float pitchRad = Mth.clamp(wrappedPitch, -30.0f, 30.0f) * Mth.DEG_TO_RAD;
		this.head.yRot = Mth.clamp(yawRad * 0.85f, -50.0f * Mth.DEG_TO_RAD, 50.0f * Mth.DEG_TO_RAD);
		this.head.xRot = Mth.clamp(pitchRad * 0.75f - this.body.xRot * 0.45f, -30.0f * Mth.DEG_TO_RAD, 30.0f * Mth.DEG_TO_RAD);
		this.jaw.xRot = 0.04f + Mth.abs(Mth.sin(t * 0.075f)) * 0.08f;

		this.shoulderSkullLeft.yRot = -1.05f + Mth.clamp(yawRad * 0.24f, -0.20f, 0.35f);
		this.shoulderSkullRight.yRot = 1.05f + Mth.clamp(yawRad * 0.24f, -0.35f, 0.20f);
		this.shoulderSkullLeft.xRot = 0.14f + pitchRad * 0.18f + Mth.sin(t * 0.08f) * 0.04f;
		this.shoulderSkullRight.xRot = 0.14f + pitchRad * 0.18f + Mth.cos(t * 0.08f) * 0.04f;

		// 3. Lower spine, floating tail, and tattered ghostly back wing-shrouds stream behind in flight
		this.lowerSpine.xRot = 0.08f + glide * 0.28f + Mth.sin(t * 0.09f) * 0.06f;
		this.tail.xRot = 0.24f + glide * 0.36f + Mth.sin(t * 0.11f - 0.8f) * 0.13f;
		this.backShroudLeft.xRot = 0.44f + glide * 0.42f + Mth.sin(t * 0.10f) * 0.09f;
		this.backShroudRight.xRot = 0.44f + glide * 0.42f + Mth.cos(t * 0.10f) * 0.09f;
		this.backShroudLeft.zRot = -0.18f - glide * 0.14f - Mth.sin(t * 0.08f) * 0.05f;
		this.backShroudRight.zRot = 0.18f + glide * 0.14f + Mth.sin(t * 0.08f) * 0.05f;

		// 4. Pure floating hover & swept-back gliding arm drift (ZERO alternating walking swing!)
		this.outerArmLeft.xRot = -0.06f + glide * 0.32f + Mth.sin(t * 0.075f) * 0.08f;
		this.outerArmRight.xRot = -0.06f + glide * 0.32f + Mth.sin(t * 0.075f + 0.9f) * 0.08f;
		this.outerArmLeft.zRot = -0.20f - glide * 0.14f - Mth.sin(t * 0.065f) * 0.06f;
		this.outerArmRight.zRot = 0.20f + glide * 0.14f + Mth.sin(t * 0.065f) * 0.06f;
		this.outerForearmLeft.xRot = -0.34f + glide * 0.14f - Mth.sin(t * 0.08f + 0.5f) * 0.06f;
		this.outerForearmRight.xRot = -0.34f + glide * 0.14f - Mth.cos(t * 0.08f + 0.5f) * 0.06f;

		this.innerArmLeft.xRot = 0.02f + glide * 0.26f + Mth.cos(t * 0.085f) * 0.08f;
		this.innerArmRight.xRot = 0.02f + glide * 0.26f + Mth.cos(t * 0.085f + 1.1f) * 0.08f;
		this.innerArmLeft.zRot = -0.14f - glide * 0.08f;
		this.innerArmRight.zRot = 0.14f + glide * 0.08f;
		this.innerForearmLeft.xRot = -0.40f + glide * 0.12f - Mth.sin(t * 0.09f) * 0.06f;
		this.innerForearmRight.xRot = -0.40f + glide * 0.12f - Mth.cos(t * 0.09f) * 0.06f;

		// 5. Sketchfab `attack` animation: outer arms flare wide out with upturned claws,
		//    inner arms slash across chest, jaw hinges wide open, shoulder skulls swing forward to roar/fire!
		int attackTicks = entity.getAttackTicks();
		if (attackTicks > 0) {
			int type = entity.getAttackType();
			float maxTicks = (type == WytherBossEntity.ATTACK_SUMMON)
				? WytherBossEntity.ATTACK_SUMMON_TICKS
				: WytherBossEntity.ATTACK_DURATION_TICKS;
			float progress = Mth.clamp(1.0f - (attackTicks / maxTicks), 0.0f, 1.0f);
			float intensity = Mth.sin(progress * Mth.PI);

			this.jaw.xRot = 0.68f * intensity;
			this.shoulderSkullLeft.zRot = 0.42f - 0.34f * intensity;
			this.shoulderSkullRight.zRot = -0.42f + 0.34f * intensity;
			// Shoulder skulls turn forward toward target during attacks
			this.shoulderSkullLeft.yRot = -1.05f + 0.72f * intensity;
			this.shoulderSkullRight.yRot = 1.05f - 0.72f * intensity;

			if (type == WytherBossEntity.ATTACK_SUMMON) {
				// Necromantic Summon Ritual: rear back, hover higher, raise all 4 clawed arms skyward
				this.body.y -= 2.4f * intensity;
				this.body.xRot -= 0.22f * intensity;
				this.head.xRot -= 0.30f * intensity;
				this.outerArmLeft.xRot = -2.05f * intensity;
				this.outerArmRight.xRot = -2.05f * intensity;
				this.outerArmLeft.zRot = -0.20f - 0.55f * intensity;
				this.outerArmRight.zRot = 0.20f + 0.55f * intensity;
				this.outerForearmLeft.xRot = -0.34f - 0.45f * intensity;
				this.outerForearmRight.xRot = -0.34f - 0.45f * intensity;
				this.innerArmLeft.xRot = -1.55f * intensity;
				this.innerArmRight.xRot = -1.55f * intensity;
				this.innerArmLeft.zRot = -0.14f - 0.26f * intensity;
				this.innerArmRight.zRot = 0.14f + 0.26f * intensity;
				this.innerForearmLeft.xRot = -0.40f - 0.45f * intensity;
				this.innerForearmRight.xRot = -0.40f - 0.45f * intensity;
			} else if (type == WytherBossEntity.ATTACK_CLAW_SLASH || type == WytherBossEntity.ATTACK_NOVA) {
				this.outerArmLeft.zRot = -0.20f - 1.30f * intensity;
				this.outerArmRight.zRot = 0.20f + 1.30f * intensity;
				this.outerArmLeft.xRot = -0.40f * intensity;
				this.outerArmRight.xRot = -0.40f * intensity;
				this.outerForearmLeft.xRot = -0.34f - 0.56f * intensity;
				this.outerForearmRight.xRot = -0.34f - 0.56f * intensity;
				this.outerHandLeft.zRot = 0.06f + 0.35f * intensity;
				this.outerHandRight.zRot = -0.06f - 0.35f * intensity;

				float slashSweep = Mth.sin(progress * Mth.PI * 1.5f);
				this.innerArmLeft.xRot = -1.20f * intensity + slashSweep * 0.38f;
				this.innerArmRight.xRot = -1.20f * intensity + slashSweep * 0.38f;
				this.innerArmLeft.zRot = 0.40f * intensity;
				this.innerArmRight.zRot = -0.40f * intensity;
				this.innerForearmLeft.xRot = -0.82f * intensity;
				this.innerForearmRight.xRot = -0.82f * intensity;
			} else {
				// Skull Volley: shoulder skulls snap sharply forward to fire!
				this.shoulderSkullLeft.yRot = -1.05f + 0.90f * intensity;
				this.shoulderSkullRight.yRot = 1.05f - 0.90f * intensity;
				this.outerArmLeft.zRot = -0.20f - 0.90f * intensity;
				this.outerArmRight.zRot = 0.20f + 0.90f * intensity;
				this.innerArmLeft.xRot = -0.72f * intensity;
				this.innerArmRight.xRot = -0.72f * intensity;
				this.body.xRot -= 0.16f * intensity;
			}
		}

		// Final neck safety clamp (never twist past +/-50 deg yaw or +/-30 deg pitch)
		this.head.yRot = Mth.clamp(this.head.yRot, -50.0f * Mth.DEG_TO_RAD, 50.0f * Mth.DEG_TO_RAD);
		this.head.xRot = Mth.clamp(this.head.xRot, -30.0f * Mth.DEG_TO_RAD, 30.0f * Mth.DEG_TO_RAD);
	}
}
