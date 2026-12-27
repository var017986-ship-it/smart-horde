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
 * FULL-BODY 3D Symbiote Exoskeleton Suit (256x256 UV):
 * - Covers HEAD (swept-back tendrils + fierce slanted wrap-around Venom eyes + toothy grin!)
 * - Covers TORSO (hulking muscular chest + iconic crest + spiked shoulders!)
 * - Covers LEFT/RIGHT ARMS (full clawed gauntlets synced cleanly to parent HumanoidModel!)
 * - Covers LEFT/RIGHT LEGS (full armored boots synced cleanly to parent HumanoidModel!)
 * - 4 THICK tapered 3-segment curving organic back tentacles!
 */
public class SymbiotePlayerLayer extends RenderLayer<AvatarRenderState, EntityModel<AvatarRenderState>> {
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png")
	};
	private static final Identifier[] EYES = {
			SmartHordeMod.id("textures/entity/symbiote_black_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_red_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_white_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_green_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple_eyes.png")
	};
	private static final Identifier[] SWIRL = {
			SmartHordeMod.id("textures/entity/symbiote_swirl_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_purple.png")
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
		final ModelPart body;
		final ModelPart rightArm;
		final ModelPart leftArm;
		final ModelPart rightLeg;
		final ModelPart leftLeg;
		private final ModelPart[] t = new ModelPart[4];

		FullSuitModel(ModelPart root) {
			super(root);
			this.head = root.getChild("head");
			this.body = root.getChild("body");
			this.rightArm = root.getChild("right_arm");
			this.leftArm = root.getChild("left_arm");
			this.rightLeg = root.getChild("right_leg");
			this.leftLeg = root.getChild("left_leg");
			for (int i = 0; i < 4; i++) this.t[i] = this.body.getChild("t_" + i);
		}

		static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();

			// Full Venom head shell + fierce cranial fins swept backward!
			root.addOrReplaceChild("head",
					CubeListBuilder.create()
							.texOffs(0, 0).addBox(-4.5f, -8.5f, -4.5f, 9, 9, 9)
							// Swept-back cranial crests
							.texOffs(84, 24).addBox(-4.2f, -9.8f, 1.5f, 2, 4, 5)
							.texOffs(84, 24).addBox(2.2f, -9.8f, 1.5f, 2, 4, 5)
							.texOffs(84, 24).addBox(-1.2f, -10.2f, 2.0f, 2, 4, 4),
					PartPose.ZERO
			);

			// Full hulking muscular torso + jagged shoulder armor!
			PartDefinition body = root.addOrReplaceChild("body",
					CubeListBuilder.create()
							.texOffs(0, 24).addBox(-5.0f, -0.2f, -3.0f, 10, 12, 6)
							.texOffs(84, 24).addBox(-8.2f, -1.8f, -3.2f, 4, 5, 6)
							.texOffs(84, 24).addBox(4.2f, -1.8f, -3.2f, 4, 5, 6),
					PartPose.ZERO
			);

			// 4 THICK tapered 3-segment curving organic back tentacles!
			float[][] pos = {{3.8f, 1.2f}, {-3.8f, 1.2f}, {3.0f, 6.2f}, {-3.0f, 6.2f}};
			for (int i = 0; i < 4; i++) {
				PartDefinition tb = body.addOrReplaceChild("t_" + i,
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.5f, -12.0f, -1.5f, 3, 12, 3),
						PartPose.offset(pos[i][0], pos[i][1], 2.9f)
				);
				PartDefinition tm = tb.addOrReplaceChild("mid",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, -12.0f, -1.0f, 2, 12, 2),
						PartPose.offset(0.0f, -11.2f, 0.0f)
				);
				tm.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(32, 52).addBox(-1.0f, -10.0f, -0.6f, 2, 10, 2),
						PartPose.offset(0.0f, -11.2f, 0.0f)
				);
			}

			// Full Symbiote ARMS + clawed gauntlets!
			root.addOrReplaceChild("right_arm",
					CubeListBuilder.create()
							.texOffs(36, 24).addBox(-3.5f, -2.2f, -2.5f, 5, 12, 5)
							// Wrist razor fins
							.texOffs(84, 24).addBox(-4.3f, 5.5f, -0.5f, 1, 5, 3),
					PartPose.offset(-5.0f, 2.0f, 0.0f)
			);
			root.addOrReplaceChild("left_arm",
					CubeListBuilder.create()
							.texOffs(36, 24).addBox(-1.5f, -2.2f, -2.5f, 5, 12, 5)
							.texOffs(84, 24).addBox(3.3f, 5.5f, -0.5f, 1, 5, 3),
					PartPose.offset(5.0f, 2.0f, 0.0f)
			);

			// Full Symbiote LEGS + heavy boots!
			root.addOrReplaceChild("right_leg",
					CubeListBuilder.create().texOffs(60, 24).addBox(-2.5f, -0.2f, -2.5f, 5, 12, 5),
					PartPose.offset(-1.9f, 12.0f, 0.0f)
			);
			root.addOrReplaceChild("left_leg",
					CubeListBuilder.create().texOffs(60, 24).addBox(-2.5f, -0.2f, -2.5f, 5, 12, 5),
					PartPose.offset(1.9f, 12.0f, 0.0f)
			);

			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(AvatarRenderState st) {
			float a = st.ageInTicks;
			boolean berserk = ClientPowersState.isBerserk(st.id);
			float spd = berserk ? 0.45f : 0.19f;
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				float spread = (i < 2) ? 0.62f : 0.92f;
				this.t[i].zRot = side * (spread + Mth.sin(a * spd + i * 1.25f) * (berserk ? 0.38f : 0.18f));
				this.t[i].xRot = -0.30f + Mth.cos(a * spd + i * 1.4f) * (berserk ? 0.42f : 0.22f);
				ModelPart mid = this.t[i].getChild("mid");
				mid.xRot = -0.45f + Mth.sin(a * spd * 1.3f + i) * 0.28f;
				mid.zRot = side * (-0.28f + Mth.cos(a * spd + i) * 0.16f);
				mid.getChild("tip").xRot = -0.58f + Mth.cos(a * spd * 1.5f + i) * 0.32f;
			}
		}
	}
}