package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.BuilderShardEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.crystal.EndCrystalModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EndCrystalRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class BuilderShardRenderer extends EntityRenderer<BuilderShardEntity, EndCrystalRenderState> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/boss/builder_shard.png");
	private final EndCrystalModel model;

	public BuilderShardRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new EndCrystalModel(context.bakeLayer(ModelLayers.END_CRYSTAL));
		this.shadowRadius = 0.35f;
	}

	@Override
	public EndCrystalRenderState createRenderState() {
		return new EndCrystalRenderState();
	}

	@Override
	public void extractRenderState(BuilderShardEntity entity, EndCrystalRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.showsBottom = false;
	}

	@Override
	public void submit(EndCrystalRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState cameraState) {
		poseStack.pushPose();
		poseStack.scale(0.65f, 0.72f, 0.65f);
		collector.submitModel(this.model, state, poseStack, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		poseStack.popPose();
		super.submit(state, poseStack, collector, cameraState);
	}
}
