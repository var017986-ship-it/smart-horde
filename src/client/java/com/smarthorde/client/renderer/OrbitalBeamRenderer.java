package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.entity.OrbitalBeamEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders the COLOSSAL Orbital Laser Cannon Strike straight down from the Moon!
 * - Lock-on (0..60t): Spinning crimson-cyan target rings on ground + thin targeting laser from y+260
 * - Fire (60..160t): MASSIVE 11-block-wide outer cyan/violet plasma column + 5.2-block blinding white core
 *                    + 3 downward-slamming energy shock rings + blazing ground corona!
 */
public class OrbitalBeamRenderer extends EntityRenderer<OrbitalBeamEntity, OrbitalBeamRenderer.State> {
	public static class State extends EntityRenderState {
		public float age;
	}

	public OrbitalBeamRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(OrbitalBeamEntity entity) {
		return false; // Never frustum-cull a 260-block sky laser!
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(OrbitalBeamEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.getBeamAge() + partialTick;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float age = state.age;
		poseStack.pushPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float topY = 260.0f;
			float botY = -14.0f;

			if (age < OrbitalBeamEntity.LOCK_TICKS) {
				// Phase 1: Crimson/Cyan orbital target lock laser + 2 spinning target rings on ground
				float progress = age / (float) OrbitalBeamEntity.LOCK_TICKS;
				float sightRad = 0.25f + progress * 0.45f;
				drawCylinder(vc, mat, sightRad, 0.0f, topY, 10, age * 0.1f, 1.0f, 0.15f + progress * 0.55f, 0.25f + progress * 0.7f, 0.72f);
				float outerRing = 10.5f * (1.0f - progress * 0.22f);
				float innerRing = 5.5f * (1.0f - progress * 0.30f);
				drawRing(vc, mat, outerRing, outerRing + 0.65f, 0.22f, 24, age * 0.08f, 1.0f, 0.18f, 0.22f, 0.85f);
				drawRing(vc, mat, innerRing, innerRing + 0.45f, 0.28f, 24, -age * 0.14f, 0.20f, 0.90f, 1.0f, 0.80f);
				return;
			}

			// Phase 2 & 3: COLOSSAL ORBITAL ANNIHILATION BEAM!
			float scale;
			if (age < OrbitalBeamEntity.LOCK_TICKS + 6.0f) {
				scale = (age - OrbitalBeamEntity.LOCK_TICKS) / 6.0f;
			} else if (age > OrbitalBeamEntity.FIRE_END_TICKS) {
				scale = Math.max(0.0f, 1.0f - (age - OrbitalBeamEntity.FIRE_END_TICKS) / 20.0f);
			} else {
				scale = 1.0f + Mth.sin(age * 1.1f) * 0.09f;
			}
			if (scale <= 0.01f) return;

			// 1. Blinding white-cyan inner core (5.2 blocks diameter!)
			drawCylinder(vc, mat, 2.65f * scale, botY, topY, 12, age * 0.12f, 0.95f, 0.98f, 1.0f, 0.96f);
			// 2. Electric cyan plasma mid-sheath (8.2 blocks diameter!)
			drawCylinder(vc, mat, 4.10f * scale, botY, topY, 12, -age * 0.18f, 0.15f, 0.86f, 1.0f, 0.58f);
			// 3. Colossal outer violet-blue plasma halo (11.5 blocks diameter!)
			drawCylinder(vc, mat, 5.75f * scale, botY, topY, 14, age * 0.09f, 0.42f, 0.22f, 1.0f, 0.34f);

			// 4. 3 downward-slamming energy rings racing along the sky beam!
			for (int k = 0; k < 3; k++) {
				float phase = ((age * 2.8f + k * 28.0f) % 84.0f);
				float ry = 84.0f - phase;
				float rr = (6.2f + (1.0f - ry / 84.0f) * 3.8f) * scale;
				drawRing(vc, mat, rr - 0.9f, rr + 0.9f, ry, 20, age * 0.2f, 0.45f, 0.95f, 1.0f, 0.72f);
			}

			// 5. Blazing ground plasma corona flare (radius 14 blocks!)
			drawRing(vc, mat, 0.2f, 13.5f * scale, 0.35f, 24, age * 0.1f, 0.35f, 0.92f, 1.0f, 0.65f);
			drawRing(vc, mat, 0.1f, 8.2f * scale, 0.50f, 20, -age * 0.15f, 1.0f, 1.0f, 1.0f, 0.85f);
		});
		poseStack.popPose();
	}

	private static void drawCylinder(VertexConsumer vc, Matrix4f mat, float r, float y0, float y1, int sides, float rot,
									 float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float x0 = Mth.cos(a0) * r, z0 = Mth.sin(a0) * r;
			float x1 = Mth.cos(a1) * r, z1 = Mth.sin(a1) * r;
			// Draw both front and back faces so the beam looks solid from any angle including inside!
			vc.addVertex(mat, x0, y0, z0).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x1, y0, z1).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x1, y1, z1).setColor(cr, cg, cb, ca * 0.85f);
			vc.addVertex(mat, x0, y1, z0).setColor(cr, cg, cb, ca * 0.85f);

			vc.addVertex(mat, x1, y0, z1).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x0, y0, z0).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x0, y1, z0).setColor(cr, cg, cb, ca * 0.85f);
			vc.addVertex(mat, x1, y1, z1).setColor(cr, cg, cb, ca * 0.85f);
		}
	}

	private static void drawRing(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float y, int sides, float rot,
								 float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			vc.addVertex(mat, c0 * rIn, y, s0 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c1 * rIn, y, s1 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c1 * rOut, y, s1 * rOut).setColor(cr, cg, cb, 0.0f);
			vc.addVertex(mat, c0 * rOut, y, s0 * rOut).setColor(cr, cg, cb, 0.0f);

			vc.addVertex(mat, c1 * rIn, y, s1 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c0 * rIn, y, s0 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c0 * rOut, y, s0 * rOut).setColor(cr, cg, cb, 0.0f);
			vc.addVertex(mat, c1 * rOut, y, s1 * rOut).setColor(cr, cg, cb, 0.0f);
		}
	}
}
