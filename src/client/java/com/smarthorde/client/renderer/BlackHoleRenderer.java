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
 * Dynamically scales the 3D Black Hole core, triple accretion disks, and polar plasma jets
 * directly with the entity's REAL uncapped eaten mass (DATA_RADIUS)!
 */
public class BlackHoleRenderer extends EntityRenderer<BlackHoleEntity, BlackHoleRenderer.State> {
	public static class State extends EntityRenderState {
		public float age;
		public float radius;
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
		state.radius = Math.max(3.5f, entity.getCoreRadius());
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float age = state.age;
		float baseR = state.radius;
		float collapse = age > BlackHoleEntity.TOTAL_TICKS - 20
				? Math.max(0.08f, (BlackHoleEntity.TOTAL_TICKS - age) / 20.0f)
				: 1.0f;
		float r = baseR * collapse * (1.0f + Mth.sin(age * 0.35f) * 0.06f);
		float jetH = r * 7.5f;

		poseStack.pushPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();

			// 1. Towering vertical polar plasma jets scaled with mass!
			drawCylinder(vc, mat, r * 0.42f, -jetH, jetH, 12, age * 0.18f, 0.65f, 0.16f, 1.0f, 0.54f);
			drawCylinder(vc, mat, r * 0.20f, -jetH, jetH, 10, -age * 0.26f, 1.0f, 0.85f, 1.0f, 0.88f);

			// 2. Triple swirling accretion disks scaled dynamically to 6.2× core radius!
			drawDisk(vc, mat, r * 1.02f, r * 3.15f, 0.0f, 32, age * 0.20f, 0.58f, 0.10f, 1.0f, 0.88f);
			drawDisk(vc, mat, r * 0.92f, r * 2.35f, r * 0.06f, 28, -age * 0.32f, 1.0f, 0.16f, 0.55f, 0.74f);
			drawDisk(vc, mat, r * 0.85f, r * 1.48f, 0.0f, 24, age * 0.44f, 1.0f, 0.94f, 1.0f, 0.94f);

			// 3. Giant pitch-black event horizon core!
			for (int i = 0; i < 6; i++) {
				float a0 = age * 0.12f + i * 0.52f;
				float c = Mth.cos(a0) * r, s = Mth.sin(a0) * r;
				vc.addVertex(mat, -c, -r, -s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
				vc.addVertex(mat, c, -r, s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
				vc.addVertex(mat, c, r, s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
				vc.addVertex(mat, -c, r, -s).setColor(0.02f, 0.0f, 0.06f, 0.99f);

				vc.addVertex(mat, c, -r, s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
				vc.addVertex(mat, -c, -r, -s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
				vc.addVertex(mat, -c, r, -s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
				vc.addVertex(mat, c, r, s).setColor(0.02f, 0.0f, 0.06f, 0.99f);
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
