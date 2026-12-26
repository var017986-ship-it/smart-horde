package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.LimbMechModel;
import com.smarthorde.entity.LimbMechEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class LimbMechRenderer extends MobRenderer<LimbMechEntity, LimbMechModel.State, LimbMechModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/limb_mech.png");

	public LimbMechRenderer(EntityRendererProvider.Context context) {
		super(context, new LimbMechModel(LimbMechModel.createBodyLayer().bakeRoot()), 1.45f);
	}

	@Override
	public LimbMechModel.State createRenderState() {
		return new LimbMechModel.State();
	}

	@Override
	public void extractRenderState(LimbMechEntity entity, LimbMechModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.boatMode = entity.isBoatMode();
		state.crushing = entity.isCrushing();
		state.age = entity.tickCount + partialTick;
		Minecraft mc = Minecraft.getInstance();
		state.firstPersonPilot = mc.player != null
				&& entity.getFirstPassenger() == mc.player
				&& mc.options.getCameraType().isFirstPerson();
	}

	@Override
	public Identifier getTextureLocation(LimbMechModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(LimbMechModel.State state, PoseStack poseStack) {
		poseStack.scale(1.48f, 1.48f, 1.48f);
	}

	@Override
	public void submit(LimbMechModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		if (!state.boatMode) {
			return;
		}
		// Twin blazing cyan-orange rear hydrojet thruster cones!
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
		float len = 1.65f + Mth.sin(state.age * 1.9f) * 0.35f;
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			for (int side = -1; side <= 1; side += 2) {
				emitJet(vc, mat, side * 1.15f, 0.72f, 2.05f, len);
			}
		});
		poseStack.popPose();
	}

	private static void emitJet(VertexConsumer vc, Matrix4f mat, float cx, float cy, float z0, float len) {
		int sides = 8;
		float r0 = 0.28f;
		for (int i = 0; i < sides; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / sides);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / sides);
			vc.addVertex(mat, cx + Mth.cos(a0) * r0, cy + Mth.sin(a0) * r0, z0).setColor(0.25f, 0.90f, 1.0f, 0.85f);
			vc.addVertex(mat, cx + Mth.cos(a1) * r0, cy + Mth.sin(a1) * r0, z0).setColor(0.25f, 0.90f, 1.0f, 0.85f);
			vc.addVertex(mat, cx, cy, z0 + len).setColor(0.1f, 0.55f, 1.0f, 0.0f);
			vc.addVertex(mat, cx, cy, z0 + len).setColor(0.1f, 0.55f, 1.0f, 0.0f);
		}
	}
}
