package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.MeteorModel;
import com.smarthorde.entity.MeteorEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

public class MeteorRenderer extends EntityRenderer<MeteorEntity, MeteorModel.State> {
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/meteor.png");
	private static final Identifier GLOW = SmartHordeMod.id("textures/entity/meteor_glow.png");
	private final MeteorModel model;

	public MeteorRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.model = new MeteorModel(MeteorModel.createBodyLayer().bakeRoot());
	}

	@Override
	public MeteorModel.State createRenderState() {
		return new MeteorModel.State();
	}

	@Override
	public void extractRenderState(MeteorEntity entity, MeteorModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.yaw = entity.getYRot();
		state.pitch = entity.getXRot();
	}

	@Override
	public void submit(MeteorModel.State state, PoseStack ps, SubmitNodeCollector col, CameraRenderState cam) {
		ps.pushPose();
		ps.translate(0.0f, 1.5f, 0.0f);
		ps.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.yaw)).rotateX((float) Math.toRadians(state.pitch)));
		this.model.setupAnim(state);
		col.submitModel(this.model, state, ps, RenderTypes.entityCutout(TEX), state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		col.order(1).submitModel(this.model, state, ps, RenderTypes.eyes(GLOW), 0x00F000F0, OverlayTexture.NO_OVERLAY, state.outlineColor);
		ps.popPose();
	}
}