package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.CyborgWolfModel;
import com.smarthorde.entity.CyborgWolfEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class CyborgWolfRenderer extends MobRenderer<CyborgWolfEntity, CyborgWolfModel.State, CyborgWolfModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/cyborg_wolf.png");

	public CyborgWolfRenderer(EntityRendererProvider.Context context) {
		super(context, new CyborgWolfModel(CyborgWolfModel.createBodyLayer().bakeRoot()), 0.58f);
	}

	@Override
	public CyborgWolfModel.State createRenderState() {
		return new CyborgWolfModel.State();
	}

	@Override
	public void extractRenderState(CyborgWolfEntity entity, CyborgWolfModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.bikeMode = entity.isBikeMode();
	}

	@Override
	public Identifier getTextureLocation(CyborgWolfModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(CyborgWolfModel.State state, PoseStack poseStack) {
		float s = state.bikeMode ? 1.24f : 1.05f;
		poseStack.scale(s, s, s);
	}
}
