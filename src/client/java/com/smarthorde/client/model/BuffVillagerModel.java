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
 * Grotesquely muscular meme bodybuilder model inspired by the user's photo:
 * tiny grinning head, colossal traps, massive chest/6-pack, melon delts,
 * posing trunks #6, pillar quads, and a giant Netherite Mace in right hand!
 */
public class BuffVillagerModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart body;
	private final ModelPart rightArm;
	private final ModelPart leftArm;
	private final ModelPart rightLeg;
	private final ModelPart leftLeg;

	public BuffVillagerModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.body = root.getChild("body");
		this.rightArm = root.getChild("right_arm");
		this.leftArm = root.getChild("left_arm");
		this.rightLeg = root.getChild("right_leg");
		this.leftLeg = root.getChild("left_leg");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Tiny smiling bald head perched atop gigantic traps!
		root.addOrReplaceChild(
				"head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-3.0f, -6.0f, -3.0f, 6, 6, 6),
				PartPose.offset(0.0f, -9.0f, -1.0f)
		);

		// Colossal chest, sculpted traps, ripped 6-pack abs & black posing trunks #6
		PartDefinition body = root.addOrReplaceChild(
				"body",
				CubeListBuilder.create()
						.texOffs(0, 14).addBox(-9.0f, -16.0f, -6.0f, 18, 8, 12)   // Giant pecs/lats
						.texOffs(0, 36).addBox(-6.0f, -8.0f, -4.0f, 12, 8, 8)     // Ripped 6-pack abs
						.texOffs(42, 36).addBox(-5.0f, 0.0f, -4.0f, 10, 4, 8),    // Black trunks + badge #6
				PartPose.offset(0.0f, 6.0f, 0.0f)
		);
		body.addOrReplaceChild(
				"left_trap",
				CubeListBuilder.create().texOffs(62, 14).addBox(-3.5f, -3.0f, -4.0f, 7, 4, 8),
				PartPose.offsetAndRotation(5.5f, -15.5f, 0.0f, 0.0f, 0.0f, 0.35f)
		);
		body.addOrReplaceChild(
				"right_trap",
				CubeListBuilder.create().texOffs(62, 14).addBox(-3.5f, -3.0f, -4.0f, 7, 4, 8),
				PartPose.offsetAndRotation(-5.5f, -15.5f, 0.0f, 0.0f, 0.0f, -0.35f)
		);

		// Right arm: melon delt + massive bicep + forearm + giant 3D Netherite MACE!
		PartDefinition rightArm = root.addOrReplaceChild(
				"right_arm",
				CubeListBuilder.create()
						.texOffs(0, 54).addBox(-8.0f, -3.0f, -4.5f, 9, 8, 9)      // Melon delt
						.texOffs(38, 54).addBox(-7.5f, 4.0f, -4.0f, 7, 9, 8)      // Huge bicep
						.texOffs(70, 54).addBox(-6.5f, 12.0f, -3.0f, 6, 8, 6),    // Forearm/fist
				PartPose.offset(-9.5f, -6.5f, 0.0f)
		);
		rightArm.addOrReplaceChild(
				"mace",
				CubeListBuilder.create()
						.texOffs(96, 14).addBox(-1.0f, -14.0f, -1.0f, 2, 16, 2)   // Long shaft
						.texOffs(96, 36).addBox(-3.0f, -19.0f, -3.0f, 6, 6, 6),   // Studded heavy mace head
				PartPose.offsetAndRotation(-3.5f, 18.0f, -2.0f, 1.45f, 0.0f, 0.0f)
		);

		// Left arm: matching melon delt + bicep + forearm
		root.addOrReplaceChild(
				"left_arm",
				CubeListBuilder.create()
						.texOffs(0, 54).addBox(-1.0f, -3.0f, -4.5f, 9, 8, 9)
						.texOffs(38, 54).addBox(0.5f, 4.0f, -4.0f, 7, 9, 8)
						.texOffs(70, 54).addBox(0.5f, 12.0f, -3.0f, 6, 8, 6),
				PartPose.offset(9.5f, -6.5f, 0.0f)
		);

		// Gigantic bulging quads & calves
		root.addOrReplaceChild(
				"right_leg",
				CubeListBuilder.create()
						.texOffs(0, 73).addBox(-5.5f, -1.0f, -5.0f, 9, 11, 10)
						.texOffs(40, 73).addBox(-4.5f, 9.0f, -3.5f, 7, 9, 7),
				PartPose.offset(-4.8f, 6.0f, 0.0f)
		);
		root.addOrReplaceChild(
				"left_leg",
				CubeListBuilder.create()
						.texOffs(0, 73).addBox(-3.5f, -1.0f, -5.0f, 9, 11, 10)
						.texOffs(40, 73).addBox(-2.5f, 9.0f, -3.5f, 7, 9, 7),
				PartPose.offset(4.8f, 6.0f, 0.0f)
		);

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		float wp = state.walkAnimationPos;
		float ws = state.walkAnimationSpeed;

		this.head.yRot = state.yRot * ((float) Math.PI / 180.0f);
		this.head.xRot = state.xRot * ((float) Math.PI / 180.0f);

		// Heavy strutting bodybuilder gait + flexing arms!
		float swing = Mth.cos(wp * 0.62f) * 0.72f * ws;
		this.rightLeg.xRot = swing;
		this.leftLeg.xRot = -swing;

		this.rightArm.zRot = 0.24f + Mth.sin(state.ageInTicks * 0.08f) * 0.05f;
		this.leftArm.zRot = -0.24f - Mth.sin(state.ageInTicks * 0.08f) * 0.05f;
		this.rightArm.xRot = -swing * 0.85f - 0.18f;
		this.leftArm.xRot = swing * 0.85f;
		this.body.zRot = Mth.sin(wp * 0.62f) * 0.08f * ws;
	}
}
