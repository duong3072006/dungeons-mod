package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.GlacialSpikeEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * 3-crystal jagged glowing ice cluster model for {@link GlacialSpikeEntity}.
 */
public class GlacialSpikeModel extends HierarchicalModel<GlacialSpikeEntity> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("glacial_spike"), "main"
	);

	private final ModelPart root;

	public GlacialSpikeModel(ModelPart root) {
		this.root = root.getChild("root");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot().addOrReplaceChild(
			"root",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, 24.0f, 0.0f)
		);

		// Central towering crystal spire
		root.addOrReplaceChild(
			"main_spire",
			CubeListBuilder.create()
				.texOffs(0, 0).addBox(-3.5f, -24.0f, -3.5f, 7.0f, 24.0f, 7.0f)
				.texOffs(8, 2).addBox(-2.0f, -31.0f, -2.0f, 4.0f, 8.0f, 4.0f),
			PartPose.offsetAndRotation(0.0f, 0.0f, 0.0f, -0.08f, 0.35f, 0.05f)
		);
		// Left jagged crystal shard
		root.addOrReplaceChild(
			"left_shard",
			CubeListBuilder.create()
				.texOffs(0, 4).addBox(-2.4f, -17.0f, -2.4f, 4.8f, 17.5f, 4.8f),
			PartPose.offsetAndRotation(-3.5f, 0.0f, 1.5f, 0.16f, 0.45f, -0.34f)
		);
		// Right jagged crystal shard
		root.addOrReplaceChild(
			"right_shard",
			CubeListBuilder.create()
				.texOffs(0, 4).addBox(-2.2f, -15.0f, -2.2f, 4.4f, 15.5f, 4.4f),
			PartPose.offsetAndRotation(3.5f, 0.0f, -1.2f, -0.22f, -0.38f, 0.36f)
		);

		return LayerDefinition.create(mesh, 32, 32);
	}

	@Override
	public ModelPart root() {
		return this.root;
	}

	@Override
	public void setupAnim(GlacialSpikeEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		// Vertical eruption driven cleanly by GlacialSpikeRenderer poseStack scaling
	}
}

