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
 * Renders the 5x COLOSSAL Orbital Laser Cannon Strike straight down from the Moon!
 * - Lock-on (0..60t): Spinning 25-block crimson-cyan target rings + targeting laser from y+300
 * - Fire (60..185t): MASSIVE 28-block-wide outer plasma halo (r=14), 20-block cyan sheath (r=10),
 *                    12-block blinding white-gold core (r=6), 4 slamming shock rings & corona!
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
		return false;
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
			float topY = 300.0f;
			float botY = -28.0f;

			if (age < OrbitalBeamEntity.LOCK_TICKS) {
				float progress = age / (float) OrbitalBeamEntity.LOCK_TICKS;
				float sightRad = 0.6f + progress * 0.8f;
				drawCylinder(vc, mat, sightRad, 0.0f, topY, 12, age * 0.1f, 1.0f, 0.15f + progress * 0.55f, 0.25f + progress * 0.7f, 0.78f);
				float outerRing = 25.0f * (1.0f - progress * 0.15f);
				float innerRing = 14.0f * (1.0f - progress * 0.25f);
				drawRing(vc, mat, outerRing, outerRing + 1.4f, 0.28f, 32, age * 0.08f, 1.0f, 0.18f, 0.22f, 0.88f);
				drawRing(vc, mat, innerRing, innerRing + 0.9f, 0.35f, 28, -age * 0.14f, 0.20f, 0.90f, 1.0f, 0.82f);
				return;
			}

			float scale;
			if (age < OrbitalBeamEntity.LOCK_TICKS + 6.0f) {
				scale = (age - OrbitalBeamEntity.LOCK_TICKS) / 6.0f;
			} else if (age > OrbitalBeamEntity.FIRE_END_TICKS) {
				scale = Math.max(0.0f, 1.0f - (age - OrbitalBeamEntity.FIRE_END_TICKS) / 25.0f);
			} else {
				scale = 1.0f + Mth.sin(age * 1.1f) * 0.08f;
			}
			if (scale <= 0.01f) return;

			// 1. Blinding white-gold inner core (12 blocks diameter!)
			drawCylinder(vc, mat, 6.0f * scale, botY, topY, 16, age * 0.12f, 1.0f, 0.98f, 0.92f, 0.96f);
			// 2. Electric cyan plasma mid-sheath (20 blocks diameter!)
			drawCylinder(vc, mat, 10.0f * scale, botY, topY, 16, -age * 0.16f, 0.15f, 0.88f, 1.0f, 0.56f);
			// 3. Colossal outer violet-blue plasma halo (28 blocks diameter!)
			drawCylinder(vc, mat, 14.0f * scale, botY, topY, 18, age * 0.08f, 0.44f, 0.20f, 1.0f, 0.34f);

			// 4. 4 downward-slamming energy shock rings racing down the sky pillar!
			for (int k = 0; k < 4; k++) {
				float phase = ((age * 3.6f + k * 27.0f) % 108.0f);
				float ry = 108.0f - phase;
				float rr = (16.0f + (1.0f - ry / 108.0f) * 10.0f) * scale;
				drawRing(vc, mat, rr - 1.6f, rr + 1.6f, ry, 28, age * 0.18f, 0.45f, 0.95f, 1.0f, 0.72f);
			}

			// 5. Blazing ground plasma corona flare (radius 28 blocks!)
			drawRing(vc, mat, 0.4f, 28.0f * scale, 0.45f, 32, age * 0.1f, 0.35f, 0.92f, 1.0f, 0.68f);
			drawRing(vc, mat, 0.2f, 17.5f * scale, 0.65f, 24, -age * 0.14f, 1.0f, 0.98f, 0.94f, 0.85f);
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
