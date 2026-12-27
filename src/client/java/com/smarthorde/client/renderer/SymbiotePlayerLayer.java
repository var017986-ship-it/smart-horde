package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.ClientPowersState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * FULL-BODY 3D Symbiote Exoskeleton Suit (v1.8.0, 256x256 organic UV atlas):
 * - Sculpted Venom head mask + hinged fanged jaw + swept-back curved cranial horns/fins!
 * - Hulking armored torso + spider crest + curved spiked pauldrons!
 * - Sleek armored gauntlets with curved wrist razor-scythes synced to parent HumanoidModel!
 * - Heavy biomechanical boots synced to parent HumanoidModel!
 * - 4 thick tapered 4-segment S-curved Venom back tentacles with organic wave physics!
 */
public class SymbiotePlayerLayer extends RenderLayer<AvatarRenderState, EntityModel<AvatarRenderState>> {
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png"),
			SmartHordeMod.id("textures/entity/symbiote_toxin.png"),
			SmartHordeMod.id("textures/entity/symbiote_scream.png"),
			SmartHordeMod.id("textures/entity/symbiote_riot.png"),
			SmartHordeMod.id("textures/entity/symbiote_phage.png"),
			SmartHordeMod.id("textures/entity/symbiote_scorn.png"),
			SmartHordeMod.id("textures/entity/symbiote_hybrid.png")
	};
	private static final Identifier[] EYES = {
			SmartHordeMod.id("textures/entity/symbiote_black_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_red_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_white_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_green_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_toxin_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_scream_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_riot_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_phage_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_scorn_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_hybrid_eyes.png")
	};
	private static final Identifier[] SWIRL = {
			SmartHordeMod.id("textures/entity/symbiote_swirl_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_purple.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_toxin.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_scream.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_riot.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_phage.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_scorn.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_hybrid.png")
	};

	private final FullSuitModel suit = new FullSuitModel(FullSuitModel.createBodyLayer().bakeRoot());

	public SymbiotePlayerLayer(RenderLayerParent<AvatarRenderState, EntityModel<AvatarRenderState>> parent) {
		super(parent);
	}

	private static void syncPose(ModelPart dst, ModelPart src) {
		dst.x = src.x; dst.y = src.y; dst.z = src.z;
		dst.xRot = src.xRot; dst.yRot = src.yRot; dst.zRot = src.zRot;
	}

	@Override
	public void submit(PoseStack ps, SubmitNodeCollector col, int light, AvatarRenderState st, float yRot, float xRot) {
		int var = ClientPowersState.getSymbiote(st.id);
		if (var < 0 || !ClientPowersState.isSuitActive(st.id)) return;
		var = Math.max(0, Math.min(TEX.length - 1, var));

		if (this.getParentModel() instanceof HumanoidModel<?> hm) {
			syncPose(this.suit.head, hm.head);
			syncPose(this.suit.body, hm.body);
			syncPose(this.suit.rightArm, hm.rightArm);
			syncPose(this.suit.leftArm, hm.leftArm);
			syncPose(this.suit.rightLeg, hm.rightLeg);
			syncPose(this.suit.leftLeg, hm.leftLeg);
		}
		this.suit.setupAnim(st);
		col.order(1).submitModel(this.suit, st, ps, RenderTypes.entityCutout(TEX[var]), light, OverlayTexture.NO_OVERLAY, st.outlineColor);
		float u = (st.ageInTicks * 0.013f) % 1.0f;
		float w = (st.ageInTicks * 0.009f) % 1.0f;
		col.order(2).submitModel(this.suit, st, ps, RenderTypes.energySwirl(SWIRL[var], u, w), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
		col.order(3).submitModel(this.suit, st, ps, RenderTypes.eyes(EYES[var]), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
	}

	public static final class FullSuitModel extends EntityModel<AvatarRenderState> {
		final ModelPart head;
		final ModelPart jaw;
		final ModelPart body;
		final ModelPart rightArm;
		final ModelPart leftArm;
		final ModelPart rightLeg;
		final ModelPart leftLeg;
		private final ModelPart[] t = new ModelPart[4];

		FullSuitModel(ModelPart root) {
			super(root);
			this.head = root.getChild("head");
			this.jaw = this.head.getChild("jaw");
			this.body = root.getChild("body");
			this.rightArm = root.getChild("right_arm");
			this.leftArm = root.getChild("left_arm");
			this.rightLeg = root.getChild("right_leg");
			this.leftLeg = root.getChild("left_leg");
			for (int i = 0; i < 4; i++) this.t[i] = this.body.getChild("t_" + i);
		}

		private static void addSweptCrest(PartDefinition parent, String name,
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

		static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();

			// Sculpted Venom head shell + hinged fanged jaw + swept-back curved cranial fins!
			PartDefinition head = root.addOrReplaceChild("head",
					CubeListBuilder.create()
							.texOffs(0, 0).addBox(-4.5f, -8.5f, -4.5f, 9, 9, 9),
					PartPose.ZERO
			);
			head.addOrReplaceChild("jaw",
					CubeListBuilder.create().texOffs(128, 64).addBox(-4.0f, 0.0f, -5.6f, 8, 4, 5),
					PartPose.offsetAndRotation(0.0f, -2.1f, 0.3f, 0.22f, 0.0f, 0.0f));
			addSweptCrest(head, "crest_r", -3.4f, -7.2f, 1.4f, -0.88f, -0.25f, -0.35f, 1.9f, 3.6f, 1.3f, 3.4f, 0.7f, 2.8f);
			addSweptCrest(head, "crest_l",  3.4f, -7.2f, 1.4f, -0.88f,  0.25f,  0.35f, 1.9f, 3.6f, 1.3f, 3.4f, 0.7f, 2.8f);
			addSweptCrest(head, "crest_c",  0.0f, -8.2f, 1.2f, -1.02f,  0.0f,   0.0f,  2.0f, 3.4f, 1.4f, 3.2f, 0.8f, 2.6f);

			// Hulking muscular torso (exact (0,24) chest crest!) + curved spiked pauldrons!
			PartDefinition body = root.addOrReplaceChild("body",
					CubeListBuilder.create()
							.texOffs(0, 24).addBox(-5.0f, -0.2f, -3.0f, 10, 12, 6)
							// Armored collar ridge
							.texOffs(84, 24).addBox(-4.8f, -1.8f, 1.2f, 10, 3, 3),
					PartPose.ZERO
			);
			for (int s = -1; s <= 1; s += 2) {
				PartDefinition pld = body.addOrReplaceChild(s < 0 ? "pld_r" : "pld_l",
						CubeListBuilder.create().texOffs(84, 24).addBox(-2.2f, -2.0f, -3.3f, 4.4f, 5.0f, 6.6f),
						PartPose.offsetAndRotation(s * 6.0f, -0.4f, 0.0f, 0.0f, 0.0f, s * 0.25f));
				addSweptCrest(pld, "sp", s * 0.9f, -1.5f, 0.5f, -0.58f, s * 0.2f, s * 0.52f, 1.7f, 3.2f, 1.2f, 2.8f, 0.7f, 2.2f);
			}

			// 4 THICK tapered 4-segment S-curving organic Venom back tentacles!
			float[][] pos = {{3.4f, 1.2f}, {-3.4f, 1.2f}, {2.8f, 6.0f}, {-2.8f, 6.0f}};
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				float spread = (i < 2) ? 0.60f : 0.90f;
				PartDefinition tb = body.addOrReplaceChild("t_" + i,
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.5f, -8.5f, -1.5f, 3, 8.5f, 3),
						PartPose.offsetAndRotation(pos[i][0], pos[i][1], 2.8f, -0.26f, side * 0.14f, side * spread));
				PartDefinition tm = tb.addOrReplaceChild("mid",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.1f, -8.0f, -1.1f, 2.2f, 8.0f, 2.2f),
						PartPose.offsetAndRotation(0.0f, -7.8f, 0.0f, 0.28f, 0.0f, -side * 0.26f));
				PartDefinition t2 = tm.addOrReplaceChild("tip2",
						CubeListBuilder.create().texOffs(32, 52).addBox(-0.8f, -7.5f, -0.8f, 1.6f, 7.5f, 1.6f),
						PartPose.offsetAndRotation(0.0f, -7.3f, 0.0f, 0.45f, 0.0f, -side * 0.28f));
				t2.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(192, 0).addBox(-0.55f, -6.0f, -0.55f, 1.1f, 6.0f, 1.1f),
						PartPose.offsetAndRotation(0.0f, -6.8f, 0.0f, 0.42f, 0.0f, -side * 0.14f));
			}

			// Sleek armored gauntlets + curved wrist scythe-claws!
			PartDefinition rArm = root.addOrReplaceChild("right_arm",
					CubeListBuilder.create()
							.texOffs(36, 24).addBox(-3.5f, -2.2f, -2.5f, 5, 12, 5)
							.texOffs(84, 24).addBox(-4.2f, 1.8f, -2.8f, 2, 5, 5),
					PartPose.offset(-5.0f, 2.0f, 0.0f)
			);
			rArm.addOrReplaceChild("blade_r",
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.5f, 0.0f, -1.2f, 1.0f, 6.5f, 2.4f),
					PartPose.offsetAndRotation(-3.6f, 6.5f, 0.8f, 0.42f, 0.0f, 0.16f));

			PartDefinition lArm = root.addOrReplaceChild("left_arm",
					CubeListBuilder.create()
							.texOffs(36, 24).addBox(-1.5f, -2.2f, -2.5f, 5, 12, 5)
							.texOffs(84, 24).addBox(2.2f, 1.8f, -2.8f, 2, 5, 5),
					PartPose.offset(5.0f, 2.0f, 0.0f)
			);
			lArm.addOrReplaceChild("blade_l",
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.5f, 0.0f, -1.2f, 1.0f, 6.5f, 2.4f),
					PartPose.offsetAndRotation(3.6f, 6.5f, 0.8f, 0.42f, 0.0f, -0.16f));

			// Heavy biomechanical armored boots!
			root.addOrReplaceChild("right_leg",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.5f, -0.2f, -2.5f, 5, 12, 5)
							.texOffs(84, 24).addBox(-2.7f, 6.2f, -2.9f, 5, 3, 2),
					PartPose.offset(-1.9f, 12.0f, 0.0f)
			);
			root.addOrReplaceChild("left_leg",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.5f, -0.2f, -2.5f, 5, 12, 5)
							.texOffs(84, 24).addBox(-2.3f, 6.2f, -2.9f, 5, 3, 2),
					PartPose.offset(1.9f, 12.0f, 0.0f)
			);

			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(AvatarRenderState st) {
			float a = st.ageInTicks;
			boolean berserk = ClientPowersState.isBerserk(st.id);
			float spd = berserk ? 0.42f : 0.18f;
			this.jaw.xRot = (berserk ? 0.34f : 0.16f) + Math.max(0.0f, Mth.sin(a * (berserk ? 0.35f : 0.16f))) * 0.22f;
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				float spread = (i < 2) ? 0.60f : 0.90f;
				this.t[i].zRot = side * (spread + Mth.sin(a * spd + i * 1.25f) * (berserk ? 0.32f : 0.15f));
				this.t[i].xRot = -0.26f + Mth.cos(a * spd + i * 1.4f) * (berserk ? 0.30f : 0.16f);
				ModelPart mid = this.t[i].getChild("mid");
				mid.xRot = 0.28f + Mth.sin(a * spd * 1.25f + i) * 0.22f;
				mid.zRot = side * (-0.26f + Mth.cos(a * spd + i) * 0.14f);
				ModelPart t2 = mid.getChild("tip2");
				t2.xRot = 0.45f + Mth.cos(a * spd * 1.4f + i) * 0.24f;
				t2.getChild("tip").xRot = 0.42f + Mth.sin(a * spd * 1.6f + i) * 0.28f;
			}
		}
	}
}
