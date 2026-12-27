package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.entity.WebLineEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Gorgeous 3D Braided Web Rope, Starburst Anchor Splat & Hard-Pin Spider Cocoon Renderer (v2.1.0)!
 */
public class WebLineRenderer extends EntityRenderer<WebLineEntity, WebLineRenderer.State> {
	public static class State extends EntityRenderState {
		public int mode;
		public int colorHex;
		public float age;
		public boolean ownerValid;
		public Vec3 startRel = Vec3.ZERO;
		public Vec3 anchorRel = Vec3.ZERO;
		public Vec3 normal = new Vec3(0.0, 1.0, 0.0);
		public boolean targetValid;
		public Vec3 targetCenterRel = Vec3.ZERO;
		public float targetW = 0.7f;
		public float targetH = 1.8f;
	}

	public WebLineRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	protected boolean affectedByCulling(WebLineEntity entity) {
		return false;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WebLineEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.mode = entity.getMode();
		state.colorHex = entity.getColorHex();
		state.age = entity.getWebAge() + partialTick;

		Vec3 base = entity.getPosition(partialTick);
		Vec3 anchor = entity.getAnchorPos();
		state.anchorRel = anchor.subtract(base);
		state.normal = entity.getWallNormal();

		Entity owner = entity.level().getEntity(entity.getOwnerEntityId());
		if (owner != null) {
			Vec3 look = owner.getViewVector(partialTick);
			Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
			if (right.lengthSqr() < 1.0E-4) right = new Vec3(1.0, 0.0, 0.0);
			else right = right.normalize();
			Vec3 up = right.cross(look).normalize();
			Minecraft mc = Minecraft.getInstance();
			boolean fp = (mc.player != null && mc.player.getId() == owner.getId() && mc.options.getCameraType().isFirstPerson());
			Vec3 wrist = fp
					? owner.getEyePosition(partialTick).add(right.scale(0.42)).add(up.scale(-0.24)).add(look.scale(0.48))
					: owner.position().add(0.0, owner.getBbHeight() * 0.62, 0.0).add(right.scale(0.32)).add(look.scale(0.28));
			state.startRel = wrist.subtract(base);
			state.ownerValid = true;
		} else {
			state.ownerValid = false;
		}

		Entity target = entity.level().getEntity(entity.getTargetEntityId());
		if (target instanceof LivingEntity le) {
			state.targetCenterRel = le.getPosition(partialTick).add(0.0, le.getBbHeight() * 0.5, 0.0).subtract(base);
			state.targetW = Math.max(0.45f, le.getBbWidth());
			state.targetH = Math.max(0.7f, le.getBbHeight());
			state.targetValid = true;
		} else {
			state.targetValid = false;
		}
	}

	@Override
	public void submit(State st, PoseStack ps, SubmitNodeCollector col, CameraRenderState camera) {
		float cr = ((st.colorHex >> 16) & 0xFF) / 255.0f;
		float cg = ((st.colorHex >> 8) & 0xFF) / 255.0f;
		float cb = (st.colorHex & 0xFF) / 255.0f;
		Vec3 n = st.normal.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 1.0, 0.0) : st.normal.normalize();

		ps.pushPose();
		col.submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();

			if (st.mode == WebLineEntity.MODE_SWING && st.ownerValid) {
				// 1. Braided 3-strand glistening 3D silk cable (wrist -> solid anchor!)
				drawBraidedCable(vc, mat, st.startRel, st.anchorRel, 0.055f, st.age, cr, cg, cb, 0.94f);
				// 2. 3D Starburst sticky web-splat flat on the block face!
				drawWebSplat(vc, mat, st.anchorRel, n, 0.95f, cr, cg, cb, 0.85f);
				return;
			}

			// MODE_PIN: initial shot cable + wrapped 3D cocoon + 6 taut anchor cables nailed to wall/floor!
			if (st.targetValid) {
				if (st.ownerValid && st.age < 7.0f) {
					drawBraidedCable(vc, mat, st.startRel, st.targetCenterRel, 0.068f, st.age * 1.8f, cr, cg, cb, 0.95f);
				}

				Vec3 t1 = Math.abs(n.y) < 0.85 ? new Vec3(-n.z, 0.0, n.x).normalize() : new Vec3(1.0, 0.0, 0.0);
				Vec3 t2 = n.cross(t1).normalize();

				// Wrapped 3D helical cocoon bands tightly around victim!
				float rX = st.targetW * 0.68f;
				float rY = st.targetH * 0.56f;
				for (int ring = 0; ring < 7; ring++) {
					float fy = -0.78f + ring * 0.26f;
					float rx = rX * (0.72f + 0.36f * Mth.cos(fy * 1.3f));
					float yy = st.targetH * 0.5f * fy;
					float tilt = Mth.sin(ring * 1.7f) * 0.24f;
					drawCocoonBand(vc, mat, st.targetCenterRel, rx, yy, tilt, cr, cg, cb, 0.88f);
				}
				// Diagonal criss-cross X silk straps pinning torso tight
				for (int s = 0; s < 4; s++) {
					float ang = s * (float) (Math.PI * 0.5);
					Vec3 side = new Vec3(Mth.cos(ang), 0.0, Mth.sin(ang));
					Vec3 top = st.targetCenterRel.add(side.scale(rX * 0.6)).add(0.0, rY * 0.82, 0.0);
					Vec3 bot = st.targetCenterRel.add(side.scale(-rX * 0.6)).add(0.0, -rY * 0.82, 0.0);
					drawRibbonSegment(vc, mat, top, bot, 0.065f, cr, cg, cb, 0.92f);
				}

				// 6 taut anchor cables stretching from the cocoon straight into the wall/floor splats!
				float splatRadius = Math.max(1.35f, Math.max(st.targetW, st.targetH) * 0.95f);
				for (int k = 0; k < 6; k++) {
					float a = k * (float) (Math.PI * 2.0 / 6.0) + 0.22f;
					Vec3 radial = t1.scale(Mth.cos(a)).add(t2.scale(Mth.sin(a)));
					Vec3 wallPt = st.anchorRel.add(radial.scale(splatRadius));
					Vec3 bodyPt = st.targetCenterRel.add(radial.scale(rX * 0.72));
					drawRibbonSegment(vc, mat, bodyPt, wallPt, 0.07f, cr, cg, cb, 0.92f);
					drawWebSplat(vc, mat, wallPt, n, 0.42f, cr, cg, cb, 0.86f);
				}
				// Giant center sticky splat behind victim
				drawWebSplat(vc, mat, st.anchorRel, n, splatRadius * 1.15f, cr, cg, cb, 0.80f);
			}
		});
		ps.popPose();
	}

	private static void drawBraidedCable(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float r, float age,
										 float cr, float cg, float cb, float ca) {
		Vec3 dir = b.subtract(a);
		double len = dir.length();
		if (len < 0.05) return;
		Vec3 f = dir.scale(1.0 / len);
		Vec3 u = Math.abs(f.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
		Vec3 right = f.cross(u).normalize();
		Vec3 up = right.cross(f).normalize();

		int segs = Math.min(24, Math.max(8, (int) (len * 1.2)));
		Vec3 prevCore = a;
		for (int i = 1; i <= segs; i++) {
			float t = i / (float) segs;
			// Slight organic sag in middle of taut cable
			float sag = Mth.sin(t * (float) Math.PI) * Math.min(0.45f, (float) len * 0.02f);
			Vec3 cur = a.lerp(b, t).add(0.0, -sag, 0.0);
			drawRibbonSegment(vc, mat, prevCore, cur, r * 1.15f, cr, cg, cb, ca);
			// 2 thin twisting glistening silk strands braiding around the core!
			for (int s = 0; s < 2; s++) {
				float p0 = (t - 1.0f / segs) * 14.0f + s * (float) Math.PI + age * 0.25f;
				float p1 = t * 14.0f + s * (float) Math.PI + age * 0.25f;
				float amp = r * 1.55f;
				Vec3 s0 = prevCore.add(right.scale(Mth.cos(p0) * amp)).add(up.scale(Mth.sin(p0) * amp));
				Vec3 s1 = cur.add(right.scale(Mth.cos(p1) * amp)).add(up.scale(Mth.sin(p1) * amp));
				drawRibbonSegment(vc, mat, s0, s1, r * 0.65f, 1.0f, 1.0f, 1.0f, ca * 0.85f);
			}
			prevCore = cur;
		}
	}

	private static void drawCocoonBand(VertexConsumer vc, Matrix4f mat, Vec3 c, float r, float yOff, float tilt,
									   float cr, float cg, float cb, float ca) {
		int sides = 10;
		for (int i = 0; i < sides; i++) {
			float a0 = i * (float) (Math.PI * 2.0 / sides);
			float a1 = (i + 1) * (float) (Math.PI * 2.0 / sides);
			Vec3 p0 = c.add(Mth.cos(a0) * r, yOff + Mth.sin(a0) * tilt, Mth.sin(a0) * r);
			Vec3 p1 = c.add(Mth.cos(a1) * r, yOff + Mth.sin(a1) * tilt, Mth.sin(a1) * r);
			drawRibbonSegment(vc, mat, p0, p1, 0.068f, cr, cg, cb, ca);
		}
	}

	private static void drawWebSplat(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 normal, float rad,
									 float cr, float cg, float cb, float ca) {
		Vec3 t1 = Math.abs(normal.y) < 0.85 ? new Vec3(-normal.z, 0.0, normal.x).normalize() : new Vec3(1.0, 0.0, 0.0);
		Vec3 t2 = normal.cross(t1).normalize();
		Vec3 offC = center.add(normal.scale(0.05));
		int spokes = 8;
		for (int i = 0; i < spokes; i++) {
			float a0 = i * (float) (Math.PI * 2.0 / spokes);
			float a1 = (i + 1) * (float) (Math.PI * 2.0 / spokes);
			Vec3 d0 = t1.scale(Mth.cos(a0)).add(t2.scale(Mth.sin(a0)));
			Vec3 d1 = t1.scale(Mth.cos(a1)).add(t2.scale(Mth.sin(a1)));
			drawRibbonSegment(vc, mat, offC, offC.add(d0.scale(rad)), 0.048f, cr, cg, cb, ca);
			drawRibbonSegment(vc, mat, offC.add(d0.scale(rad * 0.55f)), offC.add(d1.scale(rad * 0.55f)), 0.036f, cr, cg, cb, ca * 0.85f);
			drawRibbonSegment(vc, mat, offC.add(d0.scale(rad * 0.88f)), offC.add(d1.scale(rad * 0.88f)), 0.028f, cr, cg, cb, ca * 0.65f);
		}
	}

	private static void drawRibbonSegment(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float halfW,
										  float cr, float cg, float cb, float ca) {
		Vec3 d = b.subtract(a);
		if (d.lengthSqr() < 1.0E-6) return;
		Vec3 f = d.normalize();
		Vec3 ref = Math.abs(f.y) < 0.9 ? new Vec3(0.0, 1.0, 0.0) : new Vec3(1.0, 0.0, 0.0);
		Vec3 s1 = f.cross(ref).normalize().scale(halfW);
		Vec3 s2 = f.cross(s1).normalize().scale(halfW);
		quadBoth(vc, mat, a.subtract(s1), a.add(s1), b.add(s1), b.subtract(s1), cr, cg, cb, ca);
		quadBoth(vc, mat, a.subtract(s2), a.add(s2), b.add(s2), b.subtract(s2), cr, cg, cb, ca * 0.9f);
	}

	private static void quadBoth(VertexConsumer vc, Matrix4f mat, Vec3 v0, Vec3 v1, Vec3 v2, Vec3 v3,
								 float r, float g, float b, float a) {
		vc.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, b, a);
		vc.addVertex(mat, (float) v1.x, (float) v1.y, (float) v1.z).setColor(r, g, b, a);
		vc.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, b, a);
		vc.addVertex(mat, (float) v3.x, (float) v3.y, (float) v3.z).setColor(r, g, b, a);

		vc.addVertex(mat, (float) v3.x, (float) v3.y, (float) v3.z).setColor(r, g, b, a);
		vc.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, b, a);
		vc.addVertex(mat, (float) v1.x, (float) v1.y, (float) v1.z).setColor(r, g, b, a);
		vc.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, b, a);
	}
}
