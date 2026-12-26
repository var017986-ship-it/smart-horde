package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.TurretDroneModel;
import com.smarthorde.entity.TurretDroneEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class TurretDroneRenderer extends MobRenderer<TurretDroneEntity, TurretDroneModel.State, TurretDroneModel> {
	private static final Identifier TEX_BULLET  = SmartHordeMod.id("textures/entity/turret_drone.png");
	private static final Identifier TEX_LASER   = SmartHordeMod.id("textures/entity/laser_drone.png");
	private static final Identifier TEX_GRENADE = SmartHordeMod.id("textures/entity/grenade_drone.png");
	private static final Identifier TEX_SAW     = SmartHordeMod.id("textures/entity/saw_drone.png");
	private static final Identifier TEX_HEALER  = SmartHordeMod.id("textures/entity/healer_drone.png");
	private static final Identifier TEX_MINER   = SmartHordeMod.id("textures/entity/miner_drone.png");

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
		state.droneType = entity.getDroneType();
	}

	@Override
	public Identifier getTextureLocation(TurretDroneModel.State state) {
		return switch (state.droneType) {
			case 1 -> TEX_LASER;
			case 2 -> TEX_GRENADE;
			case 3 -> TEX_SAW;
			case 4 -> TEX_HEALER;
			case 5 -> TEX_MINER;
			default -> TEX_BULLET;
		};
	}
}
