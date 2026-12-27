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
 * Dual-mode Alien Symbiote Model (v1.8.0, 256x256 organic UV atlas):
 * - Free form: undulating fleshy parasite core with 6 tapered 3-segment curling tendrils!
 * - Possessed Host form: hulking Venom/Carnage brute with fanged jaw, swept cranial horns,
 *   spiked pauldrons, curved wrist scythes, chest crest (dedicated (0,96) UV slot!),
 *   and 4 thick 4-segment S-curved back tendrils!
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
	private final ModelPart hostJaw;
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
		this.hostJaw = this.hostHead.getChild("jaw");
		this.hostArmL = this.hostRoot.getChild("h_arm_l");
		this.hostArmR = this.hostRoot.getChild("h_arm_r");
		this.hostLegL = this.hostRoot.getChild("h_leg_l");
		this.hostLegR = this.hostRoot.getChild("h_leg_r");
		for (int i = 0; i < 4; i++) this.backTent[i] = this.hostRoot.getChild("bt_" + i);
	}

	private static void addBruteCrest(PartDefinition parent, String name,
									  float ox, float oy, float oz, float rx, float ry, float rz,
									  float s1, float l1, float s2, float l2, float s3, float l3) {
		PartDefinition b = parent.addOrReplaceChild(name,
				CubeListBuilder.create().texOffs(128, 0).addBox(-s1 * 0.5f, -l1, -s1 * 0.5f, s1, l1, s1),
				PartPose.offsetAndRotation(ox, oy, oz, rx, ry, rz));
		PartDefinition m = b.addOrReplaceChild("m",
				CubeListBuilder.create().texOffs(128, 0).addBox(-s2 * 0.5f, -l2, -s2 * 0.5f, s2, l2, s2),
				PartPose.offsetAndRotation(0.0f, -l1 + 0.65f, 0.0f, -0.32f, 0.0f, 0.0f));
		m.addOrReplaceChild("t",
				CubeListBuilder.create().texOffs(128, 0).addBox(-s3 * 0.5f, -l3, -s3 * 0.5f, s3, l3, s3),
				PartPose.offsetAndRotation(0.0f, -l2 + 0.55f, 0.0f, -0.26f, 0.0f, 0.0f));
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Free slithering alien parasite with organic brood-sac core + 6 tapered curling tendrils
		PartDefinition fc = root.addOrReplaceChild("free_core",
				CubeListBuilder.create()
						.texOffs(192, 64).addBox(-4.5f, -3.8f, -4.5f, 9, 7, 9)
						.texOffs(84, 24).addBox(-3.0f, -5.2f, -3.0f, 6, 2, 6),
				PartPose.offset(0.0f, 19.0f, 0.0f)
		);
		for (int i = 0; i < 6; i++) {
			float a = (float) (i * Math.PI * 2.0 / 6.0);
			PartDefinition t = fc.addOrReplaceChild("ft_" + i,
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.1f, -1.1f, 0.0f, 2.2f, 2.2f, 7.5f),
					PartPose.offsetAndRotation(Mth.cos(a) * 3.4f, 0.6f, Mth.sin(a) * 3.4f, 0.14f, -a + (float) Math.PI * 0.5f, 0.0f)
			);
			PartDefinition t2 = t.addOrReplaceChild("mid",
					CubeListBuilder.create().texOffs(18, 52).addBox(-0.8f, -0.8f, 0.0f, 1.6f, 1.6f, 6.2f),
					PartPose.offsetAndRotation(0.0f, 0.0f, 7.0f, 0.22f, 0.0f, 0.0f)
			);
			t2.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(32, 52).addBox(-0.55f, -0.55f, 0.0f, 1.1f, 1.1f, 5.2f),
					PartPose.offsetAndRotation(0.0f, 0.0f, 5.8f, -0.26f, 0.0f, 0.0f)
			);
		}

		// Hulking 2.4-block Possessed Host brute!
		PartDefinition hr = root.addOrReplaceChild("host_root", CubeListBuilder.create(), PartPose.ZERO);
		PartDefinition hh = hr.addOrReplaceChild("h_head",
				CubeListBuilder.create().texOffs(0, 0).addBox(-4.5f, -9.0f, -4.5f, 9, 9, 9),
				PartPose.offset(0.0f, -6.0f, 0.0f)
		);
		hh.addOrReplaceChild("jaw",
				CubeListBuilder.create().texOffs(128, 64).addBox(-4.0f, 0.0f, -5.6f, 8, 4, 5),
				PartPose.offsetAndRotation(0.0f, -2.5f, 0.4f, 0.28f, 0.0f, 0.0f));
		addBruteCrest(hh, "hr_r", -3.4f, -7.8f, 0.8f, -0.68f, -0.24f, -0.45f, 2.2f, 4.4f, 1.5f, 4.0f, 0.9f, 3.4f);
		addBruteCrest(hh, "hr_l",  3.4f, -7.8f, 0.8f, -0.68f,  0.24f,  0.45f, 2.2f, 4.4f, 1.5f, 4.0f, 0.9f, 3.4f);

		// Dedicated clean chest crest UV slot at (0, 96) for 13x15x8!
		PartDefinition hb = hr.addOrReplaceChild("h_body",
				CubeListBuilder.create()
						.texOffs(0, 96).addBox(-6.5f, -6.0f, -4.0f, 13, 15, 8)
						.texOffs(84, 24).addBox(-5.5f, -7.5f, 1.5f, 11, 4, 3),
				PartPose.ZERO
		);
		for (int s = -1; s <= 1; s += 2) {
			PartDefinition pld = hb.addOrReplaceChild(s < 0 ? "pld_r" : "pld_l",
					CubeListBuilder.create().texOffs(84, 24).addBox(-2.8f, -2.6f, -4.4f, 5.6f, 6.2f, 8.8f),
					PartPose.offsetAndRotation(s * 7.8f, -5.6f, 0.0f, 0.0f, 0.0f, s * 0.28f));
			addBruteCrest(pld, "sp", s * 1.4f, -2.0f, 0.5f, -0.48f, s * 0.2f, s * 0.58f, 2.2f, 4.0f, 1.4f, 3.5f, 0.8f, 2.8f);
		}

		PartDefinition al = hr.addOrReplaceChild("h_arm_l",
				CubeListBuilder.create()
						.texOffs(36, 24).addBox(0.0f, -2.0f, -2.5f, 5, 16, 5)
						.texOffs(84, 24).addBox(3.5f, 6.0f, -2.8f, 2, 6, 5),
				PartPose.offset(7.0f, -4.0f, 0.0f)
		);
		al.addOrReplaceChild("claw_l",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.6f, 0.0f, -1.5f, 1.2f, 7.5f, 3.0f),
				PartPose.offsetAndRotation(4.5f, 12.2f, -0.5f, 0.35f, 0.0f, -0.18f));

		PartDefinition ar = hr.addOrReplaceChild("h_arm_r",
				CubeListBuilder.create()
						.texOffs(36, 24).addBox(-5.0f, -2.0f, -2.5f, 5, 16, 5)
						.texOffs(84, 24).addBox(-5.5f, 6.0f, -2.8f, 2, 6, 5),
				PartPose.offset(-7.0f, -4.0f, 0.0f)
		);
		ar.addOrReplaceChild("claw_r",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.6f, 0.0f, -1.5f, 1.2f, 7.5f, 3.0f),
				PartPose.offsetAndRotation(-4.5f, 12.2f, -0.5f, 0.35f, 0.0f, 0.18f));

		hr.addOrReplaceChild("h_leg_l",
				CubeListBuilder.create()
						.texOffs(60, 24).addBox(-2.4f, 0.0f, -2.4f, 4.8f, 15, 4.8f)
						.texOffs(84, 24).addBox(-2.6f, 7.5f, -2.9f, 5.2f, 3.5f, 2),
				PartPose.offset(3.2f, 9.0f, 0.0f)
		);
		hr.addOrReplaceChild("h_leg_r",
				CubeListBuilder.create()
						.texOffs(60, 24).addBox(-2.4f, 0.0f, -2.4f, 4.8f, 15, 4.8f)
						.texOffs(84, 24).addBox(-2.6f, 7.5f, -2.9f, 5.2f, 3.5f, 2),
				PartPose.offset(-3.2f, 9.0f, 0.0f)
		);

		// 4 thick 4-segment S-curved Venom back tendrils!
		float[][] bPos = {{4.5f, -4.5f}, {-4.5f, -4.5f}, {3.5f, 2.0f}, {-3.5f, 2.0f}};
		for (int i = 0; i < 4; i++) {
			float side = (i % 2 == 0) ? 1.0f : -1.0f;
			PartDefinition bt = hr.addOrReplaceChild("bt_" + i,
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.6f, -9.5f, -1.6f, 3.2f, 9.5f, 3.2f),
					PartPose.offsetAndRotation(bPos[i][0], bPos[i][1], 4.0f, -0.28f, side * 0.14f, side * (i < 2 ? 0.48f : 0.78f))
			);
			PartDefinition m = bt.addOrReplaceChild("mid",
					CubeListBuilder.create().texOffs(18, 52).addBox(-1.2f, -9.0f, -1.2f, 2.4f, 9.0f, 2.4f),
					PartPose.offsetAndRotation(0.0f, -8.8f, 0.0f, 0.28f, 0.0f, -side * 0.24f)
			);
			PartDefinition t2 = m.addOrReplaceChild("tip2",
					CubeListBuilder.create().texOffs(32, 52).addBox(-0.9f, -8.0f, -0.9f, 1.8f, 8.0f, 1.8f),
					PartPose.offsetAndRotation(0.0f, -8.2f, 0.0f, 0.44f, 0.0f, -side * 0.26f)
			);
			t2.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.6f, -6.5f, -0.6f, 1.2f, 6.5f, 1.2f),
					PartPose.offsetAndRotation(0.0f, -7.2f, 0.0f, 0.42f, 0.0f, -side * 0.14f)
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
			this.freeCore.y = 19.0f + Mth.sin(a * 0.25f) * 1.1f;
			for (int i = 0; i < 6; i++) {
				this.freeTent[i].xRot = 0.14f + Mth.sin(a * 0.30f + i * 1.05f) * 0.32f;
				ModelPart mid = this.freeTent[i].getChild("mid");
				mid.xRot = 0.22f + Mth.cos(a * 0.36f + i * 1.2f) * 0.36f;
				mid.getChild("tip").xRot = -0.26f + Mth.sin(a * 0.42f + i * 1.4f) * 0.42f;
			}
			return;
		}
		this.hostHead.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.hostHead.xRot = state.xRot * Mth.DEG_TO_RAD;
		this.hostJaw.xRot = 0.20f + Math.max(0.0f, Mth.sin(a * 0.24f)) * 0.28f;
		float s = state.walkAnimationPos, amp = state.walkAnimationSpeed;
		this.hostLegL.xRot = Mth.cos(s * 0.6662f) * 1.05f * amp;
		this.hostLegR.xRot = -Mth.cos(s * 0.6662f) * 1.05f * amp;
		this.hostArmL.xRot = -0.65f + Mth.cos(s * 0.6662f) * 0.85f * amp;
		this.hostArmR.xRot = -0.65f - Mth.cos(s * 0.6662f) * 0.85f * amp;
		for (int i = 0; i < 4; i++) {
			float side = (i % 2 == 0) ? 1.0f : -1.0f;
			this.backTent[i].zRot = side * ((i < 2 ? 0.48f : 0.78f) + Mth.sin(a * 0.19f + i * 1.2f) * 0.18f);
			this.backTent[i].xRot = -0.28f + Mth.cos(a * 0.22f + i * 1.3f) * 0.20f;
			ModelPart mid = this.backTent[i].getChild("mid");
			mid.xRot = 0.28f + Mth.sin(a * 0.26f + i) * 0.22f;
			ModelPart t2 = mid.getChild("tip2");
			t2.xRot = 0.44f + Mth.cos(a * 0.30f + i) * 0.24f;
			t2.getChild("tip").xRot = 0.42f + Mth.sin(a * 0.34f + i) * 0.28f;
		}
	}
}
