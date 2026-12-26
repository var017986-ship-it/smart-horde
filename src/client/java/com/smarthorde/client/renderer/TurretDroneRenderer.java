package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.TurretDroneModel;
import com.smarthorde.entity.TurretDroneEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class TurretDroneRenderer extends MobRenderer<TurretDroneEntity, TurretDroneModel.State, TurretDroneModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/turret_drone.png");

	public TurretDroneRenderer(EntityRendererProvider.Context context) {
		super(context, new TurretDroneModel(TurretDroneModel.createBodyLayer().bakeRoot()), 0.45f);
	}

	@Override
	public TurretDroneModel.State createRenderState() {
		return new TurretDroneModel.State();
	}

	@Override
	public void extractRenderState(TurretDroneEntity entity, TurretDroneModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.firing = entity.isFiring();
	}

	@Override
	public Identifier getTextureLocation(TurretDroneModel.State state) {
		return TEXTURE;
	}
}
