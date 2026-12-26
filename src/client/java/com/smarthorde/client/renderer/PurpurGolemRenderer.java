package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.PurpurGolemEntity;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.IronGolemRenderState;
import net.minecraft.resources.Identifier;

public class PurpurGolemRenderer extends MobRenderer<PurpurGolemEntity, IronGolemRenderState, IronGolemModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/boss/purpur_golem.png");

	public PurpurGolemRenderer(EntityRendererProvider.Context context) {
		super(context, new IronGolemModel(context.bakeLayer(ModelLayers.IRON_GOLEM)), 0.5f);
	}

	@Override
	public IronGolemRenderState createRenderState() {
		return new IronGolemRenderState();
	}

	@Override
	public Identifier getTextureLocation(IronGolemRenderState state) {
		return TEXTURE;
	}

	@Override
	protected void scale(IronGolemRenderState state, PoseStack poseStack) {
		poseStack.scale(0.68f, 0.68f, 0.68f);
	}
}
