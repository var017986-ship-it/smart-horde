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
 * Heavy retro-industrial war mech with:
 * - Stepped glass observation dome canopy + hatch & antenna
 * - Twin shoulder tank-tread armor braces
 * - Recessed circular chest turbine ring + multi-stage barrel with muzzle brake
 * - Quad-tube angled shoulder rocket pod + side radar dish
 * - Ribbed hydraulic waist + V-shaped angled pelvic armor skirt + twin exhaust stacks
 * - Articulated multi-joint arms with shoulder pauldrons & REAL 4-FINGERED ARMORED HANDS (thumb + 3 fingers)!
 * - Smooth 2-stage colossal Energy Greatsword slash animation with torso twist!
 * - Wide tank-tread feet with 3 armored bogie wheels, knee plates & rear thigh pistons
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
	private final ModelPart leftFingers;
	private final ModelPart leftThumb;
	private final ModelPart rightFingers;
	private final ModelPart rightThumb;
	private final ModelPart leftLeg;
	private final ModelPart rightLeg;

	public LimbMechModel(ModelPart root) {
		super(root);
		this.domeHead = root.getChild("dome_head");
		this.chest = root.getChild("chest");
		this.leftArm = root.getChild("left_arm");
		this.rightArm = root.getChild("right_arm");
		this.leftFingers = this.leftArm.getChild("fingers");
		this.leftThumb = this.leftArm.getChild("thumb");
		this.rightFingers = this.rightArm.getChild("fingers");
		this.rightThumb = this.rightArm.getChild("thumb");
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
						.texOffs(0, 0).addBox(-7.5f, -2.5f, -7.5f, 15, 3, 15)
						.texOffs(0, 20).addBox(-6.5f, -9.5f, -6.5f, 13, 7, 13)
						.texOffs(56, 20).addBox(-4.5f, -11.5f, -4.5f, 9, 2, 9)
						.texOffs(96, 20).addBox(-0.6f, -18.0f, 2.5f, 1.2f, 7, 1.2f),
				PartPose.offset(0.0f, -17.0f, 0.0f)
		);
		domeHead.addOrReplaceChild(
				"visor_brow",
				CubeListBuilder.create().texOffs(104, 20).addBox(-6.8f, -10.0f, -7.2f, 13.6f, 2, 2),
				PartPose.ZERO
		);

		// 2. Chest, turbine cannon, tread braces, pelvis skirt & backpack
		PartDefinition chest = root.addOrReplaceChild(
				"chest",
				CubeListBuilder.create()
						.texOffs(0, 44).addBox(-10.5f, -15.0f, -7.5f, 21, 15, 15)
						.texOffs(76, 44).addBox(-5.5f, -12.5f, -9.5f, 11, 11, 2)
						.texOffs(108, 44).addBox(-2.5f, -9.5f, -18.0f, 5, 5, 10)
						.texOffs(144, 44).addBox(-3.2f, -10.2f, -20.5f, 6.4f, 6.4f, 3)
						.texOffs(170, 44).addBox(-12.5f, -16.0f, -8.0f, 3, 15, 16)
						.texOffs(170, 44).addBox(9.5f, -16.0f, -8.0f, 3, 15, 16)
						.texOffs(0, 78).addBox(-7.5f, 0.0f, -5.5f, 15, 5, 11)
						.texOffs(56, 78).addBox(-9.0f, 4.0f, -6.5f, 18, 7, 13)
						.texOffs(122, 78).addBox(-4.5f, 5.0f, -8.5f, 9, 8, 3)
						.texOffs(150, 78).addBox(-8.0f, -14.0f, 7.5f, 16, 13, 6)
						.texOffs(200, 78).addBox(-7.5f, -21.0f, 9.5f, 3, 9, 3)
						.texOffs(200, 78).addBox(4.5f, -21.0f, 9.5f, 3, 9, 3),
				PartPose.offset(0.0f, -2.0f, 0.0f)
		);

		PartDefinition pod = chest.addOrReplaceChild(
				"shoulder_pod",
				CubeListBuilder.create()
						.texOffs(110, 0).addBox(-5.0f, -5.5f, -5.5f, 10, 6.5f, 11)
						.texOffs(160, 0).addBox(-4.0f, -4.8f, -11.5f, 2.6f, 2.6f, 10)
						.texOffs(160, 0).addBox(1.4f, -4.8f, -11.5f, 2.6f, 2.6f, 10)
						.texOffs(160, 0).addBox(-4.0f, -1.6f, -11.5f, 2.6f, 2.6f, 10)
						.texOffs(160, 0).addBox(1.4f, -1.6f, -11.5f, 2.6f, 2.6f, 10)
						.texOffs(192, 0).addBox(5.0f, -5.0f, -3.5f, 1.5f, 6, 6),
				PartPose.offsetAndRotation(10.5f, -16.5f, 0.5f, -0.34f, -0.06f, 0.14f)
		);
		pod.addOrReplaceChild("pod_mount",
				CubeListBuilder.create().texOffs(210, 0).addBox(-2.0f, 0.5f, -2.0f, 4, 4, 4),
				PartPose.ZERO);

		// 3. Articulated arms with REAL palm + 3 armored fingers + opposable thumb!
		PartDefinition rightArm = root.addOrReplaceChild(
				"right_arm",
				CubeListBuilder.create()
						.texOffs(0, 104).addBox(-7.5f, -3.0f, -5.0f, 9, 9, 10)     // Shoulder pauldron
						.texOffs(42, 104).addBox(-6.0f, 5.5f, -3.0f, 6, 9, 6)      // Upper arm
						.texOffs(70, 104).addBox(-5.5f, 12.5f, -3.5f, 5, 5, 7)     // Elbow piston hub
						.texOffs(98, 104).addBox(-7.0f, 15.5f, -4.0f, 8, 10, 8)    // Forearm
						.texOffs(136, 104).addBox(-6.5f, 25.0f, -3.2f, 7, 3.5f, 6.4f), // Armored palm
				PartPose.offset(-13.5f, -14.0f, 0.0f)
		);
		// 3 articulated fingers on right palm
		rightArm.addOrReplaceChild("fingers",
				CubeListBuilder.create()
						.texOffs(136, 104).addBox(-6.2f, 0.0f, -1.1f, 2.0f, 5.5f, 2.0f) // Index
						.texOffs(136, 104).addBox(-3.9f, 0.0f, -1.1f, 2.0f, 6.0f, 2.0f) // Middle
						.texOffs(136, 104).addBox(-1.6f, 0.0f, -1.1f, 2.0f, 5.2f, 2.0f),// Ring/Pinky
				PartPose.offset(0.0f, 28.0f, -2.0f));
		// Opposable armored thumb on right hand
		rightArm.addOrReplaceChild("thumb",
				CubeListBuilder.create()
						.texOffs(136, 104).addBox(-1.0f, 0.0f, -1.0f, 2.2f, 4.5f, 2.2f),
				PartPose.offset(0.8f, 26.2f, 1.8f));

		PartDefinition leftArm = root.addOrReplaceChild(
				"left_arm",
				CubeListBuilder.create()
						.texOffs(0, 104).addBox(-1.5f, -3.0f, -5.0f, 9, 9, 10)
						.texOffs(42, 104).addBox(0.0f, 5.5f, -3.0f, 6, 9, 6)
						.texOffs(70, 104).addBox(0.5f, 12.5f, -3.5f, 5, 5, 7)
						.texOffs(98, 104).addBox(-1.0f, 15.5f, -4.0f, 8, 10, 8)
						.texOffs(136, 104).addBox(-0.5f, 25.0f, -3.2f, 7, 3.5f, 6.4f),
				PartPose.offset(13.5f, -14.0f, 0.0f)
		);
		leftArm.addOrReplaceChild("fingers",
				CubeListBuilder.create()
						.texOffs(136, 104).addBox(-0.4f, 0.0f, -1.1f, 2.0f, 5.5f, 2.0f)
						.texOffs(136, 104).addBox(1.9f, 0.0f, -1.1f, 2.0f, 6.0f, 2.0f)
						.texOffs(136, 104).addBox(4.2f, 0.0f, -1.1f, 2.0f, 5.2f, 2.0f),
				PartPose.offset(0.0f, 28.0f, -2.0f));
		leftArm.addOrReplaceChild("thumb",
				CubeListBuilder.create()
						.texOffs(136, 104).addBox(-1.2f, 0.0f, -1.0f, 2.2f, 4.5f, 2.2f),
				PartPose.offset(-0.8f, 26.2f, 1.8f));

		// 4. Legs & wide tank-tread feet with 3 bogie wheels
		PartDefinition rightLeg = root.addOrReplaceChild(
				"right_leg",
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

	/**
	 * Computes exact right-arm rotation angles (shared between LimbMechModel & LimbMechRenderer
	 * so the giant 3D Energy Greatsword stays 100% locked inside the closed armored fingers!).
	 */
	public static void computeRightSwordPose(State state, float[] outRotXYZ, float[] outTorsoYaw) {
		if (state.swingTicks > 0) {
			float p = Mth.clamp(1.0f - (state.swingTicks / 12.0f), 0.0f, 1.0f);
			if (p < 0.28f) {
				// Dramatic wind-up high & right over the shoulder!
				float k = p / 0.28f;
				outRotXYZ[0] = Mth.lerp(k, -1.18f, -2.35f);
				outRotXYZ[1] = Mth.lerp(k, -0.18f, -0.68f);
				outRotXYZ[2] = Mth.lerp(k, 0.14f, 0.48f);
				outTorsoYaw[0] = Mth.lerp(k, 0.0f, -0.32f);
			} else if (p < 0.72f) {
				// Blistering diagonal slash across the front arc!
				float k = (p - 0.28f) / 0.44f;
				float ease = k * k * (3.0f - 2.0f * k);
				outRotXYZ[0] = Mth.lerp(ease, -2.35f, -0.95f);
				outRotXYZ[1] = Mth.lerp(ease, -0.68f, 1.15f);
				outRotXYZ[2] = Mth.lerp(ease, 0.48f, -0.45f);
				outTorsoYaw[0] = Mth.lerp(ease, -0.32f, 0.42f);
			} else {
				// Smooth recovery back to heroic diagonal guard stance!
				float k = (p - 0.72f) / 0.28f;
				outRotXYZ[0] = Mth.lerp(k, -0.95f, -1.18f);
				outRotXYZ[1] = Mth.lerp(k, 1.15f, -0.18f);
				outRotXYZ[2] = Mth.lerp(k, -0.45f, 0.14f);
				outTorsoYaw[0] = Mth.lerp(k, 0.42f, 0.0f);
			}
		} else {
			outRotXYZ[0] = -1.18f + Mth.sin(state.age * 0.08f) * 0.05f;
			outRotXYZ[1] = -0.18f;
			outRotXYZ[2] = 0.14f + Mth.cos(state.age * 0.08f) * 0.03f;
			outTorsoYaw[0] = Mth.sin(state.age * 0.06f) * 0.04f;
		}
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.domeHead.visible = !state.firstPersonPilot;
		this.chest.visible = !state.firstPersonPilot;
		this.chest.yRot = 0.0f;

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
			return;
		}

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
			// Curled vice-grip fingers crushing victim!
			this.rightFingers.xRot = 1.25f;
			this.leftFingers.xRot = 1.25f;
			this.rightThumb.xRot = -0.95f;
			this.leftThumb.xRot = -0.95f;
		} else if (state.swordActive) {
			float[] rRot = new float[3];
			float[] tYaw = new float[1];
			computeRightSwordPose(state, rRot, tYaw);
			this.rightArm.xRot = rRot[0];
			this.rightArm.yRot = rRot[1];
			this.rightArm.zRot = rRot[2];
			this.chest.yRot = tYaw[0];

			// Tightly wrapped fist gripping the sword hilt!
			this.rightFingers.xRot = 1.55f;
			this.rightThumb.xRot = -1.25f;
			// Left arm counter-balances dynamically during the cleave!
			this.leftArm.xRot = -0.45f - tYaw[0] * 0.8f;
			this.leftArm.yRot = 0.25f;
			this.leftArm.zRot = -0.28f;
			this.leftFingers.xRot = 0.85f;
			this.leftThumb.xRot = -0.55f;
		} else {
			this.rightArm.xRot = -swing * 0.58f;
			this.leftArm.xRot = swing * 0.58f;
			this.rightArm.yRot = 0.0f;
			this.leftArm.yRot = 0.0f;
			this.rightArm.zRot = 0.0f;
			this.leftArm.zRot = 0.0f;
			float idleCurl = 0.45f + Mth.sin(state.age * 0.08f) * 0.08f;
			this.rightFingers.xRot = idleCurl;
			this.leftFingers.xRot = idleCurl;
			this.rightThumb.xRot = -0.35f;
			this.leftThumb.xRot = -0.35f;
		}
	}
}
