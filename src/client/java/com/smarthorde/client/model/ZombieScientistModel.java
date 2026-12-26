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
 * Heavy Hazmat Exosuit Mini-Boss (2.65 blocks tall, 128x128 UV):
 * - Glass bio-dome visor showing the green zombie scientist head inside
 * - Heavy yellow/steel chest armor + glowing bio-reactor core
 * - Twin neon-green toxic fluid tanks strapped to back
 * - Massive hydraulic clawed gauntlets (raised overhead when throwing a zombie, braced forward when dashing!)
 */
public class ZombieScientistModel extends EntityModel<ZombieScientistModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public int actionState;
		public float walkPos;
		public float walkSpeed;
	}

	private final ModelPart head;
	private final ModelPart body;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;

	public ZombieScientistModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.body = root.getChild("body");
		this.rightArm = root.getChild("right_arm");
		this.leftArm = root.getChild("left_arm");
		this.rightLeg = root.getChild("right_leg");
		this.leftLeg = root.getChild("left_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Head inside armored yellow/steel bio-dome helmet (y around -14..-2)
		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						// Zombie scientist skull inside dome
						.texOffs(0, 0).addBox(-4.0f, -8.5f, -4.0f, 8, 8, 8)
						// Outer hazmat collar & helmet frame
						.texOffs(32, 0).addBox(-5.5f, -10.0f, -5.5f, 11, 2.5f, 11)
						.texOffs(32, 14).addBox(-5.5f, -1.5f, -5.5f, 11, 2.5f, 11)
						// Glowing green bio-dome visor face plate
						.texOffs(0, 16).addBox(-4.5f, -8.0f, -5.2f, 9, 6, 1.4f),
				PartPose.offset(0.0f, -11.0f, 0.0f)
		);

		// Heavy armored torso + chest bio-reactor + twin neon-green back tanks!
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						// Core steel/yellow exosuit torso
						.texOffs(0, 26).addBox(-8.5f, -11.0f, -6.0f, 17, 17, 12)
						// Heavy steel shoulder yoke
						.texOffs(58, 26).addBox(-10.5f, -12.5f, -6.5f, 21, 4, 13)
						// Waist belt
						.texOffs(0, 56).addBox(-7.5f, 6.0f, -5.0f, 15, 5, 10)
						// Glowing bio-reactor core on chest!
						.texOffs(58, 44).addBox(-3.0f, -6.0f, -7.2f, 6, 6, 1.5f)
						// Twin glowing toxic-green back bio-tanks!
						.texOffs(78, 0).addBox(-7.0f, -10.0f, 6.0f, 5.5f, 14, 5.5f)
						.texOffs(100, 0).addBox(1.5f, -10.0f, 6.0f, 5.5f, 14, 5.5f)
						// Tank caps
						.texOffs(78, 20).addBox(-6.5f, -11.5f, 6.5f, 4.5f, 1.6f, 4.5f)
						.texOffs(78, 20).addBox(2.0f, -11.5f, 6.5f, 4.5f, 1.6f, 4.5f),
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);

		// Massive right hydraulic claw gauntlet
		root.addOrReplaceChild("right_arm",
				CubeListBuilder.create()
						.texOffs(0, 74).addBox(-6.0f, -3.5f, -4.5f, 7, 7, 9)   // bulky pauldron
						.texOffs(32, 74).addBox(-5.0f, 3.5f, -3.5f, 5.5f, 10, 7) // forearm
						.texOffs(58, 74).addBox(-5.8f, 13.5f, -4.5f, 7, 8, 9)    // heavy claw fist
						.texOffs(90, 74).addBox(-5.5f, 21.5f, -4.0f, 2, 3, 2)    // claws
						.texOffs(90, 74).addBox(-1.2f, 21.5f, -4.0f, 2, 3, 2),
				PartPose.offset(-10.5f, -8.0f, 0.0f)
		);

		// Massive left hydraulic claw gauntlet
		root.addOrReplaceChild("left_arm",
				CubeListBuilder.create()
						.texOffs(0, 74).addBox(-1.0f, -3.5f, -4.5f, 7, 7, 9)
						.texOffs(32, 74).addBox(-0.5f, 3.5f, -3.5f, 5.5f, 10, 7)
						.texOffs(58, 74).addBox(-1.2f, 13.5f, -4.5f, 7, 8, 9)
						.texOffs(90, 74).addBox(-0.8f, 21.5f, -4.0f, 2, 3, 2)
						.texOffs(90, 74).addBox(3.5f, 21.5f, -4.0f, 2, 3, 2),
				PartPose.offset(10.5f, -8.0f, 0.0f)
		);

		// Heavy hydraulic exosuit legs
		root.addOrReplaceChild("right_leg",
				CubeListBuilder.create()
						.texOffs(0, 96).addBox(-3.5f, 0.0f, -4.0f, 7, 13, 8)
						.texOffs(30, 96).addBox(-4.2f, 10.0f, -5.5f, 8, 4, 10),
				PartPose.offset(-4.5f, 10.0f, 0.0f)
		);
		root.addOrReplaceChild("left_leg",
				CubeListBuilder.create()
						.texOffs(0, 96).addBox(-3.5f, 0.0f, -4.0f, 7, 13, 8)
						.texOffs(30, 96).addBox(-3.8f, 10.0f, -5.5f, 8, 4, 10),
				PartPose.offset(4.5f, 10.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float walk = Mth.cos(state.walkPos * 0.6662f) * 0.65f * state.walkSpeed;
		this.rightLeg.xRot = walk;
		this.leftLeg.xRot = -walk;
		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
		this.body.xRot = 0.0f;

		if (state.actionState == 1) {
			// Holding a Zombie overhead ready to HURL!
			this.rightArm.xRot = -2.75f;
			this.leftArm.xRot = -2.75f;
			this.rightArm.zRot = 0.12f;
			this.leftArm.zRot = -0.12f;
		} else if (state.actionState == 2) {
			// Charging Juggernaut Ramming Dash!
			this.body.xRot = 0.35f;
			this.rightArm.xRot = -0.55f + Mth.sin(state.age * 1.4f) * 0.12f;
			this.leftArm.xRot = -0.55f - Mth.sin(state.age * 1.4f) * 0.12f;
			this.rightArm.zRot = 0.25f;
			this.leftArm.zRot = -0.25f;
		} else if (state.actionState == 3) {
			// Full-speed bull-ramming through walls!
			this.body.xRot = 0.48f;
			this.rightArm.xRot = -1.35f;
			this.leftArm.xRot = -1.35f;
			this.rightArm.zRot = 0.1f;
			this.leftArm.zRot = -0.1f;
		} else {
			this.rightArm.xRot = -walk * 0.75f - 0.12f;
			this.leftArm.xRot = walk * 0.75f - 0.12f;
			this.rightArm.zRot = 0.08f + Mth.sin(state.age * 0.08f) * 0.04f;
			this.leftArm.zRot = -0.08f - Mth.sin(state.age * 0.08f) * 0.04f;
		}
	}
}
