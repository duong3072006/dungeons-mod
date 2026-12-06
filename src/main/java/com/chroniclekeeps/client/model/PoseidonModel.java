package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.PoseidonEntity;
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
 * 360-Degree Video-Matched Steve-Proportioned Poseidon Boss Model (256x256 atlas, exact 1.5x Steve grid):
 * - Head:  12 x 12 x 12  (= 1.5 x Steve 8x8x8) with high-set 2x2 eyes, compact flush lemon-gold crown,
 *          thick 5-tip 3D V-beard & full wavy ocean-teal back hair
 * - Torso: 12 x 18 x 6   (= 1.5 x Steve 8x12x4) sculpted Greek golden muscle-cuirass (pecs + 6-pack abs),
 *          thin trailing seaweed tendrils, dark chocolate leather belt & bold 3D golden Scallop-Shell buckle
 * - Sleek layered golden shoulder pauldrons hugging the shoulder caps cleanly from all 360 degrees
 * - Arms:   6 x 18 x 6   (= 1.5 x Steve 4x12x4) smooth peach-tan bare arms + crisp golden wristbands
 * - Legs:   6 x 18 x 6   (= 1.5 x Steve 4x12x4) torn checkerboard Prismarine skirt, bare Right Leg & Left Calf wrap + knot
 * - Wide flared tattered sea cape (12x12 -> 14x14) with worn holes, moss specks & 5 staggered fringe tails
 * - Sculpted Prismarine Trident with 3D seaweed vines, stepped gold collar, golden elbow jewels & pixel water swirl!
 */
public class PoseidonModel extends HierarchicalModel<PoseidonEntity> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("poseidon"), "main"
	);

	private final ModelPart root;
	private final ModelPart bodyRoot;
	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart beardHang;
	private final ModelPart hairHang;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart trident;
	private final ModelPart waterFx;
	private final ModelPart capeUpper;
	private final ModelPart capeLower;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;
	private final ModelPart[] animatedParts;
	private float currentPartialTick;

	// =========================================================================
	// EXACT BEDROCK KEYFRAME ANIMATION PACK (format_version 1.8.0)
	// Format per keyframe: { timeSeconds, x, y, z } (degrees for rotation, model units for position)
	// =========================================================================
	private static final float IDLE_LEN = 2.0f;
	private static final float[][] IDLE_BODY_POS = {
		{ 0.0f, 0f, 0f, 0f }, { 1.0f, 0f, -0.5f, 0f }, { 2.0f, 0f, 0f, 0f }
	};
	private static final float[][] IDLE_RARM_ROT = {
		{ 0.0f, -10f, 0f, 5f }, { 1.0f, -18f, 0f, 8f }, { 2.0f, -10f, 0f, 5f }
	};
	private static final float[][] IDLE_LARM_ROT = {
		{ 0.0f, 0f, 0f, -5f }, { 1.0f, 5f, 0f, -10f }, { 2.0f, 0f, 0f, -5f }
	};
	private static final float[][] IDLE_CAPE_ROT = {
		{ 0.0f, 12f, 0f, 0f }, { 1.0f, 25f, 0f, 0f }, { 2.0f, 12f, 0f, 0f }
	};

	private static final float WALK_LEN = 1.0f;
	private static final float[][] WALK_RLEG_ROT = {
		{ 0.0f, -25f, 0f, 0f }, { 0.5f, 25f, 0f, 0f }, { 1.0f, -25f, 0f, 0f }
	};
	private static final float[][] WALK_LLEG_ROT = {
		{ 0.0f, 25f, 0f, 0f }, { 0.5f, -25f, 0f, 0f }, { 1.0f, 25f, 0f, 0f }
	};
	private static final float[][] WALK_RARM_ROT = {
		{ 0.0f, -15f, 0f, 5f }, { 0.5f, -25f, 0f, 5f }, { 1.0f, -15f, 0f, 5f }
	};
	private static final float[][] WALK_LARM_ROT = {
		{ 0.0f, -20f, 0f, -5f }, { 0.5f, 20f, 0f, -5f }, { 1.0f, -20f, 0f, -5f }
	};
	private static final float[][] WALK_CAPE_ROT = {
		{ 0.0f, 20f, 0f, 0f }, { 0.5f, 35f, 0f, 0f }, { 1.0f, 20f, 0f, 0f }
	};

	private static final float COMBO1_LEN = 0.9f;
	private static final float[][] COMBO1_BODY_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.2f, 0f, -35f, 0f }, { 0.4f, 10f, 40f, 0f },
		{ 0.6f, 5f, -15f, 0f }, { 0.75f, 15f, 25f, 0f }, { 0.9f, 0f, 0f, 0f }
	};
	private static final float[][] COMBO1_RARM_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.2f, -70f, -45f, 30f }, { 0.4f, -85f, 50f, -20f },
		{ 0.6f, -30f, -10f, 10f }, { 0.75f, -95f, 5f, 0f }, { 0.9f, 0f, 0f, 0f }
	};
	private static final float[][] COMBO1_RARM_POS = {
		{ 0.0f, 0f, 0f, 0f }, { 0.6f, 0f, 0f, 2f }, { 0.75f, 0f, 0f, -5f }, { 0.9f, 0f, 0f, 0f }
	};
	private static final float[][] COMBO1_LARM_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.4f, 35f, 0f, -30f }, { 0.75f, 45f, 0f, -20f }, { 0.9f, 0f, 0f, 0f }
	};

	private static final float TSUNAMI_LEN = 1.5f;
	private static final float[][] TSUNAMI_BODY_POS = {
		{ 0.0f, 0f, 0f, 0f }, { 0.4f, 0f, 8f, 0f }, { 0.75f, 0f, 10f, 0f },
		{ 1.0f, 0f, -2f, -3f }, { 1.5f, 0f, 0f, 0f }
	};
	private static final float[][] TSUNAMI_BODY_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, -25f, 0f, 0f }, { 1.0f, 30f, 0f, 0f }, { 1.5f, 0f, 0f, 0f }
	};
	private static final float[][] TSUNAMI_RARM_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, -170f, -15f, -10f }, { 1.0f, -45f, -10f, 0f }, { 1.5f, 0f, 0f, 0f }
	};
	private static final float[][] TSUNAMI_LARM_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, -165f, 25f, 15f }, { 1.0f, -45f, 20f, 0f }, { 1.5f, 0f, 0f, 0f }
	};
	private static final float[][] TSUNAMI_RLEG_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, 35f, 0f, 0f }, { 1.0f, -35f, 0f, 0f }, { 1.5f, 0f, 0f, 0f }
	};
	private static final float[][] TSUNAMI_LLEG_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, 20f, 0f, 0f }, { 1.0f, 30f, 0f, 0f }, { 1.5f, 0f, 0f, 0f }
	};

	private static final float SUMMON_LEN = 2.0f;
	private static final float[][] SUMMON_BODY_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, -15f, 0f, 0f }, { 1.3f, -15f, 0f, 0f }, { 2.0f, 0f, 0f, 0f }
	};
	private static final float[][] SUMMON_HEAD_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, -35f, 0f, 0f }, { 1.3f, -35f, 0f, 0f }, { 2.0f, 0f, 0f, 0f }
	};
	private static final float[][] SUMMON_RARM_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.4f, -175f, 0f, -5f }, { 1.4f, -175f, 0f, -5f }, { 2.0f, 0f, 0f, 0f }
	};
	private static final float[][] SUMMON_LARM_ROT = {
		{ 0.0f, 0f, 0f, 0f }, { 0.5f, -60f, 20f, -40f }, { 1.4f, -60f, 20f, -40f }, { 2.0f, 0f, 0f, 0f }
	};
	private static final float[][] SUMMON_CAPE_ROT = {
		{ 0.0f, 10f, 0f, 0f }, { 0.6f, 75f, 0f, 0f }, { 1.4f, 75f, 0f, 0f }, { 2.0f, 10f, 0f, 0f }
	};

	// Reusable scratch buffers to keep setupAnim strictly zero-allocation per frame
	private final float[] tmpA = new float[3];
	private final float[] tmpB = new float[3];

	private static void sampleTrack(float timeSec, float[][] keys, float[] out) {
		int last = keys.length - 1;
		if (timeSec <= keys[0][0]) {
			out[0] = keys[0][1];
			out[1] = keys[0][2];
			out[2] = keys[0][3];
			return;
		}
		if (timeSec >= keys[last][0]) {
			out[0] = keys[last][1];
			out[1] = keys[last][2];
			out[2] = keys[last][3];
			return;
		}
		for (int i = 0; i < last; i++) {
			float t0 = keys[i][0];
			float t1 = keys[i + 1][0];
			if (timeSec <= t1) {
				float alpha = (t1 > t0) ? ((timeSec - t0) / (t1 - t0)) : 0.0f;
				out[0] = Mth.lerp(alpha, keys[i][1], keys[i + 1][1]);
				out[1] = Mth.lerp(alpha, keys[i][2], keys[i + 1][2]);
				out[2] = Mth.lerp(alpha, keys[i][3], keys[i + 1][3]);
				return;
			}
		}
	}

	private static void setDegRot(ModelPart part, float[] deg) {
		part.xRot = deg[0] * Mth.DEG_TO_RAD;
		part.yRot = deg[1] * Mth.DEG_TO_RAD;
		part.zRot = deg[2] * Mth.DEG_TO_RAD;
	}

	private static void addDegRot(ModelPart part, float[] deg) {
		part.xRot += deg[0] * Mth.DEG_TO_RAD;
		part.yRot += deg[1] * Mth.DEG_TO_RAD;
		part.zRot += deg[2] * Mth.DEG_TO_RAD;
	}

	private static void setBlendedDegRot(ModelPart part, float[] a, float[] b, float weight) {
		part.xRot = Mth.lerp(weight, a[0], b[0]) * Mth.DEG_TO_RAD;
		part.yRot = Mth.lerp(weight, a[1], b[1]) * Mth.DEG_TO_RAD;
		part.zRot = Mth.lerp(weight, a[2], b[2]) * Mth.DEG_TO_RAD;
	}

	public PoseidonModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.root = root;
		this.bodyRoot = root.getChild("body_root");
		this.body = this.bodyRoot.getChild("body");
		this.head = this.body.getChild("head");
		this.beardHang = this.head.getChild("beard_hang");
		this.hairHang = this.head.getChild("hair_hang");
		this.rightArm = this.body.getChild("right_arm");
		this.leftArm = this.body.getChild("left_arm");
		this.trident = this.rightArm.getChild("trident");
		this.waterFx = this.trident.getChild("water_fx");
		this.capeUpper = this.body.getChild("cape_upper");
		this.capeLower = this.capeUpper.getChild("cape_lower");
		this.rightLeg = this.bodyRoot.getChild("right_leg");
		this.leftLeg = this.bodyRoot.getChild("left_leg");
		this.animatedParts = new ModelPart[] {
			this.bodyRoot, this.body, this.head, this.beardHang, this.hairHang,
			this.rightArm, this.leftArm, this.trident, this.waterFx,
			this.capeUpper, this.capeLower, this.rightLeg, this.leftLeg
		};
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Feet sit flush on ground at Y = 24.0 (bodyRoot Y = 6.0 + Legs 18.0 = 24.0)
		PartDefinition bodyRoot = root.addOrReplaceChild(
			"body_root",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, 6.0f, 0.0f)
		);

		// 1. EXACT STEVE TORSO (12x18x6) — Sculpted Golden Muscle-Cuirass + Thin Seaweed + Bold Scallop Buckle
		PartDefinition body = bodyRoot.addOrReplaceChild(
			"body",
			CubeListBuilder.create()
				.texOffs(0, 28).addBox(-6.0f, -18.0f, -3.0f, 12.0f, 18.0f, 6.0f)
				.texOffs(38, 28).addBox(-6.0f, -18.0f, -3.0f, 12.0f, 18.0f, 6.0f, new CubeDeformation(0.30f)),
			PartPose.ZERO
		);

		body.addOrReplaceChild(
			"belt_buckle",
			CubeListBuilder.create()
				.texOffs(78, 28).addBox(-3.0f, -3.0f, -1.0f, 6.0f, 6.0f, 2.0f, new CubeDeformation(-0.10f, -0.10f, -0.25f)),
			PartPose.offset(0.0f, -1.5f, -3.45f)
		);

		// 2. EXACT STEVE SQUARE HEAD (12x12x12) + 3D Furrowed Brows/Mustache Layer + Compact Flush Crown with Sea-Gem
		PartDefinition head = body.addOrReplaceChild(
			"head",
			CubeListBuilder.create()
				.texOffs(0, 0).addBox(-6.0f, -12.0f, -6.0f, 12.0f, 12.0f, 12.0f)
				.texOffs(50, 0).addBox(-6.0f, -12.0f, -6.0f, 12.0f, 12.0f, 12.0f, new CubeDeformation(0.55f))
				.texOffs(100, 0).addBox(-6.0f, -14.4f, -6.0f, 12.0f, 4.0f, 12.0f, new CubeDeformation(0.66f, 0.12f, 0.66f)),
			PartPose.offset(0.0f, -18.0f, 0.0f)
		);

		head.addOrReplaceChild(
			"beard_hang",
			CubeListBuilder.create()
				.texOffs(152, 0).addBox(-6.0f, 0.0f, -1.0f, 12.0f, 6.0f, 2.0f, new CubeDeformation(0.50f, 0.0f, 0.12f)),
			PartPose.offsetAndRotation(0.0f, -0.5f, -5.80f, -0.03f, 0.0f, 0.0f)
		);

		head.addOrReplaceChild(
			"hair_hang",
			CubeListBuilder.create()
				.texOffs(152, 10).addBox(-6.0f, 0.0f, -1.0f, 12.0f, 6.0f, 2.0f, new CubeDeformation(0.52f, 0.0f, 0.08f)),
			PartPose.offsetAndRotation(0.0f, -0.8f, 5.75f, 0.12f, 0.0f, 0.0f)
		);

		// 3. Sleek Layered Golden Shoulder Pauldrons + Silky Bare Steve Arms (6x18x6)
		body.addOrReplaceChild(
			"right_pauldron",
			CubeListBuilder.create()
				.texOffs(96, 28).addBox(-4.0f, -1.6f, -3.5f, 7.0f, 3.0f, 7.0f, new CubeDeformation(0.18f)),
			PartPose.offsetAndRotation(-8.0f, -17.3f, 0.0f, 0.0f, 0.0f, -0.34f)
		);
		body.addOrReplaceChild(
			"left_pauldron",
			CubeListBuilder.create()
				.texOffs(96, 28).mirror().addBox(-3.0f, -1.6f, -3.5f, 7.0f, 3.0f, 7.0f, new CubeDeformation(0.18f)),
			PartPose.offsetAndRotation(8.0f, -17.3f, 0.0f, 0.0f, 0.0f, 0.34f)
		);

		PartDefinition rightArm = body.addOrReplaceChild(
			"right_arm",
			CubeListBuilder.create()
				.texOffs(0, 56).addBox(-4.5f, -3.0f, -3.0f, 6.0f, 18.0f, 6.0f)
				.texOffs(26, 56).addBox(-4.5f, -3.0f, -3.0f, 6.0f, 18.0f, 6.0f, new CubeDeformation(0.38f)),
			PartPose.offset(-7.5f, -15.0f, 0.0f)
		);

		body.addOrReplaceChild(
			"left_arm",
			CubeListBuilder.create()
				.texOffs(0, 56).mirror().addBox(-1.5f, -3.0f, -3.0f, 6.0f, 18.0f, 6.0f)
				.texOffs(26, 56).mirror().addBox(-1.5f, -3.0f, -3.0f, 6.0f, 18.0f, 6.0f, new CubeDeformation(0.38f)),
			PartPose.offset(7.5f, -15.0f, 0.0f)
		);

		// Majestic Long Sculpted Prismarine Trident (72 units long: 48px seaweed shaft + golden pommel + towering 16px/12px prongs!)
		PartDefinition trident = rightArm.addOrReplaceChild(
			"trident",
			CubeListBuilder.create()
				.texOffs(140, 86).addBox(-1.0f, -30.0f, -1.0f, 2.0f, 48.0f, 2.0f, new CubeDeformation(-0.10f, 0.0f, -0.10f))
				.texOffs(150, 86).addBox(-1.0f, -30.0f, -1.0f, 2.0f, 48.0f, 2.0f, new CubeDeformation(0.18f, 0.0f, 0.18f))
				.texOffs(162, 86).addBox(-1.5f, 17.5f, -1.5f, 3.0f, 3.0f, 3.0f, new CubeDeformation(-0.35f))
				.texOffs(58, 86).addBox(-2.0f, -33.0f, -2.0f, 4.0f, 3.0f, 4.0f, new CubeDeformation(-0.35f, 0.0f, -0.35f))
				.texOffs(162, 96).addBox(-6.0f, -36.0f, -1.0f, 12.0f, 3.0f, 2.0f, new CubeDeformation(0.0f, -0.25f, 0.10f))
				.texOffs(162, 106).addBox(-1.0f, -51.5f, -1.0f, 2.0f, 16.0f, 2.0f, new CubeDeformation(0.12f, 0.0f, 0.12f))
				.texOffs(174, 106).addBox(4.0f, -47.5f, -1.0f, 2.0f, 12.0f, 2.0f, new CubeDeformation(0.05f, 0.0f, 0.05f))
				.texOffs(174, 106).addBox(-6.0f, -47.5f, -1.0f, 2.0f, 12.0f, 2.0f, new CubeDeformation(0.05f, 0.0f, 0.05f)),
			PartPose.offsetAndRotation(-1.5f, 13.5f, -1.0f, 1.57f, 0.0f, 0.0f)
		);

		PartDefinition waterFx = trident.addOrReplaceChild(
			"water_fx",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, -41.0f, 0.0f)
		);
		waterFx.addOrReplaceChild(
			"water_arc_a",
			CubeListBuilder.create().texOffs(0, 130).addBox(-12.0f, -12.0f, 0.0f, 24.0f, 24.0f, 0.0f),
			PartPose.rotation(0.0f, 0.35f, 0.15f)
		);
		waterFx.addOrReplaceChild(
			"water_arc_b",
			CubeListBuilder.create().texOffs(52, 130).addBox(-12.0f, -12.0f, 0.0f, 24.0f, 24.0f, 0.0f),
			PartPose.rotation(0.0f, -1.15f, -0.18f)
		);

		// 4. Wide Flared Tattered Sea Cape (12x12 -> 14x14 with worn holes & 5 staggered fringe tails!)
		PartDefinition capeUpper = body.addOrReplaceChild(
			"cape_upper",
			CubeListBuilder.create().texOffs(0, 86).addBox(-6.0f, 0.0f, 0.0f, 12.0f, 12.0f, 1.0f),
			PartPose.offsetAndRotation(0.0f, -17.2f, 3.25f, 0.16f, 0.0f, 0.0f)
		);
		capeUpper.addOrReplaceChild(
			"cape_lower",
			CubeListBuilder.create().texOffs(0, 102).addBox(-7.0f, 0.0f, 0.0f, 14.0f, 14.0f, 1.0f),
			PartPose.offsetAndRotation(0.0f, 11.8f, 0.0f, 0.12f, 0.0f, 0.0f)
		);

		// 5. EXACT STEVE LEGS (6x18x6)
		bodyRoot.addOrReplaceChild(
			"right_leg",
			CubeListBuilder.create()
				.texOffs(54, 56).addBox(-3.0f, 0.0f, -3.0f, 6.0f, 18.0f, 6.0f)
				.texOffs(80, 56).addBox(-3.0f, 0.0f, -3.0f, 6.0f, 18.0f, 6.0f, new CubeDeformation(0.42f)),
			PartPose.offset(-2.85f, 0.0f, 0.0f)
		);

		PartDefinition leftLeg = bodyRoot.addOrReplaceChild(
			"left_leg",
			CubeListBuilder.create()
				.texOffs(106, 56).addBox(-3.0f, 0.0f, -3.0f, 6.0f, 18.0f, 6.0f)
				.texOffs(132, 56).addBox(-3.0f, 0.0f, -3.0f, 6.0f, 18.0f, 6.0f, new CubeDeformation(0.42f)),
			PartPose.offset(2.85f, 0.0f, 0.0f)
		);
		leftLeg.addOrReplaceChild(
			"calf_knot",
			CubeListBuilder.create()
				.texOffs(160, 56).addBox(0.0f, -1.0f, -1.0f, 2.0f, 4.0f, 2.0f, new CubeDeformation(-0.2f)),
			PartPose.offsetAndRotation(3.2f, 11.2f, 0.5f, 0.15f, 0.25f, -0.35f)
		);

		return LayerDefinition.create(mesh, 256, 256);
	}

	@Override
	public ModelPart root() {
		return this.root;
	}

	@Override
	public void prepareMobModel(PoseidonEntity entity, float limbSwing, float limbSwingAmount, float partialTick) {
		this.currentPartialTick = partialTick;
	}

	@Override
	public void setupAnim(
		PoseidonEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch
	) {
		for (ModelPart p : this.animatedParts) {
			p.resetPose();
		}

		float phase = entity.getAnimPhase(this.currentPartialTick);
		boolean inWater = entity.isInWater();
		boolean phase2 = entity.isPhaseTwo();
		int attackType = entity.getAttackType();
		float atkProg = entity.getAttackProgress(this.currentPartialTick);
		float timeSec = ageInTicks / 20.0f;
		float idleTime = timeSec % IDLE_LEN;
		float walkTime = (limbSwing * 0.22f) % WALK_LEN;
		if (walkTime < 0.0f) {
			walkTime += WALK_LEN;
		}
		float moveWeight = Mth.clamp(limbSwingAmount * 2.2f, 0.0f, 1.0f);

		// 1. Base animation.poseidon.idle smoothly blended with animation.poseidon.walk
		sampleTrack(idleTime, IDLE_BODY_POS, this.tmpA);
		this.bodyRoot.y -= this.tmpA[1] * 1.5f;
		if (inWater) {
			this.bodyRoot.y += Mth.sin(phase * 1.15f) * 0.85f;
		}

		float maxYawRad   = 50.0f * Mth.DEG_TO_RAD;
		float maxPitchRad = 30.0f * Mth.DEG_TO_RAD;
		this.head.yRot = Mth.clamp(Mth.wrapDegrees(netHeadYaw), -50.0f, 50.0f) * Mth.DEG_TO_RAD;
		this.head.xRot = Mth.clamp(Mth.wrapDegrees(headPitch), -30.0f, 30.0f) * Mth.DEG_TO_RAD;

		float wave = Mth.sin(phase * 1.35f);
		float wave2 = Mth.sin(phase * 1.35f - 0.85f);
		this.beardHang.xRot = -0.03f + wave * 0.05f;
		this.hairHang.xRot = 0.12f + wave * 0.08f;

		// Arms: idle <-> walk keyframe blend
		sampleTrack(idleTime, IDLE_RARM_ROT, this.tmpA);
		sampleTrack(walkTime, WALK_RARM_ROT, this.tmpB);
		setBlendedDegRot(this.rightArm, this.tmpA, this.tmpB, moveWeight);

		sampleTrack(idleTime, IDLE_LARM_ROT, this.tmpA);
		sampleTrack(walkTime, WALK_LARM_ROT, this.tmpB);
		setBlendedDegRot(this.leftArm, this.tmpA, this.tmpB, moveWeight);

		// Legs: idle (0) <-> walk keyframe blend
		sampleTrack(walkTime, WALK_RLEG_ROT, this.tmpB);
		this.rightLeg.xRot = (this.tmpB[0] * moveWeight) * Mth.DEG_TO_RAD;
		sampleTrack(walkTime, WALK_LLEG_ROT, this.tmpB);
		this.leftLeg.xRot = (this.tmpB[0] * moveWeight) * Mth.DEG_TO_RAD;

		// Cape: idle <-> walk keyframe blend + graceful lower-cape trailing flutter
		sampleTrack(idleTime, IDLE_CAPE_ROT, this.tmpA);
		sampleTrack(walkTime, WALK_CAPE_ROT, this.tmpB);
		float capeXDeg = Mth.lerp(moveWeight, this.tmpA[0], this.tmpB[0]);
		this.capeUpper.xRot = capeXDeg * Mth.DEG_TO_RAD;
		this.capeLower.xRot = (capeXDeg * 0.35f) * Mth.DEG_TO_RAD + wave2 * 0.10f;

		// Upright Sea-God Trident stance during idle/walk
		this.trident.xRot = 0.36f;
		this.trident.zRot = -0.10f;

		// Dynamic pixel water swirl FX flares during all active skills & Phase 2 aura!
		boolean showWaterFx = (attackType != PoseidonEntity.ATTACK_NONE) || phase2;
		this.waterFx.visible = showWaterFx;
		if (showWaterFx) {
			float spinSpeed = (attackType != PoseidonEntity.ATTACK_NONE) ? 0.36f : 0.14f;
			this.waterFx.yRot = ageInTicks * spinSpeed;
			float pulse = (attackType != PoseidonEntity.ATTACK_NONE)
				? (1.05f + Mth.sin(atkProg * Mth.PI) * 0.20f)
				: (0.76f + Mth.sin(phase * 1.8f) * 0.08f);
			this.waterFx.xScale = pulse;
			this.waterFx.yScale = pulse;
			this.waterFx.zScale = pulse;
		} else {
			this.waterFx.xScale = 1.0f;
			this.waterFx.yScale = 1.0f;
			this.waterFx.zScale = 1.0f;
		}

		// 2. Synchronized Keyframe Combat & Skill Animations
		if (attackType == PoseidonEntity.ATTACK_NONE) {
			return;
		}

		float ease = Mth.sin(atkProg * Mth.PI);

		switch (attackType) {
			case PoseidonEntity.ATTACK_THRUST, PoseidonEntity.ATTACK_SLASH -> {
				// animation.poseidon.attack_combo_1 (0.9s): Right-to-left sweeping cleave + forward Trident thrust
				float t = atkProg * COMBO1_LEN;
				sampleTrack(t, COMBO1_BODY_ROT, this.tmpA);
				setDegRot(this.body, this.tmpA);
				this.head.yRot -= this.body.yRot * 0.55f;

				sampleTrack(t, COMBO1_RARM_ROT, this.tmpA);
				setDegRot(this.rightArm, this.tmpA);
				sampleTrack(t, COMBO1_RARM_POS, this.tmpA);
				this.rightArm.x += this.tmpA[0] * 1.5f;
				this.rightArm.y -= this.tmpA[1] * 1.5f;
				this.rightArm.z += this.tmpA[2] * 1.5f;

				sampleTrack(t, COMBO1_LARM_ROT, this.tmpA);
				setDegRot(this.leftArm, this.tmpA);

				// Align Trident prongs forward along the cleave & lunge axis
				float align = Mth.clamp(ease * 1.6f, 0.0f, 1.0f);
				this.trident.xRot = Mth.lerp(align, 0.36f, Mth.PI);
				this.trident.zRot = Mth.lerp(align, -0.10f, 0.0f);
				this.capeUpper.xRot += 0.35f * ease;
				this.capeUpper.yRot = -this.body.yRot * 0.45f;
			}
			case PoseidonEntity.ATTACK_THROW -> {
				// Overhand Prismarine Trident spear throw
				float wind = (atkProg < 0.45f)
					? (atkProg / 0.45f)
					: Math.max(0.0f, 1.0f - (atkProg - 0.45f) / 0.25f);
				float follow = (atkProg >= 0.45f)
					? Mth.sin(Mth.clamp((atkProg - 0.45f) / 0.55f, 0.0f, 1.0f) * Mth.PI)
					: 0.0f;

				this.body.yRot = 0.45f * wind - 0.35f * follow;
				this.rightArm.xRot = -2.45f * wind - 0.95f * follow;
				this.rightArm.zRot = -0.22f * wind + 0.25f * follow;
				this.trident.xRot = Mth.lerp(Math.max(wind, follow), 0.36f, 3.05f);

				this.leftArm.xRot = -1.15f * wind + 0.35f * follow;
				this.leftArm.zRot = -0.35f * Math.max(wind, follow);
				this.capeUpper.xRot += 0.32f * Math.max(wind, follow);
			}
			case PoseidonEntity.ATTACK_SHOCKWAVE, PoseidonEntity.ATTACK_TIDAL_WAVE -> {
				// animation.poseidon.skill_tsunami_slam (1.5s): Leap high overhead -> Violent Tsunami Shockwave Slam!
				float t = atkProg * TSUNAMI_LEN;
				sampleTrack(t, TSUNAMI_BODY_POS, this.tmpA);
				this.bodyRoot.x += this.tmpA[0] * 1.5f;
				this.bodyRoot.y -= this.tmpA[1] * 1.5f;
				this.bodyRoot.z += this.tmpA[2] * 1.5f;

				sampleTrack(t, TSUNAMI_BODY_ROT, this.tmpA);
				setDegRot(this.body, this.tmpA);

				sampleTrack(t, TSUNAMI_RARM_ROT, this.tmpA);
				setDegRot(this.rightArm, this.tmpA);

				sampleTrack(t, TSUNAMI_LARM_ROT, this.tmpA);
				setDegRot(this.leftArm, this.tmpA);

				sampleTrack(t, TSUNAMI_RLEG_ROT, this.tmpA);
				setDegRot(this.rightLeg, this.tmpA);

				sampleTrack(t, TSUNAMI_LLEG_ROT, this.tmpA);
				setDegRot(this.leftLeg, this.tmpA);

				float align = Mth.clamp(ease * 1.8f, 0.0f, 1.0f);
				this.trident.xRot = Mth.lerp(align, 0.36f, Mth.PI);
				this.trident.zRot = Mth.lerp(align, -0.10f, 0.0f);

				float slamBurst = (t >= 0.85f && t <= 1.35f)
					? Mth.sin(Mth.clamp((t - 0.85f) / 0.50f, 0.0f, 1.0f) * Mth.PI)
					: 0.0f;
				this.capeUpper.xRot += 0.45f * ease + 0.30f * slamBurst;
				this.capeLower.xRot += 0.35f * slamBurst;
				float fxBoost = 1.05f + 0.55f * slamBurst;
				this.waterFx.xScale = fxBoost;
				this.waterFx.yScale = fxBoost;
				this.waterFx.zScale = fxBoost;
			}
			case PoseidonEntity.ATTACK_SUMMON_DROWNED -> {
				// animation.poseidon.skill_summon_drowned (2.0s): Look to sky, raise Trident vertical, billowing cape!
				float t = atkProg * SUMMON_LEN;
				sampleTrack(t, SUMMON_BODY_ROT, this.tmpA);
				setDegRot(this.body, this.tmpA);

				sampleTrack(t, SUMMON_HEAD_ROT, this.tmpA);
				addDegRot(this.head, this.tmpA);

				sampleTrack(t, SUMMON_RARM_ROT, this.tmpA);
				setDegRot(this.rightArm, this.tmpA);

				sampleTrack(t, SUMMON_LARM_ROT, this.tmpA);
				setDegRot(this.leftArm, this.tmpA);

				sampleTrack(t, SUMMON_CAPE_ROT, this.tmpA);
				this.capeUpper.xRot = this.tmpA[0] * Mth.DEG_TO_RAD;
				this.capeLower.xRot = (this.tmpA[0] * 0.35f) * Mth.DEG_TO_RAD + wave2 * 0.12f;

				// Prongs point straight skyward while rightArm holds -175 deg overhead
				float align = Mth.clamp(ease * 2.0f, 0.0f, 1.0f);
				this.trident.xRot = Mth.lerp(align, 0.36f, Mth.PI);
				this.trident.zRot = Mth.lerp(align, -0.10f, 0.0f);
				this.beardHang.xRot += 0.14f * ease;
			}
		}

		// Final strict head rotation clamp (never twists past +/-50 deg yaw or +/-30 deg pitch)
		this.head.yRot = Mth.clamp(this.head.yRot, -maxYawRad, maxYawRad);
		this.head.xRot = Mth.clamp(this.head.xRot, -maxPitchRad, maxPitchRad);
	}
}
