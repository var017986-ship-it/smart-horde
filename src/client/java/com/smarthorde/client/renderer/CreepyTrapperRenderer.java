package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.CreepyTrapperModel;
import com.smarthorde.entity.CreepyTrapperEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class CreepyTrapperRenderer extends MobRenderer<CreepyTrapperEntity, CreepyTrapperModel.State, CreepyTrapperModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/creepy_trapper.png");

	public CreepyTrapperRenderer(EntityRendererProvider.Context context) {
		super(context, new CreepyTrapperModel(CreepyTrapperModel.createBodyLayer().bakeRoot()), 0.48f);
	}

	@Override
	public CreepyTrapperModel.State createRenderState() {
		return new CreepyTrapperModel.State();
	}

	@Override
	public void extractRenderState(CreepyTrapperEntity entity, CreepyTrapperModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.scaring = entity.isScaring();
	}

	@Override
	public Identifier getTextureLocation(CreepyTrapperModel.State state) {
		return TEXTURE;
	}
}
