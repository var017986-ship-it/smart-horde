package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.BackroomsStalkerModel;
import com.smarthorde.entity.meme.BackroomsStalkerEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class BackroomsStalkerRenderer extends MobRenderer<BackroomsStalkerEntity, LivingEntityRenderState, BackroomsStalkerModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/meme/backrooms_stalker.png");
	private static final Identifier EYES_TEXTURE = SmartHordeMod.id("textures/entity/meme/backrooms_stalker_eyes.png");

	public BackroomsStalkerRenderer(EntityRendererProvider.Context context) {
		super(context, new BackroomsStalkerModel(BackroomsStalkerModel.createBodyLayer().bakeRoot()), 0.35f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight, LivingEntityRenderState state, float yRot, float xRot) {
				collector.submitModel(
						this.getParentModel(),
						state,
						poseStack,
						RenderTypes.eyes(EYES_TEXTURE),
						0x00F000F0,
						OverlayTexture.NO_OVERLAY,
						-1,
						null,
						state.outlineColor
				);
			}
		});
	}

	@Override
	public LivingEntityRenderState createRenderState() {
		return new LivingEntityRenderState();
	}

	@Override
	public Identifier getTextureLocation(LivingEntityRenderState state) {
		return TEXTURE;
	}

	@Override
	protected void scale(LivingEntityRenderState state, PoseStack poseStack) {
		poseStack.scale(1.12f, 1.25f, 1.12f); // ~3.6 blocks tall!
	}
}
