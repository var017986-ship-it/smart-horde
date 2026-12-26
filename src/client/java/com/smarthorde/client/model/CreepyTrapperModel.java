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
 * Uncanny 2-block-tall Horror Trapper / Smiling Porcelain Creep (128x128 UV):
 * - Oversized slightly tilted cracked smiling mask head with hollow black eyes & pinpoint red pupils
 * - Crooked dark-violet jester collar & torn rib-striped trenchcoat
 * - Extra-long spindly dangling arms that shoot forward & twitch violently during jumpscares!
 */
public class CreepyTrapperModel extends EntityModel<CreepyTrapperModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean scaring;
	}

	private final ModelPart head;
	private final ModelPart body;
	private final ModelPart armL;
	private final ModelPart armR;
	private final ModelPart legL;
	private final ModelPart legR;

	public CreepyTrapperModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.body = root.getChild("body");
		this.armL = root.getChild("arm_l");
		this.armR = root.getChild("arm_r");
		this.legL = root.getChild("leg_l");
		this.legR = root.getChild("leg_r");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Oversized uncanny porcelain smiling mask head (tilted creepy!)
		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-5.0f, -10.5f, -5.0f, 10, 10, 9)        // Mask cranium
						.texOffs(40, 0).addBox(-5.5f, -11.0f, -5.6f, 11, 11, 1)       // Cracked porcelain face plate
						.texOffs(66, 0).addBox(-4.5f, -13.5f, -2.5f, 3, 3, 6)         // Left crooked jester horn
						.texOffs(66, 0).addBox(1.5f, -13.5f, -2.5f, 3, 3, 6),         // Right crooked jester horn
				PartPose.offset(0.0f, -4.0f, -0.5f)
		);

		// Hunched slender torn trenchcoat torso + crooked collar ruffle
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 22).addBox(-4.0f, 0.0f, -2.5f, 8, 13, 5)          // Slim hunched torso
						.texOffs(28, 22).addBox(-5.5f, -1.2f, -3.8f, 11, 2.5f, 7.6f)  // Jagged jester collar
						.texOffs(0, 42).addBox(-4.5f, 10.0f, -3.0f, 9, 5, 6),         // Tattered coat hem
				PartPose.offset(0.0f, -4.0f, 0.0f)
		);

		// Extra-long spindly dangling arms (16 units!)
		root.addOrReplaceChild("arm_l",
				CubeListBuilder.create()
						.texOffs(70, 22).addBox(-1.4f, -1.0f, -1.4f, 2.8f, 16, 2.8f)
						.texOffs(84, 22).addBox(-1.8f, 14.5f, -2.2f, 3.6f, 3.5f, 3.6f), // Clawed hand
				PartPose.offset(-5.6f, -3.0f, 0.0f)
		);
		root.addOrReplaceChild("arm_r",
				CubeListBuilder.create()
						.texOffs(70, 22).addBox(-1.4f, -1.0f, -1.4f, 2.8f, 16, 2.8f)
						.texOffs(84, 22).addBox(-1.8f, 14.5f, -2.2f, 3.6f, 3.5f, 3.6f),
				PartPose.offset(5.6f, -3.0f, 0.0f)
		);

		// Long thin legs (exact 2-block-tall stance!)
		CubeListBuilder legGeo = CubeListBuilder.create().texOffs(40, 42).addBox(-1.5f, 0.0f, -1.5f, 3, 15, 3);
		root.addOrReplaceChild("leg_l", legGeo, PartPose.offset(-2.4f, 9.0f, 0.0f));
		root.addOrReplaceChild("leg_r", legGeo, PartPose.offset(2.4f, 9.0f, 0.0f));

		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float spd = state.walkAnimationSpeed;
		float pos = state.walkAnimationPos;

		// Uncanny crooked head tilt + violent twitch when jumpscaring!
		this.head.yRot = (float) Math.toRadians(state.yRot);
		this.head.xRot = (float) Math.toRadians(state.xRot) + (state.scaring ? Mth.sin(state.age * 2.8f) * 0.2f : 0.08f);
		this.head.zRot = 0.24f + Mth.sin(state.age * (state.scaring ? 3.5f : 0.14f)) * (state.scaring ? 0.35f : 0.08f);

		this.body.xRot = 0.12f; // Creepy stalker hunch!

		float swing = Mth.cos(pos * 0.666f) * 0.95f * spd;
		this.legL.xRot = swing;
		this.legR.xRot = -swing;

		if (state.scaring) {
			// Lunge both clawed arms straight toward the player's face!
			this.armL.xRot = -1.65f + Mth.sin(state.age * 2.5f) * 0.25f;
			this.armR.xRot = -1.65f - Mth.sin(state.age * 2.5f) * 0.25f;
			this.armL.zRot = -0.22f;
			this.armR.zRot = 0.22f;
		} else {
			this.armL.xRot = -swing * 0.5f - 0.15f;
			this.armR.xRot = swing * 0.5f - 0.15f;
			this.armL.zRot = -0.10f + Mth.sin(state.age * 0.22f) * 0.06f;
			this.armR.zRot = 0.10f - Mth.sin(state.age * 0.22f) * 0.06f;
		}
	}
}
