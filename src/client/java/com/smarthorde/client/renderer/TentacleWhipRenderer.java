package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.projectile.TentacleWhipEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws a huge articulated Kraken tentacle (12 tapered 3D links with the mottled, sucker-lined
 * Kraken texture) arcing from just in front of the player's hand to the grabbed victim.
 * The tentacle is thin at the hand, bulges in the middle and coils around the victim.
 */
public class TentacleWhipRenderer extends EntityRenderer<TentacleWhipEntity, TentacleWhipRenderer.State> {
	private static final Identifier KRAKEN_TEX = SmartHordeMod.id("textures/entity/kraken/kraken.png");
	private final ModelPart segment;

	public static class State extends EntityRenderState {
		public Vec3 startRel = Vec3.ZERO;
		public Vec3 endRel = Vec3.ZERO;
		public boolean valid = false;
		public float age = 0.0f;
	}

	public TentacleWhipRenderer(EntityRendererProvider.Context context) {
		super(context);
		MeshDefinition mesh = new MeshDefinition();
		// Kraken's sucker-lined arm UV region: texOffs(69, 34), 5x5x16
		mesh.getRoot().addOrReplaceChild(
				"seg",
				CubeListBuilder.create().texOffs(69, 34).addBox(-2.5f, -2.5f, -8.0f, 5, 5, 16),
				PartPose.ZERO
		);
		this.segment = LayerDefinition.create(mesh, 128, 128).bakeRoot().getChild("seg");
	}

	/** The entity sits on the player and the tentacle spans far away: never frustum-cull it. */
	@Override
	protected boolean affectedByCulling(TentacleWhipEntity entity) {
		return false;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TentacleWhipEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Entity owner = entity.level().getEntity(entity.getOwnerEntityId());
		Entity target = entity.level().getEntity(entity.getTargetEntityId());
		state.age = entity.tickCount + partialTick;
		if (owner == null || target == null) {
			state.valid = false;
			return;
		}
		Vec3 base = entity.getPosition(partialTick);
		Vec3 look = owner.getViewVector(partialTick);
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		flat = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize();
		// Start a bit in front of and below the eyes so the root doesn't block the player's view.
		Vec3 hand = owner.getPosition(partialTick).add(0.0, 0.85, 0.0).add(flat.scale(0.9));
		Vec3 end = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.55, 0.0);
		state.startRel = hand.subtract(base);
		state.endRel = end.subtract(base);
		state.valid = true;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!state.valid) {
			return;
		}
		int links = 12;
		Vec3 p0 = state.startRel;
		Vec3 p2 = state.endRel;
		double span = p2.subtract(p0).length();
		// Arching, writhing control point.
		Vec3 p1 = p0.add(p2).scale(0.5).add(
				Mth.sin(state.age * 0.7f) * 0.55,
				1.4 + Math.min(2.2, span * 0.30),
				Mth.cos(state.age * 0.7f) * 0.55
		);

		for (int i = 0; i < links; i++) {
			float t0 = i / (float) links;
			float t1 = (i + 1) / (float) links;
			Vec3 a = bezier(p0, p1, p2, t0);
			Vec3 b = bezier(p0, p1, p2, t1);
			Vec3 center = a.add(b).scale(0.5);
			Vec3 dir = b.subtract(a);
			float segLen = (float) Math.max(0.12, dir.length());
			float yaw = (float) Math.atan2(dir.x, dir.z);
			float horiz = (float) Math.hypot(dir.x, dir.z);
			float pitch = (float) -Math.atan2(dir.y, horiz);

			// Thin at the hand, thick belly in the middle, coiling tip around the victim.
			float tm = (t0 + t1) * 0.5f;
			float thick = 1.3f + 1.4f * Mth.sin(tm * (float) Math.PI);

			poseStack.pushPose();
			poseStack.translate(center.x, center.y, center.z);
			poseStack.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch));
			poseStack.scale(thick, thick, segLen * 1.18f);
			collector.submitModelPart(
					this.segment,
					poseStack,
					RenderTypes.entitySolid(KRAKEN_TEX),
					0x00F000F0,
					OverlayTexture.NO_OVERLAY,
					null
			);
			poseStack.popPose();
		}
	}

	private static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, float t) {
		float inv = 1.0f - t;
		return p0.scale(inv * inv).add(p1.scale(2.0f * inv * t)).add(p2.scale(t * t));
	}
}
