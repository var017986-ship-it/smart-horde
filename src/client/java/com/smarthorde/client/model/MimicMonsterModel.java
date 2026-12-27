package com.smarthorde.client.model;

import com.smarthorde.entity.MimicEntity;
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
 * Terrifying 6-Tentacle Eldritch Mimic Monster Model (128x128 UV):
 * - Ribbed dark-crimson fleshy body with gaping vertical toothed maw & hollow pale eyes
 * - Torn Pig or Chicken skin flaps clinging asymmetrically to its flanks
 * - 6 LONG 3-SEGMENT ARTICULATED TENTACLES animated with an alternating tripod crawling gait!
 * - Smoothly bursts UP and OUT of the carcass during STAGE_TRANSFORMING!
 */
public class MimicMonsterModel extends EntityModel<MimicMonsterModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public int disguise;
		public int stage;
		public float transformProgress;
		public int lungeTicks;
	}

	private final ModelPart torso;
	private final ModelPart head;
	private final ModelPart pigFlaps;
	private final ModelPart chickenFlaps;
	private final ModelPart[] leftBase = new ModelPart[3];
	private final ModelPart[] leftMid = new ModelPart[3];
	private final ModelPart[] leftTip = new ModelPart[3];
	private final ModelPart[] rightBase = new ModelPart[3];
	private final ModelPart[] rightMid = new ModelPart[3];
	private final ModelPart[] rightTip = new ModelPart[3];

	public MimicMonsterModel(ModelPart root) {
		super(root);
		this.torso = root.getChild("torso");
		this.head = this.torso.getChild("head");
		this.pigFlaps = this.torso.getChild("pig_flaps");
		this.chickenFlaps = this.torso.getChild("chicken_flaps");
		for (int i = 0; i < 3; i++) {
			this.leftBase[i] = this.torso.getChild("left_tent_" + i);
			this.leftMid[i] = this.leftBase[i].getChild("mid");
			this.leftTip[i] = this.leftMid[i].getChild("tip");

			this.rightBase[i] = this.torso.getChild("right_tent_" + i);
			this.rightMid[i] = this.rightBase[i].getChild("mid");
			this.rightTip[i] = this.rightMid[i].getChild("tip");
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition torso = root.addOrReplaceChild("torso",
				CubeListBuilder.create()
						// Dark crimson fleshy core
						.texOffs(0, 0).addBox(-5.5f, -5.0f, -7.0f, 11, 9, 14)
						// Ribcage / protruding spine ridges along back
						.texOffs(50, 18).addBox(-3.0f, -7.5f, -5.0f, 6, 3, 10)
						.texOffs(82, 18).addBox(-1.2f, -10.0f, -3.5f, 2.4f, 3.0f, 2.0f)
						.texOffs(82, 18).addBox(-1.2f, -10.0f, 0.5f, 2.4f, 3.0f, 2.0f)
						.texOffs(82, 18).addBox(-1.2f, -9.2f, 4.0f, 2.4f, 2.5f, 2.0f)
						// Gaping vertical toothed maw on front chest
						.texOffs(0, 24).addBox(-3.5f, -3.5f, -8.8f, 7, 7, 2.2f),
				PartPose.offset(0.0f, 10.0f, 0.0f)
		);

		// Pale horror head erupting from top-front with 4 glowing hollow eyes!
		torso.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(50, 0).addBox(-4.2f, -6.0f, -4.5f, 8.4f, 7.2f, 7.5f)
						// Lower jaw hanging open
						.texOffs(82, 0).addBox(-3.2f, 1.0f, -5.2f, 6.4f, 3.0f, 4.0f),
				PartPose.offset(0.0f, -4.0f, -6.0f)
		);

		// Torn pink Pig skin flaps hanging off left/right flanks
		torso.addOrReplaceChild("pig_flaps",
				CubeListBuilder.create()
						.texOffs(0, 36).addBox(-7.2f, -3.5f, -5.0f, 2.0f, 7.0f, 10.0f)
						.texOffs(0, 36).addBox(5.2f, -3.5f, -5.0f, 2.0f, 7.0f, 10.0f),
				PartPose.ZERO
		);

		// Torn white feathered Chicken skin flaps hanging off flanks
		torso.addOrReplaceChild("chicken_flaps",
				CubeListBuilder.create()
						.texOffs(26, 36).addBox(-6.8f, -3.0f, -4.0f, 1.6f, 6.0f, 8.0f)
						.texOffs(26, 36).addBox(5.2f, -3.0f, -4.0f, 1.6f, 6.0f, 8.0f),
				PartPose.ZERO
		);

		float[] zOffsets = {-4.5f, 0.2f, 4.8f};
		for (int i = 0; i < 3; i++) {
			// LEFT tentacle (+X side)
			PartDefinition lb = torso.addOrReplaceChild("left_tent_" + i,
					CubeListBuilder.create().texOffs(0, 56).addBox(0.0f, -1.4f, -1.4f, 8.0f, 2.8f, 2.8f),
					PartPose.offset(5.0f, 1.0f, zOffsets[i])
			);
			PartDefinition lm = lb.addOrReplaceChild("mid",
					CubeListBuilder.create().texOffs(24, 56).addBox(0.0f, -1.1f, -1.1f, 9.0f, 2.2f, 2.2f),
					PartPose.offset(7.5f, 0.0f, 0.0f)
			);
			lm.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(48, 56).addBox(-0.9f, -0.5f, -0.9f, 1.8f, 14.0f, 1.8f),
					PartPose.offset(8.5f, 0.0f, 0.0f)
			);

			// RIGHT tentacle (-X side)
			PartDefinition rb = torso.addOrReplaceChild("right_tent_" + i,
					CubeListBuilder.create().texOffs(0, 56).addBox(-8.0f, -1.4f, -1.4f, 8.0f, 2.8f, 2.8f),
					PartPose.offset(-5.0f, 1.0f, zOffsets[i])
			);
			PartDefinition rm = rb.addOrReplaceChild("mid",
					CubeListBuilder.create().texOffs(24, 56).addBox(-9.0f, -1.1f, -1.1f, 9.0f, 2.2f, 2.2f),
					PartPose.offset(-7.5f, 0.0f, 0.0f)
			);
			rm.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(48, 56).addBox(-0.9f, -0.5f, -0.9f, 1.8f, 14.0f, 1.8f),
					PartPose.offset(-8.5f, 0.0f, 0.0f)
			);
		}

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.pigFlaps.visible = (state.disguise == MimicEntity.DISGUISE_PIG);
		this.chickenFlaps.visible = (state.disguise == MimicEntity.DISGUISE_CHICKEN);

		float age = state.age;
		float emerge = state.stage == MimicEntity.STAGE_TRANSFORMING ? state.transformProgress : 1.0f;
		float easeOut = 1.0f - (1.0f - emerge) * (1.0f - emerge);

		// Rise violently UP out of the split carcass during transformation!
		float bob = Mth.sin(state.walkAnimationPos * 1.15f) * 1.2f * state.walkAnimationSpeed + Mth.sin(age * 0.14f) * 0.65f;
		this.torso.y = Mth.lerp(easeOut, 23.0f, 10.0f + bob);
		this.torso.xRot = state.stage == MimicEntity.STAGE_TRANSFORMING
				? Mth.sin(age * 1.9f) * 0.18f
				: (state.lungeTicks > 0 ? 0.25f : 0.08f * state.walkAnimationSpeed);
		this.torso.zRot = state.stage == MimicEntity.STAGE_TRANSFORMING ? Mth.cos(age * 2.2f) * 0.16f : 0.0f;

		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD + (state.stage == MimicEntity.STAGE_TRANSFORMING ? -0.45f * easeOut : 0.0f);
		this.head.zRot = Mth.sin(age * (state.stage == MimicEntity.STAGE_TRANSFORMING ? 2.5f : 0.19f)) * 0.18f;

		// 6-Tentacle Procedural Crawling Gait (alternating tripod stride!)
		float[] baseSpreadY = {0.58f, 0.0f, -0.58f};
		float[] phaseOffset = {0.0f, (float) Math.PI, 0.4f};
		for (int i = 0; i < 3; i++) {
			float strideL = Mth.sin(state.walkAnimationPos * 1.2f + phaseOffset[i]) * state.walkAnimationSpeed;
			float liftL = Math.max(0.0f, Mth.cos(state.walkAnimationPos * 1.2f + phaseOffset[i])) * state.walkAnimationSpeed;
			float strideR = Mth.sin(state.walkAnimationPos * 1.2f + phaseOffset[i] + (float) Math.PI) * state.walkAnimationSpeed;
			float liftR = Math.max(0.0f, Mth.cos(state.walkAnimationPos * 1.2f + phaseOffset[i] + (float) Math.PI)) * state.walkAnimationSpeed;

			float wriggleL = Mth.sin(age * 0.26f + i * 2.1f) * 0.14f;
			float wriggleR = Mth.cos(age * 0.24f + i * 1.9f) * 0.14f;

			// Fold tightly inside carcass at start of transform -> violently unfurl outward!
			float arch = Mth.lerp(easeOut, -1.25f, -0.42f);
			float knee = Mth.lerp(easeOut, 1.55f, 0.58f);
			float tipCurl = Mth.lerp(easeOut, 0.9f, -0.18f);

			this.leftBase[i].yRot = baseSpreadY[i] + strideL * 0.42f;
			this.leftBase[i].zRot = arch - liftL * 0.45f + wriggleL;
			this.leftMid[i].zRot = knee + liftL * 0.25f - wriggleL * 0.7f;
			this.leftTip[i].zRot = tipCurl + Mth.sin(age * 0.32f + i) * 0.22f;

			this.rightBase[i].yRot = -baseSpreadY[i] - strideR * 0.42f;
			this.rightBase[i].zRot = -arch + liftR * 0.45f - wriggleR;
			this.rightMid[i].zRot = -knee - liftR * 0.25f + wriggleR * 0.7f;
			this.rightTip[i].zRot = -tipCurl - Mth.cos(age * 0.32f + i) * 0.22f;

			// During lunge: rear front pair of tentacles straight upward & lash forward!
			if (i == 0 && state.lungeTicks > 0) {
				this.leftBase[0].zRot = -0.95f;
				this.leftBase[0].yRot = 1.05f;
				this.leftMid[0].zRot = 0.2f;
				this.rightBase[0].zRot = 0.95f;
				this.rightBase[0].yRot = -1.05f;
				this.rightMid[0].zRot = -0.2f;
			}
		}
	}
}
