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
 * Sleek armored Cyborg Wolf / Cyber-Bike companion!
 * - Steel-and-cyan plated chassis with glowing visor & robotic ears
 * - Side saddlebags (27-slot mobile backpack!)
 * - Articulated legs & glowing energy tail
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

		// Armored torso + chest plate + side saddlebags
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.5f, -4.0f, -7.0f, 9, 7, 15)     // Core chassis
						.texOffs(0, 24).addBox(-5.5f, -4.5f, -8.5f, 11, 8, 6)    // Heavy shoulder armor
						.texOffs(34, 24).addBox(-6.5f, -3.5f, -1.0f, 2, 6, 7)    // Left backpack bag
						.texOffs(34, 24).addBox(4.5f, -3.5f, -1.0f, 2, 6, 7),    // Right backpack bag
				PartPose.offset(0.0f, 14.0f, 0.0f)
		);

		// Cyber wolf head + glowing cyan visor + twin antennae ears + jaw
		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-3.5f, -3.5f, -6.0f, 7, 6, 6)
						.texOffs(28, 40).addBox(-2.0f, -0.5f, -9.5f, 4, 3, 4)    // Armored snout
						.texOffs(46, 40).addBox(-3.5f, -6.5f, -2.5f, 2, 3, 2)    // Left ear
						.texOffs(46, 40).addBox(1.5f, -6.5f, -2.5f, 2, 3, 2),    // Right ear
				PartPose.offset(0.0f, 12.0f, -8.5f)
		);

		// 4 hydraulic legs
		CubeListBuilder leg = CubeListBuilder.create().texOffs(50, 0).addBox(-1.5f, 0.0f, -1.5f, 3, 8, 3);
		root.addOrReplaceChild("leg_fl", leg, PartPose.offset(-3.0f, 16.0f, -5.5f));
		root.addOrReplaceChild("leg_fr", leg, PartPose.offset(3.0f, 16.0f, -5.5f));
		root.addOrReplaceChild("leg_bl", leg, PartPose.offset(-3.0f, 16.0f, 5.5f));
		root.addOrReplaceChild("leg_br", leg, PartPose.offset(3.0f, 16.0f, 5.5f));

		root.addOrReplaceChild("tail",
				CubeListBuilder.create().texOffs(50, 14).addBox(-1.0f, -1.0f, 0.0f, 2, 2, 9),
				PartPose.offset(0.0f, 12.5f, 7.5f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float spd = state.walkAnimationSpeed;
		float pos = state.walkAnimationPos;
		this.head.yRot = (float) Math.toRadians(state.yRot);
		this.head.xRot = (float) Math.toRadians(state.xRot);
		float swing = Mth.cos(pos * 0.666f) * 1.1f * spd;
		this.legFL.xRot = swing;
		this.legBR.xRot = swing;
		this.legFR.xRot = -swing;
		this.legBL.xRot = -swing;
		this.tail.yRot = Mth.sin(state.age * 0.35f) * 0.35f;
		this.tail.xRot = state.bikeMode ? 0.1f : -0.35f;
	}
}
