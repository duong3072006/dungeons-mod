package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.entity.MegalodonEntity;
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
 * Sketchfab-accurate Blockbench Abyssal Megalodon model (256x256 UV atlas):
 * - Sleek pale ice-slate armored head with seamless 45-degree pointed diamond snout, sloped crown ridge,
 *   clean recessed dark eyes beneath the snout plane (no protruding side blocks), tucked overhanging underbite
 *   lower jaw with crimson inner mouth, hidden-when-closed interlocking teeth, and fine tattered chin fringes.
 * - Muscular 4-segment telescoping octagonal torso with smooth 42-degree beveled flanks, flat slate belly keel,
 *   neat mid-flank cyan-tipped lateral studs, and tight backward-swept sawtooth dorsal ridge spines.
 * - Curved shark-silhouette main dorsal fin with upper-rear battle notch, true backward-swept hierarchical
 *   triple-notched pectoral paddles, and broad crescent heterocercal caudal tail fin with lateral caudal keels.
 * - Bold hollow-link rusted iron neck collar + right-flank draped trailing chains, 5 forward-angled slender
 *   harpoon stakes with single crisp hollow square iron pommel loops & cyan wound splashes, and 6 orbiting white motes.
 */
public class MegalodonModel extends HierarchicalModel<MegalodonEntity> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
		ChronicleKeepsMod.id("megalodon"), "main"
	);

	private final ModelPart root;
	private final ModelPart bodyRoot;
	private final ModelPart torso1;
	private final ModelPart head;
	private final ModelPart headHi;
	private final ModelPart jaw;
	private final ModelPart leftPectoral;
	private final ModelPart rightPectoral;
	private final ModelPart chainTrailUpper;
	private final ModelPart chainTrailLower;
	private final ModelPart torso2;
	private final ModelPart torso3;
	private final ModelPart torso4;
	private final ModelPart tailFin;
	private final ModelPart[] motes;
	private final ModelPart[] animatedParts;
	private float currentPartialTick;

	public MegalodonModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.root = root;
		this.bodyRoot = root.getChild("body_root");
		this.torso1 = this.bodyRoot.getChild("torso1");
		this.head = this.torso1.getChild("head");
		this.headHi = this.head.getChild("head_hi");
		this.headHi.xScale = 0.5f;
		this.headHi.yScale = 0.5f;
		this.headHi.zScale = 0.5f;
		this.jaw = this.headHi.getChild("jaw");
		this.leftPectoral = this.torso1.getChild("left_pectoral");
		this.rightPectoral = this.torso1.getChild("right_pectoral");
		this.chainTrailUpper = this.torso1.getChild("chain_trail_upper");
		this.chainTrailLower = this.torso1.getChild("chain_trail_lower");
		this.torso2 = this.torso1.getChild("torso2");
		this.torso3 = this.torso2.getChild("torso3");
		this.torso4 = this.torso3.getChild("torso4");
		this.tailFin = this.torso4.getChild("tail_fin");
		this.motes = new ModelPart[6];
		for (int i = 0; i < 6; i++) {
			this.motes[i] = this.bodyRoot.getChild("mote_" + i);
		}
		this.animatedParts = new ModelPart[] {
			this.bodyRoot, this.torso1, this.head, this.jaw,
			this.leftPectoral, this.rightPectoral,
			this.chainTrailUpper, this.chainTrailLower,
			this.torso2, this.torso3, this.torso4, this.tailFin,
			this.motes[0], this.motes[1], this.motes[2], this.motes[3], this.motes[4], this.motes[5]
		};
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Centered cleanly inside the enlarged 4.2 x 2.8 giant Megalodon hitbox (feet at Y=24)
		PartDefinition bodyRoot = root.addOrReplaceChild(
			"body_root",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, 14.0f, -2.0f)
		);

		// =========================================================================
		// 1. TORSO SEGMENT 1 (Thick muscular octagonal main hull: Z = -12 .. +3)
		// =========================================================================
		PartDefinition torso1 = bodyRoot.addOrReplaceChild(
			"torso1",
			CubeListBuilder.create()
				// Main mid-flank core (18 x 11 x 15)
				.texOffs(0, 44).addBox(-9.0f, -5.2f, -12.0f, 18.0f, 11.0f, 15.0f)
				// Flat dorsal top deck (10 x 4 x 15)
				.texOffs(68, 44).addBox(-5.0f, -9.2f, -12.0f, 10.0f, 4.0f, 15.0f)
				// Narrow flat clean slate-grey belly keel (12 x 3 x 15)
				.texOffs(160, 44).addBox(-6.0f, 5.4f, -12.0f, 12.0f, 3.0f, 15.0f),
			PartPose.ZERO
		);

		// Seamless 42-degree octagonal upper-flank armor slopes on Torso 1
		torso1.addOrReplaceChild("torso1_bevel_l",
			CubeListBuilder.create().texOffs(120, 44).addBox(-3.0f, -2.0f, -7.5f, 6.0f, 4.0f, 15.0f),
			PartPose.offsetAndRotation(6.1f, -6.2f, -4.5f, 0.0f, 0.0f, 0.72f));
		torso1.addOrReplaceChild("torso1_bevel_r",
			CubeListBuilder.create().texOffs(120, 44).mirror().addBox(-3.0f, -2.0f, -7.5f, 6.0f, 4.0f, 15.0f),
			PartPose.offsetAndRotation(-6.1f, -6.2f, -4.5f, 0.0f, 0.0f, -0.72f));

		// Compact cyan-tipped lateral ridge studs along mid-flank (4 per side on Seg 1)
		addLateralStudRow(torso1, "t1", 9.0f, 0.2f, -9.5f, 3.6f, 4);

		// 2 tight dorsal ridge spines just behind the neck collar in front of main dorsal fin
		addDorsalSpine(torso1, "t1_pre_spine_0", -10.0f, -9.0f);
		addDorsalSpine(torso1, "t1_pre_spine_1", -7.2f, -9.1f);

		// =========================================================================
		// 2. CURVED SHARK-SILHOUETTE MAIN DORSAL FIN (Smooth convex front arc + crisp rear battle notch!)
		// =========================================================================
		PartDefinition dorsal = torso1.addOrReplaceChild(
			"dorsal_fin",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, -8.8f, -3.2f)
		);
		// Smooth continuous swept-back leading edge with dramatic rear square notch (matches 146!)
		dorsal.addOrReplaceChild("dorsal_base",
			CubeListBuilder.create().texOffs(0, 134).addBox(-1.5f, -7.2f, -5.5f, 3.0f, 8.0f, 11.0f),
			PartPose.offsetAndRotation(0.0f, 0.2f, 1.5f, -0.14f, 0.0f, 0.0f));
		dorsal.addOrReplaceChild("dorsal_mid",
			CubeListBuilder.create().texOffs(30, 134).addBox(-1.0f, -7.0f, -4.0f, 2.0f, 7.0f, 8.0f, new CubeDeformation(0.25f, 0.0f, 0.0f)),
			PartPose.offsetAndRotation(0.0f, -5.8f, 1.6f, -0.24f, 0.0f, 0.0f));
		dorsal.addOrReplaceChild("dorsal_upper",
			CubeListBuilder.create().texOffs(52, 134).addBox(-1.0f, -6.0f, -3.0f, 2.0f, 6.0f, 6.0f),
			PartPose.offsetAndRotation(0.0f, -11.4f, 2.4f, -0.36f, 0.0f, 0.0f));
		// Stepped upper tip creating the crisp rear square battle-notch while keeping the front edge smooth
		dorsal.addOrReplaceChild("dorsal_tip",
			CubeListBuilder.create().texOffs(68, 134).addBox(-1.0f, -4.4f, -2.5f, 2.0f, 4.0f, 5.0f),
			PartPose.offsetAndRotation(0.0f, -15.6f, 4.2f, -0.58f, 0.0f, 0.0f));

		// =========================================================================
		// 3. SWEPT HIERARCHICAL TRIPLE-NOTCHED PECTORAL PADDLES (35-45 deg back sweep + graceful droop!)
		// =========================================================================
		buildPectoralFin(torso1, "left_pectoral", 1.0f);
		buildPectoralFin(torso1, "right_pectoral", -1.0f);

		// =========================================================================
		// 4. BOLD HOLLOW-LINK IRON CHAIN COLLAR + RIGHT-FLANK DRAPED TRAILING CHAINS
		// =========================================================================
		buildChainCollar(torso1);

		// Right-flank ONLY (-X): 2 sleek forged broken chain strands draping cleanly over the right shoulder (matches 146 & 224!)
		CubeDeformation chainSlim = new CubeDeformation(-0.22f);
		PartDefinition chainTrailUpper = torso1.addOrReplaceChild(
			"chain_trail_upper",
			CubeListBuilder.create()
				.texOffs(28, 178).addBox(-1.0f, -1.0f, 0.0f, 2.0f, 2.0f, 5.0f, chainSlim)
				.texOffs(46, 178).addBox(-1.0f, -2.0f, 4.0f, 2.0f, 5.0f, 2.0f, chainSlim)
				.texOffs(28, 178).addBox(-1.0f, -0.4f, 5.2f, 2.0f, 2.0f, 5.0f, chainSlim)
				.texOffs(46, 178).addBox(-1.0f, -1.2f, 9.2f, 2.0f, 5.0f, 2.0f, chainSlim)
				.texOffs(28, 178).addBox(-1.0f, 0.4f, 10.4f, 2.0f, 2.0f, 5.0f, chainSlim),
			PartPose.offsetAndRotation(-9.9f, -2.8f, -10.8f, -0.22f, -0.05f, 0.08f)
		);
		PartDefinition chainTrailLower = torso1.addOrReplaceChild(
			"chain_trail_lower",
			CubeListBuilder.create()
				.texOffs(28, 178).addBox(-1.0f, -1.0f, 0.0f, 2.0f, 2.0f, 5.0f, chainSlim)
				.texOffs(46, 178).addBox(-1.0f, -2.0f, 4.0f, 2.0f, 5.0f, 2.0f, chainSlim)
				.texOffs(28, 178).addBox(-1.0f, -1.2f, 5.2f, 2.0f, 2.0f, 5.0f, chainSlim)
				.texOffs(46, 178).addBox(-1.0f, -2.2f, 9.2f, 2.0f, 5.0f, 2.0f, chainSlim)
				.texOffs(28, 178).addBox(-1.0f, -1.0f, 10.4f, 2.0f, 2.0f, 5.0f, chainSlim),
			PartPose.offsetAndRotation(-9.8f, 3.0f, -10.5f, 0.24f, -0.07f, -0.06f)
		);

		// Embedded Backward-Angled Slender Harpoons on Torso 1 (Right #1 & Left #1 — matches Sketchfab 146, 224, 229!)
		addHarpoon(torso1, "harpoon_right_1", -5.8f, -6.5f, -3.5f, -0.56f, 0.0f, -0.52f);
		addHarpoon(torso1, "harpoon_left_1", 5.8f, -6.5f, -5.2f, -0.48f, 0.0f, 0.54f);

		// =========================================================================
		// 5. 2X CRISP BLOCKBENCH HEAD (0.5x scaled head_hi -> exact Sketchfab close-up match!)
		//    - Tall sculpted pale sea-slate cranium + peaked triangular dorsal crown crest
		//    - Steeply pitched (~25 deg downward) overhanging snout & seamless 45-deg diamond nose
		//    - Slanted angry shark eye right at snout/diamond seam, crimson wedge grin + spaced fangs
		//    - Sculpted cheek-plate lower jaw + wild forward-swept curved/zigzag chin tendrils
		//    - Steeply backward-tilted forehead harpoon with crisp 8x8 hollow octagonal iron pommel ring
		// =========================================================================
		PartDefinition head = torso1.addOrReplaceChild(
			"head",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, 0.2f, -11.4f)
		);
		PartDefinition headHi = head.addOrReplaceChild(
			"head_hi",
			CubeListBuilder.create()
				// Tall boxy pale sea-slate rear cranium (32 x 30 x 22 -> physically 16 x 15 x 11)
				.texOffs(0, 200).addBox(-16.0f, -15.0f, -22.0f, 32.0f, 30.0f, 22.0f),
			PartPose.ZERO
		);

		// Sleek peaked triangular dorsal crown crest rising sharply at ~45 deg to a sharp apex at the collar (matches bcecda15.jpg!)
		headHi.addOrReplaceChild("crown_slope",
			CubeListBuilder.create().texOffs(112, 200).addBox(-10.0f, -9.0f, -11.0f, 20.0f, 12.0f, 20.0f),
			PartPose.offsetAndRotation(0.0f, -11.0f, -10.0f, 0.76f, 0.0f, 0.0f));

		// Steeply downward-pitched (~25 deg) overhanging shark snout plugging flush into top-front of cranium!
		PartDefinition snout = headHi.addOrReplaceChild(
			"snout_hi",
			CubeListBuilder.create()
				.texOffs(264, 200).addBox(-15.0f, 0.0f, -21.0f, 30.0f, 15.0f, 22.0f)
				// Recessed deep crimson inner upper palate along underside of the sloped snout
				.texOffs(128, 260).addBox(-12.2f, 13.8f, -20.5f, 24.4f, 4.0f, 20.0f, new CubeDeformation(-1.2f, 0.0f, 0.0f)),
			PartPose.offsetAndRotation(0.0f, -14.2f, -21.0f, 0.43f, 0.0f, 0.0f)
		);

		// Seamless 45-degree rotated pointed diamond nose tip (100% coplanar with snout top & bottom!)
		snout.addOrReplaceChild("nose_diamond_hi",
			CubeListBuilder.create().texOffs(372, 200).addBox(-10.0f, 0.0f, -10.0f, 20.0f, 15.0f, 20.0f, new CubeDeformation(0.60f, -0.02f, 0.60f)),
			PartPose.offsetAndRotation(0.0f, 0.0f, -21.0f, 0.0f, Mth.PI * 0.25f, 0.0f));

		// Spaced individual razor ivory fangs + signature slightly longer bone fang visible right beneath the eye!
		snout.addOrReplaceChild("teeth_upper_front",
			CubeListBuilder.create().texOffs(218, 260).addBox(-10.0f, 0.0f, 0.0f, 20.0f, 7.0f, 0.0f),
			PartPose.offset(0.0f, 14.5f, -21.2f));
		snout.addOrReplaceChild("teeth_upper_left",
			CubeListBuilder.create().texOffs(264, 260).addBox(0.0f, 0.0f, -10.0f, 0.0f, 8.0f, 20.0f),
			PartPose.offset(13.5f, 14.6f, -12.0f));
		snout.addOrReplaceChild("teeth_upper_right",
			CubeListBuilder.create().texOffs(264, 260).addBox(0.0f, 0.0f, -10.0f, 0.0f, 8.0f, 20.0f),
			PartPose.offset(-13.5f, 14.6f, -12.0f));

		// Forehead Harpoon Stake #5 steeply angled backward (~33 deg) with crisp 8x8 hollow octagonal iron pommel ring!
		PartDefinition foreheadHarpoon = headHi.addOrReplaceChild(
			"harpoon_forehead_hi",
			CubeListBuilder.create()
				.texOffs(0, 300).addBox(-1.5f, -17.0f, -1.5f, 3.0f, 17.0f, 3.0f, new CubeDeformation(-0.20f)),
			PartPose.offsetAndRotation(0.0f, -10.5f, -27.5f, -0.58f, 0.0f, 0.0f)
		);
		foreheadHarpoon.addOrReplaceChild("ring_hi",
			CubeListBuilder.create().texOffs(16, 300).addBox(-4.0f, -8.0f, 0.0f, 8.0f, 8.0f, 0.0f),
			PartPose.offsetAndRotation(0.0f, -16.5f, 0.0f, 0.0f, 0.62f, 0.0f));

		// Recessed Horizontal Underbite Lower Jaw + Sculpted Cheek Armor Plates + Wild Curved Chin Tendrils!
		PartDefinition jaw = headHi.addOrReplaceChild(
			"jaw",
			CubeListBuilder.create()
				.texOffs(0, 260).addBox(-11.5f, 0.0f, -22.0f, 23.0f, 9.0f, 22.0f),
			PartPose.offsetAndRotation(0.0f, 6.2f, -18.5f, 0.0f, 0.0f, 0.0f)
		);
		// Raised sculpted lower cheek armor bosses on left & right of jaw (matches Sketchfab closeup!)
		jaw.addOrReplaceChild("jaw_cheek_left",
			CubeListBuilder.create().texOffs(96, 260).addBox(-1.5f, -3.0f, -5.0f, 4.0f, 6.0f, 10.0f),
			PartPose.offsetAndRotation(10.8f, 4.8f, -10.5f, 0.0f, 0.14f, -0.10f));
		jaw.addOrReplaceChild("jaw_cheek_right",
			CubeListBuilder.create().texOffs(96, 260).mirror().addBox(-2.5f, -3.0f, -5.0f, 4.0f, 6.0f, 10.0f),
			PartPose.offsetAndRotation(-10.8f, 4.8f, -10.5f, 0.0f, -0.14f, 0.10f));

		// Lower interlocking teeth (hidden cleanly inside snout rim when closed, terrifying when jaws snap open!)
		jaw.addOrReplaceChild("teeth_lower_front",
			CubeListBuilder.create().texOffs(218, 272).addBox(-9.0f, -5.8f, 0.0f, 18.0f, 6.0f, 0.0f),
			PartPose.offset(0.0f, 0.2f, -20.5f));
		jaw.addOrReplaceChild("teeth_lower_left",
			CubeListBuilder.create().texOffs(310, 260).addBox(0.0f, -5.8f, -9.0f, 0.0f, 6.0f, 18.0f),
			PartPose.offset(10.0f, 0.2f, -11.5f));
		jaw.addOrReplaceChild("teeth_lower_right",
			CubeListBuilder.create().texOffs(310, 260).addBox(0.0f, -5.8f, -9.0f, 0.0f, 6.0f, 18.0f),
			PartPose.offset(-10.0f, 0.2f, -11.5f));

		// Wild forward-swept curved/zigzag tattered chin tendrils clustered under the overhanging front chin (matches bcecda15.jpg!)
		jaw.addOrReplaceChild("chin_tendril_front",
			CubeListBuilder.create().texOffs(352, 260).addBox(-11.0f, 0.0f, 0.0f, 22.0f, 11.0f, 0.0f),
			PartPose.offsetAndRotation(0.0f, 2.0f, -21.8f, -0.45f, 0.0f, 0.0f));
		jaw.addOrReplaceChild("chin_tendril_left_front",
			CubeListBuilder.create().texOffs(400, 260).addBox(0.0f, 0.0f, -11.0f, 0.0f, 10.0f, 22.0f),
			PartPose.offsetAndRotation(11.3f, 2.2f, -15.5f, -0.20f, 0.08f, -0.18f));
		jaw.addOrReplaceChild("chin_tendril_right_front",
			CubeListBuilder.create().texOffs(400, 260).addBox(0.0f, 0.0f, -11.0f, 0.0f, 10.0f, 22.0f),
			PartPose.offsetAndRotation(-11.3f, 2.2f, -15.5f, -0.20f, -0.08f, 0.18f));
		// Subtle short wispy underside jaw fringes hugging closely under the chin (no stiff long comb legs!)
		jaw.addOrReplaceChild("chin_fringe_left",
			CubeListBuilder.create().texOffs(450, 260).addBox(0.0f, 0.0f, -10.0f, 0.0f, 5.0f, 20.0f),
			PartPose.offsetAndRotation(8.5f, 8.6f, -11.0f, 0.0f, 0.0f, -0.14f));
		jaw.addOrReplaceChild("chin_fringe_right",
			CubeListBuilder.create().texOffs(450, 260).addBox(0.0f, 0.0f, -10.0f, 0.0f, 5.0f, 20.0f),
			PartPose.offsetAndRotation(-8.5f, 8.6f, -11.0f, 0.0f, 0.0f, 0.14f));

		// =========================================================================
		// 6. TORSO SEGMENT 2 (Telescoping octagonal mid-body: Z = 0..13 relative)
		// =========================================================================
		PartDefinition torso2 = torso1.addOrReplaceChild(
			"torso2",
			CubeListBuilder.create()
				.texOffs(0, 72).addBox(-7.5f, -4.5f, 0.0f, 15.0f, 9.0f, 13.0f)
				.texOffs(58, 72).addBox(-4.5f, -7.6f, 0.0f, 9.0f, 3.0f, 13.0f)
				.texOffs(140, 72).addBox(-5.0f, 4.3f, 0.0f, 10.0f, 2.0f, 13.0f),
			PartPose.offset(0.0f, 0.2f, 2.5f)
		);
		torso2.addOrReplaceChild("torso2_bevel_l",
			CubeListBuilder.create().texOffs(104, 72).addBox(-2.5f, -1.5f, -6.5f, 5.0f, 3.0f, 13.0f),
			PartPose.offsetAndRotation(5.2f, -5.3f, 6.5f, 0.0f, 0.0f, 0.72f));
		torso2.addOrReplaceChild("torso2_bevel_r",
			CubeListBuilder.create().texOffs(104, 72).mirror().addBox(-2.5f, -1.5f, -6.5f, 5.0f, 3.0f, 13.0f),
			PartPose.offsetAndRotation(-5.2f, -5.3f, 6.5f, 0.0f, 0.0f, -0.72f));

		addLateralStudRow(torso2, "t2", 7.5f, 0.0f, 2.0f, 3.6f, 3);
		addDorsalSpine(torso2, "t2_spine_0", 2.0f, -7.5f);
		addDorsalSpine(torso2, "t2_spine_1", 5.8f, -7.5f);
		addDorsalSpine(torso2, "t2_spine_2", 9.6f, -7.5f);

		// Embedded Harpoon Right #2 on Torso 2 upper-right bevel (angled backward like Sketchfab 224!)
		addHarpoon(torso2, "harpoon_right_2", -4.8f, -5.7f, 4.2f, -0.56f, 0.0f, -0.52f);

		// =========================================================================
		// 7. TORSO SEGMENT 3 (Tapered octagonal rear body: Z = 0..11 relative)
		// =========================================================================
		PartDefinition torso3 = torso2.addOrReplaceChild(
			"torso3",
			CubeListBuilder.create()
				.texOffs(0, 96).addBox(-6.0f, -3.8f, 0.0f, 12.0f, 8.0f, 11.0f)
				.texOffs(48, 96).addBox(-3.5f, -6.4f, 0.0f, 7.0f, 3.0f, 11.0f)
				.texOffs(118, 96).addBox(-4.0f, 3.8f, 0.0f, 8.0f, 2.0f, 11.0f),
			PartPose.offset(0.0f, 0.0f, 12.2f)
		);
		torso3.addOrReplaceChild("torso3_bevel_l",
			CubeListBuilder.create().texOffs(86, 96).addBox(-2.0f, -1.0f, -5.5f, 4.0f, 2.0f, 11.0f),
			PartPose.offsetAndRotation(4.2f, -4.4f, 5.5f, 0.0f, 0.0f, 0.72f));
		torso3.addOrReplaceChild("torso3_bevel_r",
			CubeListBuilder.create().texOffs(86, 96).mirror().addBox(-2.0f, -1.0f, -5.5f, 4.0f, 2.0f, 11.0f),
			PartPose.offsetAndRotation(-4.2f, -4.4f, 5.5f, 0.0f, 0.0f, -0.72f));

		addLateralStudRow(torso3, "t3", 6.0f, 0.0f, 2.0f, 3.4f, 3);
		addDorsalSpine(torso3, "t3_spine_0", 2.0f, -6.3f);
		addDorsalSpine(torso3, "t3_spine_1", 5.8f, -6.3f);
		addDorsalSpine(torso3, "t3_spine_2", 9.4f, -6.3f);

		// Embedded Harpoon Left #2 on Torso 3 upper-left bevel (asymmetrical rear stake, angled backward!)
		addHarpoon(torso3, "harpoon_left_2", 3.8f, -4.8f, 4.0f, -0.50f, 0.0f, 0.52f);

		// =========================================================================
		// 8. TORSO SEGMENT 4 (Sleek tail peduncle + lateral caudal keels)
		// =========================================================================
		PartDefinition torso4 = torso3.addOrReplaceChild(
			"torso4",
			CubeListBuilder.create()
				.texOffs(0, 116).addBox(-4.0f, -3.0f, 0.0f, 8.0f, 6.0f, 9.0f)
				.texOffs(36, 116).addBox(-2.5f, -4.6f, 0.0f, 5.0f, 2.0f, 9.0f)
				// Horizontal lateral caudal stabilizer keels flanking tail root
				.texOffs(66, 116).addBox(3.4f, -1.0f, 2.0f, 3.0f, 2.0f, 7.0f)
				.texOffs(66, 116).mirror().addBox(-6.4f, -1.0f, 2.0f, 3.0f, 2.0f, 7.0f),
			PartPose.offset(0.0f, 0.0f, 10.2f)
		);
		addLateralStudRow(torso4, "t4", 4.0f, 0.0f, 1.5f, 3.2f, 2);
		addDorsalSpine(torso4, "t4_spine_0", 2.2f, -4.5f);
		addDorsalSpine(torso4, "t4_spine_1", 5.8f, -4.5f);

		// =========================================================================
		// 9. BROAD POWERFUL CRESCENT HETEROCERCAL CAUDAL (TAIL) FIN (Matches 146 & 215!)
		// =========================================================================
		PartDefinition tailFin = torso4.addOrReplaceChild(
			"tail_fin",
			CubeListBuilder.create()
				.texOffs(0, 156).addBox(-2.0f, -4.5f, -1.0f, 4.0f, 9.0f, 7.0f),
			PartPose.offset(0.0f, 0.0f, 8.2f)
		);
		// Broad sweeping upper lobe with crisp V-notch at trailing edge
		tailFin.addOrReplaceChild("tail_upper_1",
			CubeListBuilder.create().texOffs(24, 156).addBox(-1.5f, -9.5f, -3.5f, 3.0f, 10.0f, 9.0f),
			PartPose.offsetAndRotation(0.0f, -2.5f, 4.0f, -0.44f, 0.0f, 0.0f));
		tailFin.addOrReplaceChild("tail_upper_2",
			CubeListBuilder.create().texOffs(50, 156).addBox(-1.0f, -8.5f, -3.0f, 2.0f, 9.0f, 8.0f, new CubeDeformation(0.25f, 0.0f, 0.0f)),
			PartPose.offsetAndRotation(0.0f, -9.8f, 7.6f, -0.56f, 0.0f, 0.0f));
		// Staggered double-fan upper tip forming the exact Sketchfab V-notch!
		tailFin.addOrReplaceChild("tail_upper_tip_a",
			CubeListBuilder.create().texOffs(74, 156).addBox(-1.0f, -6.5f, -2.0f, 2.0f, 7.0f, 5.0f),
			PartPose.offsetAndRotation(0.0f, -16.0f, 10.4f, -0.72f, 0.0f, 0.0f));
		tailFin.addOrReplaceChild("tail_upper_tip_b",
			CubeListBuilder.create().texOffs(90, 156).addBox(-1.0f, -4.5f, -1.5f, 2.0f, 5.0f, 4.0f),
			PartPose.offsetAndRotation(0.0f, -13.2f, 13.8f, -0.48f, 0.0f, 0.0f));

		// Broad swept lower lobe (~65% of upper lobe) with clean trailing notch
		tailFin.addOrReplaceChild("tail_lower_1",
			CubeListBuilder.create().texOffs(104, 156).addBox(-1.5f, -0.5f, -3.0f, 3.0f, 8.0f, 8.0f),
			PartPose.offsetAndRotation(0.0f, 2.5f, 3.6f, 0.46f, 0.0f, 0.0f));
		tailFin.addOrReplaceChild("tail_lower_tip",
			CubeListBuilder.create().texOffs(128, 156).addBox(-1.0f, -0.5f, -2.0f, 2.0f, 6.0f, 5.0f),
			PartPose.offsetAndRotation(0.0f, 8.4f, 6.8f, 0.64f, 0.0f, 0.0f));

		// =========================================================================
		// 10. 6 ORBITING PURE-WHITE EMISSIVE ABYSSAL MOTES (matches Sketchfab Emission)
		// =========================================================================
		for (int i = 0; i < 6; i++) {
			bodyRoot.addOrReplaceChild(
				"mote_" + i,
				CubeListBuilder.create().texOffs(120, 178).addBox(-0.45f, -0.45f, -0.45f, 1.0f, 1.0f, 1.0f, new CubeDeformation(-0.12f)),
				PartPose.ZERO
			);
		}

		return LayerDefinition.create(mesh, 512, 512);
	}

	/**
	 * True hierarchical backward-swept pectoral paddle with triple-notched trailing tip (matches 224, 229, 328, 345!).
	 */
	private static void buildPectoralFin(PartDefinition torso1, String name, float side) {
		boolean mirror = side < 0.0f;
		// Root sweeps ~25 deg BACKWARD (yRot = side * -0.44) and ~20 deg DOWNWARD (zRot = side * 0.34)
		PartDefinition fin = torso1.addOrReplaceChild(
			name,
			CubeListBuilder.create()
				.texOffs(84, 134).mirror(mirror)
				.addBox(side > 0 ? 0.0f : -6.0f, -2.0f, -4.0f, 6.0f, 4.0f, 8.0f),
			PartPose.offsetAndRotation(side * 8.2f, 4.6f, -6.2f, 0.06f, side * -0.44f, side * 0.34f)
		);
		// Broad inner paddle continuing smoothly outward & back (+10 deg more sweep)
		PartDefinition inner = fin.addOrReplaceChild("inner_blade",
			CubeListBuilder.create().texOffs(114, 134).mirror(mirror)
				.addBox(side > 0 ? 0.0f : -10.0f, -1.0f, -4.5f, 10.0f, 2.0f, 10.0f, new CubeDeformation(0.0f, 0.25f, 0.0f)),
			PartPose.offsetAndRotation(side * 4.8f, 0.2f, 0.6f, 0.0f, side * -0.18f, side * 0.04f));
		// Curved mid blade sweeping even further backward (+10 deg more -> total ~45 deg sweep!)
		PartDefinition mid = inner.addOrReplaceChild("mid_blade",
			CubeListBuilder.create().texOffs(156, 134).mirror(mirror)
				.addBox(side > 0 ? 0.0f : -9.0f, -1.0f, -4.0f, 9.0f, 2.0f, 9.0f),
			PartPose.offsetAndRotation(side * 8.8f, 0.2f, 0.8f, 0.0f, side * -0.18f, side * 0.04f));
		// Iconic staggered double/triple-notched shark paddle tips!
		mid.addOrReplaceChild("tip_fore",
			CubeListBuilder.create().texOffs(194, 134).mirror(mirror)
				.addBox(side > 0 ? 0.0f : -6.0f, -1.0f, -2.5f, 6.0f, 2.0f, 5.0f),
			PartPose.offsetAndRotation(side * 7.8f, 0.0f, -1.4f, 0.0f, side * -0.12f, 0.0f));
		mid.addOrReplaceChild("tip_mid",
			CubeListBuilder.create().texOffs(218, 134).mirror(mirror)
				.addBox(side > 0 ? 0.0f : -5.0f, -1.0f, -2.0f, 5.0f, 2.0f, 4.0f),
			PartPose.offsetAndRotation(side * 6.8f, 0.0f, 2.4f, 0.0f, side * 0.06f, 0.0f));
		mid.addOrReplaceChild("tip_aft",
			CubeListBuilder.create().texOffs(218, 134).mirror(mirror)
				.addBox(side > 0 ? 0.0f : -5.0f, -1.0f, -2.0f, 5.0f, 2.0f, 4.0f),
			PartPose.offsetAndRotation(side * 4.0f, 0.0f, 4.4f, 0.0f, side * 0.16f, 0.0f));
	}

	/**
	 * Bold rusted hollow-link iron chain collar clearly visible around the neck from EVERY camera angle (253, 224, 328).
	 */
	private static void buildChainCollar(PartDefinition torso1) {
		PartDefinition collar = torso1.addOrReplaceChild(
			"chain_collar",
			CubeListBuilder.create(),
			PartPose.offset(0.0f, -0.4f, -11.4f)
		);
		// Upper dorsal chain arch (clearly standing off the neck silhouette!)
		collar.addOrReplaceChild("link_top_c",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offsetAndRotation(0.0f, -9.8f, 0.0f, 0.0f, 0.0f, 0.0f));
		collar.addOrReplaceChild("link_top_l1",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offsetAndRotation(4.4f, -8.8f, 0.4f, 0.0f, 0.16f, 0.48f));
		collar.addOrReplaceChild("link_top_l2",
			CubeListBuilder.create().texOffs(46, 178).addBox(-1.2f, -2.5f, -1.2f, 2.0f, 5.0f, 2.0f),
			PartPose.offsetAndRotation(8.2f, -6.2f, 0.2f, 0.12f, 0.0f, -0.48f));
		collar.addOrReplaceChild("link_top_r1",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offsetAndRotation(-4.4f, -8.8f, 0.4f, 0.0f, -0.16f, -0.48f));
		collar.addOrReplaceChild("link_top_r2",
			CubeListBuilder.create().texOffs(46, 178).addBox(-1.2f, -2.5f, -1.2f, 2.0f, 5.0f, 2.0f),
			PartPose.offsetAndRotation(-8.2f, -6.2f, 0.2f, 0.12f, 0.0f, 0.48f));

		// Mid-side cheek interlocking heavy links standing clear of flanks
		collar.addOrReplaceChild("link_side_l1",
			CubeListBuilder.create().texOffs(46, 178).addBox(-1.2f, -2.5f, -1.2f, 2.0f, 5.0f, 2.0f),
			PartPose.offsetAndRotation(9.8f, -2.2f, -0.4f, 0.18f, 0.0f, -0.12f));
		collar.addOrReplaceChild("link_side_l2",
			CubeListBuilder.create().texOffs(46, 178).addBox(-1.2f, -2.5f, -1.2f, 2.0f, 5.0f, 2.0f),
			PartPose.offsetAndRotation(9.8f, 2.4f, 0.3f, -0.18f, 0.0f, 0.18f));
		collar.addOrReplaceChild("link_side_r1",
			CubeListBuilder.create().texOffs(46, 178).addBox(-1.2f, -2.5f, -1.2f, 2.0f, 5.0f, 2.0f),
			PartPose.offsetAndRotation(-9.8f, -2.2f, -0.4f, 0.18f, 0.0f, 0.12f));
		collar.addOrReplaceChild("link_side_r2",
			CubeListBuilder.create().texOffs(46, 178).addBox(-1.2f, -2.5f, -1.2f, 2.0f, 5.0f, 2.0f),
			PartPose.offsetAndRotation(-9.8f, 2.4f, 0.3f, -0.18f, 0.0f, -0.18f));

		// Heavy throat under-chain links
		collar.addOrReplaceChild("link_bot_l",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offsetAndRotation(6.2f, 6.8f, 0.0f, 0.0f, 0.0f, -0.52f));
		collar.addOrReplaceChild("link_bot_r",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offsetAndRotation(-6.2f, 6.8f, 0.0f, 0.0f, 0.0f, 0.52f));
		collar.addOrReplaceChild("link_bot_c1",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offset(-2.0f, 8.6f, -0.2f));
		collar.addOrReplaceChild("link_bot_c2",
			CubeListBuilder.create().texOffs(58, 178).addBox(-2.5f, -1.2f, -1.2f, 5.0f, 2.0f, 2.0f),
			PartPose.offset(2.0f, 8.6f, 0.2f));
	}

	private static void addLateralStudRow(PartDefinition parent, String prefix, float halfWidth, float y, float startZ, float stepZ, int count) {
		for (int i = 0; i < count; i++) {
			float z = startZ + i * stepZ;
			parent.addOrReplaceChild(prefix + "_stud_l_" + i,
				CubeListBuilder.create().texOffs(0, 178).addBox(-0.4f, -0.8f, -1.2f, 2.0f, 2.0f, 3.0f, new CubeDeformation(-0.35f)),
				PartPose.offset(halfWidth, y, z));
			parent.addOrReplaceChild(prefix + "_stud_r_" + i,
				CubeListBuilder.create().texOffs(0, 178).mirror().addBox(-1.6f, -0.8f, -1.2f, 2.0f, 2.0f, 3.0f, new CubeDeformation(-0.35f)),
				PartPose.offset(-halfWidth, y, z));
		}
	}

	private static void addDorsalSpine(PartDefinition parent, String name, float z, float y) {
		parent.addOrReplaceChild(name,
			CubeListBuilder.create().texOffs(14, 178).addBox(0.0f, -3.2f, -2.5f, 0.0f, 4.0f, 5.0f),
			PartPose.offsetAndRotation(0.0f, y, z, -0.22f, 0.0f, 0.0f));
	}

	/**
	 * Slender forward-tilted rusted iron harpoon stake with a single crisp hollow square iron pommel ring (matches 146, 224, 229!).
	 */
	private static void addHarpoon(PartDefinition parent, String name, float x, float y, float z, float rotX, float rotY, float rotZ) {
		PartDefinition stake = parent.addOrReplaceChild(
			name,
			CubeListBuilder.create()
				// Slender dark mahogany-iron stake (1.1 px thin!)
				.texOffs(76, 178).addBox(-1.0f, -8.5f, -1.0f, 2.0f, 9.0f, 2.0f, new CubeDeformation(-0.42f))
				// Glowing cyan entry wound splash flush at skin entry
				.texOffs(100, 178).addBox(-2.0f, -0.1f, -2.0f, 4.0f, 0.0f, 4.0f),
			PartPose.offsetAndRotation(x, y, z, rotX, rotY, rotZ)
		);
		// Single crisp hollow iron pommel ring oriented clearly visible from both front & side!
		stake.addOrReplaceChild("ring",
			CubeListBuilder.create().texOffs(88, 178).addBox(-2.0f, -4.0f, 0.0f, 4.0f, 4.0f, 0.0f),
			PartPose.offsetAndRotation(0.0f, -8.0f, 0.0f, 0.0f, (x == 0.0f) ? 0.52f : Mth.HALF_PI, 0.0f));
	}

	@Override
	public ModelPart root() {
		return this.root;
	}

	@Override
	public void prepareMobModel(MegalodonEntity entity, float limbSwing, float limbSwingAmount, float partialTick) {
		this.currentPartialTick = partialTick;
	}

	@Override
	public void setupAnim(
		MegalodonEntity entity,
		float limbSwing,
		float limbSwingAmount,
		float ageInTicks,
		float netHeadYaw,
		float headPitch
	) {
		for (ModelPart part : this.animatedParts) {
			part.resetPose();
		}

		float jawOpen = entity.getJawOpenAmount(this.currentPartialTick);
		float snap = entity.getBiteSnapIntensity(this.currentPartialTick);
		float predatorBoost = Math.max(jawOpen, snap);

		// Silky smooth interpolated swimming pitch, damped effort & monotonically integrated swim phase
		float smoothPitchDeg = Mth.lerp(this.currentPartialTick, entity.xRotO, entity.getXRot());
		float swimAmp = entity.isInWater()
			? entity.getSwimEffort(this.currentPartialTick)
			: 1.55f;
		float phase = entity.getSwimPhase(this.currentPartialTick);

		this.bodyRoot.xRot = Mth.clamp(smoothPitchDeg * Mth.DEG_TO_RAD * 0.85f, -0.58f, 0.58f);
		this.bodyRoot.y += Mth.sin(ageInTicks * 0.08f) * 0.55f;
		this.bodyRoot.zRot = Mth.sin(phase) * 0.045f * swimAmp;

		// Heavy giant-shark 4-segment sinusoidal S-wave propulsion (whips furiously during lunge!)
		this.torso1.yRot = Mth.sin(phase) * 0.06f * swimAmp;
		this.torso2.yRot = Mth.sin(phase - 0.85f) * 0.15f * swimAmp;
		this.torso3.yRot = Mth.sin(phase - 1.70f) * 0.24f * swimAmp;
		this.torso4.yRot = Mth.sin(phase - 2.55f) * 0.32f * swimAmp;
		this.tailFin.yRot = Mth.sin(phase - 3.35f) * 0.42f * swimAmp;

		// Ferocious predatory bite animation:
		//  - Lunge approach: head tilts UP exposing crimson maw, lower jaw yawns WIDE OPEN (~55 deg!)
		//  - Bite crunch snap: jaw SLAMS violently shut & head thrusts forward/down into prey!
		float snapThrust = Mth.sin(snap * Mth.PI);
		this.head.yRot = -this.torso1.yRot * 0.65f + Mth.sin(snap * Mth.TWO_PI) * 0.10f;
		this.head.xRot = -jawOpen * 0.18f + snapThrust * 0.24f;
		this.head.z -= snapThrust * 2.2f;

		float deathOpen = entity.deathTime > 0 ? Mth.clamp(entity.deathTime / 12.0f, 0.0f, 1.0f) * 0.78f : 0.0f;
		float breath = Mth.sin(ageInTicks * 0.10f) * 0.025f;
		this.jaw.xRot = Math.max(0.0f, breath + jawOpen * 0.94f + deathOpen - snapThrust * 0.12f);

		// Swept pectoral hydrodynamic glide (flares boldly during predatory attack lunge!)
		float finGlide = Mth.sin(phase - 0.4f) * 0.06f * swimAmp;
		this.leftPectoral.zRot = 0.34f + finGlide - jawOpen * 0.12f;
		this.rightPectoral.zRot = -0.34f + finGlide + jawOpen * 0.12f;
		this.leftPectoral.yRot = -0.44f - Mth.cos(phase) * 0.035f + predatorBoost * 0.10f;
		this.rightPectoral.yRot = 0.44f - Mth.cos(phase) * 0.035f - predatorBoost * 0.10f;

		// Trailing right-flank broken chains streaming in wake
		this.chainTrailUpper.yRot = -0.05f + Mth.sin(phase - 1.0f) * 0.11f * swimAmp;
		this.chainTrailUpper.xRot = -0.22f + Mth.cos(phase * 0.75f) * 0.05f;
		this.chainTrailLower.yRot = -0.07f + Mth.sin(phase - 1.4f) * 0.13f * swimAmp;
		this.chainTrailLower.xRot = 0.24f + Mth.sin(phase * 0.70f) * 0.05f;

		// 6 tiny pure-white emissive abyssal motes orbiting slowly around the colossal shark
		for (int i = 0; i < this.motes.length; i++) {
			float angle = ageInTicks * (0.040f + (i % 3) * 0.010f) + i * (Mth.TWO_PI / this.motes.length);
			float radius = 15.5f + (i % 2) * 5.0f;
			float zCenter = -18.0f + i * 7.8f;
			this.motes[i].x = Mth.cos(angle) * radius;
			this.motes[i].y = Mth.sin(angle * 1.3f + i) * 9.5f - 1.0f;
			this.motes[i].z = zCenter + Mth.sin(angle * 0.65f) * 4.5f;
		}
	}
}
