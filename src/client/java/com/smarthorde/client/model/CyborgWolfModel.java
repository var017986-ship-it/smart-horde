package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/**
 * Redesigned Heroic Sculpted Mech-Wolf / Cyber-Hound (128x128 UV):
 * - Layered titanium chest plate, glowing cyan reactor spine & slim athletic waist
 * - Angled armored snout, separate lower jaw, glowing twin visor eyes, swept cyber-ears
 * - Dual articulated shoulder/hip pauldrons, tapered hydraulic legs & armored paws
 * - Segmented glowing cyber-tail & sleek side saddlebag pods (27-slot backpack!)
 */
public class CyborgWolfModel extends EntityModel<CyborgWolfModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean bikeMode;
	}

	private final ModelPart head;
	private final ModelPart legFL, legFR, legBL, legBR;
	private final ModelPart tail;

	public CyborgWolfModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.legFL = root.getChild("leg_fl");
		this.legFR = root.getChild("leg_fr");
		this.legBL = root.getChild("leg_bl");
		this.legBR = root.getChild("leg_br");
		this.tail = root.getChild("tail");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Muscular broad titanium chest + slim tactical waist + glowing spine strip
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-5.5f, -5.0f, -9.5f, 11, 9, 9)      // Broad armored chest
						.texOffs(42, 0).addBox(-4.2f, -3.5f, -0.5f, 8.4f, 6.5f, 10) // Slim agile waist
						.texOffs(80, 0).addBox(-2.0f, -5.8f, -8.5f, 4, 1.5f, 16)  // Glowing cyan energy spine!
						.texOffs(0, 20).addBox(-6.6f, -5.2f, -8.8f, 1.5f, 6, 7)   // Left shoulder blade plate
						.texOffs(0, 20).addBox(5.1f, -5.2f, -8.8f, 1.5f, 6, 7)    // Right shoulder blade plate
						// Sleek beveled side saddlebag modules (27-slot backpack!)
						.texOffs(20, 20).addBox(-7.0f, -3.0f, 1.0f, 2.8f, 5.5f, 7)
						.texOffs(20, 20).addBox(4.2f, -3.0f, 1.0f, 2.8f, 5.5f, 7),
				PartPose.offset(0.0f, 13.0f, 0.0f)
		);

		// Sculpted armored wolf head + glowing cyan visor + snout + jaw + swept ears
		PartDefinition head = root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 38).addBox(-4.0f, -4.0f, -6.5f, 8, 7, 7)      // Armored cranium
						.texOffs(32, 38).addBox(-3.2f, -2.5f, -7.2f, 6.4f, 2, 1.2f) // Glowing visor strip
						.texOffs(0, 54).addBox(-2.4f, -0.5f, -11.5f, 4.8f, 2.6f, 5.5f) // Tapered upper snout
						.texOffs(22, 54).addBox(-1.9f, 2.1f, -10.5f, 3.8f, 1.4f, 4.5f) // Metallic lower jaw
						.texOffs(42, 54).addBox(-4.0f, -8.0f, -3.0f, 2.2f, 4.5f, 2.5f) // Left swept ear
						.texOffs(42, 54).addBox(1.8f, -8.0f, -3.0f, 2.2f, 4.5f, 2.5f)  // Right swept ear
						.texOffs(54, 54).addBox(-5.2f, -2.5f, -5.0f, 1.4f, 4.5f, 4.0f) // Left cheek guard
						.texOffs(54, 54).addBox(3.8f, -2.5f, -5.0f, 1.4f, 4.5f, 4.0f), // Right cheek guard
				PartPose.offset(0.0f, 10.2f, -9.2f)
		);

		// Articulated armored legs with upper thigh plate, slim piston shin & wide cyber-paw!
		CubeListBuilder legGeo = CubeListBuilder.create()
				.texOffs(70, 22).addBox(-2.0f, 0.0f, -2.0f, 4, 5, 4)        // Upper armor thigh
				.texOffs(88, 22).addBox(-1.4f, 5.0f, -1.4f, 2.8f, 4.5f, 2.8f) // Hydraulic shin
				.texOffs(70, 34).addBox(-2.0f, 9.2f, -2.8f, 4, 2.0f, 4.8f); // Gripping mechanical paw!

		root.addOrReplaceChild("leg_fl", legGeo, PartPose.offset(-3.6f, 12.8f, -6.8f));
		root.addOrReplaceChild("leg_fr", legGeo, PartPose.offset(3.6f, 12.8f, -6.8f));
		root.addOrReplaceChild("leg_bl", legGeo, PartPose.offset(-3.0f, 12.8f, 6.8f));
		root.addOrReplaceChild("leg_br", legGeo, PartPose.offset(3.0f, 12.8f, 6.8f));

		// Segmented glowing energy cyber-tail!
		root.addOrReplaceChild("tail",
				CubeListBuilder.create()
						.texOffs(70, 44).addBox(-1.5f, -1.5f, 0.0f, 3, 3, 5)
						.texOffs(88, 44).addBox(-1.1f, -1.1f, 5.0f, 2.2f, 2.2f, 5.5f)
						.texOffs(106, 44).addBox(-0.7f, -0.7f, 10.5f, 1.4f, 1.4f, 4.5f),
				PartPose.offset(0.0f, 11.2f, 8.8f)
		);

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float spd = state.walkAnimationSpeed;
		float pos = state.walkAnimationPos;
		this.head.yRot = (float) Math.toRadians(state.yRot);
		this.head.xRot = (float) Math.toRadians(state.xRot);
		float swing = Mth.cos(pos * 0.666f) * 1.15f * spd;
		this.legFL.xRot = swing;
		this.legBR.xRot = swing;
		this.legFR.xRot = -swing;
		this.legBL.xRot = -swing;
		this.tail.yRot = Mth.sin(state.age * 0.35f) * 0.38f;
		this.tail.xRot = state.bikeMode ? 0.12f : -0.32f;
	}
}
