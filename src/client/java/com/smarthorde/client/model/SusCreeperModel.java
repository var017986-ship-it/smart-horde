package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.CreeperRenderState;
import net.minecraft.util.Mth;

/**
 * Custom 3D Among Us crewmate / impostor model:
 * chunky rounded red bean torso, protruding glossy glass visor, oxygen backpack,
 * waddling stubby legs, and a hidden impostor knife that pops out when revealed!
 */
public class SusCreeperModel extends EntityModel<SusCreeperModel.State> {
	public static class State extends CreeperRenderState {
		public boolean revealed;
	}

	private final ModelPart body;
	private final ModelPart leftLeg;
	private final ModelPart rightLeg;
	private final ModelPart knife;

	public SusCreeperModel(ModelPart root) {
		super(root);
		this.body = root.getChild("body");
		this.leftLeg = root.getChild("left_leg");
		this.rightLeg = root.getChild("right_leg");
		this.knife = this.body.getChild("knife");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Iconic bean torso + rounded helmet dome + 3D visor + oxygen backpack
		PartDefinition body = root.addOrReplaceChild(
				"body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-5.0f, -13.0f, -4.0f, 10, 13, 8)    // Bean torso
						.texOffs(0, 22).addBox(-4.0f, -15.0f, -3.0f, 8, 2, 6)     // Rounded top dome
						.texOffs(37, 0).addBox(-3.0f, -10.0f, 4.0f, 6, 9, 3)      // 3D oxygen backpack
						.texOffs(37, 13).addBox(-4.0f, -11.0f, -5.0f, 8, 5, 2),   // 3D protruding glass visor
				PartPose.offset(0.0f, 17.0f, 0.0f)
		);

		// Hidden Impostor knife held at side — pops out when visor flashes red!
		body.addOrReplaceChild(
				"knife",
				CubeListBuilder.create()
						.texOffs(30, 32).addBox(-1.0f, -1.0f, -1.5f, 2, 2, 3)     // Handle
						.texOffs(22, 32).addBox(-0.5f, -6.5f, -1.0f, 1, 6, 2),    // Gleaming blade
				PartPose.offsetAndRotation(-6.0f, -4.5f, -2.5f, 1.15f, 0.12f, -0.15f)
		);

		// Two stubby waddling legs
		root.addOrReplaceChild(
				"left_leg",
				CubeListBuilder.create().texOffs(0, 32).addBox(-2.0f, 0.0f, -3.0f, 4, 7, 6),
				PartPose.offset(2.6f, 17.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"right_leg",
				CubeListBuilder.create().texOffs(0, 32).addBox(-2.0f, 0.0f, -3.0f, 4, 7, 6),
				PartPose.offset(-2.6f, 17.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float wp = state.walkAnimationPos;
		float ws = state.walkAnimationSpeed;

		// Iconic cute-creepy waddling walk
		float swing = Mth.cos(wp * 0.85f) * 1.15f * ws;
		this.leftLeg.xRot = swing;
		this.rightLeg.xRot = -swing;

		this.body.zRot = Mth.sin(wp * 0.85f) * 0.14f * ws;
		this.body.xRot = state.revealed ? 0.14f : 0.0f;
		this.body.yRot = state.yRot * ((float) Math.PI / 180.0f) * 0.35f;

		// Show menacing impostor knife only after snapping!
		this.knife.visible = state.revealed;
		if (state.revealed) {
			this.knife.xRot = 1.15f + Mth.sin(state.ageInTicks * 0.6f) * 0.25f;
		}
	}
}
