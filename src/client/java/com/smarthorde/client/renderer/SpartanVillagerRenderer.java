package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SpartanVillagerModel;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

public class SpartanVillagerRenderer extends HumanoidMobRenderer<SpartanVillagerEntity, HumanoidRenderState, SpartanVillagerModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/meme/spartan_villager.png");

	public SpartanVillagerRenderer(EntityRendererProvider.Context context) {
		super(context, new SpartanVillagerModel(SpartanVillagerModel.createBodyLayer().bakeRoot()), 0.55f);
	}

	@Override
	public HumanoidRenderState createRenderState() {
		return new HumanoidRenderState();
	}

	@Override
	public Identifier getTextureLocation(HumanoidRenderState state) {
		return TEXTURE;
	}
}
