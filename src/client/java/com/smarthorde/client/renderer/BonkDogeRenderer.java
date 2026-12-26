package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.meme.BonkDogeEntity;
import net.minecraft.client.model.animal.wolf.AdultWolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.resources.Identifier;

public class BonkDogeRenderer extends MobRenderer<BonkDogeEntity, WolfRenderState, AdultWolfModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/meme/bonk_doge.png");

	public BonkDogeRenderer(EntityRendererProvider.Context context) {
		super(context, new AdultWolfModel(context.bakeLayer(ModelLayers.WOLF)), 0.5f);
	}

	@Override
	public WolfRenderState createRenderState() {
		return new WolfRenderState();
	}

	@Override
	public void extractRenderState(BonkDogeEntity entity, WolfRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.isAngry = true;
		state.tailAngle = 1.6f;
	}

	@Override
	public Identifier getTextureLocation(WolfRenderState state) {
		return TEXTURE;
	}

	@Override
	protected void scale(WolfRenderState state, PoseStack poseStack) {
		poseStack.scale(1.18f, 1.18f, 1.18f);
	}
}
