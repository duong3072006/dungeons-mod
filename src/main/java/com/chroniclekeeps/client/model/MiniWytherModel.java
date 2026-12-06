package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.MiniWytherEntity;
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
 * Compact 3-headed hovering Mini-Wither ("Wither Con") model (64x64 UV texture):
 * - Central crowned mini skull with glowing pastel sakura-pink eyes
 * - Twin side skulls capped with tiny icy steel-blue crests and warm peach eyes
 * - Mini obsidian crossbar, 3-pair ribcage, curling articulated Wither tail, & wispy shadow fins
 */
public class MiniWytherModel extends HierarchicalModel<MiniWytherEntity> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("mini_wyther"), "main"
	);

	private final ModelPart root;
	private final ModelPart body;
	private final ModelPart centerHead;
	private final ModelPart leftHead;
	private final ModelPart rightHead;
	private final ModelPart tail;
	private final ModelPart wispLeft;
	private final ModelPart wispRight;
	private final ModelPart[] animatedParts;

	public MiniWytherModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.root = root;
		this.body = root.getChild("body");
		this.centerHead = this.body.getChild("center_head");
		this.leftHead = this.body.getChild("left_head");
		this.rightHead = this.body.getChild("right_head");
		this.tail = this.body.getChild("tail");
		this.wispLeft = this.body.getChild("wisp_left");
		this.wispRight = this.body.getChild("wisp_right");
		this.animatedParts = new ModelPart[] {
			this.body, this.centerHead, this.leftHead, this.rightHead,
			this.tail, this.wispLeft, this.wispRight
		};
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Floating torso centered comfortably above entity bottom (Y=24)
		PartDefinition body = root.addOrReplaceChild(
			"body",
			CubeListBuilder.create()
				// Obsidian shoulder crossbar (12x3x3)
				.texOffs(0, 16).addBox(-6.0f, -1.5f, -1.5f, 12.0f, 3.0f, 3.0f)
				// Central spine (2x8x2)
				.texOffs(0, 24).addBox(-1.0f, 1.2f, -0.5f, 2.0f, 8.0f, 2.0f)
				// 3 crisp mini horizontal ribs
				.texOffs(12, 24).addBox(-3.5f, 2.3f, -1.5f, 7.0f, 1.0f, 3.0f)
				.texOffs(12, 24).addBox(-3.5f, 4.4f, -1.5f, 7.0f, 1.0f, 3.0f)
				.texOffs(12, 24).addBox(-3.0f, 6.5f, -1.3f, 6.0f, 1.0f, 3.0f, new CubeDeformation(-0.2f, 0.0f, -0.2f)),
			PartPose.offset(0.0f, 6.0f, 0.0f)
		);

		// Curling articulated Wither tail
		body.addOrReplaceChild(
			"tail",
			CubeListBuilder.create()
				.texOffs(36, 24).addBox(-1.0f, 0.0f, -1.0f, 2.0f, 5.0f, 2.0f)
				.texOffs(36, 24).addBox(-0.8f, 4.4f, 0.4f, 1.6f, 4.2f, 1.6f, new CubeDeformation(-0.2f)),
			PartPose.offsetAndRotation(0.0f, 9.0f, 0.4f, 0.34f, 0.0f, 0.0f)
		);

		// Small tattered ghostly wing wisps behind the shoulders
		body.addOrReplaceChild(
			"wisp_left",
			CubeListBuilder.create().texOffs(0, 38).addBox(0.0f, 0.0f, 0.0f, 5.0f, 9.0f, 1.0f),
			PartPose.offsetAndRotation(1.5f, -0.5f, 1.8f, 0.42f, 0.28f, -0.22f)
		);
		body.addOrReplaceChild(
			"wisp_right",
			CubeListBuilder.create().texOffs(0, 38).mirror().addBox(-5.0f, 0.0f, 0.0f, 5.0f, 9.0f, 1.0f),
			PartPose.offsetAndRotation(-1.5f, -0.5f, 1.8f, 0.42f, -0.28f, 0.22f)
		);

		// Central Mini Crowned Skull (6x6x6) + 3 tiny swept-back crown horns
		PartDefinition centerHead = body.addOrReplaceChild(
			"center_head",
			CubeListBuilder.create().texOffs(0, 0).addBox(-3.0f, -6.0f, -3.0f, 6.0f, 6.0f, 6.0f),
			PartPose.offset(0.0f, -1.8f, -0.5f)
		);
		centerHead.addOrReplaceChild("crown_mid",
			CubeListBuilder.create().texOffs(48, 0).addBox(-0.5f, -3.0f, -0.5f, 1.0f, 3.0f, 1.0f),
			PartPose.offsetAndRotation(0.0f, -5.8f, -1.6f, -0.28f, 0.0f, 0.0f));
		centerHead.addOrReplaceChild("crown_l",
			CubeListBuilder.create().texOffs(48, 0).addBox(-0.5f, -2.6f, -0.5f, 1.0f, 2.8f, 1.0f),
			PartPose.offsetAndRotation(2.0f, -5.7f, -1.0f, -0.32f, 0.0f, 0.34f));
		centerHead.addOrReplaceChild("crown_r",
			CubeListBuilder.create().texOffs(48, 0).addBox(-0.5f, -2.6f, -0.5f, 1.0f, 2.8f, 1.0f),
			PartPose.offsetAndRotation(-2.0f, -5.7f, -1.0f, -0.32f, 0.0f, -0.34f));

		// Left & Right Armored Mini Side Skulls (5x4x5 + icy steel-blue cap + 2 tiny curved horns)
		buildSideHead(body, "left_head", 6.2f, -0.8f, -0.3f, 1.0f);
		buildSideHead(body, "right_head", -6.2f, -0.8f, -0.3f, -1.0f);

		return LayerDefinition.create(mesh, 64, 64);
	}

	private static void buildSideHead(PartDefinition body, String name, float x, float y, float z, float side) {
		PartDefinition head = body.addOrReplaceChild(
			name,
			CubeListBuilder.create()
				.texOffs(26, 0).addBox(-2.5f, -2.5f, -2.5f, 5.0f, 4.0f, 5.0f)
				.texOffs(26, 10).addBox(-2.5f, -3.4f, -2.5f, 5.0f, 1.0f, 5.0f, new CubeDeformation(0.15f, 0.05f, 0.15f)),
			PartPose.offsetAndRotation(x, y, z, 0.08f, side * -0.25f, side * 0.14f)
		);
		head.addOrReplaceChild("horn_outer",
			CubeListBuilder.create().texOffs(54, 0).addBox(-0.5f, -2.8f, -0.5f, 1.0f, 3.0f, 1.0f),
			PartPose.offsetAndRotation(side * 1.6f, -3.2f, -0.6f, -0.26f, 0.0f, side * 0.36f));
		head.addOrReplaceChild("horn_inner",
			CubeListBuilder.create().texOffs(54, 0).addBox(-0.5f, -2.4f, -0.5f, 1.0f, 2.6f, 1.0f),
			PartPose.offsetAndRotation(side * -0.8f, -3.2f, -1.0f, -0.22f, 0.0f, side * -0.14f));
	}

	@Override
	public ModelPart root() {
		return this.root;
	}

	@Override
	public void setupAnim(
		MiniWytherEntity entity,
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

		this.body.y += Mth.sin(t * 0.18f) * 1.4f;
		this.body.xRot = 0.08f + glide * 0.30f;

		float yawRad = Mth.clamp(Mth.wrapDegrees(netHeadYaw), -50.0f, 50.0f) * Mth.DEG_TO_RAD;
		float pitchRad = Mth.clamp(Mth.wrapDegrees(headPitch), -30.0f, 30.0f) * Mth.DEG_TO_RAD;
		this.centerHead.yRot = Mth.clamp(yawRad * 0.85f, -50.0f * Mth.DEG_TO_RAD, 50.0f * Mth.DEG_TO_RAD);
		this.centerHead.xRot = Mth.clamp(pitchRad * 0.75f, -30.0f * Mth.DEG_TO_RAD, 30.0f * Mth.DEG_TO_RAD);

		this.leftHead.yRot = Mth.clamp(-0.25f + yawRad * 0.55f + Mth.sin(t * 0.14f) * 0.12f, -50.0f * Mth.DEG_TO_RAD, 50.0f * Mth.DEG_TO_RAD);
		this.rightHead.yRot = Mth.clamp(0.25f + yawRad * 0.55f + Mth.cos(t * 0.14f) * 0.12f, -50.0f * Mth.DEG_TO_RAD, 50.0f * Mth.DEG_TO_RAD);
		this.leftHead.xRot = Mth.clamp(0.08f + pitchRad * 0.55f, -30.0f * Mth.DEG_TO_RAD, 30.0f * Mth.DEG_TO_RAD);
		this.rightHead.xRot = Mth.clamp(0.08f + pitchRad * 0.55f, -30.0f * Mth.DEG_TO_RAD, 30.0f * Mth.DEG_TO_RAD);

		this.tail.xRot = 0.34f + glide * 0.38f + Mth.sin(t * 0.22f) * 0.18f;
		this.wispLeft.xRot = 0.42f + glide * 0.36f + Mth.sin(t * 0.20f) * 0.12f;
		this.wispRight.xRot = 0.42f + glide * 0.36f + Mth.cos(t * 0.20f) * 0.12f;
	}
}

