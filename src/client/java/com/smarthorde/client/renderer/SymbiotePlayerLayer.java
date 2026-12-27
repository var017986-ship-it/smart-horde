package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.ClientPowersState;
import com.smarthorde.client.model.SymbioteModel;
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
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Live 3D Symbiote Exoskeleton Shell & 4 Writhing Back Tendrils rendered directly on bonded players!
 * Visible to BOTH you in F5 AND your friends in multiplayer!
 */
public class SymbiotePlayerLayer extends RenderLayer<AvatarRenderState, EntityModel<AvatarRenderState>> {
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png")
	};
	private static final Identifier EYES = SmartHordeMod.id("textures/entity/symbiote_eyes.png");

	private final ShellModel shell = new ShellModel(ShellModel.createBodyLayer().bakeRoot());

	public SymbiotePlayerLayer(RenderLayerParent<AvatarRenderState, EntityModel<AvatarRenderState>> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack ps, SubmitNodeCollector col, int light, AvatarRenderState st, float yRot, float xRot) {
		int var = ClientPowersState.getSymbiote(st.id);
		if (var < 0) return;
		var = Math.max(0, Math.min(TEX.length - 1, var));
		this.shell.setupAnim(st);
		col.order(1).submitModel(this.shell, st, ps, RenderTypes.entityCutout(TEX[var]), light, OverlayTexture.NO_OVERLAY, st.outlineColor);
		if (var != 2) {
			col.order(2).submitModel(this.shell, st, ps, RenderTypes.eyes(EYES), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
		}
	}

	public static final class ShellModel extends EntityModel<AvatarRenderState> {
		private final ModelPart[] t = new ModelPart[4];
		private final ModelPart headOverlay;

		ShellModel(ModelPart root) {
			super(root);
			this.headOverlay = root.getChild("head_shell");
			for (int i = 0; i < 4; i++) this.t[i] = root.getChild("t_" + i);
		}

		static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();
			// Symbiote mask face & jagged eyes slightly over player head
			root.addOrReplaceChild("head_shell",
					CubeListBuilder.create().texOffs(0, 0).addBox(-4.35f, -8.35f, -4.35f, 8.7f, 8.7f, 8.7f),
					PartPose.ZERO
			);
			// Symbiote torso shell + jagged shoulder armor
			root.addOrReplaceChild("torso_shell",
					CubeListBuilder.create()
							.texOffs(32, 20).addBox(-4.5f, 0.0f, -2.5f, 9, 12, 5)
							.texOffs(0, 20).addBox(-7.5f, -1.5f, -3.0f, 3.5f, 4.5f, 6)
							.texOffs(0, 20).addBox(4.0f, -1.5f, -3.0f, 3.5f, 4.5f, 6),
					PartPose.ZERO
			);
			float[][] pos = {{3.2f, 1.5f}, {-3.2f, 1.5f}, {2.6f, 6.5f}, {-2.6f, 6.5f}};
			for (int i = 0; i < 4; i++) {
				PartDefinition bt = root.addOrReplaceChild("t_" + i,
						CubeListBuilder.create().texOffs(40, 0).addBox(-1.1f, -11.0f, -1.1f, 2.2f, 11.0f, 2.2f),
						PartPose.offset(pos[i][0], pos[i][1], 2.8f)
				);
				bt.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(40, 14).addBox(-0.8f, -10.0f, -0.8f, 1.6f, 10.0f, 1.6f),
						PartPose.offset(0.0f, -10.5f, 0.0f)
				);
			}
			return LayerDefinition.create(mesh, 128, 128);
		}

		@Override
		public void setupAnim(AvatarRenderState st) {
			super.setupAnim(st);
			float a = st.ageInTicks;
			boolean berserk = ClientPowersState.isBerserk(st.id);
			float speed = berserk ? 0.55f : 0.22f;
			this.headOverlay.yRot = st.yRot * Mth.DEG_TO_RAD;
			this.headOverlay.xRot = st.xRot * Mth.DEG_TO_RAD;
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				this.t[i].zRot = side * (0.55f + Mth.sin(a * speed + i * 1.1f) * (berserk ? 0.42f : 0.22f));
				this.t[i].xRot = -0.35f + Mth.cos(a * speed + i * 1.5f) * (berserk ? 0.48f : 0.24f);
				this.t[i].getChild("tip").xRot = -0.45f + Mth.sin(a * speed * 1.4f + i) * 0.35f;
			}
		}
	}
}