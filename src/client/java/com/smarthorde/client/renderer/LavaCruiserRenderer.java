package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.LavaCruiserModel;
import com.smarthorde.entity.LavaCruiserEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class LavaCruiserRenderer extends MobRenderer<LavaCruiserEntity, LavaCruiserModel.State, LavaCruiserModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/lava_cruiser.png");

	public LavaCruiserRenderer(EntityRendererProvider.Context context) {
		super(context, new LavaCruiserModel(LavaCruiserModel.createBodyLayer().bakeRoot()), 1.35f);
	}

	@Override
	public LavaCruiserModel.State createRenderState() {
		return new LavaCruiserModel.State();
	}

	@Override
	public void extractRenderState(LavaCruiserEntity entity, LavaCruiserModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.recoil = entity.getRecoilTicks();
	}

	@Override
	public Identifier getTextureLocation(LavaCruiserModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(LavaCruiserModel.State state, PoseStack poseStack) {
		poseStack.scale(1.18f, 1.18f, 1.18f);
	}
}
