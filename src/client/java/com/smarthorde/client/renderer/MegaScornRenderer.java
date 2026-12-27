package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.MegaScornEntity;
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
 * 3D Boss Renderer for Mega-Scorn (Sector-X Techno-Parasite).
 * Uses pure veined muscle regions (60,24)/(0,52)/(18,52) of symbiote_purple.png + symbiote_swirl_purple.png
 * plus neon violet-cyan tesla rings, server-node shield barriers, and EMP lightning bursts!
 */
public class MegaScornRenderer extends MobRenderer<MegaScornEntity, MegaScornRenderer.State, MegaScornRenderer.Model> {
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/symbiote_purple.png");
	private static final Identifier SWIRL = SmartHordeMod.id("textures/entity/symbiote_swirl_purple.png");

	public static class State extends LivingEntityRenderState {
		public float age = 0.0f;
		public boolean shielded = false;
		public int nodeCount = 0;
		public int empPulse = 0;
	}

	public static class Model extends EntityModel<State> {
		private final ModelPart head;
		private final ModelPart armL;
		private final ModelPart armR;
		private final ModelPart legL;
		private final ModelPart legR;
		private final ModelPart[] cables = new ModelPart[4];

		public Model(ModelPart root) {
			super(root);
			this.head = root.getChild("head");
			this.armL = root.getChild("arm_l");
			this.armR = root.getChild("arm_r");
			this.legL = root.getChild("leg_l");
			this.legR = root.getChild("leg_r");
			for (int i = 0; i < 4; i++) {
				this.cables[i] = root.getChild("cb_" + i);
			}
		}

		public static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();

			// Biomechanical cyber-ribcage torso + rear server core pack
			PartDefinition body = root.addOrReplaceChild("body",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-6.8f, -6.5f, -4.4f, 13.6f, 15.0f, 8.8f)
							.texOffs(0, 52).addBox(-5.6f, -5.2f, 3.8f, 11.2f, 11.0f, 4.4f)
							.texOffs(18, 52).addBox(-5.2f, -8.2f, -2.5f, 10.4f, 2.8f, 6.2f),
					PartPose.ZERO);

			// Armored cyber pauldrons with upright antenna pylons
			for (int s = -1; s <= 1; s += 2) {
				PartDefinition pld = body.addOrReplaceChild(s < 0 ? "pld_r" : "pld_l",
						CubeListBuilder.create()
								.texOffs(60, 24).addBox(-3.2f, -2.8f, -4.2f, 6.4f, 6.0f, 8.4f),
						PartPose.offsetAndRotation(s * 8.2f, -5.8f, 0.0f, 0.0f, 0.0f, s * 0.18f));
				pld.addOrReplaceChild("pylon",
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.1f, -7.8f, -1.1f, 2.2f, 8.0f, 2.2f),
						PartPose.offsetAndRotation(s * 1.4f, -2.4f, 1.8f, -0.22f, 0.0f, s * 0.28f));
			}

			// Cyber-parasite visor head + twin swept horns
			PartDefinition hd = root.addOrReplaceChild("head",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-4.6f, -8.8f, -4.8f, 9.2f, 8.8f, 9.6f)
							.texOffs(18, 52).addBox(-4.8f, -6.2f, -5.5f, 9.6f, 2.8f, 2.0f),
					PartPose.offset(0.0f, -6.8f, -0.6f));
			hd.addOrReplaceChild("horn_l",
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.1f, -6.2f, -1.1f, 2.2f, 6.2f, 2.2f),
					PartPose.offsetAndRotation(3.6f, -7.8f, 0.4f, -0.58f, 0.18f, 0.35f));
			hd.addOrReplaceChild("horn_r",
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.1f, -6.2f, -1.1f, 2.2f, 6.2f, 2.2f),
					PartPose.offsetAndRotation(-3.6f, -7.8f, 0.4f, -0.58f, -0.18f, -0.35f));

			// Left arm: heavy mechanical pincer claw
			PartDefinition al = root.addOrReplaceChild("arm_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(0.0f, -2.0f, -2.8f, 5.4f, 15.2f, 5.6f)
							.texOffs(0, 52).addBox(-0.6f, 11.4f, -3.6f, 6.6f, 5.2f, 7.2f),
					PartPose.offset(7.4f, -4.4f, 0.0f));
			al.addOrReplaceChild("claw_a",
					CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, 0.0f, -1.2f, 2.0f, 5.8f, 2.4f),
					PartPose.offsetAndRotation(1.0f, 15.8f, -1.6f, 0.35f, 0.0f, 0.25f));
			al.addOrReplaceChild("claw_b",
					CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, 0.0f, -1.2f, 2.0f, 5.8f, 2.4f),
					PartPose.offsetAndRotation(4.4f, 15.8f, -1.6f, 0.35f, 0.0f, -0.25f));

			// Right arm: massive EMP Tesla Cannon forearm
			PartDefinition ar = root.addOrReplaceChild("arm_r",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-5.4f, -2.0f, -3.0f, 5.4f, 14.0f, 6.0f)
							.texOffs(0, 52).addBox(-6.6f, 9.5f, -4.6f, 7.8f, 8.2f, 9.2f),
					PartPose.offset(-7.4f, -4.4f, 0.0f));
			ar.addOrReplaceChild("barrel",
					CubeListBuilder.create().texOffs(18, 52).addBox(-2.2f, 16.5f, -2.2f, 4.4f, 5.8f, 4.4f),
					PartPose.offset(-2.7f, 0.0f, -0.6f));

			// Heavy cyber-legs
			root.addOrReplaceChild("leg_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.6f, 0.0f, -2.6f, 5.2f, 15.0f, 5.2f)
							.texOffs(0, 52).addBox(-3.0f, 8.0f, -3.2f, 6.0f, 4.0f, 2.4f),
					PartPose.offset(3.5f, 9.0f, 0.0f));
			root.addOrReplaceChild("leg_r",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.6f, 0.0f, -2.6f, 5.2f, 15.0f, 5.2f)
							.texOffs(0, 52).addBox(-3.0f, 8.0f, -3.2f, 6.0f, 4.0f, 2.4f),
					PartPose.offset(-3.5f, 9.0f, 0.0f));

			// 4 shoulder power-cable tendrils
			float[][] cp = {{4.2f, -4.2f}, {-4.2f, -4.2f}, {3.5f, 1.5f}, {-3.5f, 1.5f}};
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				PartDefinition cb = root.addOrReplaceChild("cb_" + i,
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.4f, -8.5f, -1.4f, 2.8f, 8.5f, 2.8f),
						PartPose.offsetAndRotation(cp[i][0], cp[i][1], 5.6f, -0.32f, side * 0.14f, side * (i < 2 ? 0.50f : 0.80f)));
				cb.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, -8.2f, -1.0f, 2.0f, 8.2f, 2.0f),
						PartPose.offsetAndRotation(0.0f, -7.8f, 0.0f, 0.45f, 0.0f, -side * 0.22f));
			}

			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			float a = state.age;
			this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
			this.head.xRot = state.xRot * Mth.DEG_TO_RAD;

			float s = state.walkAnimationPos;
			float amp = state.walkAnimationSpeed;
			this.legL.xRot = Mth.cos(s * 0.6662f) * 0.9f * amp;
			this.legR.xRot = -Mth.cos(s * 0.6662f) * 0.9f * amp;
			this.armL.xRot = -0.45f + Mth.cos(s * 0.6662f) * 0.72f * amp;
			this.armR.xRot = state.empPulse > 0 ? -1.45f : (-0.75f - Mth.cos(s * 0.6662f) * 0.48f * amp);

			float surge = state.empPulse > 0 ? 0.48f : 0.0f;
			for (int i = 0; i < 4; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				this.cables[i].zRot = side * ((i < 2 ? 0.50f : 0.80f) + Mth.sin(a * 0.24f + i * 1.4f) * (0.16f + surge));
				this.cables[i].xRot = -0.32f + Mth.cos(a * 0.26f + i) * 0.18f;
				this.cables[i].getChild("tip").xRot = 0.45f + Mth.sin(a * 0.35f + i * 1.2f) * 0.25f;
			}
		}
	}

	public MegaScornRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new Model(Model.createBodyLayer().bakeRoot()), 0.95f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, State st, float yRot, float xRot) {
				float u = (st.age * 0.04f) % 1.0f;
				float w = (-st.age * 0.028f) % 1.0f;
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
	public void extractRenderState(MegaScornEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.shielded = entity.isShielded();
		state.nodeCount = entity.getNodeCount();
		state.empPulse = entity.getEmpPulse();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEX;
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		poseStack.scale(1.26f, 1.26f, 1.26f);
	}

	@Override
	public void submit(State state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, ps, collector, camera);
		ps.pushPose();
		ps.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
		ps.scale(1.26f, 1.26f, 1.26f);

		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float a = state.age;

			// Glowing neon cyan visor slit across the face
			quad2(vc, mat, -0.29f, 2.22f, -0.37f, 0.29f, 2.22f, -0.37f, 0.27f, 2.31f, -0.37f, -0.27f, 2.31f, -0.37f,
					0.12f, 0.94f, 1.0f, 0.96f, 0.72f, 0.28f, 1.0f, 0.96f);

			// Violet-cyan cyber reactor core on chest
			float rCore = 0.22f + Mth.sin(a * 0.30f) * 0.03f;
			drawRing(vc, new Matrix4f(mat).translate(0.0f, 1.48f, -0.31f).rotateX((float) Math.PI * 0.5f),
					rCore * 0.55f, rCore, 0.0f, 8, a * 0.14f, 0.12f, 0.95f, 1.0f, 0.96f);
			drawRing(vc, new Matrix4f(mat).translate(0.0f, 1.48f, -0.32f).rotateX((float) Math.PI * 0.5f),
					rCore * 0.15f, rCore * 0.52f, 0.0f, 8, -a * 0.20f, 0.76f, 0.24f, 1.0f, 0.92f);

			// Spinning Tesla rings around right EMP cannon arm
			Matrix4f gunM = new Matrix4f(mat).translate(-0.62f, 1.05f, -0.45f).rotateX((float) Math.PI * 0.35f);
			drawRing(vc, gunM, 0.28f, 0.38f, 0.0f, 10, a * 0.26f, 0.12f, 0.96f, 1.0f, 0.85f);
			drawRing(vc, gunM, 0.22f, 0.30f, 0.28f, 10, -a * 0.32f, 0.72f, 0.20f, 1.0f, 0.88f);

			// Server-Node Cyber Shield rings (1..3 tilted rotating rings reflecting nearby Amethyst Nodes!)
			if (state.shielded) {
				int rings = Math.max(1, Math.min(3, state.nodeCount));
				for (int i = 0; i < rings; i++) {
					float tiltX = (i == 0 ? 0.35f : (i == 1 ? -0.45f : 0.15f));
					float tiltZ = (i == 0 ? 0.18f : (i == 1 ? 0.32f : -0.42f));
					Matrix4f sm = new Matrix4f(mat)
							.translate(0.0f, 1.32f, 0.0f)
							.rotateX(tiltX)
							.rotateZ(tiltZ)
							.rotateY(a * (0.09f + i * 0.04f) * (i % 2 == 0 ? 1.0f : -1.0f));
					float rr = 1.25f + i * 0.22f;
					drawRing(vc, sm, rr - 0.16f, rr, 0.0f, 6, 0.0f,
							i % 2 == 0 ? 0.72f : 0.12f,
							i % 2 == 0 ? 0.20f : 0.94f,
							1.0f, 0.80f);
				}
			}

			// Explosive violet-cyan EMP Hijack lightning arcs!
			if (state.empPulse > 0) {
				float p = state.empPulse / 22.0f;
				float rad = Mth.lerp(1.0f - p, 1.2f, 5.2f);
				drawRing(vc, mat, Math.max(0.2f, rad - 0.55f), rad, 0.25f, 20, a * 0.25f, 0.16f, 0.96f, 1.0f, p * 0.92f);
				drawRing(vc, mat, Math.max(0.2f, rad - 0.35f), rad + 0.35f, 1.35f, 20, -a * 0.22f, 0.78f, 0.22f, 1.0f, p * 0.88f);
				for (int i = 0; i < 6; i++) {
					float ang = i * (float) (Math.PI * 2.0 / 6.0) + a * 0.32f;
					float jx = Mth.cos(ang) * rad * 0.55f;
					float jz = Mth.sin(ang) * rad * 0.55f;
					float ex = Mth.cos(ang + 0.2f) * rad;
					float ez = Mth.sin(ang + 0.2f) * rad;
					drawBeam(vc, mat, 0.0f, 1.48f, 0.0f, jx, 1.85f, jz, 0.09f, 0.80f, 0.25f, 1.0f, p * 0.95f);
					drawBeam(vc, mat, jx, 1.85f, jz, ex, 0.65f, ez, 0.07f, 0.16f, 0.96f, 1.0f, p * 0.9f);
				}
			}
		});
		ps.popPose();
	}

	private static void drawRing(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float y, int sides, float rot,
								 float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quad2(vc, mat, c0 * rIn, y, s0 * rIn, c1 * rIn, y, s1 * rIn,
					c1 * rOut, y, s1 * rOut, c0 * rOut, y, s0 * rOut,
					cr, cg, cb, ca, cr, cg, cb, ca * 0.15f);
		}
	}

	private static void drawBeam(VertexConsumer vc, Matrix4f mat,
								 float ax, float ay, float az, float bx, float by, float bz, float hw,
								 float cr, float cg, float cb, float ca) {
		float dx = bx - ax, dy = by - ay, dz = bz - az;
		float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1.0E-4f) return;
		float px = -dz / len * hw;
		float pz = dx / len * hw;
		quad2(vc, mat, ax - px, ay, az - pz, ax + px, ay, az + pz,
				bx + px, by, bz + pz, bx - px, by, bz - pz,
				cr, cg, cb, ca, cr, cg, cb, ca * 0.5f);
		quad2(vc, mat, ax, ay - hw, az, ax, ay + hw, az,
				bx, by + hw, bz, bx, by - hw, bz,
				cr, cg, cb, ca, cr, cg, cb, ca * 0.5f);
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
