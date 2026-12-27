package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.HybridBossEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 3D Boss Renderer for Hybrid (4-in-1 Fusion: Riot + Lasher + Phage + Agony).
 * Uses pure veined muscle regions (60,24)/(0,52)/(18,52) of symbiote_red.png + symbiote_swirl_red.png
 * plus colossal glowing burgundy bat-membrane wings unfolding in Phase 2!
 */
public class HybridBossRenderer extends MobRenderer<HybridBossEntity, HybridBossRenderer.State, HybridBossRenderer.Model> {
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/symbiote_red.png");
	private static final Identifier SWIRL = SmartHordeMod.id("textures/entity/symbiote_swirl_red.png");

	public static class State extends LivingEntityRenderState {
		public float age = 0.0f;
		public boolean phase2 = false;
		public boolean gliding = false;
		public int lashTick = 0;
	}

	public static class Model extends EntityModel<State> {
		private final ModelPart head;
		private final ModelPart jaw;
		private final ModelPart armL;
		private final ModelPart armR;
		private final ModelPart legL;
		private final ModelPart legR;
		private final ModelPart[] backTent = new ModelPart[4];

		public Model(ModelPart root) {
			super(root);
			this.head = root.getChild("head");
			this.jaw = this.head.getChild("jaw");
			this.armL = root.getChild("arm_l");
			this.armR = root.getChild("arm_r");
			this.legL = root.getChild("leg_l");
			this.legR = root.getChild("leg_r");
			for (int i = 0; i < 4; i++) {
				this.backTent[i] = root.getChild("bt_" + i);
			}
		}

		public static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();

			// Hulking armored Riot torso
			PartDefinition body = root.addOrReplaceChild("body",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-6.5f, -6.5f, -4.2f, 13, 15, 8.4f)
							.texOffs(0, 52).addBox(-5.2f, -8.5f, -1.8f, 10.4f, 3.0f, 5.8f)
							.texOffs(18, 52).addBox(-4.8f, 7.5f, -3.5f, 9.6f, 3.0f, 7.0f),
					PartPose.ZERO);

			// Spiked Riot pauldrons
			for (int s = -1; s <= 1; s += 2) {
				PartDefinition pld = body.addOrReplaceChild(s < 0 ? "pld_r" : "pld_l",
						CubeListBuilder.create()
								.texOffs(60, 24).addBox(-3.2f, -2.8f, -4.2f, 6.4f, 6.2f, 8.4f)
								.texOffs(0, 52).addBox(s * 1.4f - 1.2f, -6.5f, -1.4f, 2.4f, 4.5f, 2.8f),
						PartPose.offsetAndRotation(s * 8.0f, -5.8f, 0.0f, 0.0f, 0.0f, s * 0.24f));
				pld.addOrReplaceChild("horn",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, -4.2f, -1.0f, 2.0f, 4.5f, 2.0f),
						PartPose.offsetAndRotation(s * 2.1f, -3.8f, 1.0f, -0.45f, 0.0f, s * 0.48f));
			}

			// Fanged brute head + swept cranial crests
			PartDefinition hd = root.addOrReplaceChild("head",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-4.6f, -9.0f, -4.6f, 9.2f, 9.0f, 9.2f)
							.texOffs(0, 52).addBox(-3.0f, -10.8f, -1.5f, 6.0f, 2.4f, 5.5f),
					PartPose.offset(0.0f, -6.8f, -0.5f));
			hd.addOrReplaceChild("jaw",
					CubeListBuilder.create().texOffs(18, 52).addBox(-4.1f, 0.0f, -5.2f, 8.2f, 3.6f, 5.0f),
					PartPose.offsetAndRotation(0.0f, -2.6f, 0.4f, 0.24f, 0.0f, 0.0f));
			hd.addOrReplaceChild("crest_l",
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.1f, -5.6f, -1.1f, 2.2f, 5.8f, 2.2f),
					PartPose.offsetAndRotation(3.4f, -8.2f, 0.6f, -0.72f, 0.25f, 0.42f));
			hd.addOrReplaceChild("crest_r",
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.1f, -5.6f, -1.1f, 2.2f, 5.8f, 2.2f),
					PartPose.offsetAndRotation(-3.4f, -8.2f, 0.6f, -0.72f, -0.25f, -0.42f));

			// Heavy Phage arms + forearm saw guards
			PartDefinition al = root.addOrReplaceChild("arm_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(0.0f, -2.2f, -2.8f, 5.2f, 15.8f, 5.6f)
							.texOffs(0, 52).addBox(4.0f, 5.8f, -3.2f, 2.2f, 6.8f, 6.4f),
					PartPose.offset(7.2f, -4.4f, 0.0f));
			al.addOrReplaceChild("saw_l",
					CubeListBuilder.create().texOffs(18, 52).addBox(-0.8f, 0.0f, -2.0f, 1.6f, 8.2f, 4.0f),
					PartPose.offsetAndRotation(5.0f, 11.4f, -0.6f, 0.32f, 0.0f, -0.14f));

			PartDefinition ar = root.addOrReplaceChild("arm_r",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-5.2f, -2.2f, -2.8f, 5.2f, 15.8f, 5.6f)
							.texOffs(0, 52).addBox(-6.2f, 5.8f, -3.2f, 2.2f, 6.8f, 6.4f),
					PartPose.offset(-7.2f, -4.4f, 0.0f));
			ar.addOrReplaceChild("saw_r",
					CubeListBuilder.create().texOffs(18, 52).addBox(-0.8f, 0.0f, -2.0f, 1.6f, 8.2f, 4.0f),
					PartPose.offsetAndRotation(-5.0f, 11.4f, -0.6f, 0.32f, 0.0f, 0.14f));

			// Heavy legs
			root.addOrReplaceChild("leg_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.5f, 0.0f, -2.5f, 5.0f, 15.0f, 5.0f)
							.texOffs(18, 52).addBox(-2.8f, 7.2f, -3.0f, 5.6f, 3.6f, 2.0f),
					PartPose.offset(3.3f, 9.0f, 0.0f));
			root.addOrReplaceChild("leg_r",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.5f, 0.0f, -2.5f, 5.0f, 15.0f, 5.0f)
							.texOffs(18, 52).addBox(-2.8f, 7.2f, -3.0f, 5.6f, 3.6f, 2.0f),
					PartPose.offset(-3.3f, 9.0f, 0.0f));

			// 4 thick S-curved Lasher back tentacles
			float[][] bp = {{4.5f, -4.5f}, {-4.5f, -4.5f}, {3.6f, 1.8f}, {-3.6f, 1.8f}};
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				PartDefinition bt = root.addOrReplaceChild("bt_" + i,
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.6f, -9.2f, -1.6f, 3.2f, 9.2f, 3.2f),
						PartPose.offsetAndRotation(bp[i][0], bp[i][1], 4.2f, -0.28f, side * 0.16f, side * (i < 2 ? 0.52f : 0.85f)));
				PartDefinition mid = bt.addOrReplaceChild("mid",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.2f, -8.8f, -1.2f, 2.4f, 8.8f, 2.4f),
						PartPose.offsetAndRotation(0.0f, -8.4f, 0.0f, 0.30f, 0.0f, -side * 0.24f));
				mid.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(0, 52).addBox(-0.85f, -7.8f, -0.85f, 1.7f, 7.8f, 1.7f),
						PartPose.offsetAndRotation(0.0f, -8.0f, 0.0f, 0.42f, 0.0f, -side * 0.18f));
			}

			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			float a = state.age;
			this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
			this.head.xRot = state.xRot * Mth.DEG_TO_RAD;
			this.jaw.xRot = 0.20f + Math.max(0.0f, Mth.sin(a * 0.26f)) * 0.28f;

			float s = state.walkAnimationPos;
			float amp = state.walkAnimationSpeed;
			this.legL.xRot = Mth.cos(s * 0.6662f) * 1.0f * amp;
			this.legR.xRot = -Mth.cos(s * 0.6662f) * 1.0f * amp;

			if (state.gliding) {
				this.armL.xRot = -1.15f + Mth.sin(a * 0.22f) * 0.12f;
				this.armR.xRot = -1.15f - Mth.sin(a * 0.22f) * 0.12f;
			} else {
				this.armL.xRot = -0.58f + Mth.cos(s * 0.6662f) * 0.85f * amp;
				this.armR.xRot = -0.58f - Mth.cos(s * 0.6662f) * 0.85f * amp;
			}

			float whipBoost = state.lashTick > 0 ? 0.55f : 0.0f;
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				this.backTent[i].zRot = side * ((i < 2 ? 0.52f : 0.85f) + Mth.sin(a * 0.22f + i * 1.3f) * (0.20f + whipBoost));
				this.backTent[i].xRot = -0.28f + Mth.cos(a * 0.25f + i * 1.1f) * (0.22f + whipBoost * 0.8f);
				ModelPart mid = this.backTent[i].getChild("mid");
				mid.xRot = 0.30f + Mth.sin(a * 0.30f + i) * (0.24f + whipBoost * 0.6f);
				mid.getChild("tip").xRot = 0.42f + Mth.cos(a * 0.34f + i) * 0.28f;
			}
		}
	}

	public HybridBossRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new Model(Model.createBodyLayer().bakeRoot()), 0.92f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, State st, float yRot, float xRot) {
				float u = (st.age * 0.032f) % 1.0f;
				float w = (st.age * 0.022f) % 1.0f;
				col.order(1).submitModel(getParentModel(), st, ps,
						RenderTypes.energySwirl(SWIRL, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, st.outlineColor);
			}
		});
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(HybridBossEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.phase2 = entity.isPhase2();
		state.gliding = entity.isGliding();
		state.lashTick = entity.getLashTick();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEX;
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		poseStack.scale(1.22f, 1.22f, 1.22f);
	}

	@Override
	public void submit(State state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, ps, collector, camera);
		ps.pushPose();
		ps.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
		ps.scale(1.22f, 1.22f, 1.22f);

		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float a = state.age;

			// Glowing eyes & 4-in-1 core diamond emblem (Riot silver, Lasher green, Phage amber, Agony purple!)
			float pulse = 0.85f + Mth.sin(a * 0.25f) * 0.15f;
			// Eyes near head height (y ~ 2.22, front -Z ~ -0.36)
			quad2(vc, mat, -0.26f, 2.20f, -0.39f, -0.06f, 2.26f, -0.39f, -0.08f, 2.34f, -0.39f, -0.28f, 2.27f, -0.39f,
					1.0f, 0.72f, 0.18f, 0.96f, 1.0f, 0.95f, 0.65f, 1.0f);
			quad2(vc, mat, 0.06f, 2.26f, -0.39f, 0.26f, 2.20f, -0.39f, 0.28f, 2.27f, -0.39f, 0.08f, 2.34f, -0.39f,
					1.0f, 0.72f, 0.18f, 0.96f, 1.0f, 0.95f, 0.65f, 1.0f);

			// Chest 4-strain diamond sigil (front -Z ~ -0.28, y ~ 1.48)
			drawDiamond(vc, mat, 0.0f, 1.62f, -0.29f, 0.18f * pulse, 0.82f, 0.86f, 0.94f, 0.92f); // Riot silver top
			drawDiamond(vc, mat, -0.22f, 1.46f, -0.29f, 0.15f * pulse, 0.18f, 0.94f, 0.34f, 0.92f); // Lasher green left
			drawDiamond(vc, mat, 0.22f, 1.46f, -0.29f, 0.15f * pulse, 0.96f, 0.56f, 0.12f, 0.92f);  // Phage amber right
			drawDiamond(vc, mat, 0.0f, 1.30f, -0.29f, 0.17f * pulse, 0.70f, 0.22f, 0.98f, 0.92f);  // Agony purple bottom

			// Huge Phase 2 burgundy gliding bat-membrane wings!
			if (state.phase2) {
				float flap = state.gliding
						? (0.28f + Mth.sin(a * 0.38f) * 0.32f)
						: (0.14f + Mth.sin(a * 0.14f) * 0.10f);
				for (int s = -1; s <= 1; s += 2) {
					Matrix4f wm = new Matrix4f(mat)
							.translate(s * 0.22f, 1.78f, 0.30f)
							.rotateY(s * (-0.36f - flap * 0.35f))
							.rotateZ(s * flap);
					drawBatWing(vc, wm, s, a);
				}
			}

			// Lasher multi-lash radiant emerald whip arcs during lash attack!
			if (state.lashTick > 0) {
				float f = state.lashTick / 18.0f;
				float reach = 5.6f * (1.0f - Math.abs(f - 0.5f) * 1.1f);
				for (int i = 0; i < 8; i++) {
					float ang = i * (float) (Math.PI * 2.0 / 8.0) + a * 0.22f;
					float rx = Mth.cos(ang), rz = Mth.sin(ang);
					float x1 = rx * reach * 0.55f, y1 = 1.45f + Mth.sin(a * 0.5f + i) * 0.45f, z1 = rz * reach * 0.55f;
					float x2 = rx * reach, y2 = 1.05f + Mth.cos(a * 0.55f + i) * 0.65f, z2 = rz * reach;
					drawRibbon(vc, mat, 0.0f, 1.45f, 0.18f, x1, y1, z1, 0.14f, 0.18f, 0.94f, 0.36f, f * 0.88f, 0.58f, 0.08f, 0.22f, f * 0.9f);
					drawRibbon(vc, mat, x1, y1, z1, x2, y2, z2, 0.09f, 0.58f, 0.08f, 0.22f, f * 0.88f, 0.96f, 0.65f, 0.20f, 0.0f);
				}
			}
		});
		ps.popPose();
	}

	private static void drawBatWing(VertexConsumer vc, Matrix4f wm, int s, float age) {
		float shX = 0.0f, shY = 0.0f, shZ = 0.0f;
		float elbX = s * 1.18f, elbY = 0.92f, elbZ = 0.28f;
		float tipX = s * 2.65f, tipY = 1.28f + Mth.sin(age * 0.22f) * 0.12f, tipZ = 0.72f;
		float f1X = s * 2.38f, f1Y = -0.18f, f1Z = 0.88f;
		float f2X = s * 1.56f, f2Y = -0.68f, f2Z = 0.66f;
		float f3X = s * 0.72f, f3Y = -0.78f, f3Z = 0.42f;

		// Primary deep burgundy bat-membrane panels with warm amber outer highlights
		quad2(vc, wm, shX, shY, shZ, elbX, elbY, elbZ, f2X, f2Y, f2Z, f3X, f3Y, f3Z,
				0.48f, 0.04f, 0.16f, 0.88f, 0.76f, 0.10f, 0.28f, 0.76f);
		quad2(vc, wm, elbX, elbY, elbZ, tipX, tipY, tipZ, f1X, f1Y, f1Z, f2X, f2Y, f2Z,
				0.54f, 0.05f, 0.18f, 0.86f, 0.92f, 0.34f, 0.22f, 0.74f);
		// Trailing scalloped wing root panel
		quad2(vc, wm, shX, shY - 0.15f, shZ, shX, shY - 0.72f, shZ + 0.14f, f3X, f3Y, f3Z, shX, shY, shZ,
				0.34f, 0.02f, 0.10f, 0.82f, 0.62f, 0.08f, 0.20f, 0.66f);

		// Glowing bony wing leading-edge struts
		drawRibbon(vc, wm, shX, shY, shZ, elbX, elbY, elbZ, 0.08f, 0.88f, 0.24f, 0.34f, 0.96f, 1.0f, 0.58f, 0.20f, 0.98f);
		drawRibbon(vc, wm, elbX, elbY, elbZ, tipX, tipY, tipZ, 0.065f, 1.0f, 0.58f, 0.20f, 0.98f, 1.0f, 0.88f, 0.42f, 0.92f);
		drawRibbon(vc, wm, elbX, elbY, elbZ, f1X, f1Y, f1Z, 0.04f, 0.92f, 0.26f, 0.30f, 0.88f, 0.45f, 0.04f, 0.16f, 0.62f);
		drawRibbon(vc, wm, elbX, elbY, elbZ, f2X, f2Y, f2Z, 0.04f, 0.92f, 0.26f, 0.30f, 0.88f, 0.45f, 0.04f, 0.16f, 0.62f);
		drawRibbon(vc, wm, elbX, elbY, elbZ, f3X, f3Y, f3Z, 0.035f, 0.86f, 0.20f, 0.26f, 0.82f, 0.42f, 0.03f, 0.14f, 0.55f);
	}

	private static void drawDiamond(VertexConsumer vc, Matrix4f mat, float cx, float cy, float cz, float r,
									float cr, float cg, float cb, float ca) {
		quad2(vc, mat, cx, cy + r, cz, cx + r, cy, cz, cx, cy - r, cz, cx - r, cy, cz,
				cr, cg, cb, ca, 1.0f, 0.96f, 0.88f, ca * 0.9f);
	}

	private static void drawRibbon(VertexConsumer vc, Matrix4f mat,
								   float ax, float ay, float az, float bx, float by, float bz, float hw,
								   float r0, float g0, float b0, float a0,
								   float r1, float g1, float b1, float a1) {
		float dx = bx - ax, dy = by - ay, dz = bz - az;
		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0E-4f) return;
		float px = -dz / len * hw;
		float pz = dx / len * hw;
		quad2(vc, mat, ax - px, ay, az - pz, ax + px, ay, az + pz,
				bx + px, by, bz + pz, bx - px, by, bz - pz,
				r0, g0, b0, a0, r1, g1, b1, a1);
		quad2(vc, mat, ax, ay - hw, az, ax, ay + hw, az,
				bx, by + hw, bz, bx, by - hw, bz,
				r0, g0, b0, a0, r1, g1, b1, a1);
	}

	private static void quad2(VertexConsumer vc, Matrix4f mat,
							  float x0, float y0, float z0, float x1, float y1, float z1,
							  float x2, float y2, float z2, float x3, float y3, float z3,
							  float r0, float g0, float b0, float a0,
							  float r1, float g1, float b1, float a1) {
		vc.addVertex(mat, x0, y0, z0).setColor(r0, g0, b0, a0);
		vc.addVertex(mat, x1, y1, z1).setColor(r0, g0, b0, a0);
		vc.addVertex(mat, x2, y2, z2).setColor(r1, g1, b1, a1);
		vc.addVertex(mat, x3, y3, z3).setColor(r1, g1, b1, a1);

		vc.addVertex(mat, x3, y3, z3).setColor(r1, g1, b1, a1);
		vc.addVertex(mat, x2, y2, z2).setColor(r1, g1, b1, a1);
		vc.addVertex(mat, x1, y1, z1).setColor(r0, g0, b0, a0);
		vc.addVertex(mat, x0, y0, z0).setColor(r0, g0, b0, a0);
	}
}
