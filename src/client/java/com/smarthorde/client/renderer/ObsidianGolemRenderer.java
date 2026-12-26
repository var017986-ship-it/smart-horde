package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.ObsidianGolemEntity;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renders the giant Obsidian Mega-Golem PLUS a real forged 3D Iron Ship Anchor & Chain
 * spanning from his colossal hand -> anchored player -> seabed anchor!
 */
public class ObsidianGolemRenderer extends MobRenderer<ObsidianGolemEntity, ObsidianGolemRenderer.State, IronGolemModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/obsidian_golem.png");

	private final ModelPart chainLink;
	private final ModelPart anchorModel;

	public static class State extends IronGolemRenderState {
		public boolean anchorActive = false;
		public Vec3 handRel = Vec3.ZERO;
		public Vec3 targetRel = Vec3.ZERO;
		public Vec3 anchorRel = Vec3.ZERO;
		public float age = 0.0f;
	}

	public ObsidianGolemRenderer(EntityRendererProvider.Context context) {
		super(context, new IronGolemModel(context.bakeLayer(ModelLayers.IRON_GOLEM)), 1.15f);

		// Hollow forged iron chain link (oriented along Z axis, scaled to each span)
		MeshDefinition linkMesh = new MeshDefinition();
		PartDefinition lr = linkMesh.getRoot();
		lr.addOrReplaceChild("left", CubeListBuilder.create().texOffs(0, 40).addBox(-2.2f, -0.9f, -6.0f, 1.4f, 1.8f, 12.0f), PartPose.ZERO);
		lr.addOrReplaceChild("right", CubeListBuilder.create().texOffs(0, 40).addBox(0.8f, -0.9f, -6.0f, 1.4f, 1.8f, 12.0f), PartPose.ZERO);
		lr.addOrReplaceChild("front", CubeListBuilder.create().texOffs(0, 40).addBox(-2.2f, -0.9f, 4.6f, 4.4f, 1.8f, 1.4f), PartPose.ZERO);
		lr.addOrReplaceChild("back", CubeListBuilder.create().texOffs(0, 40).addBox(-2.2f, -0.9f, -6.0f, 4.4f, 1.8f, 1.4f), PartPose.ZERO);
		this.chainLink = LayerDefinition.create(linkMesh, 128, 128).bakeRoot();

		// Chunky ~2.8-block-tall 3D Ship Anchor!
		MeshDefinition aMesh = new MeshDefinition();
		PartDefinition ar = aMesh.getRoot();
		// Heavy vertical shank
		ar.addOrReplaceChild("shank", CubeListBuilder.create().texOffs(0, 40).addBox(-3.0f, 0.0f, -3.0f, 6.0f, 38.0f, 6.0f), PartPose.ZERO);
		// Crossbar stock near top
		ar.addOrReplaceChild("stock", CubeListBuilder.create().texOffs(0, 40).addBox(-15.0f, 28.0f, -2.5f, 30.0f, 5.0f, 5.0f), PartPose.ZERO);
		// Heavy curved base crown
		ar.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(0, 40).addBox(-16.0f, 0.0f, -3.5f, 32.0f, 6.0f, 7.0f), PartPose.ZERO);
		// Left & right upturned flukes + broad barbed tips
		ar.addOrReplaceChild("flukeL", CubeListBuilder.create().texOffs(0, 40).addBox(-19.0f, 4.0f, -3.0f, 6.0f, 14.0f, 6.0f), PartPose.ZERO);
		ar.addOrReplaceChild("flukeR", CubeListBuilder.create().texOffs(0, 40).addBox(13.0f, 4.0f, -3.0f, 6.0f, 14.0f, 6.0f), PartPose.ZERO);
		ar.addOrReplaceChild("tipL", CubeListBuilder.create().texOffs(0, 40).addBox(-22.0f, 14.0f, -4.5f, 10.0f, 5.0f, 9.0f), PartPose.ZERO);
		ar.addOrReplaceChild("tipR", CubeListBuilder.create().texOffs(0, 40).addBox(12.0f, 14.0f, -4.5f, 10.0f, 5.0f, 9.0f), PartPose.ZERO);
		// Top shackle ring
		ar.addOrReplaceChild("ringL", CubeListBuilder.create().texOffs(0, 40).addBox(-5.0f, 38.0f, -2.0f, 2.0f, 8.0f, 4.0f), PartPose.ZERO);
		ar.addOrReplaceChild("ringR", CubeListBuilder.create().texOffs(0, 40).addBox(3.0f, 38.0f, -2.0f, 2.0f, 8.0f, 4.0f), PartPose.ZERO);
		ar.addOrReplaceChild("ringT", CubeListBuilder.create().texOffs(0, 40).addBox(-5.0f, 44.0f, -2.0f, 10.0f, 2.5f, 4.0f), PartPose.ZERO);
		this.anchorModel = LayerDefinition.create(aMesh, 128, 128).bakeRoot();
	}

	@Override
	protected boolean affectedByCulling(ObsidianGolemEntity entity) {
		return !entity.isAnchorActive();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(ObsidianGolemEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.attackTicksRemaining = entity.getAttackAnimationTick();
		state.offerFlowerTick = entity.getOfferFlowerTick();
		state.crackiness = entity.getCrackiness();
		state.age = entity.tickCount + partialTick;

		if (entity.isAnchorActive()) {
			Entity target = entity.level().getEntity(entity.getAnchorTargetId());
			BlockPos ap = entity.getAnchorPos();
			if (target != null && !ap.equals(BlockPos.ZERO)) {
				Vec3 base = entity.getPosition(partialTick);
				Vec3 rightVec = Vec3.directionFromRotation(0.0f, entity.getYRot() + 90.0f).scale(1.1);
				state.handRel = new Vec3(rightVec.x, 2.35, rightVec.z);
				state.targetRel = target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.45, 0.0).subtract(base);
				state.anchorRel = Vec3.atBottomCenterOf(ap).add(0.0, 0.2, 0.0).subtract(base);
				state.anchorActive = true;
				return;
			}
		}
		state.anchorActive = false;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		if (!state.anchorActive) {
			return;
		}

		// 1. Massive 3D forged Iron Ship Anchor rising from the ocean floor!
		poseStack.pushPose();
		poseStack.translate(state.anchorRel.x, state.anchorRel.y, state.anchorRel.z);
		float sway = Mth.sin(state.age * 0.14f) * 0.08f;
		poseStack.mulPose(new Matrix4f().rotateY(state.age * 0.02f).rotateZ(sway));
		poseStack.scale(1.15f, 1.15f, 1.15f);
		collector.submitModelPart(
				this.anchorModel,
				poseStack,
				RenderTypes.entitySolid(TEXTURE),
				0x00F000F0,
				OverlayTexture.NO_OVERLAY,
				null
		);
		poseStack.popPose();

		Vec3 anchorRing = state.anchorRel.add(0.0, 3.0, 0.0);

		// 2. Real alternating 3D forged iron chain links:
		//    (a) Golem hand -> trapped player
		//    (b) Trapped player -> heavy seabed ship anchor ring
		renderChainSpan(state.handRel, state.targetRel, poseStack, collector, 1.15f);
		renderChainSpan(state.targetRel, anchorRing, poseStack, collector, 1.35f);

		// 3. Glowing cyan/purple tension seam so the chain reads unmistakably through deep water!
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			drawGlowBeam(vc, mat, state.handRel, state.targetRel, 0.07f, 130, 80, 255, 135);
			drawGlowBeam(vc, mat, state.targetRel, anchorRing, 0.10f, 70, 210, 255, 175);
		});
	}

	private void renderChainSpan(Vec3 from, Vec3 to, PoseStack poseStack, SubmitNodeCollector collector, float thickness) {
		Vec3 diff = to.subtract(from);
		double totalLen = diff.length();
		if (totalLen < 0.25) {
			return;
		}
		int links = Math.max(3, Math.min(36, (int) Math.ceil(totalLen / 0.55)));
		Vec3 dir = diff.scale(1.0 / totalLen);
		float yaw = (float) Math.atan2(dir.x, dir.z);
		float horiz = (float) Math.hypot(dir.x, dir.z);
		float pitch = (float) -Math.atan2(dir.y, horiz);
		float stepLen = (float) (totalLen / links);

		for (int i = 0; i < links; i++) {
			float t = (i + 0.5f) / links;
			Vec3 pt = from.add(diff.scale(t));
			float roll = (i % 2 == 0) ? 0.0f : (float) (Math.PI * 0.5);

			poseStack.pushPose();
			poseStack.translate(pt.x, pt.y, pt.z);
			poseStack.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch).rotateZ(roll));
			poseStack.scale(thickness, thickness, stepLen * 1.65f);
			collector.submitModelPart(
					this.chainLink,
					poseStack,
					RenderTypes.entitySolid(TEXTURE),
					0x00F000F0,
					OverlayTexture.NO_OVERLAY,
					null
			);
			poseStack.popPose();
		}
	}

	private static void drawGlowBeam(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float r, int cr, int cg, int cb, int ca) {
		quad(vc, mat,
				(float) a.x - r, (float) a.y, (float) a.z,
				(float) a.x + r, (float) a.y, (float) a.z,
				(float) b.x + r, (float) b.y, (float) b.z,
				(float) b.x - r, (float) b.y, (float) b.z,
				cr, cg, cb, ca);
		quad(vc, mat,
				(float) a.x, (float) a.y, (float) a.z - r,
				(float) a.x, (float) a.y, (float) a.z + r,
				(float) b.x, (float) b.y, (float) b.z + r,
				(float) b.x, (float) b.y, (float) b.z - r,
				cr, cg, cb, ca);
	}

	private static void quad(VertexConsumer vc, Matrix4f mat,
	                         float x1, float y1, float z1,
	                         float x2, float y2, float z2,
	                         float x3, float y3, float z3,
	                         float x4, float y4, float z4,
	                         int r, int g, int b, int a) {
		vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a);
		vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a);
		vc.addVertex(mat, x3, y3, z3).setColor(r, g, b, a);
		vc.addVertex(mat, x4, y4, z4).setColor(r, g, b, a);
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		poseStack.scale(1.62f, 1.62f, 1.62f);
	}
}
