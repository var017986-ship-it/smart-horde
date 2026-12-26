package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SilverSurferModel;
import com.smarthorde.entity.boss.SilverSurferEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class SilverSurferRenderer extends MobRenderer<SilverSurferEntity, SilverSurferModel.State, SilverSurferModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/silver_surfer.png");

	public SilverSurferRenderer(EntityRendererProvider.Context context) {
		super(context, new SilverSurferModel(SilverSurferModel.createBodyLayer().bakeRoot()), 0.85f);
	}

	@Override
	public SilverSurferModel.State createRenderState() {
		return new SilverSurferModel.State();
	}

	@Override
	public void extractRenderState(SilverSurferEntity entity, SilverSurferModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public Identifier getTextureLocation(SilverSurferModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(SilverSurferModel.State state, PoseStack poseStack) {
		poseStack.scale(1.38f, 1.38f, 1.38f);
	}

	@Override
	public void submit(SilverSurferModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		super.submit(state, poseStack, collector, camera);
		// Shimmering white-silver cosmic wake strip right under the surfboard!
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
		float len = 2.0f + Mth.sin(state.age * 0.6f) * 0.4f;
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			emitWake(vc, mat, -0.45f, 0.22f, 0.9f, 0.45f, 0.22f, 0.9f + len);
		});
		poseStack.popPose();
	}

	private static void emitWake(VertexConsumer vc, Matrix4f mat, float x0, float y, float z0, float x1, float y1, float z1) {
		vc.addVertex(mat, x0, y, z0).setColor(0.88f, 0.95f, 1.0f, 0.72f);
		vc.addVertex(mat, x1, y, z0).setColor(0.88f, 0.95f, 1.0f, 0.72f);
		vc.addVertex(mat, x1 * 0.25f, y1, z1).setColor(0.65f, 0.85f, 1.0f, 0.0f);
		vc.addVertex(mat, x0 * 0.25f, y1, z1).setColor(0.65f, 0.85f, 1.0f, 0.0f);
	}
}
