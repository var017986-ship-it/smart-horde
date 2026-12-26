package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SpartanVillagerModel;
import com.smarthorde.entity.meme.VillageGuardEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

public class VillageGuardRenderer extends HumanoidMobRenderer<VillageGuardEntity, HumanoidRenderState, SpartanVillagerModel> {
	private static final Identifier SPEARMAN_TEX = SmartHordeMod.id("textures/entity/meme/village_spearman.png");
	private static final Identifier ARCHER_TEX = SmartHordeMod.id("textures/entity/meme/village_archer.png");

	public static class State extends HumanoidRenderState {
		public boolean archer;
	}

	public VillageGuardRenderer(EntityRendererProvider.Context context) {
		super(context, new SpartanVillagerModel(SpartanVillagerModel.createBodyLayer().bakeRoot()), 0.48f);
	}

	@Override
	public HumanoidRenderState createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(VillageGuardEntity entity, HumanoidRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		if (state instanceof State s) {
			s.archer = entity.isArcher();
		}
	}

	@Override
	public Identifier getTextureLocation(HumanoidRenderState state) {
		return (state instanceof State s && s.archer) ? ARCHER_TEX : SPEARMAN_TEX;
	}
}
