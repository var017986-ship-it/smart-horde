package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.NukeModel;
import com.smarthorde.entity.projectile.NukeEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

public class NukeRenderer extends EntityRenderer<NukeEntity, NukeRenderer.State> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/nuke.png");
	private final NukeModel model;

	public static class State extends EntityRenderState {
		public float yRot;
		public float xRot;
		public float spin;
	}

	public NukeRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new NukeModel(NukeModel.createBodyLayer().bakeRoot());
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(NukeEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yRot = entity.getYRot();
		state.xRot = entity.getXRot();
		state.spin = (entity.tickCount + partialTick) * 0.22f;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		poseStack.translate(0.0f, 0.35f, 0.0f);
		float yawRad = (float) Math.toRadians(state.yRot);
		float pitchRad = (float) Math.toRadians(state.xRot);
		poseStack.mulPose(new Matrix4f().rotateY(yawRad).rotateX(pitchRad).rotateZ(state.spin));
		poseStack.scale(1.45f, 1.45f, 1.45f);
		collector.submitModel(
				this.model,
				state,
				poseStack,
				RenderTypes.entitySolid(TEXTURE),
				0x00F000F0,
				OverlayTexture.NO_OVERLAY,
				-1,
				null,
				state.outlineColor
		);
		poseStack.popPose();
	}
}
