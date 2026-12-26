package com.smarthorde.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;

/**
 * Spartan Villager model: iconic Villager nose + bronze Corinthian helmet + tall crimson crest
 * + muscular bronze cuirass + flowing crimson cape!
 */
public class SpartanVillagerModel extends HumanoidModel<HumanoidRenderState> {
	private final ModelPart cape;

	public SpartanVillagerModel(ModelPart root) {
		super(root);
		this.cape = root.getChild("body").getChild("cape");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f);
		PartDefinition root = mesh.getRoot();

		PartDefinition head = root.addOrReplaceChild(
				"head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8.0f, 8.0f, 8.0f),
				PartPose.ZERO
		);
		head.addOrReplaceChild(
				"hat",
				CubeListBuilder.create(),
				PartPose.ZERO
		);
		// Classic Villager big nose!
		head.addOrReplaceChild(
				"nose",
				CubeListBuilder.create().texOffs(24, 0).addBox(-1.0f, -3.0f, -6.0f, 2.0f, 4.0f, 2.0f),
				PartPose.ZERO
		);
		// Tall crimson horsehair Spartan helmet crest (плюмаж)
		head.addOrReplaceChild(
				"crest",
				CubeListBuilder.create().texOffs(32, 0).addBox(-1.0f, -13.0f, -5.0f, 2.0f, 5.0f, 10.0f),
				PartPose.ZERO
		);

		PartDefinition body = root.addOrReplaceChild(
				"body",
				CubeListBuilder.create().texOffs(16, 16).addBox(-4.0f, 0.0f, -2.0f, 8.0f, 12.0f, 4.0f),
				PartPose.ZERO
		);
		// Flowing crimson Spartan cape
		body.addOrReplaceChild(
				"cape",
				CubeListBuilder.create().texOffs(0, 32).addBox(-4.5f, 0.0f, 2.1f, 9.0f, 14.0f, 1.0f),
				PartPose.offsetAndRotation(0.0f, 0.5f, 0.0f, 0.14f, 0.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(HumanoidRenderState state) {
		super.setupAnim(state);
		this.cape.xRot = 0.14f + Mth.clamp(state.walkAnimationSpeed * 0.55f, 0.0f, 0.65f)
				+ Mth.sin(state.ageInTicks * 0.12f) * 0.04f;
	}
}
