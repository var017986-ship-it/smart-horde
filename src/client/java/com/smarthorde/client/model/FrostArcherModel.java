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

/** Hooded Fur-Cloaked Frost Skeleton Crossbowman with sculpted crystalline ice crossbow! */
public class FrostArcherModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart legL;
	private final ModelPart legR;
	private final ModelPart cape;

	public FrostArcherModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.legL = root.getChild("leg_l");
		this.legR = root.getChild("leg_r");
		this.cape = root.getChild("cape");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8, 8, 8)
						// Fur hood wrapping skull
						.texOffs(0, 24).addBox(-4.6f, -8.6f, -4.2f, 9, 4, 9),
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);
		root.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(0, 24).addBox(-4.0f, 0.0f, -2.0f, 8, 12, 4),
				PartPose.ZERO
		);
		root.addOrReplaceChild("cape",
				CubeListBuilder.create().texOffs(0, 24).addBox(-5.0f, 0.0f, 2.0f, 10, 16, 2),
				PartPose.offset(0.0f, 0.0f, 0.2f)
		);
		PartDefinition armR = root.addOrReplaceChild("arm_r",
				CubeListBuilder.create().texOffs(0, 24).addBox(-2.0f, -1.0f, -1.5f, 3, 12, 3),
				PartPose.offsetAndRotation(-5.0f, 2.0f, 0.0f, -1.35f, -0.15f, 0.0f)
		);
		// Sculpted ice crystal crossbow aimed forward!
		armR.addOrReplaceChild("crossbow",
				CubeListBuilder.create()
						.texOffs(72, 0).addBox(-1.0f, 8.0f, -10.0f, 2, 2, 12)
						.texOffs(72, 0).addBox(-6.0f, 8.2f, -9.0f, 12, 2, 2),
				PartPose.ZERO
		);
		root.addOrReplaceChild("arm_l",
				CubeListBuilder.create().texOffs(0, 24).addBox(-1.0f, -1.0f, -1.5f, 3, 12, 3),
				PartPose.offsetAndRotation(5.0f, 2.0f, 0.0f, -1.25f, 0.35f, 0.0f)
		);
		root.addOrReplaceChild("leg_l",
				CubeListBuilder.create().texOffs(0, 24).addBox(-1.2f, 0.0f, -1.2f, 2, 12, 2),
				PartPose.offset(2.0f, 12.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_r",
				CubeListBuilder.create().texOffs(0, 24).addBox(-1.2f, 0.0f, -1.2f, 2, 12, 2),
				PartPose.offset(-2.0f, 12.0f, 0.0f)
		);
		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
		this.legL.xRot = Mth.cos(state.walkAnimationPos * 0.6662f) * 1.1f * state.walkAnimationSpeed;
		this.legR.xRot = -Mth.cos(state.walkAnimationPos * 0.6662f) * 1.1f * state.walkAnimationSpeed;
		this.cape.xRot = 0.14f + state.walkAnimationSpeed * 0.35f;
	}
}