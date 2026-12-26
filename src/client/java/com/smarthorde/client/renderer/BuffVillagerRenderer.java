package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.BuffVillagerModel;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class BuffVillagerRenderer extends MobRenderer<BuffVillagerEntity, BuffVillagerRenderer.State, BuffVillagerModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/meme/buff_villager.png");
	private static final Identifier VILLAGER_TEX = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");

	private final VillagerModel villagerModel;
	private final VillagerRenderState villagerState = new VillagerRenderState();

	public static class State extends LivingEntityRenderState {
		public boolean onRaft;
		public boolean submarine;
		public int ladderHeight;
		public boolean appeased;
		public int rageStacks;
		public boolean wings;
		public boolean jet;
		public float age;
	}

	public BuffVillagerRenderer(EntityRendererProvider.Context context) {
		super(context, new BuffVillagerModel(BuffVillagerModel.createBodyLayer().bakeRoot()), 1.15f);
		this.villagerModel = new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(BuffVillagerEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.onRaft = entity.isOnRaft();
		state.submarine = entity.isSubmarine();
		state.ladderHeight = entity.getLadderHeight();
		state.appeased = entity.isAppeased();
		state.rageStacks = entity.getRageStacks();
		state.wings = entity.isOnWings();
		state.jet = entity.isJetMode();
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		if (state.onRaft || state.jet) {
			poseStack.translate(0.0f, -0.34f, 0.0f);
		}
		float rageGrowth = 1.0f + Math.min(0.45f, state.rageStacks * 0.08f);
		poseStack.scale(1.32f * rageGrowth, 1.32f * rageGrowth, 1.32f * rageGrowth);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);

		this.villagerState.ageInTicks = state.age;
		this.villagerState.yRot = 0.0f;
		this.villagerState.xRot = 0.0f;
		this.villagerState.walkAnimationPos = 0.0f;
		this.villagerState.walkAnimationSpeed = 0.0f;
		this.villagerState.isUnhappy = true;
		this.villagerState.lightCoords = state.lightCoords;
		this.villagerState.outlineColor = state.outlineColor;

		int tint = state.rageStacks > 0 ? 0xFFFF8866 : (state.appeased ? 0xFFCCFFCC : -1);

		// 1. LIVING 4-VILLAGER RAFT (floating flat on their backs!)
		if (state.onRaft) {
			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			for (int i = 0; i < 4; i++) {
				float x = (i - 1.5f) * 0.62f;
				float bob = Mth.sin(state.age * 0.22f + i * 0.9f) * 0.05f;
				poseStack.pushPose();
				poseStack.translate(x, 0.24f + bob, 0.0f);
				poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(90.0f)));
				poseStack.translate(0.0f, -0.75f, 0.0f);
				poseStack.scale(-1.0f, -1.0f, 1.0f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
				poseStack.popPose();
			}
			poseStack.popPose();
		}

		// 2. LIVING VERTICAL VILLAGER LADDER (standing on each other's shoulders underneath him!)
		if (state.ladderHeight > 0) {
			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			int count = Math.min(10, Math.max(1, state.ladderHeight));
			for (int i = 0; i < count; i++) {
				float y = -0.35f - i * 1.15f;
				float sway = Mth.sin(state.age * 0.25f + i * 0.7f) * 0.08f;
				poseStack.pushPose();
				poseStack.translate(sway, y, 0.0f);
				poseStack.scale(-0.92f, -0.92f, 0.92f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
				poseStack.popPose();
			}
			poseStack.popPose();
		}

		// 3. FULL MILITARY SUBMARINE BUILT OF 22 PACKED VILLAGERS + SPOTLIGHT BEAMS + SPINNING PROPELLER + PERISCOPE!
		if (state.submarine) {
			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			int hullTint = 0xFFFFE066; // subtle classic yellow/steel submarine tint on the villagers!

			// Cylindrical elongated hull (3 layers high x 5 long = sleek unmistakable submarine body!)
			for (int s = 0; s < 5; s++) {
				float z = -2.8f + s * 1.4f;
				float rad = (s == 0 || s == 4) ? 0.65f : 1.35f;
				int ring = (s == 0 || s == 4) ? 1 : 4;
				if (ring == 1) {
					// Pointed bow / tapered stern villagers
					poseStack.pushPose();
					poseStack.translate(0.0f, 1.2f, z);
					poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(90.0f)));
					poseStack.translate(0.0f, -0.75f, 0.0f);
					poseStack.scale(-1.25f, -1.25f, 1.25f);
					renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, hullTint);
					poseStack.popPose();
				} else {
					for (int k = 0; k < 4; k++) {
						float ang = (float) (k * Math.PI * 0.5 + Math.PI * 0.25);
						poseStack.pushPose();
						poseStack.translate(Mth.cos(ang) * rad, 1.25f + Mth.sin(ang) * 0.9f, z);
						poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(90.0f)));
						poseStack.translate(0.0f, -0.75f, 0.0f);
						poseStack.scale(-1.05f, -1.05f, 1.05f);
						renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, hullTint);
						poseStack.popPose();
					}
				}
			}

			// Conning tower (рубка) rising prominently on top behind the pilot!
			for (int i = 0; i < 2; i++) {
				poseStack.pushPose();
				poseStack.translate(0.0f, 2.95f, 0.5f + i * 0.85f);
				poseStack.scale(-0.98f, -0.98f, 0.98f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, 0xFFCCD4DE);
				poseStack.popPose();
			}

			// Side hydroplanes / dive fins (left & right!)
			for (int side = -1; side <= 1; side += 2) {
				poseStack.pushPose();
				poseStack.translate(side * 2.15f, 1.2f, -0.4f);
				poseStack.mulPose(new Matrix4f().rotateZ(side * ((float) Math.PI * 0.5f)));
				poseStack.scale(-0.95f, -0.95f, 0.95f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, 0xFFCCD4DE);
				poseStack.popPose();
			}

			// Spinning stern cross-propeller (2 villagers spinning wildly at the back!)
			float propSpin = state.age * 0.95f;
			for (int b = 0; b < 2; b++) {
				poseStack.pushPose();
				poseStack.translate(0.0f, 1.2f, 3.85f);
				poseStack.mulPose(new Matrix4f().rotateZ(propSpin + b * (float) Math.PI * 0.5f));
				poseStack.scale(-0.75f, -0.75f, 0.75f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, 0xFF99AABB);
				poseStack.popPose();
			}

			// Glowing submarine glass canopy viewport, periscope mast & dual ocean spotlight beams!
			collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				// Periscope steel mast + glowing cyan lens
				emitBoxStrip(vc, mat, -0.09f, 3.6f, 0.55f, 0.09f, 5.1f, 0.72f, 0.72f, 0.80f, 0.88f, 0.9f);
				emitBoxStrip(vc, mat, -0.14f, 4.95f, 0.05f, 0.14f, 5.20f, 0.65f, 0.25f, 0.95f, 1.0f, 0.95f);
				// Dual forward submarine headlights sweeping through the deep ocean!
				for (int side = -1; side <= 1; side += 2) {
					float lx = side * 0.95f;
					emitBeamCone(vc, mat, lx, 1.25f, -3.55f, -11.5f, 0.28f, 2.1f, 0.35f, 0.92f, 1.0f, 0.42f);
				}
				// Glowing cyan glass dome over the conning tower
				emitBoxStrip(vc, mat, -1.05f, 2.3f, -1.25f, 1.05f, 3.55f, 0.05f, 0.28f, 0.88f, 1.0f, 0.30f);
			});
			poseStack.popPose();
		}

		// 4. GIANT FLAPPING VILLAGER WINGS (3 villagers fanning out left + 3 right!)
		if (state.wings) {
			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			float flap = Mth.sin(state.age * 0.45f) * 0.48f;
			for (int side = -1; side <= 1; side += 2) {
				poseStack.pushPose();
				poseStack.translate(side * 0.9f, 2.35f, 0.95f);
				poseStack.mulPose(new Matrix4f().rotateZ(side * flap));
				for (int i = 0; i < 3; i++) {
					poseStack.pushPose();
					poseStack.translate(side * (0.9f + i * 1.15f), i * 0.12f, 0.0f);
					poseStack.mulPose(new Matrix4f().rotateZ(side * ((float) Math.PI * 0.5f + 0.15f)));
					poseStack.scale(-0.92f, -0.92f, 0.92f);
					renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
					poseStack.popPose();
				}
				poseStack.popPose();
			}
			poseStack.popPose();
		}

		// 5. MILITARY FIGHTER JET BUILT OF 13 VILLAGERS (fuselage + swept wings + tail + fin!)
		if (state.jet) {
			poseStack.pushPose();
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			// Fuselage: 4 villagers nose-to-tail pointing straight forward!
			for (int f = 0; f < 4; f++) {
				poseStack.pushPose();
				poseStack.translate(0.0f, 0.45f, -2.0f + f * 1.35f);
				poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(90.0f)));
				poseStack.translate(0.0f, -0.75f, 0.0f);
				poseStack.scale(-1.0f, -1.0f, 1.0f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
				poseStack.popPose();
			}
			// Swept fighter wings: 3 villagers per side angled sharply backward!
			for (int side = -1; side <= 1; side += 2) {
				for (int w = 0; w < 3; w++) {
					poseStack.pushPose();
					poseStack.translate(side * (1.25f + w * 1.25f), 0.55f, 0.05f + w * 0.65f);
					poseStack.mulPose(new Matrix4f()
							.rotateY(side * -0.45f)
							.rotateZ(side * ((float) Math.PI * 0.5f)));
					poseStack.scale(-0.95f, -0.95f, 0.95f);
					renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
					poseStack.popPose();
				}
			}
			// Horizontal tail stabilizers (2) + vertical tail fin (1)!
			for (int side = -1; side <= 1; side += 2) {
				poseStack.pushPose();
				poseStack.translate(side * 1.15f, 0.65f, 2.55f);
				poseStack.mulPose(new Matrix4f().rotateZ(side * ((float) Math.PI * 0.5f)));
				poseStack.scale(-0.80f, -0.80f, 0.80f);
				renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
				poseStack.popPose();
			}
			poseStack.pushPose();
			poseStack.translate(0.0f, 1.45f, 2.65f);
			poseStack.scale(-0.90f, -0.90f, 0.90f);
			renderVillager(poseStack, collector, state.lightCoords, state.outlineColor, tint);
			poseStack.popPose();
			poseStack.popPose();
		}
	}

	private void renderVillager(PoseStack poseStack, SubmitNodeCollector collector, int light, int outline, int tint) {
		collector.submitModel(
				this.villagerModel,
				this.villagerState,
				poseStack,
				RenderTypes.entityCutout(VILLAGER_TEX),
				light,
				OverlayTexture.NO_OVERLAY,
				tint,
				null,
				outline
		);
	}

	private static void emitBeamCone(VertexConsumer vc, Matrix4f mat, float cx, float cy, float z0, float z1, float r0, float r1, float r, float g, float b, float a) {
		int sides = 8;
		for (int i = 0; i < sides; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / sides);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / sides);
			vc.addVertex(mat, cx + Mth.cos(a0) * r0, cy + Mth.sin(a0) * r0, z0).setColor(r, g, b, a);
			vc.addVertex(mat, cx + Mth.cos(a1) * r0, cy + Mth.sin(a1) * r0, z0).setColor(r, g, b, a);
			vc.addVertex(mat, cx + Mth.cos(a1) * r1, cy + Mth.sin(a1) * r1, z1).setColor(r, g, b, 0.0f);
			vc.addVertex(mat, cx + Mth.cos(a0) * r1, cy + Mth.sin(a0) * r1, z1).setColor(r, g, b, 0.0f);
		}
	}

	private static void emitBoxStrip(VertexConsumer vc, Matrix4f mat, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b, float a) {
		// front, back, left, right, top
		vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y0, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y1, z0).setColor(r, g, b, a);

		vc.addVertex(mat, x1, y0, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y0, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y1, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a);

		vc.addVertex(mat, x0, y0, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y1, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y1, z1).setColor(r, g, b, a);

		vc.addVertex(mat, x1, y0, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y0, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z0).setColor(r, g, b, a);

		vc.addVertex(mat, x0, y1, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y1, z1).setColor(r, g, b, a);
	}
}
