package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.meme.GigachadZombieEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Custom procedural NON-BLOCKY Dragon Ball Super Saiyan energy aura renderer!
 * Uses raw additive vertex-colored quads via RenderTypes.lightning():
 * - Smooth curving upward flame tongues (inner white-hot core + outer blazing gold corona)
 * - Spiraling ascending energy ribbons
 * - Rippling radial ground shockwave rings
 * - Jagged crackling cyan-white electric arcs
 * - Towering skyward ki beam during the 10-second transformation!
 */
public class GigachadZombieRenderer extends HumanoidMobRenderer<GigachadZombieEntity, GigachadZombieRenderer.State, ZombieModel<GigachadZombieRenderer.State>> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/meme/gigachad_zombie.png");

	public static class State extends ZombieRenderState {
		public boolean ascended;
		public int powerupTicks;
		public float age;
	}

	public GigachadZombieRenderer(EntityRendererProvider.Context context) {
		super(context, new ZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.7f);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(GigachadZombieEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.ascended = entity.isAscended();
		state.powerupTicks = entity.getPowerupTicks();
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		if (state.ascended) {
			float p = state.powerupTicks > 0 ? 1.0f - (state.powerupTicks / (float) GigachadZombieEntity.POWERUP_DURATION_TICKS) : 1.0f;
			float sx = Mth.lerp(p, 1.32f, 2.15f);
			float sy = Mth.lerp(p, 1.22f, 2.05f);
			float sz = Mth.lerp(p, 1.25f, 2.00f);
			if (state.powerupTicks > 0) {
				// Intense power-up muscle shake vibrating faster as breakthrough nears!
				float shake = 0.015f + p * 0.045f;
				poseStack.translate(Mth.sin(state.age * 2.7f) * shake, 0.0f, Mth.cos(state.age * 3.1f) * shake);
			}
			poseStack.scale(sx, sy, sz);
		} else {
			poseStack.scale(1.28f, 1.15f, 1.18f);
		}
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		if (!state.ascended) {
			return;
		}

		final float t = state.age;
		final boolean charging = state.powerupTicks > 0;
		final float p = charging ? 1.0f - (state.powerupTicks / (float) GigachadZombieEntity.POWERUP_DURATION_TICKS) : 1.0f;
		final float height = Mth.lerp(p, 2.5f, 4.6f) + (charging ? p * 1.4f : 0.0f);
		final float baseRadius = Mth.lerp(p, 0.72f, 1.30f) + (charging ? p * 0.45f : 0.0f);

		poseStack.pushPose();
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();

			// 1. Outer blazing golden Super-Saiyan curved flame tongues (20 smooth tapered blades!)
			int outerCount = 20;
			for (int i = 0; i < outerCount; i++) {
				float baseAng = (float) (i * Math.PI * 2.0 / outerCount) + t * 0.03f;
				float wave = Mth.sin(t * 0.42f + i * 1.7f) * 0.5f + 0.5f;
				float bladeH = height * (0.82f + wave * 0.55f);
				float r0 = baseRadius * (0.88f + Mth.cos(t * 0.35f + i) * 0.14f);
				float width = 0.28f + wave * 0.14f;
				float alpha = charging ? (0.28f + p * 0.28f) : 0.32f;
				emitFlameTongue(vc, mat, baseAng, r0, bladeH, width, t * 0.45f + i, 1.0f, 0.76f, 0.08f, alpha);
			}

			// 2. Inner white-hot plasma flame tongues (14 tight intense core blades!)
			int innerCount = 14;
			for (int i = 0; i < innerCount; i++) {
				float baseAng = (float) (i * Math.PI * 2.0 / innerCount) - t * 0.05f;
				float wave = Mth.cos(t * 0.55f + i * 2.1f) * 0.5f + 0.5f;
				float bladeH = height * (0.70f + wave * 0.42f);
				float r0 = baseRadius * 0.62f;
				float width = 0.22f + wave * 0.10f;
				float alpha = charging ? (0.34f + p * 0.32f) : 0.38f;
				emitFlameTongue(vc, mat, baseAng, r0, bladeH, width, -t * 0.5f + i, 1.0f, 0.96f, 0.68f, alpha);
			}

			// 3. Ascending helical energy vortex ribbons (4 smooth spiraling strands!)
			int ribbons = 4;
			int segs = 14;
			for (int r = 0; r < ribbons; r++) {
				float startAng = (float) (r * Math.PI * 0.5) + t * (charging ? 0.18f + p * 0.35f : 0.14f);
				for (int s = 0; s < segs; s++) {
					float f0 = s / (float) segs;
					float f1 = (s + 1) / (float) segs;
					float y0 = 0.08f + f0 * height * 1.15f;
					float y1 = 0.08f + f1 * height * 1.15f;
					float a0 = startAng + f0 * 4.2f;
					float a1 = startAng + f1 * 4.2f;
					float rad0 = baseRadius * (1.15f - f0 * 0.48f);
					float rad1 = baseRadius * (1.15f - f1 * 0.48f);
					float w = 0.14f * (1.0f - f0 * 0.5f);
					float alpha = (1.0f - f0) * (charging ? 0.42f + p * 0.35f : 0.36f);
					emitRibbonSeg(vc, mat, a0, rad0, y0, a1, rad1, y1, w, 1.0f, 0.88f, 0.28f, alpha);
				}
			}

			// 4. Expanding smooth radial ground shockwave rings!
			int ringCount = charging ? 3 : 2;
			for (int k = 0; k < ringCount; k++) {
				float cyc = ((t * (charging ? 0.055f + p * 0.06f : 0.03f) + k / (float) ringCount) % 1.0f);
				float rIn = 0.5f + cyc * (charging ? 2.4f + p * 2.8f : 2.1f);
				float rOut = rIn + 0.28f;
				float y = 0.06f + (charging ? (1.0f - cyc) * 0.18f : 0.02f);
				float alpha = (1.0f - cyc) * (charging ? 0.48f + p * 0.28f : 0.32f);
				emitRing(vc, mat, rIn, rOut, y, 24, 1.0f, 0.86f, 0.22f, alpha);
			}

			// 5. Crackling Super-Saiyan 2 jagged cyan-white electric lightning arcs!
			int boltCount = charging ? 4 + (int) (p * 5) : 4;
			int frame = (int) (t * 0.65f);
			for (int b = 0; b < boltCount; b++) {
				float seed = frame * 13.37f + b * 7.91f;
				float ang = hash(seed) * (float) (Math.PI * 2.0);
				float rad = baseRadius * (0.78f + hash(seed + 1.0f) * 0.45f);
				float bx = Mth.cos(ang) * rad;
				float bz = Mth.sin(ang) * rad;
				float y = 0.3f + hash(seed + 2.0f) * (height * 0.35f);
				for (int seg = 0; seg < 4; seg++) {
					float nx = bx + (hash(seed + seg * 3.1f + 4.0f) - 0.5f) * 0.68f;
					float nz = bz + (hash(seed + seg * 3.1f + 5.0f) - 0.5f) * 0.68f;
					float ny = y + 0.42f + hash(seed + seg * 3.1f + 6.0f) * 0.45f;
					emitBeamQuad(vc, mat, bx, y, bz, nx, ny, nz, 0.045f, 0.62f, 0.90f, 1.0f, charging ? 0.72f : 0.58f);
					bx = nx;
					y = ny;
					bz = nz;
				}
			}

			// 6. Towering skyward Ki Pillar beam during the 10-second power-up climax!
			if (charging && p > 0.2f) {
				float beamP = (p - 0.2f) / 0.8f;
				float beamH = 6.0f + beamP * 14.0f;
				float beamR = baseRadius * (0.55f + beamP * 0.55f) + Mth.sin(t * 1.4f) * 0.09f;
				int sides = 16;
				float alphaBase = beamP * 0.34f;
				for (int s = 0; s < sides; s++) {
					float a0 = (float) (s * Math.PI * 2.0 / sides) + t * 0.08f;
					float a1 = (float) ((s + 1) * Math.PI * 2.0 / sides) + t * 0.08f;
					float x0 = Mth.cos(a0) * beamR;
					float z0 = Mth.sin(a0) * beamR;
					float x1 = Mth.cos(a1) * beamR;
					float z1 = Mth.sin(a1) * beamR;
					vc.addVertex(mat, x0, 0.0f, z0).setColor(1.0f, 0.92f, 0.45f, alphaBase);
					vc.addVertex(mat, x1, 0.0f, z1).setColor(1.0f, 0.92f, 0.45f, alphaBase);
					vc.addVertex(mat, x1 * 0.65f, beamH, z1 * 0.65f).setColor(1.0f, 0.80f, 0.15f, 0.0f);
					vc.addVertex(mat, x0 * 0.65f, beamH, z0 * 0.65f).setColor(1.0f, 0.80f, 0.15f, 0.0f);
				}
			}
		});
		poseStack.popPose();
	}

	private static float hash(float x) {
		float s = Mth.sin(x * 12.9898f) * 43758.5453f;
		return s - Mth.floor(s);
	}

	private static void emitFlameTongue(VertexConsumer vc, Matrix4f mat, float ang, float r0, float h, float w, float phase, float r, float g, float b, float a) {
		float nx = Mth.cos(ang);
		float nz = Mth.sin(ang);
		float tx = -nz;
		float tz = nx;

		int segs = 4;
		for (int s = 0; s < segs; s++) {
			float f0 = s / (float) segs;
			float f1 = (s + 1) / (float) segs;

			// Iconic DBZ curved flare: curves outward around shoulders, narrows to razor flame tip above head!
			float rad0 = r0 + Mth.sin(f0 * (float) Math.PI) * 0.34f - f0 * f0 * 0.58f;
			float rad1 = r0 + Mth.sin(f1 * (float) Math.PI) * 0.34f - f1 * f1 * 0.58f;
			float sw0 = Mth.sin(phase + f0 * 3.0f) * 0.14f * f0;
			float sw1 = Mth.sin(phase + f1 * 3.0f) * 0.14f * f1;
			float w0 = w * (1.0f - f0 * 0.86f);
			float w1 = w * (1.0f - f1 * 0.86f);
			float y0 = 0.05f + f0 * h;
			float y1 = 0.05f + f1 * h;
			float a0 = a * (1.0f - f0 * 0.82f);
			float a1 = a * (1.0f - f1 * 1.0f);

			float cx0 = nx * rad0 + tx * sw0;
			float cz0 = nz * rad0 + tz * sw0;
			float cx1 = nx * rad1 + tx * sw1;
			float cz1 = nz * rad1 + tz * sw1;

			vc.addVertex(mat, cx0 - tx * w0, y0, cz0 - tz * w0).setColor(r, g, b, a0);
			vc.addVertex(mat, cx0 + tx * w0, y0, cz0 + tz * w0).setColor(r, g, b, a0);
			vc.addVertex(mat, cx1 + tx * w1, y1, cz1 + tz * w1).setColor(r, g * 0.88f, b * 0.5f, Math.max(0.0f, a1));
			vc.addVertex(mat, cx1 - tx * w1, y1, cz1 - tz * w1).setColor(r, g * 0.88f, b * 0.5f, Math.max(0.0f, a1));
		}
	}

	private static void emitRibbonSeg(VertexConsumer vc, Matrix4f mat, float a0, float r0, float y0, float a1, float r1, float y1, float halfH, float r, float g, float b, float a) {
		float x0 = Mth.cos(a0) * r0;
		float z0 = Mth.sin(a0) * r0;
		float x1 = Mth.cos(a1) * r1;
		float z1 = Mth.sin(a1) * r1;
		vc.addVertex(mat, x0, y0 - halfH, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1 - halfH, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1 + halfH, z1).setColor(r, g, b, 0.0f);
		vc.addVertex(mat, x0, y0 + halfH, z0).setColor(r, g, b, 0.0f);
	}

	private static void emitRing(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float y, int segs, float r, float g, float b, float a) {
		for (int i = 0; i < segs; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / segs);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			vc.addVertex(mat, c0 * rIn, y, s0 * rIn).setColor(r, g, b, a);
			vc.addVertex(mat, c1 * rIn, y, s1 * rIn).setColor(r, g, b, a);
			vc.addVertex(mat, c1 * rOut, y, s1 * rOut).setColor(r, g * 0.8f, b * 0.4f, 0.0f);
			vc.addVertex(mat, c0 * rOut, y, s0 * rOut).setColor(r, g * 0.8f, b * 0.4f, 0.0f);
		}
	}

	private static void emitBeamQuad(VertexConsumer vc, Matrix4f mat, float x0, float y0, float z0, float x1, float y1, float z1, float halfW, float r, float g, float b, float a) {
		vc.addVertex(mat, x0 - halfW, y0, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x0 + halfW, y0, z0).setColor(r, g, b, a);
		vc.addVertex(mat, x1 + halfW, y1, z1).setColor(1.0f, 1.0f, 1.0f, a);
		vc.addVertex(mat, x1 - halfW, y1, z1).setColor(1.0f, 1.0f, 1.0f, a);
		// Cross plane so lightning reads crisp from every angle!
		vc.addVertex(mat, x0, y0, z0 - halfW).setColor(r, g, b, a);
		vc.addVertex(mat, x0, y0, z0 + halfW).setColor(r, g, b, a);
		vc.addVertex(mat, x1, y1, z1 + halfW).setColor(1.0f, 1.0f, 1.0f, a);
		vc.addVertex(mat, x1, y1, z1 - halfW).setColor(1.0f, 1.0f, 1.0f, a);
	}
}
