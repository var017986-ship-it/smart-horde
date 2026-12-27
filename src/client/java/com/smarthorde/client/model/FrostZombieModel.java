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

/** Heavy Frost-Encrusted Zombie with jagged shoulder & dorsal ice crystal spikes! */
public class FrostZombieModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart armL;
	private final ModelPart armR;
	private final ModelPart legL;
	private final ModelPart legR;

	public FrostZombieModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.armL = root.getChild("arm_l");
		this.armR = root.getChild("arm_r");
		this.legL = root.getChild("leg_l");
		this.legR = root.getChild("leg_r");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition head = root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8, 8, 8)
						// Crown ice crystal shards
						.texOffs(64, 0).addBox(-3.5f, -11.5f, -1.5f, 2, 4, 2)
						.texOffs(64, 0).addBox(1.5f, -10.5f, 0.5f, 2, 3, 2),
				PartPose.offset(0.0f, -2.0f, 0.0f)
		);

		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(36, 0).addBox(-5.0f, -2.0f, -3.0f, 10, 14, 6)
						// Huge jagged ice plates protruding off back & shoulders!
						.texOffs(64, 0).addBox(-7.0f, -4.0f, -2.5f, 3, 5, 5)
						.texOffs(64, 0).addBox(4.0f, -5.0f, -2.0f, 3, 6, 5)
						.texOffs(64, 0).addBox(-2.0f, -4.0f, 3.0f, 2, 7, 3)
						.texOffs(64, 0).addBox(1.0f, -1.0f, 3.0f, 2, 5, 3),
				PartPose.ZERO
		);

		root.addOrReplaceChild("arm_l",
				CubeListBuilder.create()
						.texOffs(36, 0).addBox(0.0f, -2.0f, -2.0f, 4, 13, 4)
						.texOffs(64, 0).addBox(2.5f, 3.0f, -1.5f, 2, 5, 3),
				PartPose.offset(5.0f, 0.0f, 0.0f)
		);
		root.addOrReplaceChild("arm_r",
				CubeListBuilder.create()
						.texOffs(36, 0).addBox(-4.0f, -2.0f, -2.0f, 4, 13, 4)
						.texOffs(64, 0).addBox(-4.5f, 4.0f, -1.5f, 2, 5, 3),
				PartPose.offset(-5.0f, 0.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_l",
				CubeListBuilder.create().texOffs(36, 0).addBox(-2.0f, 0.0f, -2.0f, 4, 12, 4),
				PartPose.offset(2.4f, 12.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_r",
				CubeListBuilder.create().texOffs(36, 0).addBox(-2.0f, 0.0f, -2.0f, 4, 12, 4),
				PartPose.offset(-2.4f, 12.0f, 0.0f)
		);
		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
		float swing = state.walkAnimationPos;
		float amp = state.walkAnimationSpeed;
		this.legL.xRot = Mth.cos(swing * 0.6662f) * 1.1f * amp;
		this.legR.xRot = -Mth.cos(swing * 0.6662f) * 1.1f * amp;
		this.armL.xRot = -1.35f + Mth.cos(swing * 0.6662f) * 0.25f * amp;
		this.armR.xRot = -1.35f - Mth.cos(swing * 0.6662f) * 0.25f * amp;
	}
}