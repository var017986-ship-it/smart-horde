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
 * Heavy retro-industrial war mech redesigned after the user's reference photo:
 * - Stepped glass observation dome canopy + hatch & antenna
 * - Twin shoulder tank-tread armor braces
 * - Recessed circular chest turbine ring + multi-stage barrel with muzzle brake
 * - Quad-tube angled shoulder rocket pod + side radar dish
 * - Ribbed hydraulic waist + V-shaped angled pelvic armor skirt + twin exhaust stacks
 * - Articulated multi-joint arms with shoulder pauldrons & clamping industrial claws
 * - Wide tank-tread feet with 3 armored bogie wheels, knee plates & rear thigh pistons
 * Automatically folds into a sleek armored hydroplane speedboat on water!
 */
public class LimbMechModel extends EntityModel<LimbMechModel.State> {
	public static class State extends LivingEntityRenderState {
		public boolean boatMode;
		public boolean crushing;
		public boolean swordActive;
		public int swingTicks;
		public boolean firstPersonPilot;
		public float age;
	}

	private final ModelPart domeHead;
	private final ModelPart chest;
	private final ModelPart leftArm;
	private final ModelPart rightArm;
	private final ModelPart leftClawOuter;
	private final ModelPart leftClawInner;
	private final ModelPart rightClawOuter;
	private final ModelPart rightClawInner;
	private final ModelPart leftLeg;
	private final ModelPart rightLeg;

	public LimbMechModel(ModelPart root) {
		super(root);
		this.domeHead = root.getChild("dome_head");
		this.chest = root.getChild("chest");
		this.leftArm = root.getChild("left_arm");
		this.rightArm = root.getChild("right_arm");
		this.leftClawOuter = this.leftArm.getChild("claw_outer");
		this.leftClawInner = this.leftArm.getChild("claw_inner");
		this.rightClawOuter = this.rightArm.getChild("claw_outer");
		this.rightClawInner = this.rightArm.getChild("claw_inner");
		this.leftLeg = root.getChild("left_leg");
		this.rightLeg = root.getChild("right_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// 1. Stepped glass observation cockpit dome + top cap + comm antenna
		PartDefinition domeHead = root.addOrReplaceChild(
				"dome_head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-7.5f, -2.5f, -7.5f, 15, 3, 15)     // Steel collar ring
						.texOffs(0, 20).addBox(-6.5f, -9.5f, -6.5f, 13, 7, 13)    // Ribbed glass dome
						.texOffs(56, 20).addBox(-4.5f, -11.5f, -4.5f, 9, 2, 9)    // Armored dome cap
						.texOffs(96, 20).addBox(-0.6f, -18.0f, 2.5f, 1.2f, 7, 1.2f), // Antenna
				PartPose.offset(0.0f, -17.0f, 0.0f)
		);
		domeHead.addOrReplaceChild(
				"visor_brow",
				CubeListBuilder.create().texOffs(104, 20).addBox(-6.8f, -10.0f, -7.2f, 13.6f, 2, 2),
				PartPose.ZERO
		);

		// 2. Heavy spherical-styled industrial chest, turbine cannon, tread braces, pelvis skirt & backpack
		PartDefinition chest = root.addOrReplaceChild(
				"chest",
				CubeListBuilder.create()
						.texOffs(0, 44).addBox(-10.5f, -15.0f, -7.5f, 21, 15, 15)     // Main torso armor
						.texOffs(76, 44).addBox(-5.5f, -12.5f, -9.5f, 11, 11, 2)      // Circular recessed turbine bezel
						.texOffs(108, 44).addBox(-2.5f, -9.5f, -18.0f, 5, 5, 10)      // Chest barrel
						.texOffs(144, 44).addBox(-3.2f, -10.2f, -20.5f, 6.4f, 6.4f, 3) // Flared muzzle brake
						.texOffs(170, 44).addBox(-12.5f, -16.0f, -8.0f, 3, 15, 16)    // Right tread brace
						.texOffs(170, 44).addBox(9.5f, -16.0f, -8.0f, 3, 15, 16)      // Left tread brace
						.texOffs(0, 78).addBox(-7.5f, 0.0f, -5.5f, 15, 5, 11)         // Ribbed hydraulic waist
						.texOffs(56, 78).addBox(-9.0f, 4.0f, -6.5f, 18, 7, 13)        // Pelvic armor skirt
						.texOffs(122, 78).addBox(-4.5f, 5.0f, -8.5f, 9, 8, 3)         // Front V-beak plate
						.texOffs(150, 78).addBox(-8.0f, -14.0f, 7.5f, 16, 13, 6)      // Reactor backpack
						.texOffs(200, 78).addBox(-7.5f, -21.0f, 9.5f, 3, 9, 3)        // Right exhaust stack
						.texOffs(200, 78).addBox(4.5f, -21.0f, 9.5f, 3, 9, 3),        // Left exhaust stack
				PartPose.offset(0.0f, -2.0f, 0.0f)
		);

		// Shoulder-mounted quad-tube rocket launcher + radar dish!
		PartDefinition pod = chest.addOrReplaceChild(
				"shoulder_pod",
				CubeListBuilder.create()
						.texOffs(110, 0).addBox(-5.0f, -5.5f, -5.5f, 10, 6.5f, 11)    // Armored housing
						.texOffs(160, 0).addBox(-4.0f, -4.8f, -11.5f, 2.6f, 2.6f, 10) // Tube 1 (TL)
						.texOffs(160, 0).addBox(1.4f, -4.8f, -11.5f, 2.6f, 2.6f, 10)  // Tube 2 (TR)
						.texOffs(160, 0).addBox(-4.0f, -1.6f, -11.5f, 2.6f, 2.6f, 10) // Tube 3 (BL)
						.texOffs(160, 0).addBox(1.4f, -1.6f, -11.5f, 2.6f, 2.6f, 10)  // Tube 4 (BR)
						.texOffs(192, 0).addBox(5.0f, -5.0f, -3.5f, 1.5f, 6, 6),      // Side radar dish
				PartPose.offsetAndRotation(10.5f, -16.5f, 0.5f, -0.34f, -0.06f, 0.14f)
		);
		pod.addOrReplaceChild(
				"pod_mount",
				CubeListBuilder.create().texOffs(210, 0).addBox(-2.0f, 0.5f, -2.0f, 4, 4, 4),
				PartPose.ZERO
		);

		// 3. Articulated multi-joint industrial arms with rounded pauldrons & clamping claws!
		PartDefinition rightArm = root.addOrReplaceChild(
				"right_arm",
				CubeListBuilder.create()
						.texOffs(0, 104).addBox(-7.5f, -3.0f, -5.0f, 9, 9, 10)     // Rounded shoulder pauldron
						.texOffs(42, 104).addBox(-6.0f, 5.5f, -3.0f, 6, 9, 6)      // Upper arm cylinder
						.texOffs(70, 104).addBox(-5.5f, 12.5f, -3.5f, 5, 5, 7)     // Elbow piston hub
						.texOffs(98, 104).addBox(-7.0f, 15.5f, -4.0f, 8, 11, 8),   // Heavy armored forearm
				PartPose.offset(-13.5f, -14.0f, 0.0f)
		);
		rightArm.addOrReplaceChild("claw_outer",
				CubeListBuilder.create().texOffs(136, 104).addBox(-1.2f, 0.0f, -3.0f, 2.5f, 8, 6),
				PartPose.offset(-6.0f, 26.0f, -0.5f));
		rightArm.addOrReplaceChild("claw_inner",
				CubeListBuilder.create().texOffs(136, 104).addBox(-1.2f, 0.0f, -3.0f, 2.5f, 8, 6),
				PartPose.offset(-0.2f, 26.0f, -0.5f));

		PartDefinition leftArm = root.addOrReplaceChild(
				"left_arm",
				CubeListBuilder.create()
						.texOffs(0, 104).addBox(-1.5f, -3.0f, -5.0f, 9, 9, 10)     // Shoulder pauldron
						.texOffs(42, 104).addBox(0.0f, 5.5f, -3.0f, 6, 9, 6)       // Upper arm
						.texOffs(70, 104).addBox(0.5f, 12.5f, -3.5f, 5, 5, 7)      // Elbow piston hub
						.texOffs(98, 104).addBox(-1.0f, 15.5f, -4.0f, 8, 11, 8),   // Heavy forearm
				PartPose.offset(13.5f, -14.0f, 0.0f)
		);
		leftArm.addOrReplaceChild("claw_outer",
				CubeListBuilder.create().texOffs(136, 104).addBox(-1.2f, 0.0f, -3.0f, 2.5f, 8, 6),
				PartPose.offset(6.0f, 26.0f, -0.5f));
		leftArm.addOrReplaceChild("claw_inner",
				CubeListBuilder.create().texOffs(136, 104).addBox(-1.2f, 0.0f, -3.0f, 2.5f, 8, 6),
				PartPose.offset(0.2f, 26.0f, -0.5f));

		// 4. Massive legs with thigh pistons, knee shields, flared shins & tank-tread feet w/ 3 bogie wheels!
		PartDefinition rightLeg = root.addOrReplaceChild(
				"right_leg",
				CubeListBuilder.create()
						.texOffs(0, 130).addBox(-4.5f, 0.0f, -4.5f, 9, 11, 9)      // Armored thigh
						.texOffs(40, 130).addBox(-1.5f, 1.0f, 3.8f, 3, 10, 3)      // Rear hydraulic piston
						.texOffs(58, 130).addBox(-4.0f, 8.0f, -6.2f, 8, 7, 4)      // Knee guard shield
						.texOffs(88, 130).addBox(-5.0f, 10.5f, -5.0f, 10, 10, 10)  // Flared shin armor
						.texOffs(0, 158).addBox(-6.0f, 18.0f, -11.5f, 12, 7, 20)   // Wide tank-tread foot
						.texOffs(70, 158).addBox(-7.0f, 19.0f, -9.5f, 14, 5, 5)    // Front drive hub
						.texOffs(70, 158).addBox(-7.0f, 19.0f, -3.0f, 14, 5, 5)    // Mid bogie wheel
						.texOffs(70, 158).addBox(-7.0f, 19.0f, 3.0f, 14, 5, 5)     // Rear drive wheel
						.texOffs(114, 158).addBox(-5.5f, 19.5f, -13.0f, 11, 4, 3), // Armored front toe bumper
				PartPose.offset(-7.2f, 5.0f, 0.0f)
		);
		rightLeg.addOrReplaceChild("ankle_guard",
				CubeListBuilder.create().texOffs(146, 158).addBox(-4.2f, 16.0f, -6.5f, 8.4f, 3, 5),
				PartPose.ZERO);

		PartDefinition leftLeg = root.addOrReplaceChild(
				"left_leg",
				CubeListBuilder.create()
						.texOffs(0, 130).addBox(-4.5f, 0.0f, -4.5f, 9, 11, 9)
						.texOffs(40, 130).addBox(-1.5f, 1.0f, 3.8f, 3, 10, 3)
						.texOffs(58, 130).addBox(-4.0f, 8.0f, -6.2f, 8, 7, 4)
						.texOffs(88, 130).addBox(-5.0f, 10.5f, -5.0f, 10, 10, 10)
						.texOffs(0, 158).addBox(-6.0f, 18.0f, -11.5f, 12, 7, 20)
						.texOffs(70, 158).addBox(-7.0f, 19.0f, -9.5f, 14, 5, 5)
						.texOffs(70, 158).addBox(-7.0f, 19.0f, -3.0f, 14, 5, 5)
						.texOffs(70, 158).addBox(-7.0f, 19.0f, 3.0f, 14, 5, 5)
						.texOffs(114, 158).addBox(-5.5f, 19.5f, -13.0f, 11, 4, 3),
				PartPose.offset(7.2f, 5.0f, 0.0f)
		);
		leftLeg.addOrReplaceChild("ankle_guard",
				CubeListBuilder.create().texOffs(146, 158).addBox(-4.2f, 16.0f, -6.5f, 8.4f, 3, 5),
				PartPose.ZERO);

		return LayerDefinition.create(mesh, 256, 256);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		// Hide cockpit glass & chest around camera in 1st person so pilot sees cleanly outside!
		this.domeHead.visible = !state.firstPersonPilot;
		this.chest.visible = !state.firstPersonPilot;

		if (state.boatMode) {
			float bob = Mth.sin(state.age * 0.22f) * 0.6f;

			this.chest.y = 14.0f + bob;
			this.chest.xRot = (float) Math.PI * 0.5f;

			this.domeHead.y = 7.0f + bob;
			this.domeHead.z = 2.0f;

			this.rightLeg.y = 17.5f + bob;
			this.leftLeg.y = 17.5f + bob;
			this.rightLeg.x = -12.5f;
			this.leftLeg.x = 12.5f;
			this.rightLeg.xRot = (float) Math.PI * 0.5f;
			this.leftLeg.xRot = (float) Math.PI * 0.5f;

			this.rightArm.y = 14.0f + bob;
			this.leftArm.y = 14.0f + bob;
			this.rightArm.x = -14.5f;
			this.leftArm.x = 14.5f;
			this.rightArm.xRot = -(float) Math.PI * 0.5f;
			this.leftArm.xRot = -(float) Math.PI * 0.5f;
			this.rightArm.yRot = 0.0f;
			this.leftArm.yRot = 0.0f;
			this.rightArm.zRot = 0.0f;
			this.leftArm.zRot = 0.0f;
		} else {
			this.chest.y = -2.0f;
			this.chest.xRot = 0.0f;
			this.domeHead.y = -17.0f;
			this.domeHead.z = 0.0f;
			this.rightLeg.y = 5.0f;
			this.leftLeg.y = 5.0f;
			this.rightLeg.x = -7.2f;
			this.leftLeg.x = 7.2f;
			this.rightArm.y = -14.0f;
			this.leftArm.y = -14.0f;
			this.rightArm.x = -13.5f;
			this.leftArm.x = 13.5f;

			float wp = state.walkAnimationPos;
			float ws = state.walkAnimationSpeed;
			float swing = Mth.cos(wp * 0.52f) * 0.52f * ws;
			this.rightLeg.xRot = swing;
			this.leftLeg.xRot = -swing;

			if (state.crushing) {
				float squeeze = 0.34f + Mth.sin(state.age * 1.7f) * 0.08f;
				this.rightArm.xRot = -1.35f;
				this.leftArm.xRot = -1.35f;
				this.rightArm.yRot = -squeeze;
				this.leftArm.yRot = squeeze;
				this.rightArm.zRot = 0.14f;
				this.leftArm.zRot = -0.14f;
				// Clamp claw jaws shut!
				float jaw = 0.28f;
				this.rightClawOuter.zRot = -jaw;
				this.rightClawInner.zRot = jaw;
				this.leftClawOuter.zRot = jaw;
				this.leftClawInner.zRot = -jaw;
			} else if (state.swordActive) {
				// Heroic colossal energy greatsword stance + dramatic sweeping cleave!
				float swingPhase = state.swingTicks > 0 ? (1.0f - state.swingTicks / 12.0f) : 0.0f;
				if (state.swingTicks > 0) {
					float sweep = Mth.sin(swingPhase * (float) Math.PI);
					this.rightArm.xRot = -1.55f + sweep * 0.45f;
					this.rightArm.yRot = -1.25f + swingPhase * 2.5f;
					this.rightArm.zRot = 0.25f;
				} else {
					this.rightArm.xRot = -1.18f + Mth.sin(state.age * 0.09f) * 0.06f;
					this.rightArm.yRot = -0.22f;
					this.rightArm.zRot = 0.14f;
				}
				this.leftArm.xRot = -swing * 0.45f;
				this.leftArm.yRot = 0.0f;
				this.leftArm.zRot = -0.15f;
			} else {
				this.rightArm.xRot = -swing * 0.58f;
				this.leftArm.xRot = swing * 0.58f;
				this.rightArm.yRot = 0.0f;
				this.leftArm.yRot = 0.0f;
				this.rightArm.zRot = 0.0f;
				this.leftArm.zRot = 0.0f;
				float idleJaw = 0.08f + Mth.sin(state.age * 0.08f) * 0.03f;
				this.rightClawOuter.zRot = idleJaw;
				this.rightClawInner.zRot = -idleJaw;
				this.leftClawOuter.zRot = -idleJaw;
				this.leftClawInner.zRot = idleJaw;
			}
		}
	}
}
