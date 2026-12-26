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
 * Armored tripod base + 360-degree rotating twin-barrel turret head with independent yaw/pitch & alternating recoil!
 */
public class AutoTurretModel extends EntityModel<AutoTurretModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public float headYawRel;
		public float headPitch;
		public int recoil;
		public boolean altBarrel;
		public boolean locked;
	}

	private final ModelPart head;
	private final ModelPart barrelLeft;
	private final ModelPart barrelRight;
	private final ModelPart radar;

	public AutoTurretModel(ModelPart root) {
		super(root);
		this.head = root.getChild("turret_head");
		this.barrelLeft = this.head.getChild("barrel_left");
		this.barrelRight = this.head.getChild("barrel_right");
		this.radar = this.head.getChild("radar");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Stationary armored tripod & swivel pedestal
		root.addOrReplaceChild("base",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8, 2, 8)
						.texOffs(0, 10).addBox(-2.0f, -15.0f, -2.0f, 4, 7, 4)
						.texOffs(32, 0).addBox(-6.5f, -2.0f, -6.5f, 3, 2, 3)
						.texOffs(32, 0).addBox(3.5f, -2.0f, -6.5f, 3, 2, 3)
						.texOffs(32, 0).addBox(-1.5f, -2.0f, 4.5f, 3, 2, 3)
						.texOffs(16, 10).addBox(-5.5f, -6.5f, -5.5f, 2, 6, 2)
						.texOffs(16, 10).addBox(3.5f, -6.5f, -5.5f, 2, 6, 2)
						.texOffs(16, 10).addBox(-1.0f, -6.5f, 3.5f, 2, 6, 2),
				PartPose.offset(0.0f, 24.0f, 0.0f)
		);

		// 360-degree rotating turret head (yaw & pitch!)
		PartDefinition head = root.addOrReplaceChild("turret_head",
				CubeListBuilder.create()
						.texOffs(0, 22).addBox(-4.5f, -4.0f, -5.0f, 9, 6, 10)
						// Optic sensor box on front-top
						.texOffs(0, 38).addBox(-2.0f, -6.5f, -5.5f, 4, 3, 4)
						// Twin side ammo drums
						.texOffs(16, 38).addBox(-7.0f, -2.5f, -2.0f, 2.5f, 4, 5)
						.texOffs(16, 38).addBox(4.5f, -2.5f, -2.0f, 2.5f, 4, 5)
						// Armored rear counterweight
						.texOffs(32, 22).addBox(-3.5f, -3.5f, 5.0f, 7, 5, 2.5f),
				PartPose.offset(0.0f, 9.0f, 0.0f)
		);

		head.addOrReplaceChild("barrel_left",
				CubeListBuilder.create()
						.texOffs(0, 48).addBox(-1.0f, -1.0f, -11.0f, 2, 2, 9)
						.texOffs(22, 48).addBox(-1.3f, -1.3f, -12.0f, 2.6f, 2.6f, 1.5f),
				PartPose.offset(-2.8f, -0.5f, -3.0f)
		);
		head.addOrReplaceChild("barrel_right",
				CubeListBuilder.create()
						.texOffs(0, 48).addBox(-1.0f, -1.0f, -11.0f, 2, 2, 9)
						.texOffs(22, 48).addBox(-1.3f, -1.3f, -12.0f, 2.6f, 2.6f, 1.5f),
				PartPose.offset(2.8f, -0.5f, -3.0f)
		);
		head.addOrReplaceChild("radar",
				CubeListBuilder.create()
						.texOffs(36, 38).addBox(-0.5f, -6.0f, -0.5f, 1, 6, 1)
						.texOffs(40, 38).addBox(-2.0f, -6.5f, -0.5f, 4, 1.5f, 1),
				PartPose.offset(3.0f, -4.0f, 2.5f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.head.yRot = state.headYawRel * Mth.DEG_TO_RAD;
		this.head.xRot = state.headPitch * Mth.DEG_TO_RAD;

		float kick = state.recoil > 0 ? (state.recoil / 5.0f) * 2.4f : 0.0f;
		this.barrelLeft.z = -3.0f + (!state.altBarrel ? kick : 0.0f);
		this.barrelRight.z = -3.0f + (state.altBarrel ? kick : 0.0f);
		this.radar.yRot = state.age * (state.locked ? 0.35f : 0.12f);
	}
}
