package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.BlackHoleEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Cinematic Gargantua / Interstellar-style 3D Black Hole Renderer:
 * 1. TRUE OPAQUE pitch-black smooth UV-sphere Event Horizon (swallows ALL light behind it!)
 * 2. Camera-aligned blinding white-gold Photon Ring hugging the silhouette from every angle
 * 3. Camera-aligned Gravitationally Lensed Upper & Lower Arched Halos (true curved-spacetime look!)
 * 4. World-space tilted swirling multi-layer Accretion Disk (white-gold -> fiery orange -> crimson-violet)
 *    with animated spiral turbulence waves!
 * 5. Subtle vertical relativistic polar plasma wisps scaled dynamically to the hole's eaten mass!
 */
public class BlackHoleRenderer extends EntityRenderer<BlackHoleEntity, BlackHoleRenderer.State> {
	private static final Identifier CORE_TEX = SmartHordeMod.id("textures/entity/black_hole_core.png");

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
		float collapse = age > BlackHoleEntity.TOTAL_TICKS - 24
				? Math.max(0.06f, (BlackHoleEntity.TOTAL_TICKS - age) / 24.0f)
				: 1.0f;
		float r = baseR * collapse * (1.0f + Mth.sin(age * 0.28f) * 0.035f);

		// =========================================================================
		// 1. TRUE OPAQUE PITCH-BLACK SMOOTH 3D SPHERE (Event Horizon!)
		//    Uses entitySolid with pure black texture so it completely blocks sky,
		//    terrain, and behind-side disk light — NO additive transparency bug!
		// =========================================================================
		poseStack.pushPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(CORE_TEX), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			int stacks = 16;
			int slices = 28;
			for (int i = 0; i < stacks; i++) {
				float phi0 = (float) (-Math.PI * 0.5 + Math.PI * i / stacks);
				float phi1 = (float) (-Math.PI * 0.5 + Math.PI * (i + 1) / stacks);
				float y0 = Mth.sin(phi0) * r;
				float y1 = Mth.sin(phi1) * r;
				float rc0 = Mth.cos(phi0) * r;
				float rc1 = Mth.cos(phi1) * r;

				for (int j = 0; j < slices; j++) {
					float t0 = (float) (Math.PI * 2.0 * j / slices);
					float t1 = (float) (Math.PI * 2.0 * (j + 1) / slices);
					float c0 = Mth.cos(t0), s0 = Mth.sin(t0);
					float c1 = Mth.cos(t1), s1 = Mth.sin(t1);

					solidVert(vc, mat, c0 * rc0, y0, s0 * rc0, 0.0f, 0.0f);
					solidVert(vc, mat, c0 * rc1, y1, s0 * rc1, 0.0f, 1.0f);
					solidVert(vc, mat, c1 * rc1, y1, s1 * rc1, 1.0f, 1.0f);
					solidVert(vc, mat, c1 * rc0, y0, s1 * rc0, 1.0f, 0.0f);
				}
			}
		});
		poseStack.popPose();

		// =========================================================================
		// 2. CAMERA-BILLBOARDED PHOTON RING + GRAVITATIONAL LENSING HALO ARCHES
		//    Always frames the black silhouette with the iconic Interstellar arc!
		// =========================================================================
		poseStack.pushPose();
		if (camera != null && camera.orientation != null) {
			poseStack.mulPose(new Matrix4f().rotate(camera.orientation));
		}
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Razor-sharp white-gold inner photon ring hugging the black sphere edge
			drawBillboardRing(vc, mat, r * 0.99f, r * 1.14f, 44, age * 0.04f,
					1.0f, 0.97f, 0.86f, 0.98f,
					1.0f, 0.62f, 0.16f, 0.0f);
			// Warm golden gravitational lensing corona halo
			drawBillboardRing(vc, mat, r * 1.02f, r * 1.48f, 44, -age * 0.03f,
					1.0f, 0.78f, 0.34f, 0.62f,
					0.85f, 0.22f, 0.08f, 0.0f);
			// Deep violet cosmic distortion aura outside the halo
			drawBillboardRing(vc, mat, r * 1.25f, r * 1.95f, 40, age * 0.02f,
					0.65f, 0.24f, 0.95f, 0.28f,
					0.25f, 0.04f, 0.55f, 0.0f);
			// Iconic Interstellar upper & lower gravitationally lensed arches!
			drawLensingArch(vc, mat, r * 1.06f, r * 1.68f, 0.0f, 1.0f, 28, age);
			drawLensingArch(vc, mat, r * 1.05f, r * 1.56f, 0.0f, -1.0f, 28, age);
		});
		poseStack.popPose();

		// =========================================================================
		// 3. WORLD-SPACE TILTED SWIRLING ACCRETION DISK (Multi-layer spiral!)
		// =========================================================================
		poseStack.pushPose();
		// Cinematic 14-degree relativistic tilt
		poseStack.mulPose(new Matrix4f().rotateZ(0.24f).rotateX(0.11f));
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Layer A: Blinding white-gold inner plasma stream
			drawSwirlDisk(vc, mat, r * 1.05f, r * 1.65f, 0.0f, 48, age * 0.16f,
					1.0f, 0.96f, 0.80f, 0.95f,
					1.0f, 0.68f, 0.18f, 0.58f, true);
			// Layer B: Fiery solar amber-orange mid disk with spiral turbulence
			drawSwirlDisk(vc, mat, r * 1.52f, r * 2.55f, 0.04f, 48, age * 0.11f,
					1.0f, 0.62f, 0.16f, 0.72f,
					0.92f, 0.24f, 0.10f, 0.36f, true);
			// Layer C: Sweeping outer crimson-violet accretion dust fading into space
			drawSwirlDisk(vc, mat, r * 2.30f, r * 3.55f, -0.04f, 44, -age * 0.07f,
					0.78f, 0.18f, 0.42f, 0.40f,
					0.36f, 0.08f, 0.72f, 0.0f, false);
			// Layer D: Subtle opposing tilted plasma ribbon for rich 3D parallax
			drawSwirlDisk(vc, mat, r * 1.15f, r * 2.10f, 0.12f, 36, age * 0.19f,
					1.0f, 0.84f, 0.48f, 0.35f,
					1.0f, 0.32f, 0.08f, 0.0f, true);
		});
		poseStack.popPose();

		// =========================================================================
		// 4. RELATIVISTIC POLAR PLASMA JETS (subtle tapered beams above & below)
		// =========================================================================
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateZ(0.24f));
		float jetH = r * 5.8f;
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			drawTaperedJet(vc, mat, r * 0.32f, r * 0.04f, r * 0.9f, jetH, 12, age * 0.18f, 0.85f, 0.55f, 1.0f, 0.34f);
			drawTaperedJet(vc, mat, r * 0.32f, r * 0.04f, -r * 0.9f, -jetH, 12, -age * 0.18f, 0.85f, 0.55f, 1.0f, 0.34f);
			drawTaperedJet(vc, mat, r * 0.14f, r * 0.02f, r * 0.9f, jetH * 0.75f, 10, -age * 0.25f, 1.0f, 0.96f, 1.0f, 0.62f);
			drawTaperedJet(vc, mat, r * 0.14f, r * 0.02f, -r * 0.9f, -jetH * 0.75f, 10, age * 0.25f, 1.0f, 0.96f, 1.0f, 0.62f);
		});
		poseStack.popPose();
	}

	private static void solidVert(VertexConsumer vc, Matrix4f mat, float x, float y, float z, float u, float v) {
		vc.addVertex(mat, x, y, z)
				.setColor(0, 0, 0, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(0)
				.setNormal(0.0f, 1.0f, 0.0f);
	}

	private static void drawBillboardRing(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, int sides, float rot,
										  float r0, float g0, float b0, float a0,
										  float r1, float g1, float b1, float a1) {
		for (int i = 0; i < sides; i++) {
			float ang0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float ang1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
			float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);
			// Double-sided XY billboard quad
			vc.addVertex(mat, c0 * rIn, s0 * rIn, 0.0f).setColor(r0, g0, b0, a0);
			vc.addVertex(mat, c1 * rIn, s1 * rIn, 0.0f).setColor(r0, g0, b0, a0);
			vc.addVertex(mat, c1 * rOut, s1 * rOut, 0.0f).setColor(r1, g1, b1, a1);
			vc.addVertex(mat, c0 * rOut, s0 * rOut, 0.0f).setColor(r1, g1, b1, a1);

			vc.addVertex(mat, c1 * rIn, s1 * rIn, 0.0f).setColor(r0, g0, b0, a0);
			vc.addVertex(mat, c0 * rIn, s0 * rIn, 0.0f).setColor(r0, g0, b0, a0);
			vc.addVertex(mat, c0 * rOut, s0 * rOut, 0.0f).setColor(r1, g1, b1, a1);
			vc.addVertex(mat, c1 * rOut, s1 * rOut, 0.0f).setColor(r1, g1, b1, a1);
		}
	}

	private static void drawLensingArch(VertexConsumer vc, Matrix4f mat, float rIn, float rOutBase, float zOff, float ySign, int segs, float age) {
		for (int i = 0; i < segs; i++) {
			float f0 = i / (float) segs;
			float f1 = (i + 1) / (float) segs;
			float ang0 = f0 * (float) Math.PI;
			float ang1 = f1 * (float) Math.PI;

			float bulge0 = Mth.sin(ang0);
			float bulge1 = Mth.sin(ang1);
			float w0 = rIn + (rOutBase - rIn) * (0.28f + 0.72f * bulge0);
			float w1 = rIn + (rOutBase - rIn) * (0.28f + 0.72f * bulge1);

			float x0i = Mth.cos(ang0) * rIn * 1.15f;
			float y0i = Mth.sin(ang0) * rIn * ySign;
			float x0o = Mth.cos(ang0) * w0 * 1.18f;
			float y0o = Mth.sin(ang0) * w0 * ySign;

			float x1i = Mth.cos(ang1) * rIn * 1.15f;
			float y1i = Mth.sin(ang1) * rIn * ySign;
			float x1o = Mth.cos(ang1) * w1 * 1.18f;
			float y1o = Mth.sin(ang1) * w1 * ySign;

			float wave0 = 0.78f + 0.22f * Mth.sin(age * 0.25f + f0 * 9.0f);
			float wave1 = 0.78f + 0.22f * Mth.sin(age * 0.25f + f1 * 9.0f);

			vc.addVertex(mat, x0i, y0i, zOff).setColor(1.0f, 0.90f, 0.62f, 0.85f * bulge0 * wave0);
			vc.addVertex(mat, x1i, y1i, zOff).setColor(1.0f, 0.90f, 0.62f, 0.85f * bulge1 * wave1);
			vc.addVertex(mat, x1o, y1o, zOff).setColor(0.95f, 0.34f, 0.12f, 0.0f);
			vc.addVertex(mat, x0o, y0o, zOff).setColor(0.95f, 0.34f, 0.12f, 0.0f);

			vc.addVertex(mat, x1i, y1i, zOff).setColor(1.0f, 0.90f, 0.62f, 0.85f * bulge1 * wave1);
			vc.addVertex(mat, x0i, y0i, zOff).setColor(1.0f, 0.90f, 0.62f, 0.85f * bulge0 * wave0);
			vc.addVertex(mat, x0o, y0o, zOff).setColor(0.95f, 0.34f, 0.12f, 0.0f);
			vc.addVertex(mat, x1o, y1o, zOff).setColor(0.95f, 0.34f, 0.12f, 0.0f);
		}
	}

	private static void drawSwirlDisk(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float yOff, int sides, float rot,
									  float cr0, float cg0, float cb0, float ca0,
									  float cr1, float cg1, float cb1, float ca1, boolean doppler) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);

			// Animated spiral filaments & subtle relativistic Doppler brightness asymmetry!
			float streak0 = 0.72f + 0.28f * Mth.sin(i * 1.15f + rot * 3.0f);
			float streak1 = 0.72f + 0.28f * Mth.sin((i + 1) * 1.15f + rot * 3.0f);
			float d0 = doppler ? (0.82f + 0.22f * c0) : 1.0f;
			float d1 = doppler ? (0.82f + 0.22f * c1) : 1.0f;

			vc.addVertex(mat, c0 * rIn, yOff, s0 * rIn).setColor(cr0, cg0, cb0, Mth.clamp(ca0 * streak0 * d0, 0.0f, 1.0f));
			vc.addVertex(mat, c1 * rIn, yOff, s1 * rIn).setColor(cr0, cg0, cb0, Mth.clamp(ca0 * streak1 * d1, 0.0f, 1.0f));
			vc.addVertex(mat, c1 * rOut, yOff, s1 * rOut).setColor(cr1, cg1, cb1, Mth.clamp(ca1 * streak1 * d1, 0.0f, 1.0f));
			vc.addVertex(mat, c0 * rOut, yOff, s0 * rOut).setColor(cr1, cg1, cb1, Mth.clamp(ca1 * streak0 * d0, 0.0f, 1.0f));

			vc.addVertex(mat, c1 * rIn, yOff, s1 * rIn).setColor(cr0, cg0, cb0, Mth.clamp(ca0 * streak1 * d1, 0.0f, 1.0f));
			vc.addVertex(mat, c0 * rIn, yOff, s0 * rIn).setColor(cr0, cg0, cb0, Mth.clamp(ca0 * streak0 * d0, 0.0f, 1.0f));
			vc.addVertex(mat, c0 * rOut, yOff, s0 * rOut).setColor(cr1, cg1, cb1, Mth.clamp(ca1 * streak0 * d0, 0.0f, 1.0f));
			vc.addVertex(mat, c1 * rOut, yOff, s1 * rOut).setColor(cr1, cg1, cb1, Mth.clamp(ca1 * streak1 * d1, 0.0f, 1.0f));
		}
	}

	private static void drawTaperedJet(VertexConsumer vc, Matrix4f mat, float rBase, float rTip, float y0, float y1, int sides, float rot,
									   float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			vc.addVertex(mat, c0 * rBase, y0, s0 * rBase).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c1 * rBase, y0, s1 * rBase).setColor(cr, cg, cb, ca);
			vc.addVertex(mat, c1 * rTip, y1, s1 * rTip).setColor(cr, cg, cb, 0.0f);
			vc.addVertex(mat, c0 * rTip, y1, s0 * rTip).setColor(cr, cg, cb, 0.0f);
		}
	}
}
