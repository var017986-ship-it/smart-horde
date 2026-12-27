package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.GrendelModel;
import com.smarthorde.entity.boss.GrendelEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders Grendel (the colossal black-crimson Symbiote Dragon):
 * - Base cutout: pure dark veined muscle regions on symbiote_black.png.
 * - Animated swirling crimson-black Living Abyss slime coat (symbiote_swirl_red.png).
 * - Additive RenderTypes.lightning() layer locked directly onto animated bones for:
 *     * Slanted glowing crimson-white dragon eyes
 *     * Pulsing crimson chest core
 *     * Glowing crimson wing veins across both articulated wing joints
 *     * Dark-flame breathing plasma aura erupting from the hinged jaw
 */
public class GrendelRenderer extends MobRenderer<GrendelEntity, GrendelModel.State, GrendelModel> {
	private static final Identifier TEX_BLACK = SmartHordeMod.id("textures/entity/symbiote_black.png");
	private static final Identifier SWIRL_RED = SmartHordeMod.id("textures/entity/symbiote_swirl_red.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	public GrendelRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new GrendelModel(GrendelModel.createBodyLayer().bakeRoot()), 2.6f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, GrendelModel.State st, float yRot, float xRot) {
				GrendelModel model = getParentModel();

				// Animated crimson-black Living Abyss slime coat swirling over entire dragon
				float u = (st.age * 0.015f) % 1.0f;
				float w = (st.age * 0.010f) % 1.0f;
				col.order(1).submitModel(model, st, ps, RenderTypes.energySwirl(SWIRL_RED, u, w),
						FULL_BRIGHT, OverlayTexture.NO_OVERLAY, st.outlineColor);

				float pulse = 0.72f + Mth.sin(st.age * (st.breathing ? 0.42f : 0.18f)) * 0.28f;

				// Glowing crimson-white slanted dragon eyes locked to head bone
				ps.pushPose();
				model.applyHeadTransform(ps);
				col.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
					Matrix4f mat = pose.pose();
					drawSlantedEyes(vc, mat, pulse, st.breathing || st.diving);
				});
				ps.popPose();

				// Pulsing crimson Living Abyss chest core locked to torso bone
				ps.pushPose();
				model.applyTorsoTransform(ps);
				col.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
					Matrix4f mat = pose.pose();
					drawChestCore(vc, mat, pulse, st.breathing);
				});
				ps.popPose();

				// Glowing crimson wing veins on BOTH articulated wing joints
				for (int s = -1; s <= 1; s += 2) {
					boolean left = (s > 0);
					final float side = s;
					ps.pushPose();
					model.applyWingInTransform(ps, left);
					col.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
						Matrix4f mat = pose.pose();
						drawInnerWingVeins(vc, mat, side, pulse);
					});
					ps.popPose();

					ps.pushPose();
					model.applyWingOutTransform(ps, left);
					col.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
						Matrix4f mat = pose.pose();
						drawOuterWingVeins(vc, mat, side, pulse);
					});
					ps.popPose();
				}

				// Dark-flame breathing plasma aura erupting from Grendel's open jaw
				if (st.breathing) {
					ps.pushPose();
					model.applyJawTransform(ps);
					col.order(3).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
						Matrix4f mat = pose.pose();
						drawBreathAura(vc, mat, st.age, pulse);
					});
					ps.popPose();
				}
			}
		});
	}

	@Override
	protected boolean affectedByCulling(GrendelEntity entity) {
		return false;
	}

	@Override
	public GrendelModel.State createRenderState() {
		return new GrendelModel.State();
	}

	@Override
	public void extractRenderState(GrendelEntity entity, GrendelModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.breathing = entity.isBreathing();
		state.diving = entity.isDiving();
		state.flapSpeed = entity.getFlapSpeed();
	}

	@Override
	public Identifier getTextureLocation(GrendelModel.State state) {
		return TEX_BLACK;
	}

	@Override
	protected void scale(GrendelModel.State state, PoseStack poseStack) {
		// ~100 model units wingspan * 1.85 / 16 = ~11.6 blocks colossal wingspan!
		poseStack.scale(1.85f, 1.85f, 1.85f);
	}

	private static final float U = 1.0f / 16.0f;

	private static void drawSlantedEyes(VertexConsumer vc, Matrix4f mat, float pulse, boolean enraged) {
		float g = enraged ? 0.24f : 0.14f;
		float a = Math.min(1.0f, 0.85f + pulse * 0.15f);
		for (int s = -1; s <= 1; s += 2) {
			float sx = s;
			// Outer crimson glare slit wrapping side-front of skull below brow ridge
			float xIn = sx * 1.6f * U, xOut = sx * 4.72f * U;
			float yIn = -1.65f * U, yOut = -2.85f * U;
			float zFront = -8.42f * U, zSide = -5.6f * U;
			quad2(vc, mat,
					xIn, yIn, zFront,
					xOut, yOut, zFront + 0.02f * U,
					xOut, yOut + 1.05f * U, zFront + 0.02f * U,
					xIn, yIn + 0.9f * U, zFront,
					0.98f, g, 0.18f, a, 0.82f, 0.05f, 0.08f, a);
			// Inner blazing white-crimson core pupil streak
			quad2(vc, mat,
					sx * 1.95f * U, -1.52f * U, -8.46f * U,
					sx * 4.25f * U, -2.50f * U, -8.44f * U,
					sx * 4.25f * U, -2.02f * U, -8.44f * U,
					sx * 1.95f * U, -1.12f * U, -8.46f * U,
					1.0f, 0.92f, 0.92f, 1.0f, 1.0f, 0.45f, 0.45f, 0.95f);
			// Wrap eye glare slightly onto outer cheek surface
			quad2(vc, mat,
					sx * 4.62f * U, -2.82f * U, zFront + 0.2f * U,
					sx * 4.62f * U, -2.42f * U, zSide,
					sx * 4.62f * U, -1.62f * U, zSide,
					sx * 4.62f * U, -1.78f * U, zFront + 0.2f * U,
					0.96f, 0.12f, 0.14f, a, 0.55f, 0.04f, 0.06f, a * 0.45f);
		}
	}

	private static void drawChestCore(VertexConsumer vc, Matrix4f mat, float pulse, boolean breathing) {
		float z = -11.0f * U;
		float w = (breathing ? 2.8f : 2.3f) * U * (0.9f + pulse * 0.16f);
		float h = (breathing ? 2.4f : 1.9f) * U * (0.9f + pulse * 0.16f);
		float cy = 0.6f * U;
		// Outer crimson diamond halo
		quad2(vc, mat, -w, cy, z, 0.0f, cy - h, z, w, cy, z, 0.0f, cy + h, z,
				0.90f, 0.06f, 0.12f, 0.72f * pulse, 1.0f, 0.16f, 0.18f, 0.88f * pulse);
		// Inner incandescent core
		float iw = w * 0.48f, ih = h * 0.48f;
		quad2(vc, mat, -iw, cy, z - 0.02f * U, 0.0f, cy - ih, z - 0.02f * U, iw, cy, z - 0.02f * U, 0.0f, cy + ih, z - 0.02f * U,
				1.0f, 0.85f, 0.85f, 0.96f, 1.0f, 0.22f, 0.22f, 0.96f);
	}

	private static void drawInnerWingVeins(VertexConsumer vc, Matrix4f mat, float side, float pulse) {
		float alpha = 0.68f * pulse;
		// Glowing crimson vein along the humerus bone underside & topside
		drawVeinRibbon(vc, mat, side * 1.0f * U, 0.6f * U, 0.8f * U, side * 21.0f * U, 0.6f * U, 1.0f * U, 0.45f * U, 0.92f, 0.08f, 0.12f, alpha);
		drawVeinRibbon(vc, mat, side * 1.0f * U, -0.6f * U, 0.8f * U, side * 21.0f * U, -0.6f * U, 1.0f * U, 0.42f * U, 0.88f, 0.06f, 0.10f, alpha * 0.9f);
		// Branching vein running down inner wing rib toward torn edge
		drawVeinRibbon(vc, mat, side * 10.5f * U, 0.55f * U, 1.2f * U, side * 10.5f * U, 0.55f * U, 15.0f * U, 0.36f * U, 0.95f, 0.10f, 0.14f, alpha);
		drawVeinRibbon(vc, mat, side * 10.5f * U, -0.55f * U, 1.2f * U, side * 10.5f * U, -0.55f * U, 15.0f * U, 0.36f * U, 0.95f, 0.10f, 0.14f, alpha);
		drawVeinRibbon(vc, mat, side * 10.5f * U, 0.55f * U, 6.0f * U, side * 19.0f * U, 0.55f * U, 13.8f * U, 0.28f * U, 0.78f, 0.05f, 0.08f, alpha * 0.75f);
	}

	private static void drawOuterWingVeins(VertexConsumer vc, Matrix4f mat, float side, float pulse) {
		float alpha = 0.74f * pulse;
		// Main outer leading-edge glowing artery
		drawVeinRibbon(vc, mat, 0.0f, 0.5f * U, 0.6f * U, side * 23.0f * U, 0.5f * U, 0.8f * U, 0.42f * U, 0.96f, 0.10f, 0.14f, alpha);
		drawVeinRibbon(vc, mat, 0.0f, -0.5f * U, 0.6f * U, side * 23.0f * U, -0.5f * U, 0.8f * U, 0.38f * U, 0.92f, 0.08f, 0.12f, alpha * 0.92f);
		// 3 radiating crimson veins along wing-fingers (both dorsal & ventral faces)
		float[] fingerX = {5.8f, 13.3f, 20.8f};
		float[] fingerZ = {19.2f, 20.8f, 18.0f};
		for (int i = 0; i < 3; i++) {
			float fx = side * fingerX[i] * U;
			float fz = fingerZ[i] * U;
			drawVeinRibbon(vc, mat, fx, 0.5f * U, 1.0f * U, fx, 0.5f * U, fz, 0.34f * U, 0.98f, 0.12f, 0.16f, alpha);
			drawVeinRibbon(vc, mat, fx, -0.5f * U, 1.0f * U, fx, -0.5f * U, fz, 0.34f * U, 0.98f, 0.12f, 0.16f, alpha);
		}
	}

	private static void drawBreathAura(VertexConsumer vc, Matrix4f mat, float age, float pulse) {
		float flare = 0.85f + Mth.sin(age * 0.95f) * 0.18f;
		float z0 = -5.5f * U;
		float z1 = -24.0f * U * flare;
		float r0 = 1.6f * U;
		float r1 = 5.2f * U * flare;
		// Expanding 4-sided dark-crimson plasma breath cone erupting forward from jaw
		for (int i = 0; i < 4; i++) {
			float ang0 = age * 0.25f + (float) (i * Math.PI * 0.5);
			float ang1 = ang0 + (float) (Math.PI * 0.5);
			float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
			float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
			quad2(vc, mat,
					c0 * r0, -1.0f * U + s0 * r0, z0,
					c1 * r0, -1.0f * U + s1 * r0, z0,
					c1 * r1, -1.0f * U + s1 * r1, z1,
					c0 * r1, -1.0f * U + s0 * r1, z1,
					1.0f, 0.14f, 0.18f, 0.78f * pulse,
					0.12f, 0.02f, 0.06f, 0.0f);
		}
		// Inner searing mouth furnace core
		float cr = 2.0f * U * flare;
		quad2(vc, mat, -cr, -1.8f * U, z0, cr, -1.8f * U, z0, cr, 0.8f * U, z0, -cr, 0.8f * U, z0,
				1.0f, 0.75f, 0.72f, 0.92f, 0.95f, 0.10f, 0.14f, 0.88f);
	}

	private static void drawVeinRibbon(VertexConsumer vc, Matrix4f mat,
									   float x0, float y0, float z0,
									   float x1, float y1, float z1,
									   float halfW, float r, float g, float b, float a) {
		float dx = x1 - x0;
		float dz = z1 - z0;
		float len = Math.max(1.0E-4f, Mth.sqrt(dx * dx + dz * dz));
		float px = (-dz / len) * halfW;
		float pz = (dx / len) * halfW;
		quad2(vc, mat,
				x0 - px, y0, z0 - pz,
				x0 + px, y0, z0 + pz,
				x1 + px, y1, z1 + pz,
				x1 - px, y1, z1 - pz,
				r, g, b, a, r * 0.7f, g * 0.5f, b * 0.5f, a * 0.72f);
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
