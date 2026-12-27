package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.SymbioteHostState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * UNIVERSAL Symbiote Host RenderLayer attached to EVERY LivingEntityRenderer in Minecraft!
 * - Wraps the mob's EXACT REAL 3D MODEL (Pig, Chicken, Cow, Spartan, Guard, Iron Golem, Spider, Creeper, etc.)
 *   in a living, rippling animated liquid-slime energySwirl shell!
 * - Adds 4 THICK tapered curving 3-segment organic Symbiote Tendrils dynamically scaled to the mob's REAL size!
 */
public class SymbioteMobLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
	private static final Identifier[] SWIRL = {
			SmartHordeMod.id("textures/entity/symbiote_swirl_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_purple.png")
	};
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png")
	};

	private final TendrilClusterModel<S> tendrils = new TendrilClusterModel<>(TendrilClusterModel.createBodyLayer().bakeRoot());

	public SymbioteMobLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack ps, SubmitNodeCollector col, int light, S st, float yRot, float xRot) {
		if (!(st instanceof SymbioteHostState ext)) return;
		int v = ext.smarthorde$getSymbioteHost();
		if (v < 0) return;
		v = Math.max(0, Math.min(SWIRL.length - 1, v));

		// 1. Living animated liquid-slime swirl wrapping the host mob's EXACT real 3D geometry!
		float t = st.ageInTicks;
		float u = (t * 0.012f) % 1.0f;
		float w = (t * 0.008f) % 1.0f;
		ps.pushPose();
		ps.scale(1.035f, 1.035f, 1.035f);
		col.order(1).submitModel(
				this.getParentModel(),
				st,
				ps,
				RenderTypes.energySwirl(SWIRL[v], u, w),
				0x00F000F0,
				OverlayTexture.NO_OVERLAY,
				st.outlineColor
		);
		ps.popPose();

		// 2. 4 Thick tapered curving 3-segment Symbiote Tendrils scaled proportionally to host mob size!
		float hScale = Mth.clamp(st.boundingBoxHeight / 1.9f, 0.35f, 1.85f);
		float wScale = Mth.clamp(st.boundingBoxWidth / 0.8f, 0.5f, 1.65f);
		ps.pushPose();
		// Shift tendrils cleanly onto the mob's real back/mid-height in model space (ground = y=1.501)!
		ps.translate(0.0f, 1.501f - st.boundingBoxHeight * 0.58f, st.boundingBoxWidth * 0.32f);
		ps.scale(wScale, hScale, wScale);
		this.tendrils.setupAnim(st);
		col.order(2).submitModel(this.tendrils, st, ps, RenderTypes.entityCutout(TEX[v]), light, OverlayTexture.NO_OVERLAY, st.outlineColor);
		ps.popPose();
	}

	private static final class TendrilClusterModel<S extends LivingEntityRenderState> extends EntityModel<S> {
		private final ModelPart[] t = new ModelPart[4];

		TendrilClusterModel(ModelPart root) {
			super(root);
			for (int i = 0; i < 4; i++) this.t[i] = root.getChild("t_" + i);
		}

		static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();
			float[][] pos = {{2.8f, -2.5f}, {-2.8f, -2.5f}, {2.2f, 2.0f}, {-2.2f, 2.0f}};
			for (int i = 0; i < 4; i++) {
				PartDefinition tb = root.addOrReplaceChild("t_" + i,
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.4f, -11.0f, -1.4f, 3, 11, 3),
						PartPose.offset(pos[i][0], pos[i][1], 0.0f)
				);
				PartDefinition tm = tb.addOrReplaceChild("mid",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, -10.5f, -1.0f, 2, 11, 2),
						PartPose.offset(0.0f, -10.2f, 0.0f)
				);
				tm.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(32, 52).addBox(-0.8f, -9.0f, -0.8f, 2, 9, 2),
						PartPose.offset(0.0f, -9.8f, 0.0f)
				);
			}
			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(S st) {
			float a = st.ageInTicks;
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				float spread = (i < 2) ? 0.58f : 0.92f;
				this.t[i].zRot = side * (spread + Mth.sin(a * 0.22f + i * 1.2f) * 0.22f);
				this.t[i].xRot = -0.35f + Mth.cos(a * 0.25f + i * 1.4f) * 0.26f;
				ModelPart mid = this.t[i].getChild("mid");
				mid.xRot = -0.45f + Mth.sin(a * 0.28f + i) * 0.30f;
				mid.zRot = side * (-0.25f + Mth.cos(a * 0.24f + i) * 0.16f);
				mid.getChild("tip").xRot = -0.58f + Mth.cos(a * 0.34f + i) * 0.35f;
			}
		}
	}
}