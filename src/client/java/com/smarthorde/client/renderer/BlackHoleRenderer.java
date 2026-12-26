package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.entity.BlackHoleEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders a COLOSSAL 22-block-wide Black Hole Bomb Singularity:
 * - Towering vertical polar plasma jets (±36 blocks!)
 * - Giant pulsing pitch-black event horizon core (7 blocks diameter!)
 * - Triple spinning violet / magenta / blinding-white accretion disks!
 */
public class BlackHoleRenderer extends EntityRenderer<BlackHoleEntity, BlackHoleRenderer.State> {
	public static class State extends EntityRenderState {
		public float age;
	}

	public BlackHoleRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(BlackHoleEntity entity) {
		return false;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(BlackHoleEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.getHoleAge() + partialTick;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float age = state.age;
		float grow = Mth.clamp(age / 12.0f, 0.25f, 1.0f);
		float collapse = age > BlackHoleEntity.TOTAL_TICKS - 10
				? Math.max(0.08f, (BlackHoleEntity.TOTAL_TICKS - age) / 10.0f)
				: 1.0f;
		float pulse = grow * collapse * (1.0f + Mth.sin(age * 0.42f) * 0.12f);

		poseStack.pushPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();

			// 1. Towering vertical polar plasma jets (±36 blocks!)
			drawCylinder(vc, mat, 1.8f * pulse, -36.0f, 36.0f, 12, age * 0.18f, 0.65f, 0.18f, 1.0f, 0.52f);
			drawCylinder(vc, mat, 0.85f * pulse, -36.0f, 36.0f, 10, -age * 0.25f, 1.0f, 0.82f, 1.0f, 0.85f);

			// 2. Giant swirling accretion disks (22-block diameter!)
			drawDisk(vc, mat, 3.6f * pulse, 11.5f * pulse, 0.0f, 28, age * 0.22f, 0.58f, 0.12f, 1.0f, 0.86f);
			drawDisk(vc, mat, 3.2f * pulse, 8.8f * pulse, 0.28f, 24, -age * 0.34f, 1.0f, 0.18f, 0.56f, 0.72f);
			drawDisk(vc, mat, 2.8f * pulse, 5.2f * pulse, 0.0f, 22, age * 0.48f, 1.0f, 0.92f, 1.0f, 0.92f);

			// 3. Giant pitch-black event horizon core (7 blocks diameter!)
			float r = 3.5f * pulse;
			for (int i = 0; i < 6; i++) {
				float a0 = age * 0.12f + i * 0.52f;
				float c = Mth.cos(a0) * r, s = Mth.sin(a0) * r;
				vc.addVertex(mat, -c, -r, -s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
				vc.addVertex(mat, c, -r, s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
				vc.addVertex(mat, c, r, s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
				vc.addVertex(mat, -c, r, -s).setColor(0.03f, 0.0f, 0.08f, 0.98f);

				vc.addVertex(mat, c, -r, s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
				vc.addVertex(mat, -c, -r, -s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
				vc.addVertex(mat, -c, r, -s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
				vc.addVertex(mat, c, r, s).setColor(0.03f, 0.0f, 0.08f, 0.98f);
			}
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
			vc.addVertex(mat, x0, y0, z0).setColor(cr, cg, cb, 0.0f);
			vc.addVertex(mat, x1, y0, z1).setColor(cr, cg, cb, 0.0f);
			vc.addVertex(mat, x1, 0.0f, z1).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x0, 0.0f, z0).setColor(cr, cg, cb, ca);

			vc.addVertex(mat, x0, 0.0f, z0).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x1, 0.0f, z1).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, x1, y1, z1).setColor(cr, cg, cb, 0.0f);
			vc.addVertex(mat, x0, y1, z0).setColor(cr, cg, cb, 0.0f);
		}
	}

	private static void drawDisk(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float yOff, int sides, float rot,
								 float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			vc.addVertex(mat, c0 * rIn, yOff, s0 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c1 * rIn, yOff, s1 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c1 * rOut, yOff, s1 * rOut).setColor(cr * 0.4f, 0.05f, cb, 0.0f);
			vc.addVertex(mat, c0 * rOut, yOff, s0 * rOut).setColor(cr * 0.4f, 0.05f, cb, 0.0f);

			vc.addVertex(mat, c1 * rIn, yOff, s1 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c0 * rIn, yOff, s0 * rIn).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c0 * rOut, yOff, s0 * rOut).setColor(cr * 0.4f, 0.05f, cb, 0.0f);
			vc.addVertex(mat, c1 * rOut, yOff, s1 * rOut).setColor(cr * 0.4f, 0.05f, cb, 0.0f);
		}
	}
}
