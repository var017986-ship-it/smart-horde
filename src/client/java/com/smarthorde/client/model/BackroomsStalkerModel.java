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
 * Unsettlingly tall (~3.6 block) pitch-black elongated Backrooms Stalker silhouette.
 */
public class BackroomsStalkerModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart rightArm;
	private final ModelPart leftArm;

	public BackroomsStalkerModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.rightArm = root.getChild("right_arm");
		this.leftArm = root.getChild("left_arm");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild(
				"head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-3.0f, -8.0f, -3.0f, 6, 8, 6),
				PartPose.offset(0.0f, -16.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"torso",
				CubeListBuilder.create().texOffs(26, 0).addBox(-3.0f, 0.0f, -1.5f, 6, 16, 3),
				PartPose.offset(0.0f, -16.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"right_arm",
				CubeListBuilder.create().texOffs(0, 16).addBox(-1.0f, 0.0f, -1.0f, 2, 26, 2),
				PartPose.offset(-4.0f, -15.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"left_arm",
				CubeListBuilder.create().texOffs(0, 16).addBox(-1.0f, 0.0f, -1.0f, 2, 26, 2),
				PartPose.offset(4.0f, -15.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"right_leg",
				CubeListBuilder.create().texOffs(10, 16).addBox(-1.0f, 0.0f, -1.0f, 2, 24, 2),
				PartPose.offset(-1.8f, 0.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"left_leg",
				CubeListBuilder.create().texOffs(10, 16).addBox(-1.0f, 0.0f, -1.0f, 2, 24, 2),
				PartPose.offset(1.8f, 0.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		// Eerie crooked head tilt & barely perceptible sway while watching
		this.head.zRot = 0.22f + Mth.sin(state.ageInTicks * 0.05f) * 0.05f;
		this.head.yRot = state.yRot * ((float) Math.PI / 180.0f);
		this.rightArm.xRot = Mth.sin(state.ageInTicks * 0.04f) * 0.06f;
		this.leftArm.xRot = -Mth.sin(state.ageInTicks * 0.04f) * 0.06f;
	}
}
