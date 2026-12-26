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
 * Renders a dramatic pulsing 3D Black Hole core surrounded by twin spinning violet accretion rings!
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
		float pulse = age > BlackHoleEntity.TOTAL_TICKS - 10
				? Math.max(0.1f, (BlackHoleEntity.TOTAL_TICKS - age) / 10.0f)
				: 1.0f + Mth.sin(age * 0.45f) * 0.14f;

		poseStack.pushPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Outer violet accretion disk (tilted slightly)
			drawDisk(vc, mat, 1.3f * pulse, 4.4f * pulse, 0.0f, 22, age * 0.28f, 0.62f, 0.18f, 1.0f, 0.85f);
			drawDisk(vc, mat, 0.8f * pulse, 2.9f * pulse, 0.12f, 18, -age * 0.42f, 0.92f, 0.45f, 1.0f, 0.72f);
			// Dark pulsing singularity cube core
			float r = 1.15f * pulse;
			drawCoreOcta(vc, mat, r, age * 0.18f, 0.05f, 0.01f, 0.12f, 0.96f);
		});
		poseStack.popPose();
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

	private static void drawCoreOcta(VertexConsumer vc, Matrix4f mat, float r, float rot,
									 float cr, float cg, float cb, float ca) {
		float[][] pts = {
				{r, 0, 0}, {-r, 0, 0}, {0, r, 0}, {0, -r, 0}, {0, 0, r}, {0, 0, -r}
		};
		for (int i = 0; i < 3; i++) {
			float a0 = rot + i * 1.05f;
			float c = Mth.cos(a0) * r, s = Mth.sin(a0) * r;
			vc.addVertex(mat, -c, -r, -s).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c, -r, s).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c, r, s).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, -c, r, -s).setColor(cr, cg, cb, ca);
		}
		// Simple bright purple ring at core equator
		drawDisk(vc, mat, r * 0.85f, r * 1.35f, 0.0f, 16, -rot * 2.0f, 0.95f, 0.72f, 1.0f, 0.95f);
	}
}
