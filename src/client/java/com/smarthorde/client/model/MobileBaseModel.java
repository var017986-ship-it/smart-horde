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
 * Detailed Armored Mobile Home RV / Expedition Camper (Дом на Колёсах):
 * - Cozy armored cabin with glowing panoramic windows, roof rack & exhaust stacks
 * - 6 heavy spinning off-road wheels (hidden/raised when pontoons deploy!)
 * - Deployable side Boat Pontoons on Water & Lava!
 * - Massive spinning front 3x3 Tunnel Drill nose!
 */
public class MobileBaseModel extends EntityModel<MobileBaseModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean drillOn;
		public boolean boatMode;
	}

	private final ModelPart drill;
	private final ModelPart pontoons;
	private final ModelPart wheels;

	public MobileBaseModel(ModelPart root) {
		super(root);
		this.drill = root.getChild("drill");
		this.pontoons = root.getChild("pontoons");
		this.wheels = root.getChild("wheels");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Main armored chassis + living cabin (facing -Z)
		root.addOrReplaceChild("cabin",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-16.0f, 10.0f, -24.0f, 32, 10, 48)    // Lower armored frame
						.texOffs(0, 58).addBox(-15.0f, -6.0f, -14.0f, 30, 16, 38)    // Full living home cabin
						.texOffs(0, 112).addBox(-13.0f, -10.0f, -10.0f, 26, 4, 28),  // Roof rack + solar panel
				PartPose.ZERO
		);

		// 6 heavy off-road wheels (3 left, 3 right)
		root.addOrReplaceChild("wheels",
				CubeListBuilder.create()
						.texOffs(136, 0).addBox(-20.0f, 14.0f, -20.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(16.0f, 14.0f, -20.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(-20.0f, 14.0f, -4.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(16.0f, 14.0f, -4.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(-20.0f, 14.0f, 12.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(16.0f, 14.0f, 12.0f, 4, 10, 10),
				PartPose.ZERO
		);

		// Deployable side amphibious Boat Pontoons (visible on Water & Lava!)
		root.addOrReplaceChild("pontoons",
				CubeListBuilder.create()
						.texOffs(136, 28).addBox(-24.0f, 13.0f, -25.0f, 8, 9, 50)
						.texOffs(136, 28).addBox(16.0f, 13.0f, -25.0f, 8, 9, 50),
				PartPose.ZERO
		);

		// Massive spinning front Tunnel Drill cone!
		root.addOrReplaceChild("drill",
				CubeListBuilder.create()
						.texOffs(136, 92).addBox(-10.0f, -10.0f, -7.0f, 20, 20, 7)
						.texOffs(136, 120).addBox(-6.0f, -6.0f, -14.0f, 12, 12, 7)
						.texOffs(180, 120).addBox(-2.5f, -2.5f, -20.0f, 5, 5, 6),
				PartPose.offset(0.0f, 10.0f, -24.0f)
		);

		return LayerDefinition.create(mesh, 256, 160);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.drill.zRot = state.drillOn ? state.age * 1.65f : state.age * 0.05f;
		this.pontoons.visible = state.boatMode;
		this.wheels.visible = !state.boatMode;
	}
}
