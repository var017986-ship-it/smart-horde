package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.entity.SymbioteFxEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Cinema-grade 3D World-Space Ability Renderer for Red, Green, White, and Purple Symbiotes:
 *   0 = RED_BLADE_STORM:   6 massive curving 3D crimson scythe blades + 3 rising blood-tendril spirals!
 *   1 = GREEN_ACID_GLOB:   Multi-layered wobbling 3D emerald toxic orb + comet streak!
 *   2 = GREEN_ACID_POOL:   6 erupting jagged 3D acid crystal spires + bubbling toxic ring!
 *   3 = WHITE_PURIFY_NOVA: Expanding 3D pearlescent-gold dome + sky pillar + 8 crystal chevron shards!
 *   4 = PURPLE_VOID_RIFT:  Spinning jagged 3D violet-black rift vortex + twin shadow-lance claws!
 */
public class SymbioteFxRenderer extends EntityRenderer<SymbioteFxEntity, SymbioteFxRenderer.State> {
	public static class State extends EntityRenderState {
		public int kind = 0;
		public float age = 0.0f;
		public float life = 30.0f;
		public float scale = 1.0f;
		public int flag = 0;
		public Vec3 aimDir = new Vec3(0.0, 0.0, 1.0);
	}

	public SymbioteFxRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
	}

	@Override
	protected boolean affectedByCulling(SymbioteFxEntity entity) {
		return false;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SymbioteFxEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.kind = entity.getKind();
		state.age = entity.getFxAge() + partialTick;
		state.life = Math.max(1.0f, entity.getLife());
		state.scale = entity.getFxScale();
		state.flag = entity.getFlag();
		Vec3 a = entity.getAimDir();
		state.aimDir = a.lengthSqr() < 1.0E-5 ? new Vec3(0.0, 0.0, 1.0) : a.normalize();
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			switch (state.kind) {
				case SymbioteFxEntity.KIND_RED_BLADE_STORM -> drawRedBladeStorm(vc, mat, state);
				case SymbioteFxEntity.KIND_GREEN_ACID_GLOB -> drawGreenAcidGlob(vc, mat, state);
				case SymbioteFxEntity.KIND_GREEN_ACID_POOL -> drawGreenAcidPool(vc, mat, state);
				case SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA -> drawWhitePurifyNova(vc, mat, state);
				default -> drawPurpleVoidRift(vc, mat, state);
			}
		});
		poseStack.popPose();
	}

	/** 0: CARNAGE — 6 massive curving 3D spinning crimson scythe-blades + 3 rising blood-tendril spirals! */
	private static void drawRedBladeStorm(VertexConsumer vc, Matrix4f baseMat, State st) {
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float s = st.scale;
		float env = p < 0.2f ? easeOutCubic(p / 0.2f) : (p > 0.72f ? 1.0f - (p - 0.72f) / 0.28f : 1.0f);
		float radius = Mth.lerp(easeOutCubic(Math.min(1.0f, p * 1.4f)), 1.6f, 5.6f) * s;

		// 6 tilted curving scythe blades sweeping wildly around caster!
		for (int b = 0; b < 6; b++) {
			float tiltX = (b % 3 - 1) * 0.42f;
			float tiltZ = ((b % 2 == 0) ? 1.0f : -1.0f) * 0.28f;
			float spin = st.age * (0.48f + (b % 2) * 0.14f) + b * (float) (Math.PI * 2.0 / 6.0);
			float yOff = ((b % 3) - 1) * 0.48f * s;
			Matrix4f m = new Matrix4f(baseMat).translate(0.0f, yOff, 0.0f).rotateX(tiltX).rotateZ(tiltZ).rotateY(spin);

			int segs = 12;
			float arcSpan = 1.45f;
			for (int i = 0; i < segs; i++) {
				float f0 = i / (float) segs;
				float f1 = (i + 1) / (float) segs;
				float a0 = f0 * arcSpan;
				float a1 = f1 * arcSpan;
				float rIn0 = radius * (0.52f + f0 * 0.30f);
				float rOut0 = radius * (1.06f - Math.abs(f0 - 0.45f) * 0.32f);
				float rIn1 = radius * (0.52f + f1 * 0.30f);
				float rOut1 = radius * (1.06f - Math.abs(f1 - 0.45f) * 0.32f);
				float al = env * (1.0f - f0 * 0.35f) * 0.94f;
				float al1 = env * (1.0f - f1 * 0.35f) * 0.94f;

				float c0 = Mth.cos(a0), sn0 = Mth.sin(a0);
				float c1 = Mth.cos(a1), sn1 = Mth.sin(a1);
				// Deep crimson inner blade crescent
				quad2(vc, m,
						c0 * rIn0, 0.08f, sn0 * rIn0, c1 * rIn1, 0.08f, sn1 * rIn1,
						c1 * rOut1, 0.0f, sn1 * rOut1, c0 * rOut0, 0.0f, sn0 * rOut0,
						0.68f, 0.04f, 0.08f, al * 0.72f, 1.0f, 0.14f, 0.22f, al1 * 0.95f);
				// Blinding white-crimson razor cutting edge!
				float rEdge0 = rOut0 + 0.36f * s * (1.0f - f0 * 0.45f);
				float rEdge1 = rOut1 + 0.36f * s * (1.0f - f1 * 0.45f);
				quad2(vc, m,
						c0 * rOut0, 0.0f, sn0 * rOut0, c1 * rOut1, 0.0f, sn1 * rOut1,
						c1 * rEdge1, -0.05f, sn1 * rEdge1, c0 * rEdge0, -0.05f, sn0 * rEdge0,
						1.0f, 0.24f, 0.30f, al, 1.0f, 0.92f, 0.94f, al1 * 0.96f);
			}
		}

		// 3 rising helical blood-tendril spiral ribbons
		for (int h = 0; h < 3; h++) {
			float phase = h * 2.094f + st.age * 0.36f;
			int steps = 16;
			for (int i = 0; i < steps; i++) {
				float t0 = i / (float) steps;
				float t1 = (i + 1) / (float) steps;
				float a0 = phase + t0 * 4.5f;
				float a1 = phase + t1 * 4.5f;
				float rr0 = radius * (0.28f + t0 * 0.65f);
				float rr1 = radius * (0.28f + t1 * 0.65f);
				float y0 = -0.8f * s + t0 * 3.8f * s;
				float y1 = -0.8f * s + t1 * 3.8f * s;
				float al = env * (1.0f - t0 * 0.5f) * 0.85f;
				quad2(vc, baseMat,
						Mth.cos(a0) * rr0, y0, Mth.sin(a0) * rr0,
						Mth.cos(a1) * rr1, y1, Mth.sin(a1) * rr1,
						Mth.cos(a1) * rr1, y1 + 0.32f * s, Mth.sin(a1) * rr1,
						Mth.cos(a0) * rr0, y0 + 0.32f * s, Mth.sin(a0) * rr0,
						0.95f, 0.12f, 0.16f, al, 0.55f, 0.02f, 0.06f, al * 0.4f);
			}
		}
	}

	/** 1: TOXIN GLOB — Layered wobbling 3D emerald toxic slime orb + trailing comet streak! */
	private static void drawGreenAcidGlob(VertexConsumer vc, Matrix4f baseMat, State st) {
		float s = st.scale * 0.85f;
		float wobble = 1.0f + Mth.sin(st.age * 0.9f) * 0.14f;
		Matrix4f m = new Matrix4f(baseMat).rotateY(st.age * 0.35f).rotateX(st.age * 0.27f);

		// Outer bubbling translucent toxic slime shell
		drawSphere(vc, m, 0.58f * s * wobble, 8, 6, 0.08f, 0.72f, 0.18f, 0.65f, st.age * 0.5f, 0.12f);
		// Middle bright emerald layer
		drawSphere(vc, m, 0.38f * s, 8, 5, 0.22f, 0.98f, 0.32f, 0.88f, -st.age * 0.6f, 0.06f);
		// Blinding lime-yellow inner core!
		drawSphere(vc, m, 0.22f * s, 6, 4, 0.86f, 1.0f, 0.38f, 0.98f, 0.0f, 0.0f);

		// Trailing acid streak cone along -aimDir
		Vec3 back = st.aimDir.scale(-1.9 * s);
		Vec3 up = Math.abs(st.aimDir.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 side = st.aimDir.cross(up).normalize().scale(0.30 * s);
		Vec3 perp = st.aimDir.cross(side).normalize().scale(0.30 * s);
		quad2(vc, baseMat,
				(float) -side.x, (float) -side.y, (float) -side.z,
				(float) side.x, (float) side.y, (float) side.z,
				(float) back.x, (float) back.y, (float) back.z,
				(float) back.x, (float) back.y, (float) back.z,
				0.40f, 1.0f, 0.35f, 0.82f, 0.10f, 0.55f, 0.15f, 0.0f);
		quad2(vc, baseMat,
				(float) -perp.x, (float) -perp.y, (float) -perp.z,
				(float) perp.x, (float) perp.y, (float) perp.z,
				(float) back.x, (float) back.y, (float) back.z,
				(float) back.x, (float) back.y, (float) back.z,
				0.40f, 1.0f, 0.35f, 0.82f, 0.10f, 0.55f, 0.15f, 0.0f);
	}

	/** 2: TOXIN POOL — 6 erupting jagged 3D emerald crystal spires + bubbling toxic dome ring! */
	private static void drawGreenAcidPool(VertexConsumer vc, Matrix4f baseMat, State st) {
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float s = st.scale;
		float rise = st.age < 8.0f ? easeOutCubic(st.age / 8.0f) : 1.0f;
		float melt = p > 0.78f ? 1.0f - (p - 0.78f) / 0.22f : 1.0f;
		float env = rise * melt;
		if (env <= 0.02f) return;

		// 6 erupting jagged crystal spires fanning outward from the acid pool!
		for (int i = 0; i < 6; i++) {
			float a = i * (float) (Math.PI * 2.0 / 6.0) + 0.35f;
			float dist = (1.55f + (i % 2) * 1.15f) * s;
			float h = (2.1f + (i % 3) * 0.85f) * s * env * (0.94f + Mth.sin(st.age * 0.25f + i) * 0.08f);
			float bw = (0.42f + (i % 2) * 0.14f) * s * (0.85f + melt * 0.15f);
			float tilt = 0.24f + (i % 2) * 0.18f;

			Matrix4f m = new Matrix4f(baseMat)
					.translate(Mth.cos(a) * dist, 0.0f, Mth.sin(a) * dist)
					.rotateY(-a + (float) Math.PI * 0.5f)
					.rotateX(tilt);
			drawCrystalSpire(vc, m, bw, h, env);
		}

		// Bubbling glowing toxic dome ring hugging the ground (r = 3.5 * s)!
		float ringR = 3.5f * s * (0.65f + 0.35f * rise);
		drawRing(vc, baseMat, 0.15f, ringR, 0.14f, 28, st.age * 0.07f, 0.16f, 0.92f, 0.26f, 0.72f * melt);
		drawRing(vc, baseMat, ringR * 0.72f, ringR + 0.45f * s, 0.22f, 28, -st.age * 0.11f, 0.65f, 1.0f, 0.30f, 0.88f * melt);

		// 3 rising expanding toxic vapor rings!
		for (int k = 0; k < 3; k++) {
			float rp = ((st.age * 0.045f + k * 0.333f) % 1.0f);
			float rr = Mth.lerp(rp, 0.8f, 3.6f) * s;
			float ry = 0.25f + rp * 2.4f * s;
			drawRing(vc, baseMat, Math.max(0.1f, rr - 0.38f), rr + 0.38f, ry, 24, st.age * 0.1f + k, 0.42f, 1.0f, 0.35f, (1.0f - rp) * 0.65f * melt);
		}
	}

	private static void drawCrystalSpire(VertexConsumer vc, Matrix4f mat, float bw, float h, float alpha) {
		float sides = 5.0f;
		for (int i = 0; i < 5; i++) {
			float a0 = (float) (Math.PI * 2.0 * i / sides);
			float a1 = (float) (Math.PI * 2.0 * (i + 1) / sides);
			float x0 = Mth.cos(a0) * bw, z0 = Mth.sin(a0) * bw;
			float x1 = Mth.cos(a1) * bw, z1 = Mth.sin(a1) * bw;
			quad2(vc, mat, x0, 0.0f, z0, x1, 0.0f, z1, 0.0f, h, 0.0f, 0.0f, h, 0.0f,
					0.06f, 0.48f, 0.14f, alpha * 0.86f, 0.78f, 1.0f, 0.40f, alpha * 0.96f);
		}
	}

	/** 3: ANTI-VENOM — Expanding 3D pearlescent-gold hemisphere dome + sky beam pillar + 8 crystal shards! */
	private static void drawWhitePurifyNova(VertexConsumer vc, Matrix4f baseMat, State st) {
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float s = st.scale;
		float fade = p < 0.15f ? easeOutCubic(p / 0.15f) : (1.0f - easeInCubic((p - 0.15f) / 0.85f));
		float domeR = Mth.lerp(easeOutCubic(Math.min(1.0f, p * 1.15f)), 0.5f, 7.8f) * s;

		// 1. Expanding pearlescent-gold hemisphere dome!
		int segs = 18;
		int rings = 7;
		for (int r = 0; r < rings; r++) {
			float phi0 = (float) (Math.PI * 0.5 * r / rings);
			float phi1 = (float) (Math.PI * 0.5 * (r + 1) / rings);
			float y0 = Mth.sin(phi0) * domeR, rr0 = Mth.cos(phi0) * domeR;
			float y1 = Mth.sin(phi1) * domeR, rr1 = Mth.cos(phi1) * domeR;
			for (int i = 0; i < segs; i++) {
				float a0 = st.age * 0.05f + (float) (Math.PI * 2.0 * i / segs);
				float a1 = st.age * 0.05f + (float) (Math.PI * 2.0 * (i + 1) / segs);
				float c0 = Mth.cos(a0), sn0 = Mth.sin(a0);
				float c1 = Mth.cos(a1), sn1 = Mth.sin(a1);
				boolean goldBand = (r % 2 == 0);
				float cr = 1.0f;
				float cg = goldBand ? 0.96f : 0.98f;
				float cb = goldBand ? 0.72f : 1.0f;
				quad2(vc, baseMat,
						c0 * rr0, y0, sn0 * rr0, c1 * rr0, y0, sn1 * rr0,
						c1 * rr1, y1, sn1 * rr1, c0 * rr1, y1, sn0 * rr1,
						cr, cg, cb, fade * 0.52f, 1.0f, 1.0f, 0.95f, fade * 0.34f);
			}
		}

		// 2. Vertical purifying sky-pillar beam (18 blocks high!)
		float pillarH = 18.0f * s;
		float pillarR = (1.35f * (1.0f - p * 0.55f) + 0.25f) * s;
		drawCylinder(vc, baseMat, pillarR, 0.0f, pillarH, 12, st.age * 0.14f, 1.0f, 0.98f, 0.86f, fade * 0.72f);
		drawCylinder(vc, baseMat, pillarR * 0.52f, 0.0f, pillarH, 10, -st.age * 0.2f, 1.0f, 1.0f, 1.0f, fade * 0.92f);

		// 3 rising sky-rings around the pillar!
		for (int k = 0; k < 3; k++) {
			float rp = ((p * 1.4f + k * 0.3f) % 1.0f);
			float ry = rp * pillarH * 0.85f;
			float rr = (1.4f + rp * 3.8f) * s;
			drawRing(vc, baseMat, rr - 0.55f, rr + 0.55f, ry, 24, st.age * 0.15f + k, 1.0f, 0.90f, 0.55f, fade * (1.0f - rp) * 0.88f);
		}

		// 8 orbiting gold-white crystalline feather/chevron shards blasting outward!
		for (int i = 0; i < 8; i++) {
			float a = i * (float) (Math.PI * 2.0 / 8.0) + st.age * 0.16f;
			float dist = Mth.lerp(easeOutCubic(p), 1.0f, 7.2f) * s;
			float sy = (1.1f + easeOutCubic(p) * 3.2f + Mth.sin(st.age * 0.35f + i) * 0.45f) * s;
			Matrix4f m = new Matrix4f(baseMat)
					.translate(Mth.cos(a) * dist, sy, Mth.sin(a) * dist)
					.rotateY(-a)
					.rotateZ(0.65f + st.age * 0.22f);
			float sh = 1.15f * s * (1.0f - p * 0.3f);
			float sw = 0.28f * s;
			quad2(vc, m, 0, sh, 0, sw, 0, 0, 0, -sh * 0.45f, 0, -sw, 0, 0,
					1.0f, 0.95f, 0.60f, fade * 0.96f, 1.0f, 1.0f, 1.0f, fade * 0.96f);
		}
	}

	/** 4: PHANTOM — Spinning jagged 3D violet-black rift vortex + twin shadow-lance claws! */
	private static void drawPurpleVoidRift(VertexConsumer vc, Matrix4f baseMat, State st) {
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float s = st.scale;
		float open = p < 0.18f ? easeOutCubic(p / 0.18f) : (p > 0.72f ? 1.0f - (p - 0.72f) / 0.28f : 1.0f);
		if (open <= 0.02f) return;

		Matrix4f m = new Matrix4f(baseMat).mul(buildBasis(st.aimDir, new Vec3(0.0, 1.0, 0.0)));

		// Inner dark void star-core + swirling violet lightning arms!
		float coreR = 1.65f * s * open;
		int arms = 10;
		for (int i = 0; i < arms; i++) {
			float a0 = st.age * 0.26f + i * (float) (Math.PI * 2.0 / arms);
			float a1 = a0 + 0.44f;
			float tipR = coreR * (1.42f + (i % 2) * 0.35f);
			// Outer jagged violet blade-arm
			quad2(vc, m,
					Mth.cos(a0) * 0.2f, Mth.sin(a0) * 0.2f, 0.0f,
					Mth.cos(a1) * coreR * 0.7f, Mth.sin(a1) * coreR * 0.7f, 0.08f,
					Mth.cos(a0 + 0.22f) * tipR, Mth.sin(a0 + 0.22f) * tipR, -0.05f,
					Mth.cos(a0) * coreR * 0.55f, Mth.sin(a0) * coreR * 0.55f, 0.04f,
					0.58f, 0.14f, 0.96f, open * 0.92f, 0.96f, 0.72f, 1.0f, open * 0.88f);
			// Inner obsidian dark core petal
			quad2(vc, m,
					0.0f, 0.0f, -0.02f,
					Mth.cos(a0) * coreR * 0.72f, Mth.sin(a0) * coreR * 0.72f, 0.02f,
					Mth.cos(a1) * coreR * 0.72f, Mth.sin(a1) * coreR * 0.72f, 0.02f,
					0.0f, 0.0f, -0.02f,
					0.05f, 0.01f, 0.10f, open * 0.96f, 0.32f, 0.06f, 0.55f, open * 0.85f);
		}

		// Swirling magenta-white rim rings in XY portal plane
		Matrix4f ringM = new Matrix4f(m).rotateX((float) (Math.PI * 0.5));
		drawRing(vc, ringM, coreR * 0.88f, coreR * 1.24f, 0.0f, 24, st.age * 0.32f, 0.92f, 0.55f, 1.0f, open * 0.90f);
		drawRing(vc, ringM, coreR * 1.20f, coreR * 1.56f, 0.1f, 20, -st.age * 0.24f, 0.45f, 0.08f, 0.88f, open * 0.72f);

		// Destination vortex (flag == 1): twin 3D shadow-lance claws slashing straight forward + echo rings!
		if (st.flag == 1 && st.age <= 18.0f) {
			float sp = Mth.clamp(st.age / 14.0f, 0.0f, 1.0f);
			float slashZ = easeOutCubic(sp) * 4.8f * s;
			float sal = (1.0f - sp) * 0.95f;
			for (int side = -1; side <= 1; side += 2) {
				float ox = side * (0.72f - sp * 0.32f) * s;
				Matrix4f lm = new Matrix4f(m).translate(ox, 0.0f, slashZ * 0.35f).rotateZ(side * 0.38f);
				float lLen = 3.8f * s * (0.6f + sp * 0.5f);
				quad2(vc, lm,
						-0.28f * s, 0.0f, 0.0f,
						0.28f * s, 0.0f, 0.0f,
						0.0f, 0.0f, lLen,
						0.0f, 0.0f, lLen,
						0.12f, 0.02f, 0.28f, sal, 0.96f, 0.74f, 1.0f, sal);
				quad2(vc, lm,
						0.0f, -0.35f * s, 0.0f,
						0.0f, 0.35f * s, 0.0f,
						0.0f, 0.0f, lLen * 1.12f,
						0.0f, 0.0f, lLen * 1.12f,
						0.68f, 0.16f, 1.0f, sal, 1.0f, 0.92f, 1.0f, sal);
			}
			// 2 flickering void echo rings shooting forward!
			for (int k = 0; k < 2; k++) {
				float ep = Mth.clamp((st.age - k * 4.0f) / 14.0f, 0.0f, 1.0f);
				if (ep <= 0.0f || ep >= 1.0f) continue;
				Matrix4f em = new Matrix4f(m).translate(0.0f, 0.0f, ep * 3.6f * s).rotateX((float) (Math.PI * 0.5));
				float er = (1.1f + ep * 2.4f) * s;
				drawRing(vc, em, er - 0.32f, er + 0.22f, 0.0f, 20, st.age * 0.35f, 0.85f, 0.42f, 1.0f, (1.0f - ep) * 0.85f);
			}
		}
	}

	private static void drawSphere(VertexConsumer vc, Matrix4f mat, float baseR, int segs, int rings,
								   float cr, float cg, float cb, float ca, float wobblePhase, float wobbleAmp) {
		for (int r = 0; r < rings; r++) {
			float p0 = (float) (-Math.PI * 0.5 + Math.PI * r / rings);
			float p1 = (float) (-Math.PI * 0.5 + Math.PI * (r + 1) / rings);
			for (int i = 0; i < segs; i++) {
				float t0 = (float) (Math.PI * 2.0 * i / segs);
				float t1 = (float) (Math.PI * 2.0 * (i + 1) / segs);
				float w00 = 1.0f + wobbleAmp * Mth.sin(wobblePhase + r * 2.1f + i * 1.7f);
				float w10 = 1.0f + wobbleAmp * Mth.sin(wobblePhase + r * 2.1f + (i + 1) * 1.7f);
				float w01 = 1.0f + wobbleAmp * Mth.sin(wobblePhase + (r + 1) * 2.1f + i * 1.7f);
				float w11 = 1.0f + wobbleAmp * Mth.sin(wobblePhase + (r + 1) * 2.1f + (i + 1) * 1.7f);

				float y00 = Mth.sin(p0) * baseR * w00, rr00 = Mth.cos(p0) * baseR * w00;
				float y10 = Mth.sin(p0) * baseR * w10, rr10 = Mth.cos(p0) * baseR * w10;
				float y01 = Mth.sin(p1) * baseR * w01, rr01 = Mth.cos(p1) * baseR * w01;
				float y11 = Mth.sin(p1) * baseR * w11, rr11 = Mth.cos(p1) * baseR * w11;

				quad2(vc, mat,
						Mth.cos(t0) * rr00, y00, Mth.sin(t0) * rr00,
						Mth.cos(t1) * rr10, y10, Mth.sin(t1) * rr10,
						Mth.cos(t1) * rr11, y11, Mth.sin(t1) * rr11,
						Mth.cos(t0) * rr01, y01, Mth.sin(t0) * rr01,
						cr, cg, cb, ca, cr, cg, cb, ca * 0.9f);
			}
		}
	}

	private static void drawCylinder(VertexConsumer vc, Matrix4f mat, float r, float y0, float y1, int sides, float rot,
									 float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float x0 = Mth.cos(a0) * r, z0 = Mth.sin(a0) * r;
			float x1 = Mth.cos(a1) * r, z1 = Mth.sin(a1) * r;
			quad2(vc, mat, x0, y0, z0, x1, y0, z1, x1, y1, z1, x0, y1, z0, cr, cg, cb, ca, cr, cg, cb, 0.0f);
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
					cr, cg, cb, ca, cr, cg, cb, 0.0f);
		}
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

	private static Matrix4f buildBasis(Vec3 fwd, Vec3 upHint) {
		Vec3 f = fwd.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : fwd.normalize();
		Vec3 uh = upHint.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 1.0, 0.0) : upHint.normalize();
		Vec3 r = uh.cross(f);
		if (r.lengthSqr() < 1.0E-5) r = new Vec3(1.0, 0.0, 0.0).cross(f);
		r = r.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : r.normalize();
		Vec3 u = f.cross(r).normalize();
		return new Matrix4f(
				(float) r.x, (float) r.y, (float) r.z, 0.0f,
				(float) u.x, (float) u.y, (float) u.z, 0.0f,
				(float) f.x, (float) f.y, (float) f.z, 0.0f,
				0.0f, 0.0f, 0.0f, 1.0f
		);
	}

	private static float easeOutCubic(float t) {
		float u = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - u * u * u;
	}

	private static float easeInCubic(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c * c * c;
	}
}
