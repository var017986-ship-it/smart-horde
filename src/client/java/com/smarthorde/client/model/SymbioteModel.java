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
 * Dual-mode Alien Symbiote Model (128x128 UV):
 * - Free form: undulating slime core with 6 whipping tendrils!
 * - Possessed Host form: hulking 2.4-block Venom/Carnage brute with 4 massive arching back tendrils!
 */
public class SymbioteModel extends EntityModel<SymbioteModel.State> {
	public static class State extends LivingEntityRenderState {
		public int variant;
		public boolean hosted;
		public float age;
	}

	private final ModelPart freeCore;
	private final ModelPart[] freeTent = new ModelPart[6];
	private final ModelPart hostRoot;
	private final ModelPart hostHead;
	private final ModelPart hostArmL;
	private final ModelPart hostArmR;
	private final ModelPart hostLegL;
	private final ModelPart hostLegR;
	private final ModelPart[] backTent = new ModelPart[4];

	public SymbioteModel(ModelPart root) {
		super(root);
		this.freeCore = root.getChild("free_core");
		for (int i = 0; i < 6; i++) this.freeTent[i] = this.freeCore.getChild("ft_" + i);
		this.hostRoot = root.getChild("host_root");
		this.hostHead = this.hostRoot.getChild("h_head");
		this.hostArmL = this.hostRoot.getChild("h_arm_l");
		this.hostArmR = this.hostRoot.getChild("h_arm_r");
		this.hostLegL = this.hostRoot.getChild("h_leg_l");
		this.hostLegR = this.hostRoot.getChild("h_leg_r");
		for (int i = 0; i < 4; i++) this.backTent[i] = this.hostRoot.getChild("bt_" + i);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Free slithering alien parasite
		PartDefinition fc = root.addOrReplaceChild("free_core",
				CubeListBuilder.create().texOffs(0, 0).addBox(-4.5f, -4.0f, -4.5f, 9, 7, 9),
				PartPose.offset(0.0f, 19.0f, 0.0f)
		);
		for (int i = 0; i < 6; i++) {
			float a = (float) (i * Math.PI * 2.0 / 6.0);
			PartDefinition t = fc.addOrReplaceChild("ft_" + i,
					CubeListBuilder.create().texOffs(40, 0).addBox(-1.2f, -1.2f, 0.0f, 2.4f, 2.4f, 9.0f),
					PartPose.offsetAndRotation(Mth.cos(a) * 3.5f, 0.5f, Mth.sin(a) * 3.5f, 0.15f, -a + (float) Math.PI * 0.5f, 0.0f)
			);
			t.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(40, 14).addBox(-0.8f, -0.8f, 0.0f, 1.6f, 1.6f, 7.0f),
					PartPose.offset(0.0f, 0.0f, 8.5f)
			);
		}

		// Hulking 2.4-block Possessed Host brute!
		PartDefinition hr = root.addOrReplaceChild("host_root", CubeListBuilder.create(), PartPose.ZERO);
		hr.addOrReplaceChild("h_head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-4.5f, -9.0f, -4.5f, 9, 9, 9),
				PartPose.offset(0.0f, -6.0f, 0.0f)
		);
		hr.addOrReplaceChild("h_body",
				CubeListBuilder.create()
						.texOffs(32, 20).addBox(-6.5f, -6.0f, -4.0f, 13, 15, 8)
						// Huge jagged symbiote shoulder mass
						.texOffs(0, 20).addBox(-9.5f, -8.0f, -4.2f, 4, 6, 8)
						.texOffs(0, 20).addBox(5.5f, -8.0f, -4.2f, 4, 6, 8),
				PartPose.ZERO
		);
		hr.addOrReplaceChild("h_arm_l",
				CubeListBuilder.create().texOffs(0, 20).addBox(0.0f, -2.0f, -2.5f, 5, 16, 5),
				PartPose.offset(7.0f, -4.0f, 0.0f)
		);
		hr.addOrReplaceChild("h_arm_r",
				CubeListBuilder.create().texOffs(0, 20).addBox(-5.0f, -2.0f, -2.5f, 5, 16, 5),
				PartPose.offset(-7.0f, -4.0f, 0.0f)
		);
		hr.addOrReplaceChild("h_leg_l",
				CubeListBuilder.create().texOffs(0, 20).addBox(-2.4f, 0.0f, -2.4f, 4.8f, 15, 4.8f),
				PartPose.offset(3.2f, 9.0f, 0.0f)
		);
		hr.addOrReplaceChild("h_leg_r",
				CubeListBuilder.create().texOffs(0, 20).addBox(-2.4f, 0.0f, -2.4f, 4.8f, 15, 4.8f),
				PartPose.offset(-3.2f, 9.0f, 0.0f)
		);
		float[][] bPos = {{4.5f, -4.5f}, {-4.5f, -4.5f}, {3.5f, 2.0f}, {-3.5f, 2.0f}};
		for (int i = 0; i < 4; i++) {
			PartDefinition bt = hr.addOrReplaceChild("bt_" + i,
					CubeListBuilder.create().texOffs(40, 0).addBox(-1.4f, -14.0f, -1.4f, 2.8f, 14.0f, 2.8f),
					PartPose.offset(bPos[i][0], bPos[i][1], 4.2f)
			);
			bt.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(40, 14).addBox(-1.0f, -12.0f, -1.0f, 2.0f, 12.0f, 2.0f),
					PartPose.offset(0.0f, -13.5f, 0.0f)
			);
		}
		return LayerDefinition.create(mesh, 256, 256);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.freeCore.visible = !state.hosted;
		this.hostRoot.visible = state.hosted;
		float a = state.age;

		if (!state.hosted) {
			this.freeCore.y = 19.0f + Mth.sin(a * 0.25f) * 1.2f;
			for (int i = 0; i < 6; i++) {
				this.freeTent[i].xRot = 0.2f + Mth.sin(a * 0.35f + i * 1.1f) * 0.38f;
				this.freeTent[i].getChild("tip").xRot = Mth.cos(a * 0.42f + i * 1.3f) * 0.45f;
			}
			return;
		}
		this.hostHead.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.hostHead.xRot = state.xRot * Mth.DEG_TO_RAD;
		float s = state.walkAnimationPos, amp = state.walkAnimationSpeed;
		this.hostLegL.xRot = Mth.cos(s * 0.6662f) * 1.05f * amp;
		this.hostLegR.xRot = -Mth.cos(s * 0.6662f) * 1.05f * amp;
		this.hostArmL.xRot = -0.65f + Mth.cos(s * 0.6662f) * 0.85f * amp;
		this.hostArmR.xRot = -0.65f - Mth.cos(s * 0.6662f) * 0.85f * amp;
		for (int i = 0; i < 4; i++) {
			float side = (i % 2 == 0) ? 1.0f : -1.0f;
			this.backTent[i].zRot = side * (0.48f + Mth.sin(a * 0.22f + i) * 0.22f);
			this.backTent[i].xRot = -0.25f + Mth.cos(a * 0.26f + i * 1.4f) * 0.28f;
			this.backTent[i].getChild("tip").xRot = -0.42f + Mth.sin(a * 0.34f + i) * 0.35f;
		}
	}
}