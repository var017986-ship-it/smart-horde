package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/**
 * Chunky retro-military 3D Nuclear Bomb (Fat-Man style casing, nose warhead, tail stabilizer fins!).
 */
public class NukeModel extends EntityModel<EntityRenderState> {
	public NukeModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Fat rounded olive-drab warhead casing along Z axis (nose points toward -Z)
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-6.0f, -6.0f, -9.0f, 12, 12, 18)    // Main drum
						.texOffs(0, 32).addBox(-4.5f, -4.5f, -14.0f, 9, 9, 5)     // Tapered warhead collar
						.texOffs(30, 32).addBox(-2.5f, -2.5f, -17.0f, 5, 5, 3)    // Glowing red nose cone
						.texOffs(0, 48).addBox(-4.0f, -4.0f, 9.0f, 8, 8, 5),      // Tail taper
				PartPose.ZERO
		);
		// 4 crisp tail stabilizer fins
		root.addOrReplaceChild("fins",
				CubeListBuilder.create()
						.texOffs(32, 48).addBox(-1.0f, -11.0f, 9.0f, 2, 22, 6)
						.texOffs(32, 48).addBox(-11.0f, -1.0f, 9.0f, 22, 2, 6),
				PartPose.ZERO
		);

		return LayerDefinition.create(mesh, 64, 64);
	}
}
