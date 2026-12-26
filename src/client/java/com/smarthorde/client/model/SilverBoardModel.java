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
 * Rideable liquid-chrome pointed Silver Surfboard Glider (~2.4 blocks long).
 */
public class SilverBoardModel extends EntityModel<SilverBoardModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
	}

	public SilverBoardModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("board",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-6.5f, -1.0f, -14.0f, 13, 2, 28)    // Main chrome deck
						.texOffs(0, 32).addBox(-4.8f, -0.9f, -21.0f, 9.6f, 1.8f, 7) // Tapered front nose
						.texOffs(34, 32).addBox(-2.8f, -0.8f, -25.0f, 5.6f, 1.6f, 4) // Razor nose tip
						.texOffs(54, 32).addBox(-4.2f, -0.9f, 14.0f, 8.4f, 1.8f, 6)  // Tail taper
						.texOffs(0, 44).addBox(-4.4f, 1.0f, 11.0f, 1.5f, 3.5f, 5)    // Left fin
						.texOffs(0, 44).addBox(2.9f, 1.0f, 11.0f, 1.5f, 3.5f, 5)     // Right fin
						.texOffs(16, 44).addBox(-0.7f, 1.0f, 14.0f, 1.4f, 4.0f, 5),  // Center keel
				PartPose.offset(0.0f, 22.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 128, 128);
	}
}
