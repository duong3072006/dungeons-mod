package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.SwampRootSpikeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Multi-pronged jagged swamp mangrove root spike mesh for {@code chroniclekeeps:swamp_root_spike}.
 * Grounded cleanly at {@code y = 24.0} (world {@code y = 0.0}) with intertwined thorny spires.
 */
public class SwampRootSpikeModel extends EntityModel<SwampRootSpikeEntity> {
	public static final ModelLayerLocation LAYER_LOCATION =
		new ModelLayerLocation(ChronicleKeepsMod.id("swamp_root_spike"), "main");

	private final ModelPart root;

	public SwampRootSpikeModel(ModelPart root) {
		this.root = root.getChild("root");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition part = mesh.getRoot();

		PartDefinition root = part.addOrReplaceChild(
			"root",
			CubeListBuilder.create()
				// Mossy mounded root base collar touching ground y = 24.0
				.texOffs(0, 44).addBox(-6.0f, 19.5f, -6.0f, 12.0f, 4.5f, 12.0f, CubeDeformation.NONE)
				// Central lower root trunk
				.texOffs(0, 0).addBox(-3.5f, 6.0f, -3.5f, 7.0f, 15.0f, 7.0f, CubeDeformation.NONE),
			PartPose.ZERO
		);

		// Slightly arched sharp main central spear tip
		root.addOrReplaceChild(
			"main_tip",
			CubeListBuilder.create()
				.texOffs(28, 0).addBox(-2.2f, -14.0f, -2.2f, 4.4f, 15.0f, 4.4f, CubeDeformation.NONE)
				.texOffs(46, 0).addBox(-1.1f, -21.0f, -1.1f, 2.2f, 8.0f, 2.2f, CubeDeformation.NONE),
			PartPose.offsetAndRotation(0.0f, 6.5f, 0.0f, 0.08f, 0.35f, -0.06f)
		);

		// Flanking curved root thorn A (leaning outward-front-right)
		root.addOrReplaceChild(
			"thorn_a",
			CubeListBuilder.create()
				.texOffs(0, 22).addBox(-2.0f, -13.0f, -2.0f, 4.0f, 14.0f, 4.0f, CubeDeformation.NONE)
				.texOffs(16, 22).addBox(-1.0f, -19.0f, -1.0f, 2.0f, 7.0f, 2.0f, CubeDeformation.NONE),
			PartPose.offsetAndRotation(3.0f, 21.0f, -2.4f, 0.28f, 0.15f, 0.24f)
		);

		// Flanking curved root thorn B (leaning outward-back-left)
		root.addOrReplaceChild(
			"thorn_b",
			CubeListBuilder.create()
				.texOffs(28, 22).addBox(-2.0f, -12.0f, -2.0f, 4.0f, 13.0f, 4.0f, CubeDeformation.NONE)
				.texOffs(44, 22).addBox(-1.0f, -18.0f, -1.0f, 2.0f, 7.0f, 2.0f, CubeDeformation.NONE),
			PartPose.offsetAndRotation(-3.0f, 21.5f, 2.5f, -0.26f, -0.20f, -0.24f)
		);

		// Flanking curved root thorn C (tight side spur)
		root.addOrReplaceChild(
			"thorn_c",
			CubeListBuilder.create()
				.texOffs(0, 22).addBox(-1.5f, -10.5f, -1.5f, 3.0f, 11.5f, 3.0f, CubeDeformation.NONE),
			PartPose.offsetAndRotation(-2.6f, 22.0f, -2.8f, 0.22f, 0.45f, -0.22f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(SwampRootSpikeEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
		this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
	}
}

