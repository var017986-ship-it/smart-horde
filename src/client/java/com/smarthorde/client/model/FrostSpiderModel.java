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

/** Ice-Crystal Ambush Spider: faceted glowing crystal abdomen + 8 articulated 2-segment spiky ice legs! */
public class FrostSpiderModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart head;
	private final ModelPart[] legsL = new ModelPart[4];
	private final ModelPart[] legsR = new ModelPart[4];

	public FrostSpiderModel(ModelPart root) {
		super(root);
		this.head = root.getChild("head");
		for (int i = 0; i < 4; i++) {
			this.legsL[i] = root.getChild("leg_l_" + i);
			this.legsR[i] = root.getChild("leg_r_" + i);
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		root.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -3.5f, -7.0f, 8, 6, 8)
						// Twin crystal fangs
						.texOffs(0, 20).addBox(-2.5f, 1.5f, -9.0f, 1, 3, 2)
						.texOffs(0, 20).addBox(1.5f, 1.5f, -9.0f, 1, 3, 2),
				PartPose.offset(0.0f, 15.0f, -2.0f)
		);
		root.addOrReplaceChild("thorax",
				CubeListBuilder.create().texOffs(36, 0).addBox(-3.5f, -2.5f, -3.0f, 7, 5, 6),
				PartPose.offset(0.0f, 15.5f, 2.0f)
		);
		// Faceted glowing ice-crystal abdomen with dorsal spikes!
		root.addOrReplaceChild("abdomen",
				CubeListBuilder.create()
						.texOffs(0, 20).addBox(-5.5f, -5.0f, 0.0f, 11, 9, 13)
						.texOffs(0, 20).addBox(-3.5f, -8.0f, 3.0f, 2, 4, 3)
						.texOffs(0, 20).addBox(1.5f, -9.0f, 5.0f, 2, 5, 3)
						.texOffs(0, 20).addBox(-1.0f, -7.0f, 8.5f, 2, 4, 3),
				PartPose.offset(0.0f, 14.5f, 4.0f)
		);

		float[] zs = {-2.5f, 0.0f, 2.5f, 5.0f};
		for (int i = 0; i < 4; i++) {
			PartDefinition ll = root.addOrReplaceChild("leg_l_" + i,
					CubeListBuilder.create().texOffs(54, 24).addBox(0.0f, -1.0f, -1.0f, 11, 2, 2),
					PartPose.offset(3.5f, 16.0f, zs[i])
			);
			ll.addOrReplaceChild("shin",
					CubeListBuilder.create().texOffs(54, 32).addBox(-1.0f, 0.0f, -1.0f, 2, 12, 2),
					PartPose.offset(10.5f, 0.0f, 0.0f)
			);
			PartDefinition lr = root.addOrReplaceChild("leg_r_" + i,
					CubeListBuilder.create().texOffs(54, 24).addBox(-11.0f, -1.0f, -1.0f, 11, 2, 2),
					PartPose.offset(-3.5f, 16.0f, zs[i])
			);
			lr.addOrReplaceChild("shin",
					CubeListBuilder.create().texOffs(54, 32).addBox(-1.0f, 0.0f, -1.0f, 2, 12, 2),
					PartPose.offset(-10.5f, 0.0f, 0.0f)
			);
		}
		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
		float[] spread = {0.72f, 0.28f, -0.22f, -0.68f};
		for (int i = 0; i < 4; i++) {
			float phase = state.walkAnimationPos * 1.15f + i * 1.4f;
			float sL = Mth.sin(phase) * state.walkAnimationSpeed;
			float lL = Math.max(0.0f, Mth.cos(phase)) * state.walkAnimationSpeed;
			this.legsL[i].yRot = spread[i] + sL * 0.35f;
			this.legsL[i].zRot = -0.58f - lL * 0.35f;
			this.legsL[i].getChild("shin").zRot = 0.58f + lL * 0.12f;

			float sR = Mth.sin(phase + (float) Math.PI) * state.walkAnimationSpeed;
			float lR = Math.max(0.0f, Mth.cos(phase + (float) Math.PI)) * state.walkAnimationSpeed;
			this.legsR[i].yRot = -spread[i] - sR * 0.35f;
			this.legsR[i].zRot = 0.58f + lR * 0.35f;
			this.legsR[i].getChild("shin").zRot = -0.58f - lR * 0.12f;
		}
	}
}