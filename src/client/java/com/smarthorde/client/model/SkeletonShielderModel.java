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

/** Phalanx Skeleton Legionary holding a massive iron-rimmed brass tower shield & short sword! */
public class SkeletonShielderModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart legL;
	private final ModelPart legR;
	private final ModelPart armR;

	public SkeletonShielderModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.legL = root.getChild("leg_l");
		this.legR = root.getChild("leg_r");
		this.armR = root.getChild("arm_r");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8, 8, 8)
						// Iron legionary helmet crest
						.texOffs(52, 36).addBox(-4.5f, -8.5f, -4.5f, 9, 3, 9),
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);
		root.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(52, 36).addBox(-4.0f, 0.0f, -2.0f, 8, 12, 4),
				PartPose.ZERO
		);
		// Left arm holding HUGE protective tower shield right across the front!
		PartDefinition armL = root.addOrReplaceChild("arm_l",
				CubeListBuilder.create().texOffs(0, 0).addBox(-0.5f, -1.0f, -1.5f, 2, 12, 2),
				PartPose.offsetAndRotation(5.0f, 2.0f, 0.0f, -0.85f, -0.45f, 0.0f)
		);
		armL.addOrReplaceChild("shield",
				CubeListBuilder.create().texOffs(0, 36).addBox(-6.5f, -4.0f, -7.0f, 11, 18, 2),
				PartPose.ZERO
		);
		PartDefinition armR = root.addOrReplaceChild("arm_r",
				CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -1.0f, -1.5f, 2, 12, 2),
				PartPose.offset(-5.0f, 2.0f, 0.0f)
		);
		armR.addOrReplaceChild("sword",
				CubeListBuilder.create().texOffs(52, 36).addBox(-1.0f, 9.5f, -10.0f, 1.5f, 2.5f, 10),
				PartPose.ZERO
		);
		root.addOrReplaceChild("leg_l",
				CubeListBuilder.create().texOffs(0, 0).addBox(-1.2f, 0.0f, -1.2f, 2, 12, 2),
				PartPose.offset(2.0f, 12.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_r",
				CubeListBuilder.create().texOffs(0, 0).addBox(-1.2f, 0.0f, -1.2f, 2, 12, 2),
				PartPose.offset(-2.0f, 12.0f, 0.0f)
		);
		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
		float s = state.walkAnimationPos, a = state.walkAnimationSpeed;
		this.legL.xRot = Mth.cos(s * 0.6662f) * 1.0f * a;
		this.legR.xRot = -Mth.cos(s * 0.6662f) * 1.0f * a;
		this.armR.xRot = -0.45f + Mth.cos(s * 0.6662f) * 0.55f * a;
	}
}