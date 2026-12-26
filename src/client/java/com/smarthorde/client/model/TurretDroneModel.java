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
 * Sleek hovering mini bullet-turret drone: armored shell, glowing optic sensor,
 * twin spinning quad-rotors, and an underslung twin-barrel rotary gun!
 */
public class TurretDroneModel extends EntityModel<TurretDroneModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean firing;
	}

	private final ModelPart rotorLeft;
	private final ModelPart rotorRight;
	private final ModelPart gunBarrel;

	public TurretDroneModel(ModelPart root) {
		super(root);
		this.rotorLeft = root.getChild("rotor_left");
		this.rotorRight = root.getChild("rotor_right");
		this.gunBarrel = root.getChild("gun_barrel");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Core armored chassis + glowing eye lens
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.5f, -4.0f, -4.5f, 9, 7, 9)        // Armored sphere-body
						.texOffs(0, 18).addBox(-2.5f, -2.5f, -5.6f, 5, 4, 2)       // Front optic housing
						.texOffs(20, 18).addBox(-6.5f, -2.5f, -1.5f, 2, 2, 3)      // Left rotor strut
						.texOffs(20, 18).addBox(4.5f, -2.5f, -1.5f, 2, 2, 3),      // Right rotor strut
				PartPose.offset(0.0f, 18.0f, 0.0f)
		);

		// Twin spinning top rotors!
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

		// Underslung rotary bullet minigun barrel!
		root.addOrReplaceChild("gun_barrel",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-1.5f, -1.2f, -8.5f, 3, 2.4f, 8.0f),
				PartPose.offset(0.0f, 22.0f, -1.0f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.rotorLeft.yRot = state.age * 1.45f;
		this.rotorRight.yRot = -state.age * 1.45f;
		this.gunBarrel.zRot = state.firing ? state.age * 2.2f : 0.0f;
	}
}
