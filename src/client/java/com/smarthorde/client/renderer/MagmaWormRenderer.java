package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.MagmaWormModel;
import com.smarthorde.entity.MagmaWormEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class MagmaWormRenderer extends MobRenderer<MagmaWormEntity, LivingEntityRenderState, MagmaWormModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/magma_worm.png");

	public MagmaWormRenderer(EntityRendererProvider.Context context) {
		super(context, new MagmaWormModel(MagmaWormModel.createBodyLayer().bakeRoot()), 0.95f);
	}

	@Override
	public LivingEntityRenderState createRenderState() {
		return new LivingEntityRenderState();
	}

	@Override
	public Identifier getTextureLocation(LivingEntityRenderState state) {
		return TEXTURE;
	}
}
