package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.livestock.ZombieChickenEntity;
import net.minecraft.client.model.animal.chicken.AdultChickenModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.resources.Identifier;

public class ZombieChickenRenderer extends MobRenderer<ZombieChickenEntity, ChickenRenderState, AdultChickenModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/livestock/zombie_chicken.png");

	public ZombieChickenRenderer(EntityRendererProvider.Context context) {
		super(context, new AdultChickenModel(context.bakeLayer(ModelLayers.CHICKEN)), 0.3f);
	}

	@Override
	public ChickenRenderState createRenderState() {
		return new ChickenRenderState();
	}

	@Override
	public Identifier getTextureLocation(ChickenRenderState state) {
		return TEXTURE;
	}
}
