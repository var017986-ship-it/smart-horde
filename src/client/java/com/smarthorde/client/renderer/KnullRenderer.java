package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.KnullEntity;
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
 * Colossal 3D God-of-Symbiotes Renderer for Knull (НАЛЛ — Бог Симбиотов и Живой Бездны):
 * - Tall regal obsidian dragon-armor titan (pure veined muscle regions (60,24)/(0,52)/(18,52)
 *   of symbiote_black.png + dual animated symbiote_swirl_black.png & symbiote_swirl_red.png!).
 * - Long flowing silver-white hair strips & ragged black-crimson abyss cloak strips.
 * - Pale skeletal-crimson sculpted face with piercing glowing scarlet eyes.
 * - Glowing crimson dragon chest emblem & spiked gothic twin-horned pauldrons.
 * - GIANT 4.5-block black-crimson Necrosword sweeping across dramatic arcs!
 * - Pulsing dark Abyss Shield rings (shatters into pearl-gold shards when broken by Anti-Venom!).
 */
public class KnullRenderer extends MobRenderer<KnullEntity, KnullRenderer.State, KnullRenderer.Model> {
	private static final int FULL_BRIGHT = 0x00F000F0;
	private static final Identifier TEX_BLACK = SmartHordeMod.id("textures/entity/symbiote_black.png");
	private static final Identifier SWIRL_BLACK = SmartHordeMod.id("textures/entity/symbiote_swirl_black.png");
	private static final Identifier SWIRL_RED = SmartHordeMod.id("textures/entity/symbiote_swirl_red.png");

	public static class State extends LivingEntityRenderState {
		public float age = 0.0f;
		public int phase = 1;
		public boolean shieldBroken = false;
		public int slashTick = 0;
		public int roarTick = 0;
	}

	public static class Model extends EntityModel<State> {
		private final ModelPart head;
		private final ModelPart armL;
		private final ModelPart armR;
		private final ModelPart legL;
		private final ModelPart legR;
		private final ModelPart[] spineTendrils = new ModelPart[2];

		public Model(ModelPart root) {
			super(root);
			this.head = root.getChild("head");
			this.armL = root.getChild("arm_l");
			this.armR = root.getChild("arm_r");
			this.legL = root.getChild("leg_l");
			this.legR = root.getChild("leg_r");
			this.spineTendrils[0] = root.getChild("sp_l");
			this.spineTendrils[1] = root.getChild("sp_r");
		}

		public static LayerDefinition createBodyLayer() {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition root = mesh.getRoot();

			// Tall regal obsidian dragon-armor chest & gothic waist tassets
			PartDefinition body = root.addOrReplaceChild("body",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-5.6f, -8.5f, -3.5f, 11.2f, 15.0f, 7.0f)
							.texOffs(0, 52).addBox(-6.2f, -9.2f, -2.2f, 12.4f, 3.6f, 5.2f)
							.texOffs(18, 52).addBox(-4.8f, 5.5f, -3.0f, 9.6f, 4.0f, 6.0f),
					PartPose.ZERO);

			// Sweeping gothic waist armor plates (tassets)
			body.addOrReplaceChild("tasset_l",
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.2f, 0.0f, -2.8f, 2.4f, 9.5f, 5.6f),
					PartPose.offsetAndRotation(4.6f, 6.5f, 0.2f, 0.08f, 0.0f, -0.18f));
			body.addOrReplaceChild("tasset_r",
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.2f, 0.0f, -2.8f, 2.4f, 9.5f, 5.6f),
					PartPose.offsetAndRotation(-4.6f, 6.5f, 0.2f, 0.08f, 0.0f, 0.18f));

			// High gothic dragon-collar spikes & oversized horned pauldrons
			for (int s = -1; s <= 1; s += 2) {
				PartDefinition pld = body.addOrReplaceChild(s < 0 ? "pld_r" : "pld_l",
						CubeListBuilder.create()
								.texOffs(60, 24).addBox(-3.4f, -3.2f, -4.0f, 6.8f, 5.6f, 8.0f),
						PartPose.offsetAndRotation(s * 7.6f, -7.8f, 0.0f, 0.0f, 0.0f, s * 0.28f));
				pld.addOrReplaceChild("spike_main",
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.2f, -7.8f, -1.2f, 2.4f, 8.2f, 2.4f),
						PartPose.offsetAndRotation(s * 1.8f, -2.6f, 0.0f, -0.25f, 0.0f, s * 0.56f));
				pld.addOrReplaceChild("spike_back",
						CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, -6.2f, -1.0f, 2.0f, 6.4f, 2.0f),
						PartPose.offsetAndRotation(s * 0.6f, -2.4f, 2.6f, -0.68f, 0.0f, s * 0.34f));
			}

			// Tall regal gothic head + swept crown tendrils
			PartDefinition hd = root.addOrReplaceChild("head",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-4.2f, -9.2f, -4.2f, 8.4f, 9.2f, 8.4f)
							.texOffs(0, 52).addBox(-3.2f, -10.8f, -2.2f, 6.4f, 2.2f, 6.2f),
					PartPose.offset(0.0f, -9.2f, -0.2f));
			hd.addOrReplaceChild("crown_l",
					CubeListBuilder.create().texOffs(18, 52).addBox(-0.9f, -5.6f, -0.9f, 1.8f, 5.8f, 1.8f),
					PartPose.offsetAndRotation(3.4f, -8.8f, 0.4f, -0.42f, 0.2f, 0.38f));
			hd.addOrReplaceChild("crown_r",
					CubeListBuilder.create().texOffs(18, 52).addBox(-0.9f, -5.6f, -0.9f, 1.8f, 5.8f, 1.8f),
					PartPose.offsetAndRotation(-3.4f, -8.8f, 0.4f, -0.42f, -0.2f, -0.38f));

			// Gauntleted slender-titan arms
			root.addOrReplaceChild("arm_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(0.0f, -2.0f, -2.3f, 4.4f, 16.5f, 4.6f)
							.texOffs(0, 52).addBox(2.8f, 8.0f, -2.8f, 2.2f, 5.8f, 5.6f),
					PartPose.offset(6.2f, -6.5f, 0.0f));
			root.addOrReplaceChild("arm_r",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-4.4f, -2.0f, -2.3f, 4.4f, 16.5f, 4.6f)
							.texOffs(0, 52).addBox(-5.0f, 8.0f, -2.8f, 2.2f, 5.8f, 5.6f),
					PartPose.offset(-6.2f, -6.5f, 0.0f));

			// Tall armored legs (feet reach y=24)
			root.addOrReplaceChild("leg_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.2f, 0.0f, -2.2f, 4.4f, 17.5f, 4.4f)
							.texOffs(18, 52).addBox(-2.5f, 9.0f, -2.8f, 5.0f, 4.5f, 2.0f),
					PartPose.offset(2.9f, 6.5f, 0.0f));
			root.addOrReplaceChild("leg_r",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.2f, 0.0f, -2.2f, 4.4f, 17.5f, 4.4f)
							.texOffs(18, 52).addBox(-2.5f, 9.0f, -2.8f, 5.0f, 4.5f, 2.0f),
					PartPose.offset(-2.9f, 6.5f, 0.0f));

			// Twin jagged dorsal crown-wing tendrils behind shoulders
			for (int s = -1; s <= 1; s += 2) {
				PartDefinition sp = root.addOrReplaceChild(s < 0 ? "sp_r" : "sp_l",
						CubeListBuilder.create().texOffs(0, 52).addBox(-1.2f, -11.0f, -1.2f, 2.4f, 11.0f, 2.4f),
						PartPose.offsetAndRotation(s * 3.8f, -7.8f, 3.8f, -0.36f, s * 0.22f, s * 0.54f));
				sp.addOrReplaceChild("tip",
						CubeListBuilder.create().texOffs(18, 52).addBox(-0.85f, -9.5f, -0.85f, 1.7f, 9.5f, 1.7f),
						PartPose.offsetAndRotation(0.0f, -10.2f, 0.0f, 0.32f, 0.0f, s * 0.28f));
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
			this.legL.xRot = Mth.cos(s * 0.6662f) * 0.85f * amp;
			this.legR.xRot = -Mth.cos(s * 0.6662f) * 0.85f * amp;

			if (state.roarTick > 0) {
				this.armL.xRot = -2.1f;
				this.armL.zRot = -0.45f;
				this.armR.xRot = -2.2f;
				this.armR.zRot = 0.5f;
			} else if (state.slashTick > 0) {
				float p = 1.0f - (state.slashTick / 18.0f);
				this.armR.xRot = -1.75f + p * 1.45f;
				this.armR.yRot = -0.85f + p * 1.9f;
				this.armL.xRot = -0.35f + p * 0.4f;
				this.armL.zRot = 0.0f;
				this.armR.zRot = 0.0f;
			} else {
				this.armL.xRot = -0.35f + Mth.cos(s * 0.6662f) * 0.55f * amp;
				this.armL.zRot = -0.10f;
				this.armR.xRot = -0.78f + Mth.sin(a * 0.12f) * 0.08f;
				this.armR.yRot = 0.12f;
				this.armR.zRot = 0.08f;
			}

			for (int i = 0; i < 2; i++) {
				float side = i == 0 ? 1.0f : -1.0f;
				this.spineTendrils[i].zRot = side * (0.54f + Mth.sin(a * 0.15f + i * 1.5f) * 0.12f);
				this.spineTendrils[i].xRot = -0.36f + Mth.cos(a * 0.18f + i) * 0.14f;
			}
		}
	}

	public KnullRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new Model(Model.createBodyLayer().bakeRoot()), 1.08f);
		// Dual animated black + crimson energySwirl aura!
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, State st, float yRot, float xRot) {
				float u = (st.age * 0.025f) % 1.0f;
				float w = (st.age * 0.018f) % 1.0f;
				col.order(1).submitModel(getParentModel(), st, ps,
						RenderTypes.energySwirl(SWIRL_BLACK, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, st.outlineColor);
				col.order(1).submitModel(getParentModel(), st, ps,
						RenderTypes.energySwirl(SWIRL_RED, -u * 1.45f, w * 1.3f), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, st.outlineColor);
			}
		});
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(KnullEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.phase = entity.getPhase();
		state.shieldBroken = entity.isShieldBroken();
		state.slashTick = entity.getSlashTick();
		state.roarTick = entity.getRoarTick();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEX_BLACK;
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		poseStack.scale(1.38f, 1.38f, 1.38f);
	}

	@Override
	public void submit(State state, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, ps, collector, camera);
		ps.pushPose();
		ps.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
		ps.scale(1.38f, 1.38f, 1.38f);

		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float a = state.age;

			// 1. Pale skeletal-crimson face mask + glowing red eyes + jagged grin (head sits near y = 2.08..2.65)
			quad2(vc, mat, -0.22f, 2.09f, -0.29f, 0.22f, 2.09f, -0.29f, 0.24f, 2.52f, -0.29f, -0.24f, 2.52f, -0.29f,
					0.84f, 0.80f, 0.84f, 0.86f, 0.62f, 0.50f, 0.56f, 0.78f);
			// Glowing crimson eyes!
			quad2(vc, mat, -0.19f, 2.33f, -0.31f, -0.04f, 2.31f, -0.31f, -0.05f, 2.39f, -0.31f, -0.21f, 2.40f, -0.31f,
					1.0f, 0.08f, 0.14f, 1.0f, 1.0f, 0.82f, 0.82f, 0.96f);
			quad2(vc, mat, 0.04f, 2.31f, -0.31f, 0.19f, 2.33f, -0.31f, 0.21f, 2.40f, -0.31f, 0.05f, 2.39f, -0.31f,
					1.0f, 0.08f, 0.14f, 1.0f, 1.0f, 0.82f, 0.82f, 0.96f);
			// Crimson fanged mouth line
			quad2(vc, mat, -0.16f, 2.16f, -0.31f, 0.16f, 2.16f, -0.31f, 0.14f, 2.21f, -0.31f, -0.14f, 2.21f, -0.31f,
					0.92f, 0.05f, 0.12f, 0.95f, 0.36f, 0.02f, 0.06f, 0.90f);

			// 2. Long flowing silver-white hair strips streaming behind skull!
			for (int i = -2; i <= 2; i++) {
				float sx = i * 0.11f;
				float phase = a * 0.16f + i * 0.85f;
				float p0y = 2.58f, p0z = 0.24f;
				float p1x = sx * 1.35f + Mth.sin(phase) * 0.07f;
				float p1y = 2.10f, p1z = 0.56f + Math.abs(i) * 0.03f;
				float p2x = sx * 1.72f + Mth.cos(phase + 0.7f) * 0.14f;
				float p2y = 1.48f, p2z = 0.88f + Math.abs(i) * 0.05f;
				float p3x = sx * 2.0f + Mth.sin(phase + 1.4f) * 0.20f;
				float p3y = 0.82f + (i == 0 ? -0.15f : 0.0f), p3z = 1.12f;

				drawRibbon(vc, mat, sx, p0y, p0z, p1x, p1y, p1z, 0.07f, 0.96f, 0.97f, 1.0f, 0.95f, 0.84f, 0.86f, 0.94f, 0.90f);
				drawRibbon(vc, mat, p1x, p1y, p1z, p2x, p2y, p2z, 0.06f, 0.84f, 0.86f, 0.94f, 0.88f, 0.70f, 0.72f, 0.84f, 0.74f);
				drawRibbon(vc, mat, p2x, p2y, p2z, p3x, p3y, p3z, 0.042f, 0.70f, 0.72f, 0.84f, 0.72f, 0.92f, 0.94f, 1.0f, 0.0f);
			}

			// 3. Dark obsidian dragon-armor chest emblem (iconic glowing crimson spiral dragon sigil!)
			float cz = -0.25f;
			drawBeam(vc, mat, 0.0f, 1.78f, cz, 0.0f, 1.16f, cz, 0.05f, 1.0f, 0.08f, 0.16f, 0.96f);
			drawBeam(vc, mat, -0.05f, 1.66f, cz, -0.34f, 1.84f, cz, 0.045f, 0.96f, 0.06f, 0.14f, 0.96f);
			drawBeam(vc, mat, 0.05f, 1.66f, cz, 0.34f, 1.84f, cz, 0.045f, 0.96f, 0.06f, 0.14f, 0.96f);
			drawBeam(vc, mat, -0.34f, 1.84f, cz, -0.44f, 1.50f, cz, 0.036f, 1.0f, 0.24f, 0.26f, 0.90f);
			drawBeam(vc, mat, 0.34f, 1.84f, cz, 0.44f, 1.50f, cz, 0.036f, 1.0f, 0.24f, 0.26f, 0.90f);
			drawBeam(vc, mat, -0.06f, 1.44f, cz, -0.32f, 1.24f, cz, 0.034f, 0.88f, 0.06f, 0.12f, 0.88f);
			drawBeam(vc, mat, 0.06f, 1.44f, cz, 0.32f, 1.24f, cz, 0.034f, 0.88f, 0.06f, 0.12f, 0.88f);

			// 4. Ragged flowing black-crimson abyss cloak strips trailing behind shoulders!
			for (int i = -2; i <= 2; i++) {
				float bx = i * 0.21f;
				float wave = a * 0.18f + i * 1.1f;
				float s1z = 0.42f + Mth.sin(wave) * 0.10f;
				float s2z = 0.72f + Mth.cos(wave + 0.6f) * 0.16f;
				float s3z = 1.02f + Mth.sin(wave + 1.2f) * 0.22f;
				float sxOff = i * 0.26f;
				quad2(vc, mat, bx - 0.12f, 1.98f, 0.26f, bx + 0.12f, 1.98f, 0.26f,
						sxOff + 0.13f, 1.24f, s1z, sxOff - 0.13f, 1.24f, s1z,
						0.08f, 0.01f, 0.04f, 0.94f, 0.28f, 0.02f, 0.08f, 0.90f);
				quad2(vc, mat, sxOff - 0.13f, 1.24f, s1z, sxOff + 0.13f, 1.24f, s1z,
						sxOff * 1.12f + 0.14f, 0.56f, s2z, sxOff * 1.12f - 0.14f, 0.56f, s2z,
						0.22f, 0.02f, 0.06f, 0.86f, 0.74f, 0.06f, 0.16f, 0.68f);
				quad2(vc, mat, sxOff * 1.12f - 0.14f, 0.56f, s2z, sxOff * 1.12f + 0.14f, 0.56f, s2z,
						sxOff * 1.24f + 0.05f, 0.04f, s3z, sxOff * 1.24f - 0.05f, 0.04f, s3z,
						0.66f, 0.05f, 0.14f, 0.66f, 0.95f, 0.12f, 0.20f, 0.0f);
			}

			// 5. COLOSSAL ~4.5-block black-crimson Necrosword held in right hand!
			// (Note: parent is already scaled 1.38x, so blade length 3.28 * 1.38 ≈ 4.53 world blocks!)
			Matrix4f sw = new Matrix4f(mat).translate(-0.66f, 1.05f, -0.35f);
			if (state.slashTick > 0) {
				float p = 1.0f - (state.slashTick / 18.0f);
				sw.rotateY(-1.25f + p * 2.55f).rotateX(0.32f - p * 0.45f).rotateZ(0.35f);
				// Translucent crimson sweeping slash arc trailing the blade!
				drawSlashArc(vc, mat, p, state.slashTick / 18.0f);
			} else if (state.roarTick > 0) {
				sw.rotateX(-1.35f).rotateZ(0.28f).rotateY(Mth.sin(a * 0.35f) * 0.12f);
			} else {
				sw.rotateX(-0.34f + Mth.sin(a * 0.10f) * 0.06f).rotateY(0.18f).rotateZ(-0.18f);
			}
			drawNecrosword(vc, sw, a);

			// 6. Pulsing dark Abyss Shield OR Anti-Venom shattered pearl-gold rings!
			if (state.shieldBroken) {
				float pulse = 0.72f + Mth.sin(a * 0.45f) * 0.2f;
				drawRing(vc, new Matrix4f(mat).translate(0.0f, 1.25f, 0.0f).rotateX(0.55f).rotateZ(0.38f),
						1.28f, 1.56f, 0.0f, 6, a * 0.28f, 0.98f, 0.96f, 0.85f, pulse * 0.75f);
			} else {
				float pulse = 0.65f + Mth.sin(a * 0.14f) * 0.15f;
				Matrix4f sh1 = new Matrix4f(mat).translate(0.0f, 1.38f, 0.0f).rotateX(0.28f).rotateY(a * 0.055f);
				Matrix4f sh2 = new Matrix4f(mat).translate(0.0f, 1.38f, 0.0f).rotateZ(0.38f).rotateY(-a * 0.075f);
				drawRing(vc, sh1, 1.26f, 1.54f, 0.0f, 8, 0.0f, 0.12f, 0.01f, 0.06f, 0.82f);
				drawRing(vc, sh1, 1.48f, 1.62f, 0.0f, 8, 0.0f, 0.92f, 0.08f, 0.18f, pulse);
				drawRing(vc, sh2, 1.34f, 1.48f, 0.0f, 8, 0.0f, 0.76f, 0.06f, 0.16f, pulse * 0.75f);
			}

			// 7. Phase 3 Abyss Fury crimson crown halo
			if (state.phase >= 3) {
				Matrix4f halo = new Matrix4f(mat).translate(0.0f, 2.75f, 0.0f).rotateX(0.18f).rotateY(a * 0.16f);
				drawRing(vc, halo, 0.42f, 0.66f, 0.0f, 12, 0.0f, 1.0f, 0.08f, 0.18f, 0.90f);
			}
		});
		ps.popPose();
	}

	private static void drawNecrosword(VertexConsumer vc, Matrix4f sw, float age) {
		// Obsidian handle & pommel
		drawBeam(vc, sw, 0.0f, 0.0f, 0.35f, 0.0f, 0.0f, -0.35f, 0.07f, 0.14f, 0.02f, 0.06f, 0.98f);
		// Gothic dragon-wing spiked crossguard
		drawBeam(vc, sw, -0.48f, 0.16f, -0.36f, 0.48f, 0.16f, -0.36f, 0.08f, 0.12f, 0.01f, 0.05f, 0.98f);
		drawBeam(vc, sw, -0.48f, 0.16f, -0.36f, -0.66f, 0.24f, -0.78f, 0.05f, 0.96f, 0.08f, 0.18f, 0.95f);
		drawBeam(vc, sw, 0.48f, 0.16f, -0.36f, 0.66f, 0.24f, -0.78f, 0.05f, 0.96f, 0.08f, 0.18f, 0.95f);

		// Giant 3.28 local units (≈ 4.53 world blocks scaled 1.38x!) jagged obsidian-crimson Necrosword blade!
		float bladeLen = 3.28f;
		int segs = 7;
		for (int i = 0; i < segs; i++) {
			float t0 = i / (float) segs;
			float t1 = (i + 1) / (float) segs;
			float z0 = -0.38f - t0 * bladeLen;
			float z1 = -0.38f - t1 * bladeLen;
			float w0 = (i == segs - 1 ? 0.26f : (0.28f + Mth.sin(t0 * 3.1f) * 0.08f));
			float w1 = (i == segs - 1 ? 0.0f : (0.28f + Mth.sin(t1 * 3.1f) * 0.08f));

			// Deep obsidian-void inner blade core
			quad2(vc, sw, -w0 * 0.72f, 0.0f, z0, w0 * 0.72f, 0.0f, z0,
					w1 * 0.72f, 0.0f, z1, -w1 * 0.72f, 0.0f, z1,
					0.06f, 0.01f, 0.03f, 0.98f, 0.18f, 0.02f, 0.06f, 0.96f);
			// Cross-section thickness plane
			quad2(vc, sw, 0.0f, -w0 * 0.28f, z0, 0.0f, w0 * 0.28f, z0,
					0.0f, w1 * 0.28f, z1, 0.0f, -w1 * 0.28f, z1,
					0.12f, 0.01f, 0.04f, 0.95f, 0.92f, 0.06f, 0.16f, 0.92f);

			// Blazing crimson razor outer aura edges!
			quad2(vc, sw, w0 * 0.65f, 0.0f, z0, w0 * 1.18f, 0.02f, z0,
					w1 * 1.18f, 0.02f, z1, w1 * 0.65f, 0.0f, z1,
					0.98f, 0.08f, 0.16f, 0.95f, 1.0f, 0.78f, 0.78f, 0.92f);
			quad2(vc, sw, -w0 * 1.18f, -0.02f, z0, -w0 * 0.65f, 0.0f, z0,
					-w1 * 0.65f, 0.0f, z1, -w1 * 1.18f, -0.02f, z1,
					0.98f, 0.08f, 0.16f, 0.95f, 1.0f, 0.78f, 0.78f, 0.92f);

			// Animated crimson lightning vein wrapping up the blade
			float ph0 = age * 0.28f + t0 * 8.0f;
			float ph1 = age * 0.28f + t1 * 8.0f;
			drawBeam(vc, sw,
					Mth.cos(ph0) * w0 * 1.05f, Mth.sin(ph0) * 0.16f, z0,
					Mth.cos(ph1) * w1 * 1.05f, Mth.sin(ph1) * 0.16f, z1,
					0.04f, 1.0f, 0.14f, 0.22f, 0.88f);
		}
	}

	private static void drawSlashArc(VertexConsumer vc, Matrix4f mat, float progress, float alpha) {
		float aStart = -1.35f;
		float aEnd = -1.35f + progress * 2.65f;
		int segs = 12;
		float rIn = 1.6f;
		float rOut = 3.55f;
		for (int i = 0; i < segs; i++) {
			float f0 = i / (float) segs;
			float f1 = (i + 1) / (float) segs;
			float ang0 = Mth.lerp(f0, aStart, aEnd);
			float ang1 = Mth.lerp(f1, aStart, aEnd);
			float s0 = Mth.sin(ang0), c0 = -Mth.cos(ang0);
			float s1 = Mth.sin(ang1), c1 = -Mth.cos(ang1);
			float al = alpha * f0 * 0.88f;
			quad2(vc, mat,
					s0 * rIn, 1.38f, c0 * rIn, s1 * rIn, 1.38f, c1 * rIn,
					s1 * rOut, 1.24f, c1 * rOut, s0 * rOut, 1.24f, c0 * rOut,
					0.24f, 0.01f, 0.06f, al * 0.5f, 1.0f, 0.12f, 0.22f, al);
		}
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

	private static void drawRibbon(VertexConsumer vc, Matrix4f mat,
								   float ax, float ay, float az, float bx, float by, float bz, float hw,
								   float r0, float g0, float b0, float a0,
								   float r1, float g1, float b1, float a1) {
		quad2(vc, mat, ax - hw, ay, az, ax + hw, ay, az,
				bx + hw, by, bz, bx - hw, by, bz,
				r0, g0, b0, a0, r1, g1, b1, a1);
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
				cr, cg, cb, ca, cr, cg, cb, ca);
		quad2(vc, mat, ax, ay - hw, az, ax, ay + hw, az,
				bx, by + hw, bz, bx, by - hw, bz,
				cr, cg, cb, ca, cr, cg, cb, ca);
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
