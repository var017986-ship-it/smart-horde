package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.ZombieScientistModel;
import com.smarthorde.entity.ZombieScientistEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class ZombieScientistRenderer extends MobRenderer<ZombieScientistEntity, ZombieScientistModel.State, ZombieScientistModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/zombie_scientist.png");
	private static final Identifier EYES_TEX = SmartHordeMod.id("textures/entity/zombie_scientist_eyes.png");

	public ZombieScientistRenderer(EntityRendererProvider.Context context) {
		super(context, new ZombieScientistModel(ZombieScientistModel.createBodyLayer().bakeRoot()), 0.85f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
							   ZombieScientistModel.State state, float yRot, float xRot) {
				collector.order(1).submitModel(
						this.getParentModel(),
						state,
						poseStack,
						RenderTypes.eyes(EYES_TEX),
						0x00F000F0,
						OverlayTexture.NO_OVERLAY,
						state.outlineColor
				);
			}
		});
	}

	@Override
	protected void scale(ZombieScientistModel.State state, PoseStack poseStack) {
		poseStack.scale(0.98f, 0.98f, 0.98f);
	}

	@Override
	public ZombieScientistModel.State createRenderState() {
		return new ZombieScientistModel.State();
	}

	@Override
	public void extractRenderState(ZombieScientistEntity entity, ZombieScientistModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.actionState = entity.getActionState();
		state.walkPos = entity.walkAnimation.position(partialTick);
		state.walkSpeed = entity.walkAnimation.speed(partialTick);
	}

	@Override
	public Identifier getTextureLocation(ZombieScientistModel.State state) {
		return TEXTURE;
	}
}
