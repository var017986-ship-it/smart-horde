package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.livestock.ZombieSmartHorseEntity;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.resources.Identifier;

public class ZombieSmartHorseRenderer extends MobRenderer<ZombieSmartHorseEntity, EquineRenderState, HorseModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/livestock/zombie_horse.png");

	public ZombieSmartHorseRenderer(EntityRendererProvider.Context context) {
		super(context, new HorseModel(context.bakeLayer(ModelLayers.HORSE)), 0.75f);
	}

	@Override
	public EquineRenderState createRenderState() {
		return new EquineRenderState();
	}

	@Override
	public Identifier getTextureLocation(EquineRenderState state) {
		return TEXTURE;
	}
}
