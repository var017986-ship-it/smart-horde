package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SilverBoardModel;
import com.smarthorde.entity.SilverBoardEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class SilverBoardRenderer extends MobRenderer<SilverBoardEntity, SilverBoardModel.State, SilverBoardModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/silver_surfer.png");

	public SilverBoardRenderer(EntityRendererProvider.Context context) {
		super(context, new SilverBoardModel(SilverBoardModel.createBodyLayer().bakeRoot()), 0.55f);
	}

	@Override
	public SilverBoardModel.State createRenderState() {
		return new SilverBoardModel.State();
	}

	@Override
	public void extractRenderState(SilverBoardEntity entity, SilverBoardModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public Identifier getTextureLocation(SilverBoardModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(SilverBoardModel.State state, PoseStack poseStack) {
		poseStack.scale(1.18f, 1.18f, 1.18f);
	}

	@Override
	public void submit(SilverBoardModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
		float len = 1.6f + Mth.sin(state.age * 0.7f) * 0.35f;
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			vc.addVertex(mat, -0.42f, 0.14f, 0.85f).setColor(0.90f, 0.96f, 1.0f, 0.75f);
			vc.addVertex(mat, 0.42f, 0.14f, 0.85f).setColor(0.90f, 0.96f, 1.0f, 0.75f);
			vc.addVertex(mat, 0.10f, 0.14f, 0.85f + len).setColor(0.60f, 0.86f, 1.0f, 0.0f);
			vc.addVertex(mat, -0.10f, 0.14f, 0.85f + len).setColor(0.60f, 0.86f, 1.0f, 0.0f);
		});
		poseStack.popPose();
	}
}
