package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

public class BomberZombieRenderer extends ZombieRenderer {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/zombie/bomber_zombie.png");

	public BomberZombieRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public Identifier getTextureLocation(ZombieRenderState state) {
		return TEXTURE;
	}
}
