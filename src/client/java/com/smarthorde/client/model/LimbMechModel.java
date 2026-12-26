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
 * Giant retro-industrial walker mech inspired by the user's reference photo.
 * Automatically transforms into a sleek armored hydroplane speedboat on water:
 * legs fold forward into twin pontoons, arms sweep out into side sponsons,
 * chest lays flat like a gunboat deck, and the glass cockpit rides upright!
 */
public class LimbMechModel extends EntityModel<LimbMechModel.State> {
	public static class State extends LivingEntityRenderState {
		public boolean boatMode;
		public boolean crushing;
		public boolean firstPersonPilot;
		public float age;
	}

	private final ModelPart domeHead;
	private final ModelPart chest;
	private final ModelPart leftArm;
	private final ModelPart rightArm;
	private final ModelPart leftLeg;
	private final ModelPart rightLeg;

	public LimbMechModel(ModelPart root) {
		super(root);
		this.domeHead = root.getChild("dome_head");
		this.chest = root.getChild("chest");
		this.leftArm = root.getChild("left_arm");
		this.rightArm = root.getChild("right_arm");
		this.leftLeg = root.getChild("left_leg");
		this.rightLeg = root.getChild("right_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild(
				"dome_head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-7.0f, -10.0f, -7.0f, 14, 10, 14),
				PartPose.offset(0.0f, -16.0f, 0.0f)
		);

		PartDefinition chest = root.addOrReplaceChild(
				"chest",
				CubeListBuilder.create()
						.texOffs(0, 26).addBox(-10.0f, -14.0f, -7.0f, 20, 14, 14)
						.texOffs(0, 56).addBox(-7.0f, 0.0f, -5.0f, 14, 8, 10),
				PartPose.offset(0.0f, -2.0f, 0.0f)
		);
		chest.addOrReplaceChild(
				"chest_cannon",
				CubeListBuilder.create().texOffs(70, 26).addBox(-3.0f, -3.0f, -10.0f, 6, 6, 10),
				PartPose.offset(0.0f, -7.0f, -5.5f)
		);
		chest.addOrReplaceChild(
				"shoulder_pod",
				CubeListBuilder.create().texOffs(58, 0).addBox(-5.0f, -8.0f, -5.0f, 10, 8, 10),
				PartPose.offsetAndRotation(9.0f, -13.0f, 0.0f, -0.25f, 0.0f, 0.15f)
		);

		root.addOrReplaceChild(
				"right_arm",
				CubeListBuilder.create()
						.texOffs(70, 44).addBox(-8.0f, -2.0f, -4.0f, 8, 14, 8)
						.texOffs(0, 76).addBox(-8.5f, 11.0f, -4.5f, 9, 14, 9),
				PartPose.offset(-10.5f, -14.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"left_arm",
				CubeListBuilder.create()
						.texOffs(70, 44).addBox(0.0f, -2.0f, -4.0f, 8, 14, 8)
						.texOffs(0, 76).addBox(-0.5f, 11.0f, -4.5f, 9, 14, 9),
				PartPose.offset(10.5f, -14.0f, 0.0f)
		);

		root.addOrReplaceChild(
				"right_leg",
				CubeListBuilder.create()
						.texOffs(38, 76).addBox(-5.0f, 0.0f, -5.0f, 10, 16, 10)
						.texOffs(0, 104).addBox(-6.0f, 14.0f, -9.0f, 12, 7, 16),
				PartPose.offset(-6.0f, 4.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"left_leg",
				CubeListBuilder.create()
						.texOffs(38, 76).addBox(-5.0f, 0.0f, -5.0f, 10, 16, 10)
						.texOffs(0, 104).addBox(-6.0f, 14.0f, -9.0f, 12, 7, 16),
				PartPose.offset(6.0f, 4.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		// Hide cockpit glass & solid chest around camera in 1st person so you get a clean Titanfall cockpit view!
		this.domeHead.visible = !state.firstPersonPilot;
		this.chest.visible = !state.firstPersonPilot;

		if (state.boatMode) {
			// TRANSFORMED ARMORED CATAMARAN / SPEEDBOAT MODE!
			float bob = Mth.sin(state.age * 0.22f) * 0.6f;

			// Chest lays flat horizontally as the sleek armored boat deck!
			this.chest.y = 14.0f + bob;
			this.chest.xRot = (float) Math.PI * 0.5f;

			// Glass cockpit sits upright right on top of the boat deck!
			this.domeHead.y = 7.0f + bob;
			this.domeHead.z = 2.0f;

			// Legs fold forward horizontally into twin wide hydroplane pontoons!
			this.rightLeg.y = 17.5f + bob;
			this.leftLeg.y = 17.5f + bob;
			this.rightLeg.x = -12.0f;
			this.leftLeg.x = 12.0f;
			this.rightLeg.xRot = (float) Math.PI * 0.5f;
			this.leftLeg.xRot = (float) Math.PI * 0.5f;

			// Arms sweep back flat as side gunboat sponsons/wings!
			this.rightArm.y = 14.0f + bob;
			this.leftArm.y = 14.0f + bob;
			this.rightArm.x = -13.5f;
			this.leftArm.x = 13.5f;
			this.rightArm.xRot = -(float) Math.PI * 0.5f;
			this.leftArm.xRot = -(float) Math.PI * 0.5f;
			this.rightArm.zRot = 0.0f;
			this.leftArm.zRot = 0.0f;
		} else {
			// Standard towering bipedal walker pose
			this.chest.y = -2.0f;
			this.chest.xRot = 0.0f;
			this.domeHead.y = -16.0f;
			this.domeHead.z = 0.0f;
			this.rightLeg.y = 4.0f;
			this.leftLeg.y = 4.0f;
			this.rightLeg.x = -6.0f;
			this.leftLeg.x = 6.0f;
			this.rightArm.y = -14.0f;
			this.leftArm.y = -14.0f;
			this.rightArm.x = -10.5f;
			this.leftArm.x = 10.5f;

			float wp = state.walkAnimationPos;
			float ws = state.walkAnimationSpeed;
			float swing = Mth.cos(wp * 0.55f) * 0.55f * ws;
			this.rightLeg.xRot = swing;
			this.leftLeg.xRot = -swing;
			if (state.crushing) {
				// Both colossal hands clamped forward squeezing tightly!
				float squeeze = 0.36f + Mth.sin(state.age * 1.6f) * 0.08f;
				this.rightArm.xRot = -1.35f;
				this.leftArm.xRot = -1.35f;
				this.rightArm.yRot = -squeeze;
				this.leftArm.yRot = squeeze;
				this.rightArm.zRot = 0.14f;
				this.leftArm.zRot = -0.14f;
			} else {
				this.rightArm.xRot = -swing * 0.65f;
				this.leftArm.xRot = swing * 0.65f;
				this.rightArm.yRot = 0.0f;
				this.leftArm.yRot = 0.0f;
				this.rightArm.zRot = 0.0f;
				this.leftArm.zRot = 0.0f;
			}
		}
	}
}
