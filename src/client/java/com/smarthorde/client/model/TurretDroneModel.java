package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/**
 * Modular Combat Drone supporting 4 visual variants:
 *   Bullet / Laser / Mini-Grenade / Spinning Front Buzzsaw!
 */
public class TurretDroneModel extends EntityModel<TurretDroneModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean firing;
		public int droneType;
	}

	private final ModelPart rotorLeft;
	private final ModelPart rotorRight;
	private final ModelPart gunBarrel;
	private final ModelPart sawBlade;
	private final ModelPart healCross;

	public TurretDroneModel(ModelPart root) {
		super(root);
		this.rotorLeft = root.getChild("rotor_left");
		this.rotorRight = root.getChild("rotor_right");
		this.gunBarrel = root.getChild("gun_barrel");
		this.sawBlade = root.getChild("saw_blade");
		this.healCross = root.getChild("heal_cross");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.5f, -4.0f, -4.5f, 9, 7, 9)
						.texOffs(0, 18).addBox(-2.5f, -2.5f, -5.6f, 5, 4, 2)
						.texOffs(20, 18).addBox(-6.5f, -2.5f, -1.5f, 2, 2, 3)
						.texOffs(20, 18).addBox(4.5f, -2.5f, -1.5f, 2, 2, 3),
				PartPose.offset(0.0f, 18.0f, 0.0f)
		);

		root.addOrReplaceChild("rotor_left",
				CubeListBuilder.create()
						.texOffs(0, 26).addBox(-4.5f, -0.5f, -0.8f, 9, 1, 1.6f)
						.texOffs(0, 26).addBox(-0.8f, -0.5f, -4.5f, 1.6f, 1, 9),
				PartPose.offset(-6.5f, 15.0f, 0.0f)
		);
		root.addOrReplaceChild("rotor_right",
				CubeListBuilder.create()
						.texOffs(0, 26).addBox(-4.5f, -0.5f, -0.8f, 9, 1, 1.6f)
						.texOffs(0, 26).addBox(-0.8f, -0.5f, -4.5f, 1.6f, 1, 9),
				PartPose.offset(6.5f, 15.0f, 0.0f)
		);

		root.addOrReplaceChild("gun_barrel",
				CubeListBuilder.create().texOffs(0, 40).addBox(-1.5f, -1.2f, -8.5f, 3, 2.4f, 8.0f),
				PartPose.offset(0.0f, 22.0f, -1.0f)
		);

		// Oversized spinning circular buzzsaw disc for Saw Drone (type 3)!
		root.addOrReplaceChild("saw_blade",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-5.5f, -0.5f, -5.5f, 11, 1, 11)
						.texOffs(0, 40).addBox(-6.5f, -0.5f, -1.5f, 13, 1, 3)
						.texOffs(0, 40).addBox(-1.5f, -0.5f, -6.5f, 3, 1, 13),
				PartPose.offset(0.0f, 18.0f, -6.5f)
		);

		// Floating medical halo cross underneath Healer Drone (type 4)!
		root.addOrReplaceChild("heal_cross",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-3.5f, -1.0f, -1.0f, 7, 2, 2)
						.texOffs(0, 40).addBox(-1.0f, -3.5f, -1.0f, 2, 7, 2),
				PartPose.offset(0.0f, 23.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.rotorLeft.yRot = state.age * 1.45f;
		this.rotorRight.yRot = -state.age * 1.45f;
		boolean isSaw = state.droneType == 3;
		boolean isHealer = state.droneType == 4;
		this.gunBarrel.visible = !isSaw && !isHealer;
		this.sawBlade.visible = isSaw;
		this.healCross.visible = isHealer;
		this.gunBarrel.zRot = state.firing ? state.age * (state.droneType == 5 ? 3.5f : 2.2f) : 0.0f;
		this.sawBlade.yRot = state.age * (state.firing ? 3.0f : 1.1f);
		this.healCross.yRot = state.age * (state.firing ? 0.55f : 0.18f);
	}
}
