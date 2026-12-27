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

/** Soot-blackened Siege Sapper carrying a glowing red explosive breach keg on his back! */
public class SiegeSapperModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart legL;
	private final ModelPart legR;
	private final ModelPart armL;
	private final ModelPart armR;

	public SiegeSapperModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.legL = root.getChild("leg_l");
		this.legR = root.getChild("leg_r");
		this.armL = root.getChild("arm_l");
		this.armR = root.getChild("arm_r");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8, 8, 8),
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);
		PartDefinition body = root.addOrReplaceChild("body",
				CubeListBuilder.create().texOffs(32, 0).addBox(-4.0f, 0.0f, -2.0f, 8, 12, 4),
				PartPose.ZERO
		);
		// Huge glowing explosive red keg strapped on the sapper's back!
		body.addOrReplaceChild("keg",
				CubeListBuilder.create()
						.texOffs(0, 40).addBox(-4.5f, -1.0f, 2.0f, 9, 12, 8)
						.texOffs(0, 40).addBox(-1.0f, -4.0f, 5.0f, 2, 3, 2),
				PartPose.ZERO
		);
		root.addOrReplaceChild("arm_l",
				CubeListBuilder.create().texOffs(32, 0).addBox(0.0f, -1.0f, -2.0f, 4, 12, 4),
				PartPose.offset(4.0f, 1.0f, 0.0f)
		);
		root.addOrReplaceChild("arm_r",
				CubeListBuilder.create().texOffs(32, 0).addBox(-4.0f, -1.0f, -2.0f, 4, 12, 4),
				PartPose.offset(-4.0f, 1.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_l",
				CubeListBuilder.create().texOffs(32, 0).addBox(-2.0f, 0.0f, -2.0f, 4, 12, 4),
				PartPose.offset(2.0f, 12.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_r",
				CubeListBuilder.create().texOffs(32, 0).addBox(-2.0f, 0.0f, -2.0f, 4, 12, 4),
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
		this.legL.xRot = Mth.cos(s * 0.6662f) * 1.1f * a;
		this.legR.xRot = -Mth.cos(s * 0.6662f) * 1.1f * a;
		this.armL.xRot = -1.2f + Mth.cos(s * 0.6662f) * 0.35f * a;
		this.armR.xRot = -1.2f - Mth.cos(s * 0.6662f) * 0.35f * a;
	}
}