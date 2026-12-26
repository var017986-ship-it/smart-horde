package com.smarthorde.client.model;

import com.smarthorde.entity.boss.KrakenEntity;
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
 * Custom colossal deep-sea octopus model inspired by the 1801 Le Poulpe Colossal engraving.
 * Supports:
 * - Severed tentacle stumps synced via severedMask bitmask
 * - Slam animation bending the grabbing arm skyward and slamming downward
 * - Articulated 4-petal gaping abyssal beak/maw opening wide during MOUTH_DEVOUR!
 */
public class KrakenModel extends EntityModel<KrakenModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public int grabMode;
		public int grabArm;
		public int severedMask;
		public float grabPhase;
		public boolean stunned;
		public boolean phaseTwo;
	}

	private final ModelPart mantle;
	private final ModelPart jawTop;
	private final ModelPart jawBottom;
	private final ModelPart jawLeft;
	private final ModelPart jawRight;
	private final ModelPart[] armBases = new ModelPart[8];
	private final ModelPart[] armMids = new ModelPart[8];
	private final ModelPart[] armTips = new ModelPart[8];

	public KrakenModel(ModelPart root) {
		super(root);
		this.mantle = root.getChild("mantle");
		this.jawTop = this.mantle.getChild("jaw_top");
		this.jawBottom = this.mantle.getChild("jaw_bottom");
		this.jawLeft = this.mantle.getChild("jaw_left");
		this.jawRight = this.mantle.getChild("jaw_right");
		for (int i = 0; i < 8; i++) {
			ModelPart base = root.getChild("arm_base_" + i);
			ModelPart mid = base.getChild("arm_mid_" + i);
			ModelPart tip = mid.getChild("arm_tip_" + i);
			this.armBases[i] = base;
			this.armMids[i] = mid;
			this.armTips[i] = tip;
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition mantle = root.addOrReplaceChild(
				"mantle",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-11.0f, -10.0f, -10.0f, 22, 13, 20)
						.texOffs(0, 34).addBox(-9.0f, -18.0f, -8.0f, 18, 9, 16)
						.texOffs(0, 83).addBox(-6.0f, -23.0f, -6.0f, 12, 6, 12)
						.texOffs(0, 60).addBox(-8.0f, 2.0f, -8.0f, 16, 6, 16)
						.texOffs(85, 19).addBox(-3.0f, 4.0f, -10.0f, 6, 4, 4),
				PartPose.offset(0.0f, 14.0f, 0.0f)
		);

		mantle.addOrReplaceChild(
				"left_eye",
				CubeListBuilder.create().texOffs(85, 0).addBox(-3.0f, -3.0f, -2.0f, 6, 6, 3),
				PartPose.offsetAndRotation(6.5f, -2.5f, -9.8f, 0.0f, -0.18f, 0.0f)
		);
		mantle.addOrReplaceChild(
				"right_eye",
				CubeListBuilder.create().texOffs(85, 0).addBox(-3.0f, -3.0f, -2.0f, 6, 6, 3),
				PartPose.offsetAndRotation(-6.5f, -2.5f, -9.8f, 0.0f, 0.18f, 0.0f)
		);
		mantle.addOrReplaceChild(
				"left_brow",
				CubeListBuilder.create().texOffs(85, 11).addBox(-3.5f, -1.0f, -2.0f, 7, 2, 4),
				PartPose.offsetAndRotation(6.5f, -6.0f, -10.0f, 0.18f, -0.18f, -0.12f)
		);
		mantle.addOrReplaceChild(
				"right_brow",
				CubeListBuilder.create().texOffs(85, 11).addBox(-3.5f, -1.0f, -2.0f, 7, 2, 4),
				PartPose.offsetAndRotation(-6.5f, -6.0f, -10.0f, 0.18f, 0.18f, 0.12f)
		);

		// 4 Articulated chitinous beak/maw jaws opening wide during MOUTH_DEVOUR!
		mantle.addOrReplaceChild(
				"jaw_top",
				CubeListBuilder.create().texOffs(85, 11).addBox(-3.5f, -2.0f, -4.0f, 7, 2, 4),
				PartPose.offset(0.0f, 4.0f, -9.0f)
		);
		mantle.addOrReplaceChild(
				"jaw_bottom",
				CubeListBuilder.create().texOffs(85, 11).addBox(-3.5f, 0.0f, -4.0f, 7, 2, 4),
				PartPose.offset(0.0f, 8.0f, -9.0f)
		);
		mantle.addOrReplaceChild(
				"jaw_left",
				CubeListBuilder.create().texOffs(85, 19).addBox(0.0f, -2.0f, -4.0f, 3, 4, 4),
				PartPose.offset(3.2f, 6.0f, -9.0f)
		);
		mantle.addOrReplaceChild(
				"jaw_right",
				CubeListBuilder.create().texOffs(85, 19).addBox(-3.0f, -2.0f, -4.0f, 3, 4, 4),
				PartPose.offset(-3.2f, 6.0f, -9.0f)
		);

		for (int i = 0; i < 8; i++) {
			float angle = (float) (i * Math.PI * 0.25 + Math.PI * 0.125);
			float rx = Mth.sin(angle) * 8.5f;
			float rz = Mth.cos(angle) * 8.5f;

			PartDefinition base = root.addOrReplaceChild(
					"arm_base_" + i,
					CubeListBuilder.create().texOffs(69, 34).addBox(-2.5f, -2.5f, 0.0f, 5, 5, 16),
					PartPose.offsetAndRotation(rx, 19.0f, rz, -0.25f, angle, 0.0f)
			);
			PartDefinition mid = base.addOrReplaceChild(
					"arm_mid_" + i,
					CubeListBuilder.create().texOffs(65, 60).addBox(-2.0f, -2.0f, 0.0f, 4, 4, 15),
					PartPose.offsetAndRotation(0.0f, 0.0f, 15.0f, 0.90f, 0.0f, 0.0f)
			);
			mid.addOrReplaceChild(
					"arm_tip_" + i,
					CubeListBuilder.create().texOffs(49, 83).addBox(-1.5f, -1.5f, 0.0f, 3, 3, 13),
					PartPose.offsetAndRotation(0.0f, 0.0f, 14.0f, 1.05f, 0.0f, 0.0f)
			);
		}

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float t = state.age;

		// Mantle recoil/tremble when stunned, ominous bobbing normally
		if (state.stunned) {
			this.mantle.y = 16.5f + Mth.sin(t * 1.4f) * 0.6f;
			this.mantle.xRot = -0.28f + Mth.cos(t * 1.1f) * 0.08f;
			this.mantle.zRot = Mth.sin(t * 1.5f) * 0.14f;
		} else {
			this.mantle.y = 14.0f + Mth.sin(t * 0.07f) * 1.4f;
			this.mantle.xRot = (state.grabMode == KrakenEntity.MODE_DEVOUR ? 0.24f : 0.06f) + Mth.sin(t * 0.05f) * 0.07f;
			this.mantle.zRot = Mth.cos(t * 0.045f) * 0.06f;
		}

		// Gaping abyssal jaws open wide during MOUTH_DEVOUR!
		float jawOpen = state.grabMode == KrakenEntity.MODE_DEVOUR
				? 0.55f + state.grabPhase * 0.55f + Mth.sin(t * 0.35f) * 0.08f
				: (state.grabMode == KrakenEntity.MODE_SLAM ? 0.22f : 0.04f + Mth.sin(t * 0.08f) * 0.03f);
		this.jawTop.xRot = -jawOpen;
		this.jawBottom.xRot = jawOpen;
		this.jawLeft.yRot = jawOpen * 0.9f;
		this.jawRight.yRot = -jawOpen * 0.9f;

		for (int i = 0; i < 8; i++) {
			boolean severed = (state.severedMask & (1 << i)) != 0;
			this.armMids[i].visible = !severed;
			this.armTips[i].visible = !severed;

			float phase = t * 0.11f + i * 0.85f;
			float angle = (float) (i * Math.PI * 0.25 + Math.PI * 0.125);

			if (severed) {
				// Short bleeding stump recoiling gently
				this.armBases[i].zScale = 0.28f;
				this.armBases[i].yRot = angle;
				this.armBases[i].xRot = -0.35f + Mth.sin(t * 0.3f + i) * 0.12f;
				continue;
			}
			this.armBases[i].zScale = 1.0f;

			if (state.grabMode == KrakenEntity.MODE_SLAM && i == state.grabArm) {
				float h = state.grabPhase;
				this.armBases[i].yRot = (float) Math.PI;
				this.armBases[i].xRot = Mth.lerp(h, -0.35f, 1.05f);
				this.armMids[i].xRot = Mth.lerp(h, -0.25f, 0.35f);
				this.armTips[i].xRot = Mth.lerp(h, 0.1f, 0.65f);
				this.armTips[i].zRot = Mth.sin(t * 0.5f) * 0.2f;
			} else if (state.grabMode == KrakenEntity.MODE_BURY_SLAM && i == state.grabArm) {
				// Towering sky-high hoist before slamming player 10 blocks deep!
				float h = state.grabPhase;
				this.armBases[i].yRot = (float) Math.PI;
				this.armBases[i].xRot = Mth.lerp(h, -0.65f, 1.35f);
				this.armMids[i].xRot = Mth.lerp(h, -0.45f, 0.45f);
				this.armTips[i].xRot = Mth.lerp(h, -0.25f, 0.75f);
				this.armTips[i].zRot = Mth.sin(t * 0.9f) * 0.25f;
			} else if (state.grabMode == KrakenEntity.MODE_DEVOUR && (i == 3 || i == 4)) {
				float sideSign = (i == 3 ? 1.0f : -1.0f);
				this.armBases[i].yRot = (float) Math.PI + sideSign * (0.48f - state.grabPhase * 0.25f);
				this.armBases[i].xRot = 0.25f + Mth.sin(t * 0.25f) * 0.1f;
				this.armMids[i].xRot = 0.35f;
				this.armMids[i].yRot = -sideSign * 0.48f;
				this.armTips[i].xRot = 0.55f;
			} else if (state.phaseTwo && !state.isInWater) {
				// Creepy spider-like land-crawling tentacle gait!
				float stride = t * 0.30f + (i % 2 == 0 ? 0.0f : (float) Math.PI) + i * 0.4f;
				this.armBases[i].yRot = angle + Mth.cos(stride) * 0.32f;
				this.armBases[i].xRot = -0.18f + Math.max(0.0f, Mth.sin(stride)) * 0.36f;
				this.armMids[i].xRot = -0.58f - Math.max(0.0f, Mth.sin(stride)) * 0.20f;
				this.armMids[i].yRot = Mth.cos(stride) * 0.18f;
				this.armTips[i].xRot = 0.25f + Mth.sin(stride) * 0.25f;
				this.armTips[i].zRot = 0.0f;
			} else {
				boolean outerReach = (i % 2 == 0);
				this.armBases[i].yRot = angle + Mth.sin(phase * 0.7f) * 0.18f;
				this.armBases[i].xRot = (outerReach ? 0.22f : 0.42f) + Mth.sin(phase) * 0.26f;
				this.armMids[i].xRot = (outerReach ? 0.92f : 0.68f) + Mth.sin(phase - 0.8f) * 0.34f;
				this.armMids[i].yRot = Mth.cos(phase * 0.65f) * 0.22f;
				this.armTips[i].xRot = (outerReach ? 1.15f : 0.88f) + Mth.sin(phase - 1.5f) * 0.42f;
				this.armTips[i].zRot = Mth.sin(phase * 0.8f) * 0.28f;
			}
		}
	}
}
