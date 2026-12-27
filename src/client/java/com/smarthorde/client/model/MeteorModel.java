package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** Faceted Blazing 3D Asteroid Meteor (~3.4 blocks diameter) + trailing glowing plasma cone! */
public class MeteorModel extends EntityModel<MeteorModel.State> {
	public static class State extends EntityRenderState {
		public float age;
		public float yaw;
		public float pitch;
	}

	private final ModelPart rock;
	private final ModelPart tail;

	public MeteorModel(ModelPart root) {
		super(root);
		this.rock = root.getChild("rock");
		this.tail = root.getChild("tail");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Multi-angle faceted asteroid rock boulder (~3.2 blocks wide)
		PartDefinition rock = root.addOrReplaceChild("rock",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-16.0f, -16.0f, -16.0f, 32, 32, 32)
						.texOffs(20, 8).addBox(-20.0f, -11.0f, -11.0f, 40, 22, 22)
						.texOffs(10, 14).addBox(-12.0f, -20.0f, -12.0f, 24, 40, 24),
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);
		rock.addOrReplaceChild("facet_a",
				CubeListBuilder.create().texOffs(0, 0).addBox(-14.0f, -14.0f, -14.0f, 28, 28, 28),
				PartPose.rotation(0.785f, 0.6f, 0.35f)
		);

		// Blazing plasma reentry tail stretching behind along -Z!
		PartDefinition tail = root.addOrReplaceChild("tail",
				CubeListBuilder.create()
						.texOffs(0, 88).addBox(-13.0f, -13.0f, -44.0f, 26, 26, 36)
						.texOffs(20, 88).addBox(-8.0f, -8.0f, -78.0f, 16, 16, 38)
						.texOffs(40, 88).addBox(-4.0f, -4.0f, -108.0f, 8, 8, 34),
				PartPose.ZERO
		);
		tail.addOrReplaceChild("sheath",
				CubeListBuilder.create().texOffs(10, 88).addBox(-14.0f, -14.0f, -34.0f, 28, 28, 26),
				PartPose.rotation(0.0f, 0.0f, 0.785f)
		);
		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.rock.xRot = state.age * 0.14f;
		this.rock.yRot = state.age * 0.19f;
		this.tail.zRot = state.age * 0.35f;
	}
}