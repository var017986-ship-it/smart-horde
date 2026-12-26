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
 * Modular Combat & Utility Drone with 6 UNIQUE 3D silhouettes:
 *   0 = Bullet   — twin rotary minigun barrels + underslung ammo drum
 *   1 = Laser    — faceted focusing crystal dish + side plasma emitter coils
 *   2 = Grenade  — wide underslung 4-tube mini-grenade pod
 *   3 = Buzzsaw  — oversized spinning circular buzzsaw disc + spiked front bumper
 *   4 = Healer   — floating rotating emerald medical cross + halo ring
 *   5 = Miner    — twin front mining laser drill arms + spinning amber hazard beacon
 */
public class TurretDroneModel extends EntityModel<TurretDroneModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean firing;
		public int droneType;
	}

	private final ModelPart rotorLeft;
	private final ModelPart rotorRight;
	private final ModelPart minigunPod;
	private final ModelPart minigunBarrels;
	private final ModelPart laserRig;
	private final ModelPart grenadePod;
	private final ModelPart sawBlade;
	private final ModelPart sawBumper;
	private final ModelPart healCross;
	private final ModelPart healHalo;
	private final ModelPart minerDrills;
	private final ModelPart minerDrillLeft;
	private final ModelPart minerDrillRight;
	private final ModelPart minerBeacon;

	public TurretDroneModel(ModelPart root) {
		super(root);
		this.rotorLeft = root.getChild("rotor_left");
		this.rotorRight = root.getChild("rotor_right");
		this.minigunPod = root.getChild("minigun_pod");
		this.minigunBarrels = this.minigunPod.getChild("barrels");
		this.laserRig = root.getChild("laser_rig");
		this.grenadePod = root.getChild("grenade_pod");
		this.sawBlade = root.getChild("saw_blade");
		this.sawBumper = root.getChild("saw_bumper");
		this.healCross = root.getChild("heal_cross");
		this.healHalo = root.getChild("heal_halo");
		this.minerDrills = root.getChild("miner_drills");
		this.minerDrillLeft = this.minerDrills.getChild("drill_left");
		this.minerDrillRight = this.minerDrills.getChild("drill_right");
		this.minerBeacon = root.getChild("miner_beacon");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.5f, -4.0f, -4.5f, 9, 7, 9)
						.texOffs(0, 18).addBox(-2.5f, -2.5f, -5.6f, 5, 4, 2)
						.texOffs(20, 18).addBox(-6.5f, -2.5f, -1.5f, 2, 2, 3)
						.texOffs(20, 18).addBox(4.5f, -2.5f, -1.5f, 2, 2, 3),
				PartPose.offset(0.0f, 18.0f, 0.0f)
		);

		root.addOrReplaceChild("rotor_left",
				CubeListBuilder.create()
						.texOffs(0, 26).addBox(-4.5f, -0.5f, -0.8f, 9, 1, 1.6f)
						.texOffs(0, 26).addBox(-0.8f, -0.5f, -4.5f, 1.6f, 1, 9),
				PartPose.offset(-6.5f, 15.0f, 0.0f)
		);
		root.addOrReplaceChild("rotor_right",
				CubeListBuilder.create()
						.texOffs(0, 26).addBox(-4.5f, -0.5f, -0.8f, 9, 1, 1.6f)
						.texOffs(0, 26).addBox(-0.8f, -0.5f, -4.5f, 1.6f, 1, 9),
				PartPose.offset(6.5f, 15.0f, 0.0f)
		);

		// Type 0: Bullet — twin rotary minigun barrels + underslung ammo drum
		PartDefinition minigun = root.addOrReplaceChild("minigun_pod",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-2.5f, -1.0f, -1.5f, 5, 3, 5)
						.texOffs(0, 40).addBox(-4.2f, 0.5f, -0.5f, 2.5f, 2.5f, 3.0f),
				PartPose.offset(0.0f, 21.8f, -0.5f)
		);
		minigun.addOrReplaceChild("barrels",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-1.6f, -0.7f, -8.5f, 1.2f, 1.4f, 8.0f)
						.texOffs(0, 40).addBox(0.4f, -0.7f, -8.5f, 1.2f, 1.4f, 8.0f)
						.texOffs(0, 40).addBox(-1.8f, -0.9f, -6.5f, 3.6f, 1.8f, 1.0f),
				PartPose.offset(0.0f, 0.4f, -1.0f)
		);

		// Type 1: Laser — faceted focusing crystal dish + side energy coils
		root.addOrReplaceChild("laser_rig",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-2.5f, -2.5f, -7.8f, 5, 5, 2.5f)
						.texOffs(0, 40).addBox(-1.2f, -1.2f, -10.0f, 2.4f, 2.4f, 2.4f)
						.texOffs(20, 18).addBox(-6.2f, -1.5f, -5.5f, 1.8f, 3.0f, 4.5f)
						.texOffs(20, 18).addBox(4.4f, -1.5f, -5.5f, 1.8f, 3.0f, 4.5f),
				PartPose.offset(0.0f, 18.8f, 0.0f)
		);

		// Type 2: Grenade — underslung 4-tube mini-grenade launcher pod
		root.addOrReplaceChild("grenade_pod",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-3.8f, -1.8f, -4.5f, 7.6f, 3.8f, 6.5f)
						.texOffs(0, 40).addBox(-3.2f, -1.4f, -6.2f, 2.2f, 1.3f, 2.0f)
						.texOffs(0, 40).addBox(1.0f, -1.4f, -6.2f, 2.2f, 1.3f, 2.0f)
						.texOffs(0, 40).addBox(-3.2f, 0.2f, -6.2f, 2.2f, 1.3f, 2.0f)
						.texOffs(0, 40).addBox(1.0f, 0.2f, -6.2f, 2.2f, 1.3f, 2.0f),
				PartPose.offset(0.0f, 22.8f, 0.0f)
		);

		// Type 3: Buzzsaw — oversized spinning circular buzzsaw + spiked front bumper
		root.addOrReplaceChild("saw_blade",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-5.5f, -0.5f, -5.5f, 11, 1, 11)
						.texOffs(0, 40).addBox(-7.0f, -0.5f, -1.5f, 14, 1, 3)
						.texOffs(0, 40).addBox(-1.5f, -0.5f, -7.0f, 3, 1, 14),
				PartPose.offset(0.0f, 18.2f, -7.2f)
		);
		root.addOrReplaceChild("saw_bumper",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-5.5f, -1.5f, -5.8f, 11, 2.5f, 2.2f)
						.texOffs(20, 18).addBox(-5.2f, -2.5f, -6.8f, 1.6f, 2.0f, 1.6f)
						.texOffs(20, 18).addBox(3.6f, -2.5f, -6.8f, 1.6f, 2.0f, 1.6f),
				PartPose.offset(0.0f, 17.5f, 0.0f)
		);

		// Type 4: Healer — floating rotating emerald medical cross + halo ring
		root.addOrReplaceChild("heal_cross",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-3.8f, -1.0f, -1.0f, 7.6f, 2, 2)
						.texOffs(0, 40).addBox(-1.0f, -3.8f, -1.0f, 2, 7.6f, 2),
				PartPose.offset(0.0f, 23.2f, 0.0f)
		);
		root.addOrReplaceChild("heal_halo",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-5.8f, -0.5f, -5.8f, 11.6f, 1.0f, 1.2f)
						.texOffs(0, 40).addBox(-5.8f, -0.5f, 4.6f, 11.6f, 1.0f, 1.2f)
						.texOffs(0, 40).addBox(-5.8f, -0.5f, -4.6f, 1.2f, 1.0f, 9.2f)
						.texOffs(0, 40).addBox(4.6f, -0.5f, -4.6f, 1.2f, 1.0f, 9.2f),
				PartPose.offset(0.0f, 13.0f, 0.0f)
		);

		// Type 5: Miner — twin front mining laser drill arms + spinning amber hazard beacon
		PartDefinition miner = root.addOrReplaceChild("miner_drills",
				CubeListBuilder.create()
						.texOffs(20, 18).addBox(-5.5f, -1.0f, -3.5f, 2.0f, 2.0f, 4.0f)
						.texOffs(20, 18).addBox(3.5f, -1.0f, -3.5f, 2.0f, 2.0f, 4.0f),
				PartPose.offset(0.0f, 19.5f, -1.8f)
		);
		miner.addOrReplaceChild("drill_left",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-1.3f, -1.3f, -5.5f, 2.6f, 2.6f, 4.5f)
						.texOffs(0, 40).addBox(-0.7f, -0.7f, -8.5f, 1.4f, 1.4f, 3.2f),
				PartPose.offset(-4.5f, 0.2f, -2.5f)
		);
		miner.addOrReplaceChild("drill_right",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-1.3f, -1.3f, -5.5f, 2.6f, 2.6f, 4.5f)
						.texOffs(0, 40).addBox(-0.7f, -0.7f, -8.5f, 1.4f, 1.4f, 3.2f),
				PartPose.offset(4.5f, 0.2f, -2.5f)
		);
		root.addOrReplaceChild("miner_beacon",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-2.0f, -3.0f, -2.0f, 4.0f, 3.0f, 4.0f)
						.texOffs(20, 18).addBox(-0.8f, -4.4f, -0.8f, 1.6f, 1.5f, 1.6f),
				PartPose.offset(0.0f, 14.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.rotorLeft.yRot = state.age * 1.45f;
		this.rotorRight.yRot = -state.age * 1.45f;

		int t = state.droneType;
		this.minigunPod.visible = (t == 0);
		this.laserRig.visible = (t == 1);
		this.grenadePod.visible = (t == 2);
		this.sawBlade.visible = (t == 3);
		this.sawBumper.visible = (t == 3);
		this.healCross.visible = (t == 4);
		this.healHalo.visible = (t == 4);
		this.minerDrills.visible = (t == 5);
		this.minerBeacon.visible = (t == 5);

		if (t == 0) {
			this.minigunBarrels.zRot = state.firing ? state.age * 2.8f : 0.0f;
		} else if (t == 3) {
			this.sawBlade.yRot = state.age * (state.firing ? 3.4f : 1.2f);
		} else if (t == 4) {
			this.healCross.yRot = state.age * (state.firing ? 0.55f : 0.2f);
			this.healHalo.yRot = -state.age * 0.25f;
		} else if (t == 5) {
			float ds = state.firing ? 3.8f : 0.6f;
			this.minerDrillLeft.zRot = state.age * ds;
			this.minerDrillRight.zRot = -state.age * ds;
			this.minerBeacon.yRot = state.age * 0.35f;
		}
	}
}
