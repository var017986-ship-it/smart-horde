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

/** Towering Undead War Commander: horned steel war-helm, bone plate armor & crimson back war-banner! */
public class WarCommanderModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart armL;
	private final ModelPart armR;
	private final ModelPart legL;
	private final ModelPart legR;
	private final ModelPart banner;

	public WarCommanderModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		this.armL = root.getChild("arm_l");
		this.armR = root.getChild("arm_r");
		this.legL = root.getChild("leg_l");
		this.legR = root.getChild("leg_r");
		this.banner = root.getChild("banner");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8, 8, 8)
						// Horned steel helm + gold horns!
						.texOffs(64, 0).addBox(-4.8f, -9.2f, -4.6f, 9, 4, 9)
						.texOffs(64, 0).addBox(-6.8f, -13.0f, -1.0f, 2, 5, 2)
						.texOffs(64, 0).addBox(4.8f, -13.0f, -1.0f, 2, 5, 2),
				PartPose.offset(0.0f, -6.0f, 0.0f)
		);
		root.addOrReplaceChild("body",
				CubeListBuilder.create()
						.texOffs(0, 20).addBox(-5.5f, -6.0f, -3.5f, 11, 15, 7)
						// Heavy spiked pauldrons
						.texOffs(64, 0).addBox(-8.5f, -7.5f, -3.5f, 3, 5, 7)
						.texOffs(64, 0).addBox(5.5f, -7.5f, -3.5f, 3, 5, 7),
				PartPose.ZERO
		);
		// Tall fluttering crimson war banner rising above head!
		root.addOrReplaceChild("banner",
				CubeListBuilder.create()
						.texOffs(64, 0).addBox(-0.6f, -28.0f, 4.0f, 1.2f, 26, 1.2f)
						.texOffs(0, 56).addBox(-5.5f, -27.0f, 5.2f, 11, 15, 1),
				PartPose.ZERO
		);
		PartDefinition armR = root.addOrReplaceChild("arm_r",
				CubeListBuilder.create().texOffs(0, 20).addBox(-3.5f, -1.5f, -2.0f, 4, 14, 4),
				PartPose.offset(-6.0f, -4.0f, 0.0f)
		);
		// Heavy notched steel war-blade!
		armR.addOrReplaceChild("blade",
				CubeListBuilder.create()
						.texOffs(64, 0).addBox(-2.0f, 11.0f, -1.5f, 2, 2, 7)
						.texOffs(64, 0).addBox(-1.6f, 10.5f, -14.0f, 1.2f, 3, 13),
				PartPose.ZERO
		);
		root.addOrReplaceChild("arm_l",
				CubeListBuilder.create().texOffs(0, 20).addBox(-0.5f, -1.5f, -2.0f, 4, 14, 4),
				PartPose.offset(6.0f, -4.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_l",
				CubeListBuilder.create().texOffs(0, 20).addBox(-2.0f, 0.0f, -2.0f, 4, 15, 4),
				PartPose.offset(2.6f, 9.0f, 0.0f)
		);
		root.addOrReplaceChild("leg_r",
				CubeListBuilder.create().texOffs(0, 20).addBox(-2.0f, 0.0f, -2.0f, 4, 15, 4),
				PartPose.offset(-2.6f, 9.0f, 0.0f)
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
		this.armR.xRot = -0.65f + Mth.cos(s * 0.6662f + (float) Math.PI) * 0.7f * a;
		this.armL.xRot = Mth.cos(s * 0.6662f) * 0.6f * a;
		this.banner.zRot = Mth.sin(state.ageInTicks * 0.14f) * 0.07f;
	}
}